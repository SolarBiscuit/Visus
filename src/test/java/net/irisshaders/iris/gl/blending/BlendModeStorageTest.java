package net.irisshaders.iris.gl.blending;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Visus 0.11.0: the saved blend function is kept as four ints; each must come back in its own place. */
class BlendModeStorageTest {
	@Test
	void theDeferredBlendFunctionIsTheOneRestored() {
		BlendModeStorage.deferBlendFunc(770, 771, 1, 0);
		assertEquals(new BlendMode(770, 771, 1, 0), BlendModeStorage.savedBlendFunc());
	}
}
