package dev.visus.glsl.rewrite;

import java.util.Arrays;

/**
 * The tokens of a preprocessed GLSL text, as places in that text: a token is a type and two numbers, not an object.
 * What lies between two tokens is blanks and comments. Written from the GLSL 4.60 specification (chapter 3), for the
 * rewriter that will replace glsl-transformer; nothing here comes from that library.
 */
public final class GlslTokens {
	/** An identifier or a keyword. */
	public static final byte NAME = 1;
	public static final byte NUMBER = 2;
	/** An operator or a bracket, one to three characters. */
	public static final byte SIGN = 3;
	/** A whole line that starts with {@code #}, without its line break. */
	public static final byte DIRECTIVE = 4;
	/** A character GLSL does not have. */
	public static final byte OTHER = 5;

	public final String text;
	private byte[] types;
	private int[] starts;
	private int[] ends;
	private int count;

	private GlslTokens(String text) {
		this.text = text;
		int guess = 16 + text.length() / 6;
		types = new byte[guess];
		starts = new int[guess];
		ends = new int[guess];
	}

	public static GlslTokens of(String text) {
		GlslTokens tokens = new GlslTokens(text);
		tokens.read();
		return tokens;
	}

	public int count() {
		return count;
	}

	/** The type of token {@code i}, or 0 after the last one. */
	public byte type(int i) {
		return i < count ? types[i] : 0;
	}

	public int start(int i) {
		return starts[i];
	}

	public int end(int i) {
		return ends[i];
	}

	public String get(int i) {
		return text.substring(starts[i], ends[i]);
	}

	public boolean is(int i, String expected) {
		return i < count && ends[i] - starts[i] == expected.length() && text.startsWith(expected, starts[i]);
	}

	/** True for a token that is exactly this character. */
	public boolean is(int i, char expected) {
		return i < count && ends[i] - starts[i] == 1 && text.charAt(starts[i]) == expected;
	}

	/** The tokens {@code from} to before {@code to}, with one space between them. */
	public String join(int from, int to) {
		StringBuilder joined = new StringBuilder();
		for (int i = from; i < to; i++) {
			if (i > from) joined.append(' ');
			joined.append(text, starts[i], ends[i]);
		}
		return joined.toString();
	}

	/** The token after the bracket that closes the one at {@code open}, or -1 if there is none. */
	public int afterBracket(int open) {
		int depth = 0;
		for (int i = open; i < count; i++) {
			if (types[i] != SIGN || ends[i] - starts[i] != 1) continue;
			switch (text.charAt(starts[i])) {
				case '(', '[', '{' -> depth++;
				case ')', ']', '}' -> {
					if (--depth == 0) return i + 1;
				}
			}
		}
		return -1;
	}

	private void add(byte type, int start, int end) {
		if (count == types.length) {
			int size = count * 2;
			types = Arrays.copyOf(types, size);
			starts = Arrays.copyOf(starts, size);
			ends = Arrays.copyOf(ends, size);
		}
		types[count] = type;
		starts[count] = start;
		ends[count++] = end;
	}

	private void read() {
		int n = text.length();
		int i = 0;
		boolean lineStart = true;
		while (i < n) {
			char c = text.charAt(i);
			char next = i + 1 < n ? text.charAt(i + 1) : 0;
			if (c == '\n' || c == '\r') {
				lineStart = true;
				i++;
				continue;
			}
			if (c == ' ' || c >= '\t' && c < ' ') {
				i++;
				continue;
			}
			if (c == '/' && next == '/') {
				i = lineEnd(i);
				continue;
			}
			if (c == '/' && next == '*') {
				int close = text.indexOf("*/", i + 2);
				i = close < 0 ? n : close + 2;
				continue;
			}
			int start = i;
			byte type;
			if (c == '#' && lineStart) {
				type = DIRECTIVE;
				i = lineEnd(i);
			} else if (isLetter(c)) {
				type = NAME;
				do {
					i++;
				} while (i < n && (isLetter(text.charAt(i)) || isDigit(text.charAt(i))));
			} else if (isDigit(c) || c == '.' && isDigit(next)) {
				type = NUMBER;
				i = numberEnd(i);
			} else {
				int length = signLength(c, next, i + 2 < n ? text.charAt(i + 2) : 0);
				type = length == 0 ? OTHER : SIGN;
				i += Math.max(1, length);
			}
			add(type, start, i);
			lineStart = false;
		}
	}

	private int lineEnd(int i) {
		int n = text.length();
		while (i < n && text.charAt(i) != '\n' && text.charAt(i) != '\r') i++;
		return i;
	}

	private int numberEnd(int i) {
		int n = text.length();
		boolean hex = text.charAt(i) == '0' && i + 1 < n && (text.charAt(i + 1) | 32) == 'x';
		if (hex) i += 2;
		while (i < n) {
			char c = text.charAt(i);
			if (isDigit(c) || c == '.' || isLetter(c)) {
				i++;
				if (!hex && (c | 32) == 'e' && i < n && (text.charAt(i) == '+' || text.charAt(i) == '-')) i++;
			} else {
				break;
			}
		}
		return i;
	}

	/** The length of the sign that starts with these characters, or 0. */
	private static int signLength(char c, char next, char third) {
		switch (c) {
			case '(', ')', '[', ']', '{', '}', '.', ',', ';', ':', '?', '~' -> {
				return 1;
			}
			case '<', '>' -> {
				if (next == c) return third == '=' ? 3 : 2;
				return next == '=' ? 2 : 1;
			}
			case '+', '-', '&', '|', '^' -> {
				return next == c || next == '=' ? 2 : 1;
			}
			case '*', '/', '%', '=', '!' -> {
				return next == '=' ? 2 : 1;
			}
			default -> {
				return 0;
			}
		}
	}

	private static boolean isLetter(char c) {
		return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_';
	}

	private static boolean isDigit(char c) {
		return c >= '0' && c <= '9';
	}
}
