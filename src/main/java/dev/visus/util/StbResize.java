package dev.visus.util;

import org.lwjgl.stb.STBImageResize;
import org.lwjgl.system.MemoryUtil;

/** Visus 0.12.0: 8-bit image scaling in native code. Works on raw memory, so it is unit-tested without Minecraft. */
public final class StbResize {
	private StbResize() {
	}

	/**
	 * Scales tightly packed pixels with a triangle (bilinear) filter; edges are clamped. Every channel is a plain linear
	 * number and none is treated as alpha: PBR textures keep unrelated data in each. Made smaller, a pixel averages all the
	 * pixels it covers, not only four of them.
	 *
	 * @return false if the library could not (out of memory); the target is then undefined
	 */
	public static boolean bilinear(long from, int fromWidth, int fromHeight, long to, int toWidth, int toHeight, int channels) {
		return STBImageResize.stbir_resize_uint8_generic(
			MemoryUtil.memByteBuffer(from, Math.multiplyExact(Math.multiplyExact(fromWidth, fromHeight), channels)), fromWidth, fromHeight, 0,
			MemoryUtil.memByteBuffer(to, Math.multiplyExact(Math.multiplyExact(toWidth, toHeight), channels)), toWidth, toHeight, 0,
			channels, STBImageResize.STBIR_ALPHA_CHANNEL_NONE, 0, STBImageResize.STBIR_EDGE_CLAMP,
			STBImageResize.STBIR_FILTER_TRIANGLE, STBImageResize.STBIR_COLORSPACE_LINEAR);
	}
}
