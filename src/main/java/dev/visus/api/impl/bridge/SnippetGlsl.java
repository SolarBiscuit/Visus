package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;
import dev.visus.api.bridge.VertexSnippet;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Builds the GLSL that runs vertex snippets in a terrain vertex program. Pure string work, so unit-tested; the
 * transformer injects the declarations and calls {@link #CALL} at the end of {@code _vert_init()}.
 */
public final class SnippetGlsl {
	// Visus 0.10.0: compiled once (String.replaceAll compiled it on every call).
	private static final java.util.regex.Pattern NON_IDENTIFIER = java.util.regex.Pattern.compile("[^A-Za-z0-9_]");

	/** The statement appended to {@code _vert_init()} when {@link Result#declarations()} is not empty. */
	public static final String CALL = "visus_vertex_snippets();";

	/** Global declarations in injection order; empty when no snippet applies to the program. */
	public record Result(List<String> declarations) {
		public boolean isEmpty() {
			return declarations.isEmpty();
		}
	}

	private static final Result NONE = new Result(List.of());

	private SnippetGlsl() {
	}

	/**
	 * @param sourceHas whether the pack's vertex source uses an identifier (for ASSIST pack markers)
	 */
	public static Result build(BridgeRegistry.Snippet[] snippets, BridgeRegistry.Ubo[] ubos, Predicate<String> sourceHas) {
		List<BridgeRegistry.Snippet> active = new ArrayList<>();
		for (BridgeRegistry.Snippet entry : snippets) {
			String marker = entry.snippet().packMarker();
			if (entry.policy() == Policy.DEFER
				|| (entry.policy() == Policy.ASSIST && !marker.isEmpty() && sourceHas.test(marker))) {
				continue;
			}
			active.add(entry);
		}
		if (active.isEmpty()) {
			return NONE;
		}

		// Visus 0.9.7: every registered block, in the registry's order. Only the snippet owners' blocks were declared,
		// so a snippet reading another mod's block (Gale, Lumis or Torrente reading AtmospheraLib's AtmosFrame) did not
		// compile. An unused block costs nothing in the linked program.
		List<String> declarations = new ArrayList<>();
		for (BridgeRegistry.Ubo ubo : ubos) {
			declarations.add(ubo.declaration());
		}

		StringBuilder dispatch = new StringBuilder("void visus_vertex_snippets() { uint visus_mesh = (a_PosId.w >> 3u) & 31u;");
		Set<String> functions = new HashSet<>();
		for (BridgeRegistry.Snippet entry : active) {
			VertexSnippet snippet = entry.snippet();
			declarations.addAll(snippet.declarations());
			// Visus 0.12.0: owners that differ only in characters GLSL does not allow ("a-b", "a_b") gave the same name, and the
			// program did not compile. The later one gets a number.
			String name = functionName(entry.owner(), snippet.id());
			String function = name;
			for (int n = 2; !functions.add(function); n++) function = name + "_" + n;
			declarations.add("void " + function + "() { " + snippet.body() + " }");
			if (snippet.meshMask() == 0) {
				dispatch.append(' ').append(function).append("();");
			} else {
				dispatch.append(" if ((visus_mesh & ").append(snippet.meshMask()).append("u) != 0u) ").append(function).append("();");
			}
		}
		declarations.add(dispatch.append(" }").toString());
		return new Result(List.copyOf(declarations));
	}

	static String functionName(String owner, String id) {
		return "visus_snippet_" + NON_IDENTIFIER.matcher(owner).replaceAll("_") + "_" + id;
	}
}
