package net.irisshaders.iris.gl.uniform;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The array uniforms behind the revision-3 sink types upload a value once, and again only when it changes. */
class ArrayUniformCacheTest {
	@Test
	void floatsUploadOnChangeOnly() {
		float[] source = {0, 0, 0, 0, 0, 0, 0, 0, 0};
		FloatArrayUniform u = new FloatArrayUniform(0, 9, dst -> System.arraycopy(source, 0, dst, 0, 9));
		u.scratchForTest()[0] = 0;
		assertTrue(u.store(), "the first value uploads, zeros included");
		assertFalse(u.store());
		u.scratchForTest()[8] = 1;
		assertTrue(u.store());
	}

	@Test
	void intsUploadOnChangeOnly() {
		IntArrayUniform u = new IntArrayUniform(0, 4, dst -> {
		});
		assertTrue(u.store());
		assertFalse(u.store());
		u.scratchForTest()[3] = -1;
		assertTrue(u.store());
	}

	@Test
	void unsupportedSizesAreRejected() {
		assertThrows(IllegalArgumentException.class, () -> new FloatArrayUniform(0, 5, dst -> {
		}));
		assertThrows(IllegalArgumentException.class, () -> new IntArrayUniform(0, 1, dst -> {
		}));
	}
}
