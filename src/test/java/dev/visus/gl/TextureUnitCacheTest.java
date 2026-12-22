package dev.visus.gl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** V-63 (Visus 0.12.0): the cached binding of a texture unit is its 2D texture. */
class TextureUnitCacheTest {
	private static final int TEXTURE_2D = 0x0DE1;
	private static final int TEXTURE_3D = 0x806F;

	/** One unit: what GL has bound, next to the cache, using the same two calls as IrisRenderSystem. */
	private static final class Unit {
		int real2D;
		int real3D;
		int cached;

		void bind(int target, int texture) {
			if (!TextureUnitCache.needsBind(target, cached, texture)) return;
			if (texture == 0) {
				real2D = 0;
				real3D = 0;
			} else if (target == TEXTURE_2D) {
				real2D = texture;
			} else {
				real3D = texture;
			}
			cached = TextureUnitCache.cachedAfterBind(target, cached, texture);
		}
	}

	@Test
	void a3DBindKeepsTheCached2DTexture() {
		Unit unit = new Unit();
		unit.bind(TEXTURE_2D, 5);
		unit.bind(TEXTURE_3D, 9);
		assertEquals(5, unit.cached);
		unit.bind(TEXTURE_2D, 5);
		assertEquals(5, unit.real2D);
		assertEquals(9, unit.real3D);
	}

	@Test
	void a3DBindIsNeverSkipped() {
		assertTrue(TextureUnitCache.needsBind(TEXTURE_3D, 9, 9), "the cache says nothing about 3D textures");
		assertFalse(TextureUnitCache.needsBind(TEXTURE_2D, 9, 9));
	}

	@Test
	void textureZeroClearsTheCacheForEveryTarget() {
		Unit unit = new Unit();
		unit.bind(TEXTURE_2D, 5);
		unit.bind(TEXTURE_3D, 0);
		assertEquals(0, unit.cached);
		unit.bind(TEXTURE_2D, 5);
		assertEquals(5, unit.real2D);
	}
}
