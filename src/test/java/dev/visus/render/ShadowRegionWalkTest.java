package dev.visus.render;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShadowRegionWalkTest {
	private record Section(int x, int y, int z) {
	}

	private static final class Region {
		final int x, y, z;
		final long[] active = new long[ShadowRegionWalk.WORDS];
		final Section[] sections = new Section[256];

		Region(int x, int y, int z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}

		void put(int lx, int ly, int lz, boolean on) {
			int i = ShadowRegionWalk.index(lx, ly, lz);
			sections[i] = new Section(x + lx, y + ly, z + lz);
			if (on) active[i >> 6] |= 1L << i;
		}
	}

	/** The view is one side of a plane, like each plane of the real frustum. */
	private static final class Walk extends ShadowRegionWalk<Region, Section> {
		double nx, ny, nz, d;
		int tests;
		final List<Section> found = new ArrayList<>();

		boolean visible(double x, double y, double z, double hx, double hy, double hz) {
			return nx * x + ny * y + nz * z + Math.abs(nx) * hx + Math.abs(ny) * hy + Math.abs(nz) * hz >= d;
		}

		@Override
		protected int x(Region r) {
			return r.x;
		}

		@Override
		protected int y(Region r) {
			return r.y;
		}

		@Override
		protected int z(Region r) {
			return r.z;
		}

		@Override
		protected long[] active(Region r) {
			return r.active;
		}

		@Override
		protected Section section(Region r, int index) {
			return r.sections[index];
		}

		@Override
		protected boolean regionVisible(Region r) {
			return visible(r.x + 4, r.y + 2, r.z + 4, 4, 2, 4);
		}

		@Override
		protected boolean sectionVisible(Section s) {
			tests++;
			return visible(s.x + 0.5, s.y + 0.5, s.z + 0.5, 0.5, 0.5, 0.5);
		}

		@Override
		protected void visit(Section s) {
			found.add(s);
		}
	}

	private static List<Region> world(Random random, int radius, Set<Section> active) {
		List<Region> regions = new ArrayList<>();
		for (int x = -radius; x < radius; x++) {
			for (int z = -radius; z < radius; z++) {
				for (int y = -1; y < 3; y++) {
					Region r = new Region(x * 8, y * 4, z * 8);
					for (int i = 0; i < 256; i++) {
						if (random.nextInt(8) == 0) continue; // not loaded
						boolean on = random.nextInt(3) == 0;
						r.put(i >> 5, i & 3, i >> 2 & 7, on);
						if (on) active.add(r.sections[i]);
					}
					regions.add(r);
				}
			}
		}
		Collections.shuffle(regions, random);
		return regions;
	}

	@Test
	void findsWhatAPlainSearchFinds() {
		Random random = new Random(155);
		for (int run = 0; run < 200; run++) {
			Set<Section> active = new HashSet<>();
			Walk walk = new Walk();
			walk.setRegions(world(random, 1 + random.nextInt(3), active));
			walk.nx = random.nextGaussian();
			walk.ny = random.nextGaussian();
			walk.nz = random.nextGaussian();
			walk.d = random.nextGaussian() * 10;
			// Also outside the loaded terrain, above and below it.
			Section camera = new Section(random.nextInt(60) - 30, random.nextInt(30) - 10, random.nextInt(60) - 30);

			walk.walk(camera.x, camera.y, camera.z);

			Set<Section> expected = new HashSet<>();
			for (Section s : active) if (s.equals(camera) || walk.sectionVisible(s)) expected.add(s);
			assertEquals(expected.size(), walk.found.size(), "each one once");
			assertEquals(expected, new HashSet<>(walk.found));
		}
	}

	@Test
	void nearestFirstWithinARegionAndBetweenRegions() {
		Region near = new Region(0, 0, 0), far = new Region(16, 0, 0);
		for (int x = 0; x < 8; x++) {
			near.put(x, 0, 0, true);
			far.put(x, 0, 0, true);
		}
		for (int camera : new int[]{-3, 40}) {
			Walk walk = new Walk();
			walk.setRegions(List.of(far, near));
			walk.d = -1;
			walk.walk(camera, 0, 0);
			assertEquals(16, walk.found.size());
			for (int i = 1; i < 16; i++) {
				assertTrue(Math.abs(walk.found.get(i).x - camera) > Math.abs(walk.found.get(i - 1).x - camera), "section " + i);
			}
		}
	}

	@Test
	void hiddenRegionsAndInactiveSectionsAreNotTested() {
		Region seen = new Region(0, 0, 0), hidden = new Region(-16, 0, 0);
		for (int i = 0; i < 256; i++) {
			seen.put(i >> 5, i & 3, i >> 2 & 7, i == 77);
			hidden.put(i >> 5, i & 3, i >> 2 & 7, true);
		}
		Walk walk = new Walk();
		walk.setRegions(List.of(hidden, seen));
		walk.nx = 1;
		walk.d = 0.5;
		walk.walk(20, 0, 0);
		assertEquals(1, walk.found.size());
		assertEquals(1, walk.tests);
	}

	@Test
	void regionsThatLeaveAreForgotten() {
		Set<Section> active = new HashSet<>();
		Walk walk = new Walk();
		walk.d = -1;
		walk.setRegions(world(new Random(1), 2, active));
		Region only = new Region(0, 0, 0);
		only.put(1, 2, 3, true);
		walk.setRegions(List.of(only));
		walk.walk(5, 5, 5);
		assertEquals(List.of(new Section(1, 2, 3)), walk.found);
		walk.setRegions(List.of());
		walk.walk(5, 5, 5);
		assertEquals(1, walk.found.size());
	}

	@Test
	void sameNumberingAsSodium() {
		assertEquals(0b101_110_11, ShadowRegionWalk.index(5, 3, 6));
		assertEquals(ShadowRegionWalk.index(7, 3, 7), ShadowRegionWalk.index(-1, -1, -1));
	}
}
