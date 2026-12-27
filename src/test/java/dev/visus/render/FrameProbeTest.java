package dev.visus.render;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The test aid must not favour one side, and must do nothing unless asked. */
class FrameProbeTest {
	private static final long SECOND = 1_000_000_000L;

	@AfterEach
	void reset() {
		for (FrameProbe.Feature f : FrameProbe.Feature.values()) f.on = true;
	}

	@Test
	void offByDefaultAndEveryFeatureOn() {
		assertFalse(FrameProbe.ENABLED);
		assertFalse(FrameProbe.SWITCH);
		for (FrameProbe.Feature f : FrameProbe.Feature.values()) assertTrue(f.on, f.id());
	}

	@Test
	void aFeatureThatIsOffByDefaultCanBeTested() {
		FrameProbe.Feature f = FrameProbe.Feature.OVERLAYS;
		assertFalse(f.active(false));
		assertTrue(f.active(true));
		new FrameProbe(f);
		assertTrue(f.active(false));
		f.on = false;
		assertFalse(f.active(true));
		f.on = true;
		f.asked = false;
	}

	@Test
	void theSecondOrderSwapsTheDistancesFromTheMiddle() {
		for (int state = 0; state < 4; state++) {
			int count = 0, drift = 0, near = 0;
			for (int i = 0; i < 8; i++) {
				if (FrameProbe.ORDER_2[i] == state) {
					count++;
					drift += 2 * i - 7;
				}
				if (FrameProbe.ORDER[i] == state && FrameProbe.ORDER_2[i] == state) near++;
			}
			assertEquals(2, count);
			assertEquals(0, drift);
			assertEquals(0, near, "never at the same place in both launches");
		}
	}

	@Test
	void oneFeatureIsNotGivenTheOuterBlocks() {
		int count = 0, drift = 0, bend = 0;
		for (int i = 0; i < FrameProbe.SINGLE.length; i++) {
			int sign = FrameProbe.SINGLE[i] == 1 ? 1 : -1;
			count += sign;
			drift += sign * i;
			bend += sign * i * i;
		}
		assertEquals(0, count);
		assertEquals(0, drift);
		assertEquals(0, bend, "blocks at both ends cost more; that must not look like the feature");
	}

	@Test
	void switchesAreNamed() {
		assertEquals(0, FrameProbe.parse("").length);
		assertArrayEquals(new FrameProbe.Feature[]{FrameProbe.Feature.LEAN}, FrameProbe.parse("lean"));
		assertArrayEquals(new FrameProbe.Feature[]{FrameProbe.Feature.REUSE, FrameProbe.Feature.FAST}, FrameProbe.parse("true"));
		assertArrayEquals(new FrameProbe.Feature[]{FrameProbe.Feature.FAST, FrameProbe.Feature.LEAN}, FrameProbe.parse("fast, lean"));
		assertThrows(IllegalArgumentException.class, () -> FrameProbe.parse("leen"));
		assertThrows(IllegalArgumentException.class, () -> FrameProbe.parse("reuse,fast,lean"));
	}

	@Test
	void oneSwitchFollowsTheOrderAndEndsOn() {
		FrameProbe p = new FrameProbe(FrameProbe.Feature.LEAN);
		p.begin("base", true, 0);
		for (int block = 0; block < FrameProbe.ORDER.length; block++) {
			p.nextFrame((block * FrameProbe.BLOCK_S + 1) * SECOND, 0);
			assertEquals(FrameProbe.SINGLE[block] == 1, FrameProbe.Feature.LEAN.on, "block " + block);
			assertTrue(FrameProbe.Feature.REUSE.on, "not switched in this launch");
		}
		p.nextFrame((FrameProbe.BLOCK_S + 1) * SECOND, 0);
		p.end();
		assertTrue(FrameProbe.Feature.LEAN.on);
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
		FrameProbe p = new FrameProbe(FrameProbe.Feature.REUSE, FrameProbe.Feature.FAST);
		p.begin("base", false, SECOND);
		assertEquals(-1, p.nextFrame(SECOND, 0), "warm-up is not recorded");
		p.begin("base", true, 100 * SECOND);
		assertEquals(0, p.nextFrame(100 * SECOND, 1));
		FrameProbe.tick = 7_000_000;
		FrameProbe.ticks = 1;
		FrameProbe.reused = true;
		p.gpu(0, 9_000_000); // arrives before the row is stored
		p.gpu(0, FrameProbe.Part.LOD, 2_000_000);
		p.gpu(0, FrameProbe.Part.POST, 1_000_000);
		p.gpu(0, FrameProbe.Part.POST, 3_000_000);
		FrameProbe.lod = 500_000;
		assertEquals(1, p.nextFrame(100 * SECOND + 20_000_000, 2));
		assertEquals(0, FrameProbe.tick, "the next frame starts from zero");
		p.nextFrame(116 * SECOND, 3); // second block
		p.nextFrame(116 * SECOND + 10_000_000, 4);
		p.end();
		assertEquals(-1, p.nextFrame(117 * SECOND, 5));

		Path file = dir.resolve(FrameProbe.FILE_NAME);
		assertEquals(3, p.write(file));
		List<String> lines = Files.readAllLines(file);
		int columns = lines.get(0).split(",").length;
		for (String line : lines) assertEquals(columns, line.split(",").length);
		assertTrue(lines.get(0).contains(",on:reuse,on:fast,render_ms,"), lines.get(0));
		assertTrue(lines.get(1).startsWith("2,20.0000,base,0,0.000,1,1,0.0000,7.0000,1,"), lines.get(1));
		assertTrue(lines.get(1).contains(",9.0000,1,"), lines.get(1));
		assertTrue(lines.get(0).endsWith(",lod_ms,gpu_shadow_ms,gpu_lod_ms,gpu_lod_water_ms,gpu_post_ms"), lines.get(0));
		assertTrue(lines.get(1).endsWith(",0.5000,0.0000,2.0000,0.0000,4.0000"), lines.get(1));
		assertTrue(lines.get(2).endsWith(",0.0000,0.0000,0.0000,0.0000,0.0000"), lines.get(2));
		assertTrue(lines.get(3).startsWith("4,10.0000,base,1,1.000,"), lines.get(3));
	}
}
