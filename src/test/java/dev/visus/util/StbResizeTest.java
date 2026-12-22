package dev.visus.util;

import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PBR textures of another size than their block texture (0.12.0). */
class StbResizeTest {
	private static byte[] resize(byte[] pixels, int w, int h, int toW, int toH, int channels) {
		ByteBuffer in = MemoryUtil.memAlloc(pixels.length);
		ByteBuffer out = MemoryUtil.memAlloc(toW * toH * channels + 1);
		try {
			in.put(pixels).flip();
			out.put(toW * toH * channels, (byte) 0x5A); // a guard byte behind the target
			assertTrue(StbResize.bilinear(MemoryUtil.memAddress(in), w, h, MemoryUtil.memAddress0(out), toW, toH, channels));
			assertEquals(0x5A, out.get(toW * toH * channels), "wrote past the target");
			byte[] result = new byte[toW * toH * channels];
			out.get(0, result);
			return result;
		} finally {
			MemoryUtil.memFree(in);
			MemoryUtil.memFree(out);
		}
	}

	@Test
	void aFlatImageStaysFlatAtAnySize() {
		int[][] sizes = {{1, 1}, {1, 7}, {3, 5}, {16, 16}, {17, 3}};
		byte[] color = {(byte) 128, (byte) 255, 3, 0};
		for (int[] from : sizes) {
			byte[] pixels = new byte[from[0] * from[1] * 4];
			for (int i = 0; i < pixels.length; i++) pixels[i] = color[i % 4];
			for (int[] to : sizes) {
				byte[] out = resize(pixels, from[0], from[1], to[0], to[1], 4);
				for (int i = 0; i < out.length; i++) {
					assertEquals(color[i % 4], out[i], from[0] + "x" + from[1] + " to " + to[0] + "x" + to[1]);
				}
			}
		}
	}

	@Test
	void theAlphaChannelDoesNotChangeTheOthers() {
		// A labPBR normal map keeps height in alpha: 0 must not erase the normal, as an alpha-weighted resize would.
		byte[] out = resize(new byte[]{100, 100, 100, 0, (byte) 200, (byte) 200, (byte) 200, (byte) 255}, 2, 1, 1, 1, 4);
		assertArrayEquals(new byte[]{(byte) 150, (byte) 150, (byte) 150, (byte) 128}, out);
	}

	@Test
	void makingItLargerIsLinear() {
		// pixel centres at 1/4 and 3/4; edges clamped. A smoother filter would pull the outer two inwards.
		byte[] out = resize(new byte[]{0, (byte) 200}, 2, 1, 4, 1, 1);
		int[] expected = {0, 50, 150, 200};
		for (int i = 0; i < 4; i++) {
			assertEquals(expected[i], out[i] & 0xFF, 1, "pixel " + i);
		}
	}

	@Test
	void makingItSmallerAveragesEveryPixel() {
		// 8 to 1: the old loop read two of the eight.
		byte[] row = {0, 0, 0, (byte) 80, (byte) 80, 0, 0, 0};
		int middle = resize(row, 8, 1, 1, 1, 1)[0] & 0xFF;
		assertTrue(middle > 5 && middle < 60, "got " + middle);
	}
}
