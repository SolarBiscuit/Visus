package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Merges mod option overrides into the player's option values for a pack load. Pure, so unit-tested. */
public final class OptionOverrides {
	/**
	 * @param effective the values the pack is built with
	 * @param applied   the options whose value came from a mod; they must not be saved to the pack's option file
	 * @param lockedBy  OVERRIDE options and the owner that set them
	 */
	public record Result(Map<String, String> effective, Set<String> applied, Map<String, String> lockedBy) {
	}

	private OptionOverrides() {
	}

	/**
	 * OVERRIDE entries win over the player, the first registered winning between mods. ASSIST entries only fill options
	 * the player has not set and no OVERRIDE took. DEFER entries change nothing.
	 */
	public static Result apply(Map<String, String> playerValues, BridgeRegistry.OptionOverride[] overrides) {
		Map<String, String> effective = new HashMap<>(playerValues);
		Set<String> applied = new LinkedHashSet<>();
		Map<String, String> lockedBy = new LinkedHashMap<>();

		for (BridgeRegistry.OptionOverride override : overrides) {
			if (override.policy() == Policy.OVERRIDE && !lockedBy.containsKey(override.option())) {
				effective.put(override.option(), override.value());
				applied.add(override.option());
				lockedBy.put(override.option(), override.owner());
			}
		}

		for (BridgeRegistry.OptionOverride override : overrides) {
			if (override.policy() == Policy.ASSIST && !playerValues.containsKey(override.option())
				&& !applied.contains(override.option())) {
				effective.put(override.option(), override.value());
				applied.add(override.option());
			}
		}

		return new Result(effective, Collections.unmodifiableSet(applied), Collections.unmodifiableMap(lockedBy));
	}

	/**
	 * Keeps mod values out of the saved file: an applied option is saved with the player's own value, or not at all.
	 */
	public static void restorePlayerValues(Map<Object, Object> toSave, Map<String, String> playerValues, Set<String> applied) {
		for (String option : applied) {
			String own = playerValues.get(option);
			if (own != null) {
				toSave.put(option, own);
			} else {
				toSave.remove(option);
			}
		}
	}
}
