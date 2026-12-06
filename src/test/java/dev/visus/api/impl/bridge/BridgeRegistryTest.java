package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;
import dev.visus.api.bridge.VertexSnippet;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BridgeRegistryTest {
	private static VertexSnippet snippet(String id) {
		return new VertexSnippet(id, List.of(), "_vert_position.y += 0.0;", 1, "");
	}

	@Test
	void everyRegistrationChangesTheVersion() {
		BridgeRegistry registry = new BridgeRegistry();
		int v0 = registry.version();
		registry.setOption("gale", "WAVING", "true", Policy.ASSIST);
		int v1 = registry.version();
		registry.addSnippet("gale", snippet("waves"), Policy.OVERRIDE);
		int v2 = registry.version();

		assertNotEquals(v0, v1);
		assertNotEquals(v1, v2);
	}

	@Test
	void sameOwnerAndOptionReplaces() {
		BridgeRegistry registry = new BridgeRegistry();
		registry.setOption("gale", "WAVING", "true", Policy.ASSIST);
		registry.setOption("gale", "WAVING", "false", Policy.OVERRIDE);
		registry.setOption("lumis", "WAVING", "true", Policy.ASSIST);

		assertEquals(2, registry.options().length);
		assertEquals("false", registry.options()[0].value());
		assertEquals(Policy.OVERRIDE, registry.options()[0].policy());
		assertEquals("lumis", registry.options()[1].owner());
	}

	@Test
	void clearRemovesOnlyThatOwner() {
		BridgeRegistry registry = new BridgeRegistry();
		registry.setOption("gale", "A", "1", Policy.ASSIST);
		registry.setOption("lumis", "B", "2", Policy.ASSIST);
		registry.clearOptions("gale");

		assertEquals(1, registry.options().length);
		assertEquals("lumis", registry.options()[0].owner());
	}

	@Test
	void sameSnippetIdReplaces() {
		BridgeRegistry registry = new BridgeRegistry();
		registry.addSnippet("gale", snippet("waves"), Policy.ASSIST);
		registry.addSnippet("gale", snippet("waves"), Policy.OVERRIDE);

		assertEquals(1, registry.snippets().length);
		assertEquals(Policy.OVERRIDE, registry.snippets()[0].policy());
	}

	@Test
	void uboBindingsCountDownAndRepeatTheSameBinding() {
		BridgeRegistry registry = new BridgeRegistry();
		String frame = "layout(std140) uniform AtmosFrame { vec4 atmos_time; };";
		assertEquals(71, registry.reserveUbo("atmos", "AtmosFrame", frame, 72));
		assertEquals(71, registry.reserveUbo("atmos", "AtmosFrame", frame, 72));
		assertEquals(70, registry.reserveUbo("gale", "GaleWind", "layout(std140) uniform GaleWind { vec4 w; };", 72));
	}

	@Test
	void uboRulesAreEnforced() {
		BridgeRegistry registry = new BridgeRegistry();
		assertThrows(IllegalStateException.class, () -> registry.reserveUbo("a", "B", "decl", 0));
		registry.reserveUbo("a", "B", "decl", 36);
		assertThrows(IllegalStateException.class, () -> registry.reserveUbo("other", "B", "decl", 36));
		assertThrows(IllegalStateException.class, () -> registry.reserveUbo("a", "B", "different", 36));
	}

	@Test
	void blockIdsMustBeNamespacedAndNotTags() {
		BridgeRegistry registry = new BridgeRegistry();
		assertThrows(IllegalArgumentException.class, () -> registry.addMaterial("m", "oak_leaves", "minecraft:oak_leaves", Policy.ASSIST));
		assertThrows(IllegalArgumentException.class, () -> registry.addMaterial("m", "#minecraft:leaves", "minecraft:oak_leaves", Policy.ASSIST));
		assertThrows(IllegalArgumentException.class, () -> registry.setOption(" ", "A", "1", Policy.ASSIST));
	}
}
