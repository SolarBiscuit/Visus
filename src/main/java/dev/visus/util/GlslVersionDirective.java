package dev.visus.util;

import java.util.regex.Matcher;

/**
 * Finds the {@code #version} directive of a GLSL source (bug ledger V-55): the first one outside comments. The pattern
 * used before took the last mention anywhere, so a comment like {@code // needs #version 430} set the parser's version.
 */
public final class GlslVersionDirective {
	private static final String VERSION = "version";

	private GlslVersionDirective() {
	}

	/** @return the version number, or -1 when the source has no directive */
	public static int find(String source) {
		int n = source.length();
		int i = 0;
		while (i < n) {
			char c = source.charAt(i);
			if (c == '/' && source.startsWith("//", i)) {
				int eol = source.indexOf('\n', i);
				i = eol < 0 ? n : eol + 1;
			} else if (c == '/' && source.startsWith("/*", i)) {
				int close = source.indexOf("*/", i + 2);
				i = close < 0 ? n : close + 2;
			} else {
				int number = c == '#' ? numberAt(source, i + 1) : -1;
				if (number >= 0) {
					return number;
				}
				i++;
			}
		}
		// Only inside a comment, or after an unclosed one: what the pattern accepted still loads.
		Matcher matcher = Patterns.GLSL_VERSION.matcher(source);
		return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
	}

	/** The number when {@code version <digits>} follows, else -1. */
	private static int numberAt(String source, int from) {
		int i = skipBlanks(source, from);
		if (!source.startsWith(VERSION, i)) {
			return -1;
		}
		int blanks = i + VERSION.length();
		int start = skipBlanks(source, blanks);
		int end = start;
		while (end < source.length() && source.charAt(end) >= '0' && source.charAt(end) <= '9') {
			end++;
		}
		return start == blanks || end == start ? -1 : Integer.parseInt(source.substring(start, end));
	}

	private static int skipBlanks(String source, int i) {
		while (i < source.length() && (source.charAt(i) == ' ' || source.charAt(i) == '\t')) {
			i++;
		}
		return i;
	}
}
