package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;
import dev.visus.api.bridge.VertexSnippet;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnippetGlslTest {
	private static final BridgeRegistry.Ubo FRAME =
		new BridgeRegistry.Ubo("atmos.lib", "AtmosFrame", "layout(std140) uniform AtmosFrame { vec4 atmos_time; };", 71);

	private static BridgeRegistry.Snippet entry(String owner, VertexSnippet snippet, Policy policy) {
		return new BridgeRegistry.Snippet(owner, snippet, policy);
	}

	@Test
	void noSnippetsMeansNoGlsl() {
		// Without API users the transform must stay identical (T1).
		SnippetGlsl.Result result = SnippetGlsl.build(new BridgeRegistry.Snippet[0], new BridgeRegistry.Ubo[]{FRAME}, name -> false);
		assertTrue(result.isEmpty());
	}

	@Test
	void buildsGatedFunctionsWithTheOwnersUniformBlockFirst() {
		VertexSnippet waves = new VertexSnippet("waves", List.of("float gale_wave(float t) { return sin(t); }"),
			"_vert_position.y += 0.05 * gale_wave(atmos_time.x);", 6, "");
		SnippetGlsl.Result result = SnippetGlsl.build(
			new BridgeRegistry.Snippet[]{entry("atmos.lib", waves, Policy.OVERRIDE)}, new BridgeRegistry.Ubo[]{FRAME}, name -> false);

		List<String> d = result.declarations();
		assertEquals(FRAME.declaration(), d.get(0));
		assertEquals("float gale_wave(float t) { return sin(t); }", d.get(1));
		assertEquals("void visus_snippet_atmos_lib_waves() { _vert_position.y += 0.05 * gale_wave(atmos_time.x); }", d.get(2));
		assertEquals("void visus_vertex_snippets() { uint visus_mesh = (a_PosId.w >> 3u) & 31u;"
			+ " if ((visus_mesh & 6u) != 0u) visus_snippet_atmos_lib_waves(); }", d.get(3));
	}

	@Test
	void maskZeroRunsForEveryVertex() {
		VertexSnippet all = new VertexSnippet("all", List.of(), "", 0, "");
		String dispatch = SnippetGlsl.build(new BridgeRegistry.Snippet[]{entry("m", all, Policy.OVERRIDE)},
			new BridgeRegistry.Ubo[0], name -> false).declarations().get(1);
		assertEquals("void visus_vertex_snippets() { uint visus_mesh = (a_PosId.w >> 3u) & 31u; visus_snippet_m_all(); }", dispatch);
	}

	@Test
	void assistStepsAsideWhenThePackHasTheMarkerAndDeferNeverRuns() {
		VertexSnippet waves = new VertexSnippet("waves", List.of(), "", 1, "waving_leaves");
		Set<String> packIdentifiers = Set.of("waving_leaves");

		assertTrue(SnippetGlsl.build(new BridgeRegistry.Snippet[]{entry("m", waves, Policy.ASSIST)},
			new BridgeRegistry.Ubo[0], packIdentifiers::contains).isEmpty());
		assertTrue(SnippetGlsl.build(new BridgeRegistry.Snippet[]{entry("m", waves, Policy.DEFER)},
			new BridgeRegistry.Ubo[0], name -> false).isEmpty());
		assertEquals(2, SnippetGlsl.build(new BridgeRegistry.Snippet[]{entry("m", waves, Policy.OVERRIDE)},
			new BridgeRegistry.Ubo[0], packIdentifiers::contains).declarations().size());
	}

	@Test
	void snippetRecordRejectsBadInput() {
		assertThrows(IllegalArgumentException.class, () -> new VertexSnippet("bad id", List.of(), "", 1, ""));
		assertThrows(IllegalArgumentException.class, () -> new VertexSnippet("ok", List.of(), "", 32, ""));
		assertThrows(IllegalArgumentException.class, () -> new VertexSnippet("ok", List.of(), "", 1, "not an identifier"));
	}

	@Test
	void aSnippetCanReadAnotherOwnersBlock() {
		// Gale's snippet reads AtmospheraLib's AtmosFrame; before 0.9.7 only the snippet owner's blocks were declared.
		VertexSnippet sway = new VertexSnippet("sway", List.of(), "_vert_position.x += atmos_time.x;", 0, "");
		List<String> d = SnippetGlsl.build(new BridgeRegistry.Snippet[]{entry("gale", sway, Policy.OVERRIDE)},
			new BridgeRegistry.Ubo[]{FRAME}, name -> false).declarations();
		assertEquals(FRAME.declaration(), d.get(0));
	}

	@Test
	void ownersThatBecomeTheSameIdentifierGetDifferentFunctions() {
		VertexSnippet waves = new VertexSnippet("waves", List.of(), "", 0, "");
		List<String> d = SnippetGlsl.build(new BridgeRegistry.Snippet[]{entry("a-b", waves, Policy.OVERRIDE), entry("a_b", waves, Policy.OVERRIDE)},
			new BridgeRegistry.Ubo[0], name -> false).declarations();
		assertTrue(d.get(0).startsWith("void visus_snippet_a_b_waves()"), d.get(0));
		assertTrue(d.get(1).startsWith("void visus_snippet_a_b_waves_2()"), d.get(1));
		assertTrue(d.get(2).endsWith(" visus_snippet_a_b_waves(); visus_snippet_a_b_waves_2(); }"), d.get(2));
	}
}
