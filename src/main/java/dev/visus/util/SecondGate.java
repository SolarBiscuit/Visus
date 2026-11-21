package dev.visus.util;

/**
 * Opens once per wall-clock second (M7). The real-time uniforms ({@code currentDate}, {@code currentTime},
 * {@code currentYearTime}) have one-second resolution, but {@code LocalDateTime.now()} ran every frame, allocating the
 * date, the time and a time-zone lookup each time. Not thread-safe; render thread.
 */
public final class SecondGate {
	private long lastSecond = Long.MIN_VALUE;

	/** True on the first call in each epoch second (the first call ever included). */
	public boolean advance(long epochMillis) {
		long second = Math.floorDiv(epochMillis, 1000L);

		if (second == lastSecond) {
			return false;
		}

		lastSecond = second;
		return true;
	}
}
