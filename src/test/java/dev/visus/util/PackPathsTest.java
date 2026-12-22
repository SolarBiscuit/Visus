package dev.visus.util;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** V-68 (Visus 0.12.0): texture paths from shaders.properties stay inside the pack. */
class PackPathsTest {
	private static final Path SHADERS = Path.of("shaderpacks", "Pack", "shaders").toAbsolutePath();

	@Test
	void namesAreRelativeToTheShadersFolder() throws IOException {
		Path expected = SHADERS.resolve("tex").resolve("noise.png");
		assertEquals(expected, PackPaths.resolve(SHADERS, "tex/noise.png"));
		assertEquals(expected, PackPaths.resolve(SHADERS, "/tex/noise.png"));
		assertEquals(expected, PackPaths.resolve(SHADERS, "//tex/noise.png"), "this was an absolute path");
	}

	@Test
	void thePackItselfCanBeReachedButNothingAboveIt() throws IOException {
		assertEquals(SHADERS.getParent().resolve("logo.png"), PackPaths.resolve(SHADERS, "../logo.png"));
		assertThrows(IOException.class, () -> PackPaths.resolve(SHADERS, "../../options.txt"));
		assertThrows(IOException.class, () -> PackPaths.resolve(SHADERS, "tex/../../../Other/shaders/a.png"));
	}

	@Test
	void anInvalidNameIsAnIoError() {
		assertThrows(IOException.class, () -> PackPaths.resolve(SHADERS, "a\0b.png"));
	}
}
