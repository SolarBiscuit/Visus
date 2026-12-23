package dev.visus.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BufferShrinkTest {
	private static final int MB = 1024 * 1024;

	private static int window(BufferShrink s, int capacity, int used) {
		for (int i = 1; i < BufferShrink.WINDOW; i++) {
			assertEquals(0, s.use(capacity, used), "decides only at the end of a window");
		}
		return s.use(capacity, used);
	}

	@Test
	void shrinksToTwiceTheMostUsedAfterAQuietWindow() {
		BufferShrink s = new BufferShrink(MB / 2);
		assertEquals(0, s.use(32 * MB, 30 * MB));
		for (int i = 2; i < BufferShrink.WINDOW; i++) s.use(32 * MB, MB);
		assertEquals(0, s.use(32 * MB, MB), "the peak was inside this window");
		assertEquals(2 * MB, window(s, 32 * MB, MB));
		assertEquals(0, window(s, 2 * MB, MB), "and stays there");
	}

	@Test
	void neverGoesBelowTheMinimum() {
		BufferShrink s = new BufferShrink(MB / 2);
		assertEquals(MB / 2, window(s, 8 * MB, 0));
		assertEquals(0, window(s, MB / 2, 0));
	}
}
