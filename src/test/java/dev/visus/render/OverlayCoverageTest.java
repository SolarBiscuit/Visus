package dev.visus.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverlayCoverageTest {
	private static OverlayCoverage.Mask rect(int size, int x0, int y0, int x1, int y1, int alpha) {
		return OverlayCoverage.mask(size, size, (x, y) -> x >= x0 && x < x1 && y >= y0 && y < y1 ? alpha : 0);
	}

	/** A box face over the pixels x0..x1, y0..y1 of a 64 pixel texture, as ModelPart writes it. */
	private static float[] face(int x0, int y0, int x1, int y1) {
		return new float[]{x1 / 64f, y0 / 64f, x0 / 64f, y0 / 64f, x0 / 64f, y1 / 64f, x1 / 64f, y1 / 64f};
	}

	private final OverlayCoverage.Mask base = rect(64, 0, 0, 32, 64, 255);

	@Test
	void hiddenOnlyWhereSomethingOpaqueIsBelow() {
		OverlayCoverage.Mask over = rect(64, 8, 8, 40, 16, 255);
		assertTrue(OverlayCoverage.hidden(face(8, 8, 32, 16), over, base));
		assertFalse(OverlayCoverage.hidden(face(8, 8, 33, 16), over, base), "one column too far");
		assertTrue(OverlayCoverage.hidden(face(40, 8, 64, 16), over, base), "nothing drawn here");
		assertFalse(OverlayCoverage.hidden(new float[]{0, 0, 0.1f, 0, 0.1f, 0.1f, 0, 0.1f, 32 / 64f, 8 / 64f, 40 / 64f, 8 / 64f, 40 / 64f, 16 / 64f, 32 / 64f, 16 / 64f}, over, base),
			"every face counts");
	}

	@Test
	void severalLayersCoverTogether() {
		OverlayCoverage.Mask over = rect(64, 0, 0, 64, 8, 255), right = rect(64, 32, 0, 64, 64, 255);
		assertFalse(OverlayCoverage.hidden(face(0, 0, 64, 8), over, base));
		assertTrue(OverlayCoverage.hidden(face(0, 0, 64, 8), over, base, right));
	}

	@Test
	void translucentPixelsNeverHideAndAreNeverIgnored() {
		assertFalse(OverlayCoverage.hidden(face(0, 0, 8, 8), rect(64, 0, 0, 8, 8, 255), rect(64, 0, 0, 64, 64, 254)));
		assertFalse(OverlayCoverage.hidden(face(40, 0, 48, 8), rect(64, 40, 0, 48, 8, 1), base));
	}

	@Test
	void unknownCasesCountAsVisible() {
		assertFalse(OverlayCoverage.hidden(face(0, 0, 8, 8), rect(128, 0, 0, 16, 16, 255), base), "other size");
		assertFalse(OverlayCoverage.hidden(face(60, 0, 68, 8), rect(64, 0, 0, 1, 1, 255), base), "outside the texture");
		assertFalse(OverlayCoverage.hidden(new float[]{Float.NaN, 0, 0, 0, 0, 0, 0, 0}, rect(64, 0, 0, 1, 1, 255), base));
	}
}
