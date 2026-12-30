package dev.visus.debug;

import dev.visus.Visus;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.shader.ShaderCompileException;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.shaderpack.ShaderPack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Says in which file and line of a shader pack a program is wrong (Visus 0.17.0).
 *
 * <p>Two texts lie between the pack's files and the graphics driver. The preprocessed one has every #include resolved and
 * keeps track of its lines, so an error found while reading it ({@link Place#exact}) is certain. The rewritten one is
 * printed anew, one statement per line, and has no memory of its lines: a driver's error is matched by the words of the
 * statement and its neighbours, and is shown as probable.
 *
 * <p>Runs only when a pack failed to load, and a failure in here leaves the message as it was.
 */
public final class PackErrors {
	private static final int MAX_PLACES = 5;
	/** NVIDIA: {@code 0(12) : error C1008: text}; AMD and Intel: {@code ERROR: 0:12: text}; Mesa: {@code 0:12(5): error: text}. */
	private static final Pattern DRIVER = Pattern.compile("^(?:ERROR:\\s*)?\\d+(?::(\\d+)(?:\\(\\d+\\))?|\\((\\d+)\\))\\s*:\\s*(.+)$", Pattern.MULTILINE);
	/** ANTLR: {@code line 12:39 mismatched input}. */
	private static final Pattern PARSER = Pattern.compile("line (\\d+):\\d+ (.+)", Pattern.DOTALL);
	private static final Pattern WORD = Pattern.compile("[A-Za-z_]\\w*|\\d+(?:\\.\\d*)?|\\.\\d+");

	/**
	 * @param where   file and line, such as {@code /lib/common.glsl:12}
	 * @param exact   false when it was found by likeness
	 * @param message what is wrong there
	 * @param source  the line as the author wrote it
	 * @param sent    for a driver's error: the rewritten line it complained about, else null
	 */
	public record Place(String where, boolean exact, String message, String source, String sent) {
		@Override
		public String toString() {
			return (exact ? "" : "probably ") + where + "  " + message + "\n    " + source.strip() + (sent == null ? "" : "\n    sent to the driver as: " + sent.strip());
		}
	}

	/** One line of a driver's or parser's log. */
	record Complaint(int line, String message) {
	}

	private PackErrors() {
	}

	/** Where the pack is wrong, the most important first; empty if that cannot be told. */
	public static List<Place> places(Throwable error) {
		try {
			ShaderPack pack = Iris.getCurrentPack().orElse(null);
			for (int depth = 0; error != null && pack != null && depth < 10; error = error.getCause(), depth++) {
				if (!(error instanceof ShaderCompileException e) || e.visus$text() == null) continue;
				if (!e.visus$sentToDriver()) {
					return parsed(pack.visus$sourceOf(e.visus$text()), complaints(PARSER, causes(e)));
				}
				String input = TransformPatcher.visus$inputOf(e.visus$text());
				return input == null ? List.of()
					: compiled(pack.visus$sourceOf(input), input, e.visus$text(), complaints(DRIVER, e.getError()));
			}
		} catch (RuntimeException e) {
			Visus.LOGGER.warn("Could not find the place of the shader pack's error", e);
		}
		return List.of();
	}

	/** One line for chat and toast, or null. */
	public static String summary(List<Place> places) {
		if (places.isEmpty()) return null;
		Place first = places.get(0);
		String message = first.message.length() > 160 ? first.message.substring(0, 160) + "..." : first.message;
		return (first.exact ? "" : "Probably ") + first.where + ": " + message;
	}

	private static String causes(Throwable e) {
		StringBuilder all = new StringBuilder();
		for (int depth = 0; e != null && depth < 10; e = e.getCause(), depth++) all.append(e.getMessage()).append('\n');
		return all.toString();
	}

	static List<Complaint> complaints(Pattern pattern, String log) {
		List<Complaint> found = new ArrayList<>();
		Matcher m = pattern.matcher(log);
		while (m.find() && found.size() < MAX_PLACES) {
			boolean driver = pattern == DRIVER;
			String message = m.group(driver ? 3 : 2).strip();
			if (message.startsWith("warning") || message.startsWith("note") || message.endsWith("compilation terminated")) continue;
			int end = message.indexOf(" expecting {"); // ANTLR lists every word GLSL has
			if (!driver) message = (end < 0 ? message : message.substring(0, end)).lines().findFirst().orElse("");
			Complaint complaint = new Complaint(Integer.parseInt(driver && m.group(1) == null ? m.group(2) : m.group(1)), message);
			if (!found.contains(complaint)) found.add(complaint);
		}
		return found;
	}

	static List<Complaint> driverLog(String log) {
		return complaints(DRIVER, log);
	}

	static List<Complaint> parserLog(String log) {
		return complaints(PARSER, log);
	}

	/** Errors in the preprocessed text. */
	static List<Place> parsed(PackSource source, List<Complaint> complaints) {
		List<Place> places = new ArrayList<>();
		if (source == null) return places;
		for (Complaint complaint : complaints) {
			int index = source.index(complaint.line);
			if (index >= 0) places.add(place(source, index, true, complaint.message, null));
		}
		return places;
	}

	/** Errors in the rewritten text. */
	static List<Place> compiled(PackSource source, String input, String sent, List<Complaint> complaints) {
		List<Place> places = new ArrayList<>();
		if (source == null) return places;
		List<String> inputLines = input.lines().toList();
		List<String> sentLines = sent.lines().toList();
		for (Complaint complaint : complaints) {
			if (complaint.line < 1 || complaint.line > sentLines.size()) continue;
			int line = mostAlike(inputLines, sentLines, complaint.line - 1);
			int index = line < 0 ? -1 : source.index(line + 1);
			if (index >= 0) places.add(place(source, index, false, complaint.message, sentLines.get(complaint.line - 1)));
		}
		return places;
	}

	private static Place place(PackSource source, int index, boolean exact, String message, String sent) {
		return new Place(source.written().get(index).toString(), exact, message, source.lines().get(index), sent);
	}

	/**
	 * The line of {@code input} that says most of what {@code sent[line]} says, or -1. A statement can go over several lines of the
	 * input, so up to three are taken together. Lines that say it equally well are told apart by the statements around them.
	 */
	static int mostAlike(List<String> input, List<String> sent, int line) {
		Map<String, Integer> wanted = words(sent.get(line));
		int size = size(wanted);
		if (size == 0) return -1;
		List<Map<String, Integer>> words = new ArrayList<>(input.size());
		for (String text : input) words.add(words(text));
		List<Map<String, Integer>> before = new ArrayList<>(), after = new ArrayList<>();
		for (int k = 1; k <= 3; k++) {
			if (line - k >= 0) before.add(words(sent.get(line - k)));
			if (line + k < sent.size()) after.add(words(sent.get(line + k)));
		}
		int best = -1;
		double bestScore = 0;
		for (int i = 0; i < words.size(); i++) {
			if (common(wanted, words.get(i)) == 0) continue; // a match starts on a line that has a part of it
			Map<String, Integer> window = new HashMap<>();
			for (int height = 1; height <= 3 && i + height <= words.size(); height++) {
				words.get(i + height - 1).forEach((word, count) -> window.merge(word, count, Integer::sum));
				int common = common(wanted, window);
				double found = (double) common / size;
				if (found < 0.6) continue;
				// Rather all of it than a part, rather one line than three, and little that is not in the statement.
				double score = 4 * found + (double) common / size(window) - 0.1 * height;
				score += around(words, before, i - 8, i) + around(words, after, i, i + height + 8);
				if (score > bestScore) {
					bestScore = score;
					best = i;
				}
			}
		}
		return best;
	}

	private static double around(List<Map<String, Integer>> words, List<Map<String, Integer>> neighbours, int from, int to) {
		double sum = 0;
		for (Map<String, Integer> neighbour : neighbours) {
			int size = size(neighbour);
			if (size == 0) continue;
			int most = 0;
			for (int i = Math.max(0, from); i < Math.min(words.size(), to); i++) most = Math.max(most, common(neighbour, words.get(i)));
			sum += 0.5 * most / size;
		}
		return sum;
	}

	private static Map<String, Integer> words(String text) {
		Map<String, Integer> words = new HashMap<>();
		int comment = text.indexOf("//");
		Matcher m = WORD.matcher(comment < 0 ? text : text.substring(0, comment));
		while (m.find()) {
			String word = m.group();
			// The printer writes 1. and 1.0 as 1.0f, and .5 as 0.5f.
			if (!Character.isLetter(word.charAt(0)) && word.charAt(0) != '_') {
				if (word.indexOf('.') >= 0) word = Double.toString(Double.parseDouble(word));
			} else if (word.equals("f")) {
				continue;
			}
			words.merge(word, 1, Integer::sum);
		}
		return words;
	}

	private static int size(Map<String, Integer> words) {
		int size = 0;
		for (int count : words.values()) size += count;
		return size;
	}

	private static int common(Map<String, Integer> a, Map<String, Integer> b) {
		int common = 0;
		for (Map.Entry<String, Integer> word : a.entrySet()) common += Math.min(word.getValue(), b.getOrDefault(word.getKey(), 0));
		return common;
	}
}
