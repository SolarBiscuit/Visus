package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;
import dev.visus.api.bridge.VertexSnippet;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
	void theSameRegistrationAgainIsNoChange() { // each change reloads the pack
		BridgeRegistry registry = new BridgeRegistry();
		List<String> reloads = new ArrayList<>();
		BridgeApiImpl api = new BridgeApiImpl(registry, reloads::add);
		for (int i = 0; i < 2; i++) {
			api.set("gale", "WAVING", "true", Policy.ASSIST);
			api.mapLike("gale", "gale:reed", "minecraft:sugar_cane", Policy.ASSIST);
			api.add("gale", snippet("waves"), Policy.ASSIST);
		}
		assertEquals(3, reloads.size(), reloads.toString());
		assertEquals(1, registry.materials().length);
		api.set("gale", "WAVING", "false", Policy.ASSIST);
		assertEquals(4, reloads.size());
		assertEquals(1, registry.options().length);
	}

	private static final String ATMOS = "layout(std140) uniform AtmosFrame { vec4 atmos_time; };";
	private static final String GALE = "layout(std140) uniform GaleWind { vec4 w; };";

	private static BridgeRegistry filled(String... owners) {
		BridgeRegistry registry = new BridgeRegistry();
		for (String owner : owners) {
			registry.addSnippet(owner, snippet(owner + "_a"), Policy.ASSIST);
			registry.addSnippet(owner, snippet(owner + "_b"), Policy.ASSIST);
			if (owner.equals("atmos")) registry.reserveUbo("atmos", "AtmosFrame", ATMOS, 72);
			if (owner.equals("gale")) registry.reserveUbo("gale", "GaleWind", GALE, 72);
		}
		return registry;
	}

	@Test
	void theLoadOrderOfModsChangesNeitherTheGlslNorItsFingerprint() { // V-29: the disk cache key
		BridgeRegistry one = filled("atmos", "gale", "lumis");
		for (String[] order : new String[][]{{"lumis", "gale", "atmos"}, {"gale", "atmos", "lumis"}}) {
			BridgeRegistry other = filled(order);
			assertEquals(one.glslFingerprint(), other.glslFingerprint());
			assertEquals(SnippetGlsl.build(one.snippets(), one.ubos(), n -> false).declarations(),
				SnippetGlsl.build(other.snippets(), other.ubos(), n -> false).declarations());
		}
	}

	@Test
	void theFingerprintCoversEverythingASnippetWrites() {
		Set<String> seen = new HashSet<>();
		VertexSnippet[] variants = {
			new VertexSnippet("w", List.of(), "a();", 1, ""), new VertexSnippet("w", List.of(), "b();", 1, ""),
			new VertexSnippet("w", List.of(), "a();", 2, ""), new VertexSnippet("w", List.of(), "a();", 1, "marker"),
			new VertexSnippet("v", List.of(), "a();", 1, ""), new VertexSnippet("w", List.of("float x;"), "a();", 1, ""),
			new VertexSnippet("w", List.of("float", " x;"), "a();", 1, "")};
		for (VertexSnippet variant : variants) {
			BridgeRegistry registry = new BridgeRegistry();
			registry.addSnippet("gale", variant, Policy.ASSIST);
			assertTrue(seen.add(registry.glslFingerprint()), variant.toString());
		}
		BridgeRegistry registry = new BridgeRegistry();
		registry.addSnippet("gale", variants[0], Policy.OVERRIDE);
		assertTrue(seen.add(registry.glslFingerprint()), "policy");
		registry.reserveUbo("gale", "GaleWind", GALE, 72);
		assertTrue(seen.add(registry.glslFingerprint()), "uniform block");
		// the same characters, split between two neighbouring fields in another place
		for (String[] idAndBody : new String[][] {{"w", "xa();"}, {"wx", "a();"}}) {
			registry = new BridgeRegistry();
			registry.addSnippet("gale", new VertexSnippet(idAndBody[0], List.of(), idAndBody[1], 1, ""), Policy.ASSIST);
			assertTrue(seen.add(registry.glslFingerprint()), idAndBody[0] + " + " + idAndBody[1]);
		}
	}

	@Test
	void whatWritesNoGlslKeepsTheFingerprint() {
		BridgeRegistry registry = new BridgeRegistry();
		registry.setOption("gale", "WAVING", "true", Policy.ASSIST);
		registry.addMaterial("gale", "minecraft:oak_leaves", "minecraft:oak_leaves", Policy.ASSIST);
		registry.reserveUbo("atmos", "AtmosFrame", ATMOS, 72); // declared only when a snippet runs
		assertEquals(BridgeRegistry.NO_GLSL, registry.glslFingerprint());
		registry.addSnippet("gale", snippet("waves"), Policy.ASSIST);
		String before = registry.glslFingerprint();
		registry.setOption("gale", "WAVING", "false", Policy.ASSIST);
		assertEquals(before, registry.glslFingerprint());
		assertNotEquals(BridgeRegistry.NO_GLSL, before);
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
