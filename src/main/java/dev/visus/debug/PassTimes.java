package dev.visus.debug;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** GPU time per named part of the frame, over the last {@value #FRAMES} frames. */
final class PassTimes {
	static final int FRAMES = 120;

	/** Milliseconds. {@code max} is the slowest of the frames. */
	record Row(String name, double average, double max) {
	}

	private static final class Part {
		final long[] window = new long[FRAMES];
		long now, sum;
	}

	private final Map<String, Part> parts = new LinkedHashMap<>();
	private final Part total = new Part();
	private int at, frames;

	/** @param stamps the times at which {@code names} began; the last one is the end */
	void frame(String[] names, long[] stamps, int count) {
		for (int i = 0; i + 1 < count; i++) {
			Part part = parts.get(names[i]);
			if (part == null) parts.put(names[i], part = new Part());
			part.now += Math.max(0, stamps[i + 1] - stamps[i]);
		}
		total.now = count < 2 ? 0 : Math.max(0, stamps[count - 1] - stamps[0]);
		for (Part part : parts.values()) next(part);
		next(total);
		parts.values().removeIf(part -> part.sum == 0); // of another pack
		at = (at + 1) % FRAMES;
		if (frames < FRAMES) frames++;
	}

	private void next(Part part) {
		part.sum += part.now - part.window[at];
		part.window[at] = part.now;
		part.now = 0;
	}

	/** The most expensive first; empty before the first frame. */
	List<Row> rows() {
		List<Row> rows = new ArrayList<>();
		parts.forEach((name, part) -> rows.add(row(name, part)));
		rows.sort(Comparator.comparingDouble(Row::average).reversed());
		return rows;
	}

	Row total() {
		return row("total", total);
	}

	private Row row(String name, Part part) {
		long max = 0;
		for (long value : part.window) max = Math.max(max, value);
		return new Row(name, frames == 0 ? 0 : part.sum / 1e6 / frames, max / 1e6);
	}

	int frames() {
		return frames;
	}

	void clear() {
		parts.clear();
		java.util.Arrays.fill(total.window, 0);
		total.sum = 0;
		at = 0;
		frames = 0;
	}
}
