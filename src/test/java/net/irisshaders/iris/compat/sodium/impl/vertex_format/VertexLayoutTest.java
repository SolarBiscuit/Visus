package net.irisshaders.iris.compat.sodium.impl.vertex_format;

import dev.visus.render.SelectiveVertexSerializer;
import net.caffeinemc.mods.sodium.api.vertex.serializer.VertexSerializer;
import net.irisshaders.iris.vertices.NormI8;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Visus 0.9.2: the vertex layout fixes that run without the vertex-format mixins (entity to terrain, glyph
 * serializer, NormI8). Each fails on Oculus 1.8.0. The cloud count and the glyph quad tangent are checked in game (T3).
 */
class VertexLayoutTest {
	private static long alloc(int bytes) {
		long p = MemoryUtil.nmemCalloc(1, bytes);
		if (p == 0) throw new OutOfMemoryError();
		return p;
	}

	@Test
	void entityToTerrainMapsEveryFieldFromItsOwnOffset() {
		int srcStride = IrisEntityToTerrainVertexSerializer.SRC_STRIDE, dstStride = IrisEntityToTerrainVertexSerializer.DST_STRIDE;
		long src = alloc(srcStride * 2), dst = alloc(dstStride * 2);
		try {
			for (int i = 0; i < srcStride * 2; i++) MemoryUtil.memPutByte(src + i, (byte) (i * 7 + 1));
			for (int i = 0; i < dstStride * 2; i++) MemoryUtil.memPutByte(dst + i, (byte) 0x5A);
			new IrisEntityToTerrainVertexSerializer().serialize(src, dst, 2);
			for (int v = 0; v < 2; v++) {
				long s = src + (long) v * srcStride, d = dst + (long) v * dstStride;
				for (int i = 0; i < 24; i++) assertEquals(MemoryUtil.memGetByte(s + i), MemoryUtil.memGetByte(d + i), "pos/color/uv byte " + i);
				assertEquals(MemoryUtil.memGetInt(s + 28), MemoryUtil.memGetInt(d + 24), "light");
				assertEquals(MemoryUtil.memGetInt(s + 32), MemoryUtil.memGetInt(d + 28), "normal");
				assertEquals(0, MemoryUtil.memGetInt(d + 32), "mc_Entity");
				assertEquals(MemoryUtil.memGetLong(s + 42), MemoryUtil.memGetLong(d + 36), "midTexCoord");
				assertEquals(MemoryUtil.memGetInt(s + 50), MemoryUtil.memGetInt(d + 44), "tangent");
				assertEquals(0, MemoryUtil.memGetInt(d + 48), "midBlock");
			}
		} finally {
			MemoryUtil.nmemFree(src);
			MemoryUtil.nmemFree(dst);
		}
	}

	private static void putGlyphSource(long p, float x, float y, float u, float v) {
		MemoryUtil.memPutFloat(p, x);
		MemoryUtil.memPutFloat(p + 4, y);
		MemoryUtil.memPutFloat(p + 8, 0);
		MemoryUtil.memPutInt(p + 12, -1);
		MemoryUtil.memPutFloat(p + 16, u);
		MemoryUtil.memPutFloat(p + 20, v);
		MemoryUtil.memPutInt(p + 24, 0xF000F0);
	}

	@Test
	void glyphSerializerTakesAnyVertexCount() {
		int srcStride = GlyphExtVertexSerializer.SRC_STRIDE;
		int dstStride = GlyphExtVertexSerializer.STRIDE;
		int count = 6; // one quad and two loose vertices; Oculus 1.8.0 threw for anything but 4
		long src = alloc(srcStride * count), dst = alloc(dstStride * count);
		try {
			float[][] quad = {{0, 0, 0, 0}, {0, 1, 0, 1}, {1, 1, 1, 1}, {1, 0, 1, 0}, {2, 2, 0.25f, 0.5f}, {3, 3, 0.75f, 0.125f}};
			for (int i = 0; i < count; i++) putGlyphSource(src + (long) i * srcStride, quad[i][0], quad[i][1], quad[i][2], quad[i][3]);
			assertDoesNotThrow(() -> new GlyphExtVertexSerializer().serialize(src, dst, count));
			for (int i = 0; i < 4; i++) {
				assertEquals(0.5f, MemoryUtil.memGetFloat(dst + (long) i * dstStride + 38), "quad mid u");
				assertEquals(0.5f, MemoryUtil.memGetFloat(dst + (long) i * dstStride + 42), "quad mid v");
			}
			for (int i = 4; i < count; i++) {
				long d = dst + (long) i * dstStride;
				assertEquals(quad[i][2], MemoryUtil.memGetFloat(d + 38), "loose mid u");
				assertEquals(quad[i][3], MemoryUtil.memGetFloat(d + 42), "loose mid v");
				assertEquals(0, MemoryUtil.memGetInt(d + 28), "loose normal");
				assertEquals(0, MemoryUtil.memGetInt(d + 46), "loose tangent");
			}
		} finally {
			MemoryUtil.nmemFree(src);
			MemoryUtil.nmemFree(dst);
		}
	}

	/** PM-17: leaving data out changes those bytes only, and they are zero, not what was in memory before. */
	@Test
	void selectiveSerializersDifferOnlyInWhatIsLeftOut() {
		check(new GlyphExtVertexSerializer(), GlyphExtVertexSerializer.SRC_STRIDE, GlyphExtVertexSerializer.STRIDE, 38, 46);
		check(new ModelToEntityVertexSerializer(), 36, IrisEntityToTerrainVertexSerializer.SRC_STRIDE, 42, 50);
	}

	private static void check(SelectiveVertexSerializer serializer, int srcStride, int dstStride, int mid, int tangent) {
		int count = 8;
		long src = alloc(srcStride * count), full = alloc(dstStride * count), lean = alloc(dstStride * count);
		Random r = new Random(5);
		try {
			for (int i = 0; i < srcStride * count; i++) MemoryUtil.memPutByte(src + i, (byte) r.nextInt());
			for (int v = 0; v < count; v++) {
				for (int o : new int[]{0, 4, 8, 16, 20}) MemoryUtil.memPutFloat(src + (long) v * srcStride + o, r.nextFloat());
			}
			for (int state = 0; state < 4; state++) {
				boolean readsMid = (state & 1) != 0, readsTangent = (state & 2) != 0;
				MemoryUtil.memSet(full, 0x5A, (long) dstStride * count);
				MemoryUtil.memSet(lean, 0x5A, (long) dstStride * count);
				((VertexSerializer) serializer).serialize(src, full, count);
				serializer.serialize(src, lean, count, readsMid, readsTangent);
				for (int i = 0; i < dstStride * count; i++) {
					int at = i % dstStride;
					boolean leftOut = !readsMid && at >= mid && at < mid + 8 || !readsTangent && at >= tangent && at < tangent + 4;
					assertEquals(leftOut ? 0 : MemoryUtil.memGetByte(full + i), MemoryUtil.memGetByte(lean + i), serializer.getClass().getSimpleName() + " state " + state + " byte " + i);
				}
			}
		} finally {
			MemoryUtil.nmemFree(src);
			MemoryUtil.nmemFree(full);
			MemoryUtil.nmemFree(lean);
		}
	}

	@Test
	void normI8PackClampsAndKeepsInRangeBytes() {
		assertEquals(127, NormI8.pack(1.01f, 0, 0, 0) & 0xFF, "slightly over 1 stays +127");
		assertEquals(0x81, NormI8.pack(-1.5f, 0, 0, 0) & 0xFF, "under -1 clamps to -127");
		Random r = new Random(42);
		for (int i = 0; i < 100_000; i++) {
			float x = r.nextFloat() * 2 - 1, y = r.nextFloat() * 2 - 1, z = r.nextFloat() * 2 - 1, w = r.nextFloat() * 2 - 1;
			int old = ((int) (x * 127) & 0xFF) | (((int) (y * 127) & 0xFF) << 8) | (((int) (z * 127) & 0xFF) << 16) | (((int) (w * 127) & 0xFF) << 24);
			assertEquals(old, NormI8.pack(x, y, z, w));
		}
		assertEquals(0, NormI8.pack(Float.NaN, 0, 0, 0));
	}
}
