package net.irisshaders.iris.gl.uniform;

import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * iris_ScreenSize (VanillaUniforms) returns one Vector2f that it mutates. Oculus 1.8.0 kept that object as the
 * "last uploaded" value, so after the first upload a resize compared the object with itself and never uploaded.
 */
class VectorUniformCacheTest {
	@Test
	void mutatedSupplierObjectIsUploadedAgain() {
		Vector2f shared = new Vector2f(1920, 1080);
		Vector2Uniform u = new Vector2Uniform(0, () -> shared);
		assertTrue(u.store(shared), "first value uploads");
		assertFalse(u.store(shared), "unchanged value is skipped");
		shared.set(2560, 1440);
		assertTrue(u.store(shared), "a resize uploads, though the supplier returns the same object");
		assertFalse(u.store(new Vector2f(2560, 1440)));
	}

	@Test
	void zeroIsUploadedTheFirstTime() {
		Vector4ArrayUniform u = new Vector4ArrayUniform(0, () -> null);
		assertTrue(u.store(new float[]{0, 0, 0, 0}), "the first value always uploads, zero included");
		float[] shared = {1, 2, 3, 4};
		assertTrue(u.store(shared));
		shared[3] = 5;
		assertTrue(u.store(shared), "a refilled array uploads");
		assertFalse(u.store(new float[]{1, 2, 3, 5}));
	}
}
