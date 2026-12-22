package net.irisshaders.iris.shaderpack.include;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** Visus 0.12.0 (V-59): cycle detection in #include directives. */
class IncludeGraphTest {
	@TempDir
	Path root;

	private void file(String name, String... lines) throws IOException {
		Files.writeString(root.resolve(name), String.join("\n", lines));
	}

	private IncludeGraph graph(String... starts) {
		ImmutableList.Builder<AbsolutePackPath> paths = ImmutableList.builder();
		for (String start : starts) {
			paths.add(AbsolutePackPath.fromAbsolutePath("/" + start));
		}
		return new IncludeGraph(root, paths.build());
	}

	@Test
	void aCycleIsReported() throws IOException {
		// Passed before 0.12.0 too; kept because the search and the report were rewritten.
		file("start.fsh", "#version 330", "#include \"/a.glsl\"");
		file("a.glsl", "// a", "#include \"/b.glsl\"");
		file("b.glsl", "#include \"/a.glsl\"");
		assertThrows(IllegalStateException.class, () -> graph("start.fsh"));
		assertThrows(IllegalStateException.class, () -> graph("a.glsl"));
	}

	@Test
	void sharedIncludesTakeLinearTime() throws IOException {
		int layers = 200; // every layer doubles the number of chains
		file("start.fsh", "#include \"/l0.glsl\"", "#include \"/r0.glsl\"");
		for (int i = 0; i < layers; i++) {
			String next = i + 1 < layers ? "#include \"/l" + (i + 1) + ".glsl\"\n#include \"/r" + (i + 1) + ".glsl\"" : "// end";
			file("l" + i + ".glsl", next);
			file("r" + i + ".glsl", next);
		}
		IncludeGraph graph = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> graph("start.fsh"));
		assertEquals(2 * layers + 1, graph.getNodes().size());
	}
}
