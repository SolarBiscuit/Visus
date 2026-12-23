package dev.visus.render;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The test aid must not favour one side, and must do nothing unless asked. */
class FrameProbeTest {
	private static final long SECOND = 1_000_000_000L;

	@AfterEach
	void reset() {
		FrameProbe.reuseList = FrameProbe.fastVertices = true;
	}

	@Test
	void offByDefaultAndBothFeaturesOn() {
		assertFalse(FrameProbe.ENABLED);
		assertFalse(FrameProbe.SWITCH);
		assertTrue(FrameProbe.reuseList && FrameProbe.fastVertices);
	}

	@Test
	void orderIsBalancedAndCancelsDrift() {
		int[] order = FrameProbe.ORDER, perState = new int[4];
		for (int s : order) perState[s]++;
		for (int n : perState) assertEquals(order.length / 4, n);
		for (int bit = 1; bit <= 2; bit++) {
			int drift = 0;
			for (int i = 0; i < order.length; i++) drift += (order[i] & bit) != 0 ? i : -i;
			assertEquals(0, drift, "a steady drift would look like an effect of bit " + bit);
		}
	}

	@Test
	void rowsHoldTheFrameTheyDescribe(@TempDir Path dir) throws Exception {
		FrameProbe p = new FrameProbe();
		p.begin("base", false, SECOND);
		assertEquals(-1, p.nextFrame(SECOND, 0), "warm-up is not recorded");
		p.begin("base", true, 100 * SECOND);
		assertEquals(0, p.nextFrame(100 * SECOND, 1));
		FrameProbe.tick = 7_000_000;
		FrameProbe.ticks = 1;
		FrameProbe.reused = true;
		p.gpu(0, 9_000_000); // arrives before the row is stored
		assertEquals(1, p.nextFrame(100 * SECOND + 20_000_000, 2));
		assertEquals(0, FrameProbe.tick, "the next frame starts from zero");
		p.nextFrame(116 * SECOND, 3); // second block
		p.nextFrame(116 * SECOND + 10_000_000, 4);
		p.end();
		assertEquals(-1, p.nextFrame(117 * SECOND, 5));

		Path file = dir.resolve(FrameProbe.FILE_NAME);
		assertEquals(3, p.write(file));
		List<String> lines = Files.readAllLines(file);
		int columns = FrameProbe.HEADER.split(",").length;
		for (String line : lines) assertEquals(columns, line.split(",").length);
		assertTrue(lines.get(1).startsWith("2,20.0000,base,0,0.000,1,1,0.0000,7.0000,1,"), lines.get(1));
		assertTrue(lines.get(1).contains(",9.0000,1,"), lines.get(1));
		assertTrue(lines.get(3).startsWith("4,10.0000,base,1,1.000,"), lines.get(3));
	}
}
