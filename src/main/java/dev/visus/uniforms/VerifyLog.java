package dev.visus.uniforms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Counts and reports what the verify switches ({@code -Dvisus.uniforms.verify}, {@code -Dvisus.order.verify}) compare.
 * For tests: both ways run on every value, so it costs frame time. Render thread only.
 */
public final class VerifyLog {
	private static final Logger LOGGER = LoggerFactory.getLogger("Visus");
	private static final int MAX_REPORTS = 20;

	private final String what;
	private long checks;
	private long mismatches;
	private long nextReport = 1024;

	public VerifyLog(String what) {
		this.what = what;
	}

	public void check(boolean same, java.util.function.Supplier<String> detail) {
		checks++;
		if (!same && ++mismatches <= MAX_REPORTS) {
			LOGGER.error("[verify] {} differs: {}", what, detail.get());
		}
		if (checks == nextReport) {
			nextReport *= 4;
			LOGGER.info("[verify] {}: {} compared, {} different", what, checks, mismatches);
		}
	}

	public long checks() {
		return checks;
	}

	public long mismatches() {
		return mismatches;
	}
}
