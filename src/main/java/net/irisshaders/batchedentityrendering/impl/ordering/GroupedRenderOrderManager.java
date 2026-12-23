package net.irisshaders.batchedentityrendering.impl.ordering;

import dev.visus.render.GroupDepth;
import net.irisshaders.batchedentityrendering.impl.BlendingStateHolder;
import net.irisshaders.batchedentityrendering.impl.TransparencyType;
import net.irisshaders.batchedentityrendering.impl.WrappableRenderType;
import net.minecraft.client.renderer.RenderType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * The part of a render order that does not depend on how it is found: the entity groups (V-01), and which type came
 * before which in the current group. The rest is a {@link TypeOrder} per transparency. Taken out of {@link GraphTranslucencyRenderOrderManager} in Visus 0.14.0.
 */
abstract class GroupedRenderOrderManager implements RenderOrderManager {
	// Visus 0.10.0: TransparencyType.values() copies its array on every call.
	private static final TransparencyType[] TRANSPARENCY_TYPES = TransparencyType.values();
	private static final Logger LOGGER = LoggerFactory.getLogger("Visus");

	/** One order per transparency, by ordinal. */
	private final TypeOrder<RenderType>[] layers;

	/** The last type of each transparency in the open group, by ordinal. */
	private final RenderType[] currentTypes = new RenderType[TRANSPARENCY_TYPES.length];
	// Visus V-01: a re-entrant depth counter instead of Oculus's boolean, which threw "Already in a group".
	private final GroupDepth groupDepth = new GroupDepth();
	private boolean warnedUnmatchedEnd;
	private boolean warnedLeakedGroup;

	@SuppressWarnings("unchecked")
	GroupedRenderOrderManager(Supplier<TypeOrder<RenderType>> order) {
		layers = new TypeOrder[TRANSPARENCY_TYPES.length];
		Arrays.setAll(layers, i -> order.get());
	}

	static TransparencyType getTransparencyType(RenderType type) {
		while (type instanceof WrappableRenderType) {
			type = ((WrappableRenderType) type).unwrap();
		}

		if (type instanceof BlendingStateHolder) {
			return ((BlendingStateHolder) type).getTransparencyType();
		}

		// Default to "generally transparent" if we can't figure it out.
		return TransparencyType.GENERAL_TRANSPARENT;
	}

	@Override
	public void begin(RenderType renderType) {
		int transparency = getTransparencyType(renderType).ordinal();
		RenderType previous = null;
		if (groupDepth.isInGroup()) {
			previous = currentTypes[transparency];
			currentTypes[transparency] = renderType;
		}
		layers[transparency].add(renderType, previous);
	}

	@Override
	public void reset() {
		for (TypeOrder<RenderType> layer : layers) {
			layer.clear();
		}
	}

	@Override
	public void resetType(TransparencyType type) {
		layers[type.ordinal()].clear();
	}

	@Override
	public void getRenderOrderInto(List<RenderType> out) {
		out.clear();
		for (TypeOrder<RenderType> layer : layers) {
			layer.appendOrder(out);
		}
	}

	@Override
	public void forgetRenderOrder() {
		for (TypeOrder<RenderType> layer : layers) {
			layer.forget();
		}
	}

	@Override
	public void startGroup() {
		// A nested group (an entity rendered from inside another entity's renderer) joins the outer group, so its
		// types are ordered as part of the outer entity.
		if (groupDepth.enter()) {
			clearCurrentTypes();
		}
	}

	@Override
	public boolean maybeStartGroup() {
		if (!groupDepth.tryEnterOutermost()) {
			return false;
		}

		clearCurrentTypes();
		return true;
	}

	@Override
	public void endGroup() {
		if (!groupDepth.isInGroup()) {
			if (!warnedUnmatchedEnd) {
				warnedUnmatchedEnd = true;
				LOGGER.warn("Entity render group ended without being started; ignoring (logged once).");
			}

			return;
		}

		if (groupDepth.exit()) {
			clearCurrentTypes();
		}
	}

	@Override
	public void resetGroupState() {
		int leaked = groupDepth.reset();

		if (leaked > 0) {
			clearCurrentTypes();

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
	public List<RenderType> getRenderOrder() {
		List<RenderType> allLayers = new ArrayList<>();
		getRenderOrderInto(allLayers);
		return allLayers;
	}

	private void clearCurrentTypes() {
		Arrays.fill(currentTypes, null);
	}
}
