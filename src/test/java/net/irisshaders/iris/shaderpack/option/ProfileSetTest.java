package net.irisshaders.iris.shaderpack.option;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Visus 0.12.0 (V-59): profiles may share a base profile. */
class ProfileSetTest {
	private static ProfileSet parse(Map<String, List<String>> tree) {
		return ProfileSet.fromTree(new LinkedHashMap<>(tree), OptionSet.builder().build());
	}

	@Test
	void aSharedBaseIsNotACycle() {
		assertEquals(4, parse(Map.of(
			"BASE", List.of("QUALITY=1"),
			"LEFT", List.of("profile.BASE"),
			"RIGHT", List.of("profile.BASE"),
			"ALL", List.of("profile.LEFT", "profile.RIGHT"))).size());
	}

	@Test
	void aCycleIsStillRefused() {
		assertThrows(IllegalArgumentException.class, () -> parse(Map.of("A", List.of("profile.B"), "B", List.of("profile.A"))));
		assertThrows(IllegalArgumentException.class, () -> parse(Map.of("A", List.of("profile.A"))));
	}
}
