package dev.visus.render;

import java.util.BitSet;

/**
 * V-88: whether a texture drawn over the same model can change its outline. A pixel can only do that if it is drawn
 * where nothing below it is. No Minecraft types.
 */
public final class OverlayCoverage {
	/** What a texture covers. {@code any}: pixels that are not fully transparent, {@code full}: pixels that are fully opaque. */
	public record Mask(int width, int height, BitSet any, BitSet full) {
	}

	@FunctionalInterface
	public interface Alpha {
		/** 0 to 255 */
		int at(int x, int y);
	}

	private OverlayCoverage() {
	}

	public static Mask mask(int width, int height, Alpha alpha) {
		BitSet any = new BitSet(width * height), full = new BitSet(width * height);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int a = alpha.at(x, y);
				if (a != 0) any.set(y * width + x);
				if (a == 255) full.set(y * width + x);
			}
		}
		return new Mask(width, height, any, full);
	}

	/**
	 * @param uv    texture coordinates of quads, 4 corners of 2 values each
	 * @param below what is already drawn at the same place; a texture of another size counts for nothing
	 * @return true if every pixel of {@code over} inside the quads lies on an opaque pixel of one texture below
	 */
	public static boolean hidden(float[] uv, Mask over, Mask... below) {
		for (int q = 0; q < uv.length; q += 8) {
			float u0 = Float.POSITIVE_INFINITY, v0 = u0, u1 = Float.NEGATIVE_INFINITY, v1 = u1;
			for (int i = q; i < q + 8; i += 2) {
				u0 = Math.min(u0, uv[i]);
				u1 = Math.max(u1, uv[i]);
				v0 = Math.min(v0, uv[i + 1]);
				v1 = Math.max(v1, uv[i + 1]);
			}
			// Coordinates outside the texture repeat it; no model here has them.
			if (!(u0 >= 0 && v0 >= 0 && u1 <= 1 && v1 <= 1)) return false;
			// Rounded outwards: a pixel the quad only touches counts too, except for rounding errors.
			int x0 = (int) Math.floor(u0 * over.width + 0.01f), x1 = (int) Math.ceil(u1 * over.width - 0.01f);
			int y0 = (int) Math.floor(v0 * over.height + 0.01f), y1 = (int) Math.ceil(v1 * over.height - 0.01f);
			for (int y = y0; y < y1; y++) {
				for (int x = x0; x < x1; x++) {
					int pixel = y * over.width + x;
					if (over.any.get(pixel) && !covered(pixel, over, below)) return false;
				}
			}
		}
		return true;
	}

	private static boolean covered(int pixel, Mask over, Mask[] below) {
		for (Mask m : below) {
			if (m.width == over.width && m.height == over.height && m.full.get(pixel)) return true;
		}
		return false;
	}
}
