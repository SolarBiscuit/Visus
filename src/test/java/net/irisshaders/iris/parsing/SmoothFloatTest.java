package net.irisshaders.iris.parsing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Visus 0.12.0 (V-54): a pack's smooth() recovers from a bad sample. */
class SmoothFloatTest {
	@Test
	void recoversFromNaNAndInfinity() {
		for (float bad : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
			SmoothFloat smooth = new SmoothFloat();
			smooth.updateAndGet(1.0f, 1, 1, 0.05f);
			assertEquals(1.0f, smooth.updateAndGet(bad, 1, 1, 0.05f));
			float next = smooth.updateAndGet(2.0f, 1, 1, 0.05f);
			assertTrue(next > 1.0f && next < 2.0f, "got " + next);

			SmoothFloat badFirst = new SmoothFloat();
			badFirst.updateAndGet(bad, 1, 1, 0.05f);
			assertEquals(3.0f, badFirst.updateAndGet(3.0f, 1, 1, 0.05f));
		}
	}

	@Test
	void zeroAndNegativeHalfLifeMeanNoSmoothing() {
		for (float halfLife : new float[]{0.0f, -1.0f}) {
			SmoothFloat smooth = new SmoothFloat();
			smooth.updateAndGet(0.0f, halfLife, halfLife, 0.05f);
			assertEquals(5.0f, smooth.updateAndGet(5.0f, halfLife, halfLife, 0.05f));
			assertEquals(-5.0f, smooth.updateAndGet(-5.0f, halfLife, halfLife, 0.0f));
			assertEquals(-5.0f, smooth.updateAndGet(Float.NaN, halfLife, halfLife, 0.05f));
			assertEquals(1.0f, smooth.updateAndGet(1.0f, halfLife, halfLife, 0.05f));
		}
	}

	@Test
	void oneHalfLifeGoesHalfWay() {
		SmoothFloat smooth = new SmoothFloat();
		smooth.updateAndGet(0.0f, 2, 2, 0.0f);
		assertEquals(0.5f, smooth.updateAndGet(1.0f, 2, 2, 0.2f), 1e-5f); // half-life 2 is 0.2 s
	}
}
