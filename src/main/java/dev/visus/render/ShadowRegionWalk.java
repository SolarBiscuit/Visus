package dev.visus.render;

import java.util.Arrays;
import java.util.Collection;

/**
 * V-87: finds the chunk sections of the shadow pass region by region.
 *
 * <p>Sodium's search spreads from section to section and tests every one it reaches, empty or not. That pays off with
 * occlusion culling, which the shadow pass cannot use. Here a region (8 x 4 x 8 sections) outside the view is skipped
 * with one test, and in the others only sections that have something to draw or to build are looked at.
 *
 * <p>Regions are visited nearest first, and a region's sections from the corner that faces the camera: translucent
 * geometry is drawn in the opposite order. Render thread only; nothing is allocated while the terrain stays the same.
 * No Sodium types, so T0 can compare it with a plain search.
 */
public abstract class ShadowRegionWalk<R, S> {
	/** Sections per region along x, y and z. */
	public static final int WIDTH = 8, HEIGHT = 4, LENGTH = 8;
	/** How many longs hold one bit for each section of a region. */
	public static final int WORDS = WIDTH * HEIGHT * LENGTH / 64;
	/** For tests: also run Sodium's search and count what it finds that this one does not. -Dvisus.shadowSearch.verify=true or op visus:feature. */
	public static boolean verify = Boolean.getBoolean("visus.shadowSearch.verify");
	public static long verifiedPasses, missingSections, additionalSections;
	private static final int FLIP_X = 0b111 << 5, FLIP_Z = 0b111 << 2, FLIP_Y = 0b11;

	private Object[] regions = new Object[0];
	private Object[] unsorted = regions;
	private long[] order = new long[0];
	private int count;
	private boolean sorted;
	private int sortedX, sortedY, sortedZ;

	/** Position of the region's lowest section, in sections. */
	protected abstract int x(R region);

	protected abstract int y(R region);

	protected abstract int z(R region);

	/** One bit per section, at {@link #index}: it has something to draw or waits to be built. */
	protected abstract long[] active(R region);

	protected abstract S section(R region, int index);

	/** Must be true if any section of the region could be visible. */
	protected abstract boolean regionVisible(R region);

	protected abstract boolean sectionVisible(S section);

	protected abstract void visit(S section);

	/** Sodium's numbering of the sections in a region (LocalSectionIndex). */
	public static int index(int x, int y, int z) {
		return (x & 7) << 5 | (z & 7) << 2 | y & 3;
	}

	/** To be called when regions came or went. */
	public final void setRegions(Collection<R> loaded) {
		int n = loaded.size();
		if (regions.length < n) {
			regions = new Object[n + n / 2];
			unsorted = new Object[regions.length];
			order = new long[regions.length];
		}
		int i = 0;
		for (R region : loaded) regions[i++] = region;
		if (i < count) Arrays.fill(regions, i, count, null);
		Arrays.fill(unsorted, null);
		count = i;
		sorted = false;
	}

	/** @param cameraX the section the camera is in; like in Sodium's search it is always visible */
	@SuppressWarnings("unchecked")
	public final void walk(int cameraX, int cameraY, int cameraZ) {
		if (!sorted || cameraX != sortedX || cameraY != sortedY || cameraZ != sortedZ) sort(cameraX, cameraY, cameraZ);
		for (int i = 0; i < count; i++) {
			R region = (R) regions[i];
			long[] active = active(region);
			if ((active[0] | active[1] | active[2] | active[3]) == 0) continue;
			int x = cameraX - x(region), y = cameraY - y(region), z = cameraZ - z(region);
			int home = x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT && z >= 0 && z < LENGTH ? index(x, y, z) : -1;
			if (home < 0 && !regionVisible(region)) continue;

			int flip = (x >= WIDTH / 2 ? FLIP_X : 0) | (y >= HEIGHT / 2 ? FLIP_Y : 0) | (z >= LENGTH / 2 ? FLIP_Z : 0);
			for (int j = 0; j < WIDTH * HEIGHT * LENGTH; j++) {
				int index = j ^ flip;
				long word = active[index >> 6];
				if (word == 0) {
					j |= 63;
				} else if ((word >>> index & 1) != 0) {
					S section = section(region, index);
					if (section != null && (index == home || sectionVisible(section))) visit(section);
				}
			}
		}
	}

	@SuppressWarnings("unchecked")
	private void sort(int cameraX, int cameraY, int cameraZ) {
		for (int i = 0; i < count; i++) {
			R region = (R) regions[i];
			long distance = away(cameraX, x(region), WIDTH) + away(cameraY, y(region), HEIGHT) + away(cameraZ, z(region), LENGTH);
			order[i] = distance << 32 | i;
		}
		Arrays.sort(order, 0, count);
		System.arraycopy(regions, 0, unsorted, 0, count);
		for (int i = 0; i < count; i++) regions[i] = unsorted[(int) order[i]];
		sorted = true;
		sortedX = cameraX;
		sortedY = cameraY;
		sortedZ = cameraZ;
	}

	private static long away(int camera, int from, int size) {
		return Math.max(0, Math.max(from - camera, camera - (from + size - 1)));
	}
}
