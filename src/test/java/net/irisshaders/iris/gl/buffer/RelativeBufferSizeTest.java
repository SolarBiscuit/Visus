package net.irisshaders.iris.gl.buffer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Visus 0.12.0 (V-53): the size of a screen-relative SSBO. */
class RelativeBufferSizeTest {
	@Test
	void largeBuffersDoNotOverflow() {
		assertEquals(7680L * 4320 * 128, ShaderStorageBuffer.relativeSize(7680, 4320, new ShaderStorageInfo(128, true, 1, 1)));
	}

	@Test
	void aMinimisedWindowStillHasOneElement() {
		assertEquals(16, ShaderStorageBuffer.relativeSize(0, 0, new ShaderStorageInfo(16, true, 1, 1)));
		assertEquals(16, ShaderStorageBuffer.relativeSize(3, 3, new ShaderStorageInfo(16, true, 0.25f, 0.25f)));
	}

	@Test
	void scalesEachAxis() {
		assertEquals(960L * 270 * 4, ShaderStorageBuffer.relativeSize(1920, 1080, new ShaderStorageInfo(4, true, 0.5f, 0.25f)));
	}
}
