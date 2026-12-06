package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;
import it.unimi.dsi.fastutil.objects.Object2IntMap;

import java.util.List;

/** Applies material id assists to a pack's block state id map. Generic over the state type, so unit-tested. */
public final class MaterialAssist {
	/** Looks blocks up by namespaced id. */
	public interface Resolver<S> {
		/** All states of the block, or an empty list if the block does not exist. */
		List<S> states(String blockId);

		/** The block's default state, or null if the block does not exist. */
		S defaultState(String blockId);
	}

	private MaterialAssist() {
	}

	/**
	 * Gives each mapped block the id of its reference block's default state: ASSIST only for states the pack leaves
	 * unmapped, OVERRIDE for all. Mappings whose reference the pack does not map are skipped.
	 *
	 * @return how many states received an id
	 */
	public static <S> int apply(Object2IntMap<S> ids, BridgeRegistry.MaterialMapping[] mappings, Resolver<S> resolver) {
		int changed = 0;
		for (BridgeRegistry.MaterialMapping mapping : mappings) {
			if (mapping.policy() == Policy.DEFER) {
				continue;
			}
			S reference = resolver.defaultState(mapping.referenceBlock());
			if (reference == null || !ids.containsKey(reference)) {
				continue;
			}
			int id = ids.getInt(reference);
			for (S state : resolver.states(mapping.block())) {
				if (mapping.policy() == Policy.OVERRIDE || !ids.containsKey(state)) {
					if (!ids.containsKey(state) || ids.getInt(state) != id) {
						ids.put(state, id);
						changed++;
					}
				}
			}
		}
		return changed;
	}
}
