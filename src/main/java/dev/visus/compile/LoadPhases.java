package dev.visus.compile;

import dev.visus.Visus;

/**
 * Visus 0.12.0: where the time of one pipeline build goes, as one "[load]" line. {@code load/apply_probe.py} reads it.
 * Render thread only. A build that fails logs nothing; the next {@link #begin} starts over.
 */
public final class LoadPhases {
	private static final StringBuilder LINE = new StringBuilder();
	private static long started;
	private static long last;
	private static int marks;
	private static long links;

	private LoadPhases() {
	}

	public static void begin() {
		LINE.setLength(0);
		marks = 0;
		links = 0;
		started = last = System.nanoTime();
	}

	/** Ends the phase that ran since {@link #begin} or the last mark. Names are lower-case words. */
	public static void mark(String phase) {
		if (started == 0) return;
		long now = System.nanoTime();
		LINE.append(phase).append(' ').append((now - last) / 1_000_000).append(" ms, ");
		last = now;
		marks++;
	}

	/** Time in glLinkProgram and its status query, over all phases: what cached program binaries could save at most. */
	public static void linked(long nanos) {
		if (started != 0) links += nanos;
	}

	public static void end() {
		if (started == 0) return;
		mark("rest");
		LINE.append("total ").append((last - started) / 1_000_000).append(" ms, of that links ").append(links / 1_000_000).append(" ms");
		started = 0;
		// Without a pack only the outer marks run; that build takes no time worth a line.
		if (marks <= 2) return;
		Visus.LOGGER.info("[load] {}", LINE);
	}
}
