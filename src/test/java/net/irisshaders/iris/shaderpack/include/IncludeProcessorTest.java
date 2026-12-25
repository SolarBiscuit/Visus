package net.irisshaders.iris.shaderpack.include;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/** V-84: the joined files are dropped after a load and joined again, the same, for another dimension. */
class IncludeProcessorTest {
	@Test
	void joinsTheSameTextAgainAfterClear(@TempDir Path root) throws IOException {
		Files.writeString(root.resolve("start.fsh"), "#version 330\n#include \"/a.glsl\"\nvoid main() {}");
		Files.writeString(root.resolve("a.glsl"), "// a\n#include \"/b.glsl\"");
		Files.writeString(root.resolve("b.glsl"), "// b");
		AbsolutePackPath start = AbsolutePackPath.fromAbsolutePath("/start.fsh");
		IncludeProcessor processor = new IncludeProcessor(new IncludeGraph(root, ImmutableList.of(start)));

		ImmutableList<String> joined = processor.getIncludedFile(start);
		assertEquals(ImmutableList.of("#version 330", "// a", "// b", "void main() {}"), joined);
		assertSame(joined, processor.getIncludedFile(start), "kept while loading");
		processor.visus$clear();
		assertNotSame(joined, processor.getIncludedFile(start));
		assertEquals(joined, processor.getIncludedFile(start));
	}
}
