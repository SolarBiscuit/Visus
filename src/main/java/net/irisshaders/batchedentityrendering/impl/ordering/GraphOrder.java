package net.irisshaders.batchedentityrendering.impl.ordering;

import de.odysseus.ithaka.digraph.Digraphs;
import de.odysseus.ithaka.digraph.MapDigraph;
import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSet;
import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSetPolicy;
import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSetProvider;
import de.odysseus.ithaka.digraph.util.fas.SimpleFeedbackArcSetProvider;
import dev.visus.render.GraphOrderMemo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Oculus's way to an order: a graph of the types, sorted topologically after its cycles are broken. */
final class GraphOrder<T> implements TypeOrder<T> {
	private final FeedbackArcSetProvider feedbackArcSetProvider = new SimpleFeedbackArcSetProvider();
	private final MapDigraph<T> graph = new MapDigraph<>();
	private final GraphOrderMemo<T> memo = new GraphOrderMemo<>();
	private final Set<T> discoveredScratch = new HashSet<>();
	private final List<T> orderScratch = new ArrayList<>();

	@Override
	public void add(T type, T previous) {
		graph.add(type);

		if (previous != null) {
			// Visus 0.10.0 (V-36): the weight read and written as an int, not through an OptionalInt.
			graph.putInt(previous, type, graph.getInt(previous, type, 0) + 1);
		}
	}

	@Override
	public void appendOrder(List<T> out) {
		if (graph.getVertexCount() == 0) {
			return;
		}

		// Visus 0.11.0 (V-43): the search below only runs when the graph differs from the last one.
		if (!memo.matches(graph)) {
			boolean hadCycles = order(graph, orderScratch);
			memo.store(orderScratch, hadCycles);
			orderScratch.clear();
		}

		List<T> order = memo.order();
		for (int i = 0, n = order.size(); i < n; i++) {
			out.add(order.get(i));
		}
	}

	@Override
	public void clear() {
		// Visus 0.10.0 (V-36): cleared, not rebuilt every frame. A cleared graph orders its vertices and edges by
		// insertion again, exactly like a new one.
		graph.clear();
	}

	@Override
	public void forget() {
		memo.forget();
	}

	/** Puts the order of {@code graph} into {@code out}. Returns true if the graph had cycles, which it then lost. */
	boolean order(MapDigraph<T> graph, List<T> out) {
		boolean hadCycles = removeCycles(graph);
		Digraphs.toposort(graph, false, discoveredScratch, out);
		discoveredScratch.clear();
		return hadCycles;
	}

	/** Returns true if the graph had cycles, which are then broken. */
	private boolean removeCycles(MapDigraph<T> graph) {
		// TODO: Make sure that FAS can't become a bottleneck!
		// Running NP-hard algorithms in a real time rendering loop might not be an amazing idea.
		// This shouldn't be necessary in sane scenes, though, and if there aren't cycles,
		// then this *should* be relatively inexpensive, since it'll bail out and return an empty set.
		FeedbackArcSet<T> arcSet =
			feedbackArcSetProvider.getFeedbackArcSet(graph, graph, FeedbackArcSetPolicy.MIN_WEIGHT);

		if (arcSet.getEdgeCount() == 0) {
			return false;
		}

		// This means that our dependency graph had cycles!!!
		// This is very weird and isn't expected - but we try to handle it gracefully anyways.

		// Our feedback arc set algorithm finds some dependency links that can be removed hopefully
		// without disrupting the overall order too much. Hopefully it isn't too slow!
		for (T source : arcSet.vertices()) {
			for (T target : arcSet.targets(source)) {
				graph.remove(source, target);
			}
		}
		return true;
	}
}
