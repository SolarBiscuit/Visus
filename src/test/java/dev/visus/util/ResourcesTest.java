package dev.visus.util;

import org.junit.jupiter.api.Test;

import java.io.FileNotFoundException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResourcesTest {
	@Test
	void readsABundledShader() throws Exception {
		assertTrue(Resources.readUtf8("/colorSpace.vsh").contains("#version"));
	}

	@Test
	void aMissingResourceNamesItself() {
		FileNotFoundException e = assertThrows(FileNotFoundException.class, () -> Resources.readUtf8("/no-such-file.glsl"));
		assertTrue(e.getMessage().contains("/no-such-file.glsl"));
	}
}
