package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OptionOverridesTest {
	private static BridgeRegistry.OptionOverride o(String owner, String option, String value, Policy policy) {
		return new BridgeRegistry.OptionOverride(owner, option, value, policy);
	}

	@Test
	void assistOnlyFillsWhatThePlayerLeftUnset() {
		Map<String, String> player = Map.of("SHADOWS", "false");
		OptionOverrides.Result result = OptionOverrides.apply(player, new BridgeRegistry.OptionOverride[]{
			o("gale", "SHADOWS", "true", Policy.ASSIST),
			o("gale", "WAVING", "true", Policy.ASSIST)});

		assertEquals("false", result.effective().get("SHADOWS"));
		assertEquals("true", result.effective().get("WAVING"));
		assertEquals(Set.of("WAVING"), result.applied());
		assertTrue(result.lockedBy().isEmpty());
	}

	@Test
	void overrideWinsOverThePlayerAndLocks() {
		OptionOverrides.Result result = OptionOverrides.apply(Map.of("WAVING", "false"), new BridgeRegistry.OptionOverride[]{
			o("gale", "WAVING", "true", Policy.OVERRIDE)});

		assertEquals("true", result.effective().get("WAVING"));
		assertEquals("gale", result.lockedBy().get("WAVING"));
	}

	@Test
	void firstOverrideWinsAndBeatsAnyAssist() {
		OptionOverrides.Result result = OptionOverrides.apply(Map.of(), new BridgeRegistry.OptionOverride[]{
			o("lumis", "WAVING", "false", Policy.ASSIST),
			o("gale", "WAVING", "true", Policy.OVERRIDE),
			o("torrente", "WAVING", "false", Policy.OVERRIDE)});

		assertEquals("true", result.effective().get("WAVING"));
		assertEquals("gale", result.lockedBy().get("WAVING"));
	}

	@Test
	void deferChangesNothing() {
		OptionOverrides.Result result = OptionOverrides.apply(Map.of(), new BridgeRegistry.OptionOverride[]{
			o("gale", "WAVING", "true", Policy.DEFER)});

		assertFalse(result.effective().containsKey("WAVING"));
		assertTrue(result.applied().isEmpty());
	}

	@Test
	void modValuesAreNeverSaved() {
		Map<String, String> player = new HashMap<>(Map.of("WAVING", "false"));
		Properties toSave = new Properties();
		toSave.setProperty("WAVING", "true");     // the pack's value, forced by a mod
		toSave.setProperty("SHADOWS", "true");    // assisted, the player never set it
		toSave.setProperty("BLOOM", "false");     // the player's own change

		OptionOverrides.restorePlayerValues(toSave, player, Set.of("WAVING", "SHADOWS"));

		assertEquals("false", toSave.getProperty("WAVING"));
		assertFalse(toSave.containsKey("SHADOWS"));
		assertEquals("false", toSave.getProperty("BLOOM"));
	}
}
