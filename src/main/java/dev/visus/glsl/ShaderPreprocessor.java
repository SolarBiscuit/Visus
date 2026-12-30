package dev.visus.glsl;

import dev.visus.config.VisusConfig;
import dev.visus.uniforms.VerifyLog;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Preprocesses shader files with one set of defines: with {@link StreamingPreprocessor}, or with jcpp for a file that
 * needs it, or for all files if {@code loading.preprocessor=jcpp} says so. Can be used by several threads.
 */
public final class ShaderPreprocessor {
	private static final Logger LOGGER = LogManager.getLogger("Visus");
	/** Runs jcpp as well and logs every file whose text differs. For testing. */
	private static final boolean VERIFY = Boolean.getBoolean("visus.preproc.verify");
	private static final VerifyLog VERIFY_LOG = VERIFY ? new VerifyLog("preprocessed file") : null;

	private final Iterable<StringPair> defines;
	private final StreamingPreprocessor streaming;
	private final AtomicInteger files = new AtomicInteger();
	private final AtomicInteger withJcpp = new AtomicInteger();
	private volatile String reason;

	public ShaderPreprocessor(Iterable<StringPair> defines) {
		this.defines = defines;
		StreamingPreprocessor own = null;
		if (VisusConfig.get().streamingPreprocessor) {
			try {
				own = new StreamingPreprocessor(defines);
			} catch (StreamingPreprocessor.Unsupported e) {
				reason = e.getMessage();
			}
		}
		streaming = own;
	}

	/** @param lines the file with every #include resolved, without line breaks */
	public String process(List<String> lines) {
		files.incrementAndGet();
		if (streaming != null) {
			try {
				String result = streaming.shader(lines);
				if (VERIFY) verify(result, JcppProcessor.jcpp(join(lines), defines));
				return result;
			} catch (StreamingPreprocessor.Unsupported e) {
				reason = e.getMessage();
			}
		}
		withJcpp.incrementAndGet();
		return JcppProcessor.jcpp(join(lines), defines);
	}

	public String process(String source) {
		files.incrementAndGet();
		if (streaming != null) {
			try {
				String result = streaming.shader(source);
				if (VERIFY) verify(result, JcppProcessor.jcpp(source, defines));
				return result;
			} catch (StreamingPreprocessor.Unsupported e) {
				reason = e.getMessage();
			}
		}
		withJcpp.incrementAndGet();
		return JcppProcessor.jcpp(source, defines);
	}

	/**
	 * Visus 0.17.0, for error messages: which of {@code lines} each line of {@code result} came from (-1: unknown). Exact for
	 * the own preprocessor; a file that needed jcpp is compared line by line, which misses lines that macros changed.
	 */
	public int[] origins(List<String> lines, String result) {
		if (streaming != null) {
			try {
				int[] exact = streaming.origins(lines);
				if (exact.length >= result.lines().count()) return exact;
			} catch (StreamingPreprocessor.Unsupported e) {
				// below
			}
		}
		List<String> out = result.lines().toList();
		int[] origins = new int[out.size()];
		int next = 0;
		for (int i = 0; i < origins.length; i++) {
			String text = out.get(i).strip();
			origins[i] = -1;
			if (text.isEmpty()) continue;
			for (int k = next; k < lines.size(); k++) {
				if (lines.get(k).strip().equals(text)) {
					origins[i] = k;
					next = k + 1;
					break;
				}
			}
		}
		return origins;
	}

	/** Preprocesses a .properties file, already prepared by Iris's code. @param jcpp the same with jcpp */
	public static String properties(String source, Iterable<StringPair> defines, Supplier<String> jcpp) {
		if (!VisusConfig.get().streamingPreprocessor) return jcpp.get();
		String result;
		try {
			result = new StreamingPreprocessor(defines).text(source);
		} catch (StreamingPreprocessor.Unsupported e) {
			return jcpp.get();
		}
		if (VERIFY) verify(result, jcpp.get());
		return result;
	}

	/** Says how many files went to jcpp since the last call, if any did although the settings name the other one. */
	public void logSummary() {
		logVerified();
		int all = files.getAndSet(0);
		int some = withJcpp.getAndSet(0);
		if (some > 0 && VisusConfig.get().streamingPreprocessor) {
			LOGGER.info("[Visus] {} of {} shader files were preprocessed with jcpp (last reason: {})", some, all, reason);
		}
	}

	/** Logs how many files {@code -Dvisus.preproc.verify} has compared so far. */
	public static void logVerified() {
		if (!VERIFY) return;
		synchronized (VERIFY_LOG) {
			LOGGER.info("[verify] preprocessed files: {} compared, {} different", VERIFY_LOG.checks(), VERIFY_LOG.mismatches());
		}
	}

	private static void verify(String result, String expected) {
		synchronized (VERIFY_LOG) {
			VERIFY_LOG.check(result.equals(expected), () -> firstDifference(expected, result));
		}
	}

	static String firstDifference(String expected, String result) {
		int i = 0;
		int n = Math.min(expected.length(), result.length());
		while (i < n && expected.charAt(i) == result.charAt(i)) i++;
		int from = Math.max(0, i - 60);
		return "at character " + i + ": jcpp \"" + expected.substring(from, Math.min(expected.length(), i + 40))
			+ "\", Visus \"" + result.substring(from, Math.min(result.length(), i + 40)) + '"';
	}

	private static String join(List<String> lines) {
		int length = 0;
		for (String line : lines) length += line.length() + 1;
		StringBuilder text = new StringBuilder(length);
		for (String line : lines) text.append(line).append('\n');
		return text.toString();
	}
}
