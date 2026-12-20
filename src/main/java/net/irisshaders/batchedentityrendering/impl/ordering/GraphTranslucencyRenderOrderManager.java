package net.irisshaders.batchedentityrendering.impl.ordering;

import dev.visus.render.GraphOrderMemo;
import dev.visus.render.GroupDepth;
import de.odysseus.ithaka.digraph.Digraphs;
import de.odysseus.ithaka.digraph.MapDigraph;
import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSet;
import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSetPolicy;
import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSetProvider;
import de.odysseus.ithaka.digraph.util.fas.SimpleFeedbackArcSetProvider;
import net.irisshaders.batchedentityrendering.impl.BlendingStateHolder;
import net.irisshaders.batchedentityrendering.impl.TransparencyType;
import net.irisshaders.batchedentityrendering.impl.WrappableRenderType;
import net.minecraft.client.renderer.RenderType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GraphTranslucencyRenderOrderManager implements RenderOrderManager {
	private final FeedbackArcSetProvider feedbackArcSetProvider;
	private final EnumMap<TransparencyType, MapDigraph<RenderType>> types;
	// Visus 0.10.0: TransparencyType.values() copies its array on every call.
	private static final TransparencyType[] TRANSPARENCY_TYPES = TransparencyType.values();
	private final EnumMap<TransparencyType, RenderType> currentTypes;
	private final GraphOrderMemo<RenderType>[] memos;
	private final Set<RenderType> discoveredScratch = new HashSet<>();
	private final List<RenderType> orderScratch = new ArrayList<>();
	private static final Logger LOGGER = LoggerFactory.getLogger("Visus");
	// Visus V-01: a re-entrant depth counter instead of Oculus's boolean, which threw "Already in a group".
	private final GroupDepth groupDepth = new GroupDepth();
	private boolean warnedUnmatchedEnd;
	private boolean warnedLeakedGroup;

	@SuppressWarnings("unchecked")
	public GraphTranslucencyRenderOrderManager() {
		memos = new GraphOrderMemo[TRANSPARENCY_TYPES.length];
		Arrays.setAll(memos, i -> new GraphOrderMemo<>());
		feedbackArcSetProvider = new SimpleFeedbackArcSetProvider();
		types = new EnumMap<>(TransparencyType.class);
		currentTypes = new EnumMap<>(TransparencyType.class);

		for (TransparencyType type : TransparencyType.values()) {
			types.put(type, new MapDigraph<>());
		}
	}

	private static TransparencyType getTransparencyType(RenderType type) {
		while (type instanceof WrappableRenderType) {
			type = ((WrappableRenderType) type).unwrap();
		}

		if (type instanceof BlendingStateHolder) {
			return ((BlendingStateHolder) type).getTransparencyType();
		}

		// Default to "generally transparent" if we can't figure it out.
		return TransparencyType.GENERAL_TRANSPARENT;
	}

	public void begin(RenderType renderType) {
		TransparencyType transparencyType = getTransparencyType(renderType);
		MapDigraph<RenderType> graph = types.get(transparencyType);
		graph.add(renderType);

		if (groupDepth.isInGroup()) {
			RenderType previous = currentTypes.put(transparencyType, renderType);

			if (previous == null) {
				return;
			}

			// Visus 0.10.0 (V-36): the weight read and written as an int, not through an OptionalInt.
			int weight = graph.getInt(previous, renderType, 0);
			weight += 1;
			graph.putInt(previous, renderType, weight);
		}
	}

	public void startGroup() {
		// A nested group (an entity rendered from inside another entity's renderer) joins the outer group, so its
		// types are ordered as part of the outer entity.
		if (groupDepth.enter()) {
			currentTypes.clear();
		}
	}

	public boolean maybeStartGroup() {
		if (!groupDepth.tryEnterOutermost()) {
			return false;
		}

		currentTypes.clear();
		return true;
	}

	public void endGroup() {
		if (!groupDepth.isInGroup()) {
			if (!warnedUnmatchedEnd) {
				warnedUnmatchedEnd = true;
				LOGGER.warn("Entity render group ended without being started; ignoring (logged once).");
			}

			return;
		}

		if (groupDepth.exit()) {
			currentTypes.clear();
		}
	}

	@Override
	public void resetGroupState() {
		int leaked = groupDepth.reset();

		if (leaked > 0) {
			currentTypes.clear();

			if (!warnedLeakedGroup) {
				warnedLeakedGroup = true;
				LOGGER.warn("{} entity render group(s) were still open at frame start, probably after a renderer threw; "
					+ "closed them (logged once).", leaked);
			}
		}
	}

	/** For tests: how deep the current group nesting is. */
	public int getGroupDepth() {
		return groupDepth.depth();
	}

	@Override
	public void reset() {
		// Visus 0.10.0 (V-36): the graphs are cleared, not rebuilt every frame. A cleared graph orders its vertices
		// and edges by insertion again, exactly like a new one.
		for (TransparencyType type : TRANSPARENCY_TYPES) {
			types.get(type).clear();
		}
	}

	@Override
	public void resetType(TransparencyType type) {
		types.get(type).clear();
	}

	public List<RenderType> getRenderOrder() {
		List<RenderType> allLayers = new ArrayList<>();
		getRenderOrderInto(allLayers);
		return allLayers;
	}

	@Override
	public void getRenderOrderInto(List<RenderType> out) {
		out.clear();

		for (TransparencyType type : TRANSPARENCY_TYPES) {
			MapDigraph<RenderType> graph = types.get(type);
			if (graph.getVertexCount() == 0) {
				continue;
			}

			// Visus 0.11.0 (V-43): the search below only runs when the graph differs from the last one.
			GraphOrderMemo<RenderType> memo = memos[type.ordinal()];
			if (!memo.matches(graph)) {
				boolean hadCycles = removeCycles(graph);
				Digraphs.toposort(graph, false, discoveredScratch, orderScratch);
				memo.store(orderScratch, hadCycles);
				discoveredScratch.clear();
				orderScratch.clear();
			}

			List<RenderType> order = memo.order();
			for (int i = 0, n = order.size(); i < n; i++) {
				out.add(order.get(i));
			}
		}
	}

	/** Returns true if the graph had cycles, which are then broken. */
	private boolean removeCycles(MapDigraph<RenderType> graph) {
		// TODO: Make sure that FAS can't become a bottleneck!
		// Running NP-hard algorithms in a real time rendering loop might not be an amazing idea.
		// This shouldn't be necessary in sane scenes, though, and if there aren't cycles,
		// then this *should* be relatively inexpensive, since it'll bail out and return an empty set.
		FeedbackArcSet<RenderType> arcSet =
			feedbackArcSetProvider.getFeedbackArcSet(graph, graph, FeedbackArcSetPolicy.MIN_WEIGHT);

		if (arcSet.getEdgeCount() == 0) {
			return false;
		}

		// This means that our dependency graph had cycles!!!
		// This is very weird and isn't expected - but we try to handle it gracefully anyways.

		// Our feedback arc set algorithm finds some dependency links that can be removed hopefully
		// without disrupting the overall order too much. Hopefully it isn't too slow!
		for (RenderType source : arcSet.vertices()) {
			for (RenderType target : arcSet.targets(source)) {
				graph.remove(source, target);
			}
		}
		return true;
	}

	@Override
	public void forgetRenderOrder() {
		for (GraphOrderMemo<RenderType> memo : memos) {
			memo.forget();
		}
	}
}
