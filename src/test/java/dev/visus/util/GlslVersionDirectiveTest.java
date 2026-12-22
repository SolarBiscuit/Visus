package dev.visus.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Visus 0.12.0 (V-55): the version comes from the directive, not from the last time the source mentions one. */
class GlslVersionDirectiveTest {
	private static int find(String... lines) {
		return GlslVersionDirective.find(String.join("\n", lines));
	}

	@Test
	void mentionsInCommentsDoNotCount() {
		assertEquals(120, find("#version 120", "// needs #version 430 for compute"));
		assertEquals(330, find("/* was #version 120 */", "// #version 150", "#version 330 core", "/* #version 460 */"));
	}

	@Test
	void ordinaryForms() {
		assertEquals(150, find("#version 150"));
		assertEquals(330, find("", "  # version   330 core", "void main() {}"));
		assertEquals(400, find("\uFEFF#version 400 compatibility"));
		assertEquals(330, find("#line 1", "#version 330"));
	}

	@Test
	void whatLoadedBeforeStillLoads() {
		assertEquals(120, find("/* never closed", "#version 120", "void main() {}"));
		assertEquals(-1, find("void main() {}", "#versions 12", "#version"));
	}

	@Test
	void aLongHeaderIsFine() {
		assertEquals(330, find("/*" + " *".repeat(200_000) + "/", "#version 330"));
	}
}
