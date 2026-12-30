package dev.visus.glsl;

import net.irisshaders.iris.helpers.StringPair;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Visus 0.15.0: the preprocessor for shader files. It gives exactly the text jcpp gave (Oculus's preprocessor), without
 * making an object for every character group of a pack: text is copied in pieces, lines of inactive branches are only
 * looked at, and only names that are macros are expanded.
 *
 * <p><b>What it leaves to jcpp.</b> Anything rare or wrong throws {@link Unsupported}, and the caller gives the file to
 * jcpp: {@code #} and {@code ##} in a macro, variadic macros, {@code __LINE__} and its kind, {@code #include},
 * {@code #pragma}, an {@code #error} that is reached, unknown directives, and mistakes. So such files
 * still give jcpp's text and jcpp's messages. Two notes of jcpp in the log are lost: oddly spelled numbers, and a missing
 * value in an {@code #if} (taken as 0, as before).
 *
 * <p><b>Rules of jcpp that look like mistakes</b> and are kept, because packs were written against them:
 * <ul>
 *   <li>A line continued with a backslash gives its line breaks after the joined line.</li>
 *   <li>Blanks and line breaks between a macro that takes arguments and a following word (not a bracket) are lost.</li>
 *   <li>The line breaks after {@code #version} and {@code #extension} are lost; both directives move to the top.</li>
 *   <li>A commented-out {@code #version} keeps the marker Iris puts in its place.</li>
 * </ul>
 *
 * <p>An instance holds the defines every file starts with, and can be used by several threads.
 */
public final class StreamingPreprocessor {
	/** This text is for jcpp. Has no stack trace: it is an answer, not a failure. */
	public static final class Unsupported extends RuntimeException {
		Unsupported(String why) {
			super(why, null, false, false);
		}
	}

	static final String VERSION_MARKER = "#warning IRIS_JCPP_GLSL_VERSION";
	static final String EXTENSION_MARKER = "#warning IRIS_JCPP_GLSL_EXTENSION";
	private static final String MARKER_START = "#warning IRIS_JCPP_GLSL_";

	/** Body of the macros whose value depends on the place they are used in. */
	private static final Token[] PLACE = {};

	private final MacroTable defines = new MacroTable();
	/** A one-line #define gives the same macro in every file that includes it. */
	private final Map<String, Macro> definitions = new ConcurrentHashMap<>();
	/** The output of the file a thread is at: kept for its next file, as growing it is most of what a file allocates. */
	private final ThreadLocal<StringBuilder> output = ThreadLocal.withInitial(() -> new StringBuilder(1 << 15));

	/** @throws Unsupported if a value needs jcpp; then every file does */
	public StreamingPreprocessor(Iterable<StringPair> environmentDefines) {
		for (String name : new String[]{"__LINE__", "__FILE__", "__COUNTER__"}) {
			defines.put(new Macro(name, -1, PLACE));
		}
		for (StringPair define : environmentDefines) {
			if (define.key().equals("defined")) throw new Unsupported("a macro named 'defined'");
			defines.put(new Macro(define.key(), -1, valueTokens(define.value())));
		}
	}

	/** The value as written: unlike the body of a #define, its blanks and comments stay. */
	private static Token[] valueTokens(String value) {
		if (value.indexOf('\n') >= 0) throw new Unsupported("a define with a line break");
		Run run = new Run(List.of(value), false, new MacroTable(), null, new StringBuilder(0));
		run.load();
		List<Token> tokens = new ArrayList<>();
		for (Token token = run.text(true); token.type != Token.END; token = run.text(true)) {
			if (token.type == Token.HASH) throw new Unsupported("a define with a #");
			tokens.add(token);
		}
		return tokens.toArray(new Token[0]);
	}

	/** A shader file: {@code lines} without line breaks, each of which ends with one. */
	public String shader(List<String> lines) {
		return shader(lines, true);
	}

	/** A shader file as one text. */
	public String shader(String source) {
		List<String> lines = new ArrayList<>();
		return shader(lines, split(source, lines));
	}

	private String shader(List<String> lines, boolean lastLineEnds) {
		Run run = new Run(lines, lastLineEnds, new MacroTable(defines), definitions, emptyOutput());
		run.shader = true;
		run.all();
		run.out.append('\n');
		return run.top.length() == 0 ? run.out.toString() : run.out.insert(0, run.top).toString();
	}

	/**
	 * Visus 0.17.0, for error messages: for each line of what {@link #shader(List)} gives, the index of the line it came from,
	 * or -1. A line made of several (a macro call over some lines) counts as the first.
	 */
	public int[] origins(List<String> lines) {
		Run run = new Run(lines, true, new MacroTable(defines), definitions, new StringBuilder());
		run.shader = true;
		run.marks = new it.unimi.dsi.fastutil.ints.IntArrayList();
		run.all();
		run.out.append('\n');

		it.unimi.dsi.fastutil.ints.IntArrayList origins = new it.unimi.dsi.fastutil.ints.IntArrayList();
		// The moved lines are the only #version and #extension lines there are, in their order.
		int from = 0;
		for (int i = 0; i < run.top.length(); i++) {
			if (run.top.charAt(i) != '\n') continue;
			while (from < lines.size() && !isMoved(lines.get(from))) from++;
			origins.add(from < lines.size() ? from++ : -1);
		}
		int mark = 0;
		for (int start = 0; start < run.out.length(); start = run.out.indexOf("\n", start) + 1) {
			while (mark + 2 < run.marks.size() && run.marks.getInt(mark + 2) <= start) mark += 2;
			origins.add(run.marks.isEmpty() ? -1 : run.marks.getInt(mark + 1));
		}
		return origins.toIntArray();
	}

	private static boolean isMoved(String line) {
		String text = line.strip();
		if (!text.startsWith("#")) return false;
		text = text.substring(1).strip();
		return text.startsWith("version") || text.startsWith("extension");
	}

	/** Any other text, for example a .properties file: no directive is moved. */
	public String text(String source) {
		List<String> lines = new ArrayList<>();
		Run run = new Run(lines, split(source, lines), new MacroTable(defines), null, emptyOutput());
		run.all();
		return run.out.toString();
	}

	private StringBuilder emptyOutput() {
		StringBuilder empty = output.get();
		empty.setLength(0);
		return empty;
	}

	/** @return whether the last line ends with a line break */
	private static boolean split(String source, List<String> lines) {
		int start = 0;
		for (int end; (end = source.indexOf('\n', start)) >= 0; start = end + 1) {
			lines.add(source.substring(start, end));
		}
		if (start == source.length()) return true;
		lines.add(source.substring(start));
		return false;
	}

	/** Where the next token comes from, above the file itself. */
	private static final class Source {
		final Source parent;
		/** The macro this is the expansion of; null for the argument being expanded. */
		final Macro macro;
		final Token[] tokens;
		final Token[][] arguments;
		private int next;
		private Token[] argument;
		private int nextInArgument;

		Source(Source parent, Macro macro, Token[] tokens, Token[][] arguments) {
			this.parent = parent;
			this.macro = macro;
			this.tokens = tokens;
			this.arguments = arguments;
		}

		Token next() {
			while (true) {
				if (argument != null) {
					if (nextInArgument < argument.length) return argument[nextInArgument++];
					argument = null;
				}
				if (next == tokens.length) return null;
				Token token = tokens[next++];
				if (token.type != Token.PARAMETER) return token;
				argument = arguments[token.parameter];
				nextInArgument = 0;
			}
		}
	}

	// Kinds of characters outside comments and quotes.
	private static final byte PLAIN = 0, LETTER = 1, DIGIT = 2, SPECIAL = 3, ODD = 4;
	private static final byte[] KIND = new byte[128];

	static {
		for (int c = 0; c < 128; c++) {
			KIND[c] = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_' || c == '$' ? LETTER
				: c >= '0' && c <= '9' ? DIGIT
				: c == '/' || c == '"' || c == '\'' || c == '.' || c == '#' || c == '\\' || c == '&' || c == '|' ? SPECIAL
				: c == '\t' || c >= ' ' && c < 127 ? PLAIN : ODD;
		}
	}

	private static byte kind(char c) {
		return c < 128 ? KIND[c] : ODD;
	}

	private static boolean isWord(char c) {
		return c < 128 && (KIND[c] == LETTER || KIND[c] == DIGIT);
	}

	/** jcpp also ends a line at these. */
	private static boolean isOtherBreak(char c) {
		return c < ' ' ? c == '\r' || c == '\f' || c == 0x0b : c == 0x85 || c == 0x2028 || c == 0x2029;
	}

	/** One file. */
	private static final class Run {
		final StringBuilder out;
		/** The #version and #extension lines. */
		final StringBuilder top = new StringBuilder();
		boolean shader;
		/** Pairs: a place in {@link #out}, and the line of the file that was reached there. Null unless they are asked for. */
		it.unimi.dsi.fastutil.ints.IntArrayList marks;

		private final List<String> lines;
		private final boolean lastLineEnds;
		private final MacroTable macros;
		private final Map<String, Macro> definitions;
		private int nextLine;

		// The current line: continued lines are joined, and their line breaks counted in `breaks`.
		private char[] line = new char[256];
		private int length;
		private int breaks;
		private int at;
		/** Only blanks and comments so far on this line. */
		private boolean lineStart;
		private boolean end;
		/** The line as a String if it is a single one. */
		private String whole;

		private Source source;
		private Token returned;
		private boolean inDirective;
		private Token returnedInCondition;

		// The #if blocks around this place: is the block around it active, is this branch active, was there an #else.
		private static final byte AROUND = 1, BRANCH = 2, ELSE = 4;
		private byte[] blocks = new byte[16];
		private int depth;

		Run(List<String> lines, boolean lastLineEnds, MacroTable macros, Map<String, Macro> definitions, StringBuilder out) {
			this.lines = lines;
			this.lastLineEnds = lastLineEnds;
			this.macros = macros;
			this.definitions = definitions;
			this.out = out;
			blocks[0] = AROUND | BRANCH;
		}

		private boolean active() {
			return (blocks[depth] & (AROUND | BRANCH)) == (AROUND | BRANCH);
		}

		void all() {
			load();
			while (!end) {
				if (active()) activeText();
				else inactiveText();
			}
		}

		// ---- lines ---------------------------------------------------------------------------------------------------

		/** Makes the next line the current one. */
		void load() {
			at = 0;
			length = 0;
			breaks = 0;
			lineStart = true;
			whole = null;
			if (nextLine == lines.size()) {
				end = true;
				return;
			}
			mark(nextLine);
			while (true) {
				String text = clean(lines.get(nextLine++));
				boolean ends = nextLine < lines.size() || lastLineEnds;
				int n = text.length();
				if (length + n > line.length) line = java.util.Arrays.copyOf(line, Math.max(length + n, line.length * 2));
				text.getChars(0, n, line, length);
				length += n;
				if (n > 0 && ends && text.charAt(n - 1) == '\\') {
					length--;
					breaks++;
					if (nextLine < lines.size()) continue;
				} else {
					if (breaks == 0) whole = text;
					if (ends) breaks++;
				}
				return;
			}
		}

		private void mark(int number) {
			if (marks != null && !(marks.size() > 0 && marks.getInt(marks.size() - 2) == out.length())) {
				marks.add(out.length());
				marks.add(number);
			}
		}

		private String clean(String text) {
			if (shader) {
				for (int i = text.indexOf('#'); i >= 0; i = text.indexOf('#', i + 1)) {
					if (text.startsWith("version", i + 1) || text.startsWith("extension", i + 1) || text.startsWith(MARKER_START, i)) {
						if (text.contains(MARKER_START)) throw new Unsupported("Iris's own marker");
						text = text.replace("#version", VERSION_MARKER).replace("#extension", EXTENSION_MARKER);
						break;
					}
				}
				if (text.indexOf('\0') >= 0) text = text.replace("\0", "");
			}
			return text;
		}

		private void endLine() {
			for (int i = 0; i < breaks; i++) out.append('\n');
			load();
		}

		/** The end of a directive's line. */
		private void endDirective() {
			if (at != length) throw new Unsupported("text after a directive");
			if (breaks == 0) throw new Unsupported("a directive without a line break");
			endLine();
		}

		/** The line break and the empty lines after it count as one, and are lost. */
		private void loseLineBreaks() {
			if (marks != null && marks.size() > 0 && marks.getInt(marks.size() - 2) == out.length()) marks.size(marks.size() - 2);
			if (breaks == 0) throw new Unsupported("a directive without a line break");
			do {
				load();
			} while (!end && length == 0);
		}

		// ---- text ----------------------------------------------------------------------------------------------------

		/** Copies until a directive, or the end. */
		private void activeText() {
			int copied = at;
			while (true) {
				if (at == length) {
					if (copied == 0 && whole != null) out.append(whole);
					else out.append(line, copied, length - copied);
					endLine();
					copied = 0;
					if (end) return;
					continue;
				}
				char c = line[at];
				switch (kind(c)) {
					case PLAIN -> {
						if (c != ' ' && c != '\t') {
							lineStart = false;
							if (c == '<' || c == '%' || c == ':') refuseDigraph(c, at + 1 < length ? line[at + 1] : 0);
						}
						at++;
					}
					case LETTER -> {
						lineStart = false;
						int start = at;
						int hash = 0;
						do {
							hash = 31 * hash + line[at++];
						} while (at < length && isWord(line[at]));
						Macro macro = macros.get(line, start, at, hash);
						if (macro != null) {
							out.append(line, copied, start - copied);
							expand(macro);
							copied = at;
							if (end) return;
						}
					}
					case DIGIT -> {
						lineStart = false;
						number();
					}
					case SPECIAL -> {
						char next = at + 1 < length ? line[at + 1] : 0;
						if (c == '/' && next == '*') {
							out.append(line, copied, at - copied);
							blockComment(out, true);
							copied = at;
						} else if (c == '/' && next == '/') {
							lineComment();
						} else if (c == '#' && lineStart) {
							out.append(line, copied, at - copied);
							directive();
							return;
						} else {
							lineStart = false;
							special(c, next);
						}
					}
					default -> throw new Unsupported("character " + (int) c);
				}
			}
		}

		/** Only the blanks at the start of a line, and its line breaks, are left of inactive text. */
		private void inactiveText() {
			if (at == 0 && breaks > 0) skipPlainLines();
			while (!end) {
				if (at == length) {
					endLine();
					return;
				}
				char c = line[at];
				if (c == ' ' || c == '\t') {
					out.append(c);
					at++;
				} else if (c == '/' && at + 1 < length && line[at + 1] == '*') {
					blockComment(out, false);
				} else if (c == '#') {
					directive();
					return;
				} else {
					if (c < ' ' || c >= 127 && Character.isWhitespace(c)) throw new Unsupported("character " + (int) c);
					rest(null);
					if (breaks == 0) out.append('\n'); // jcpp ends a skipped last line
					endLine();
					return;
				}
			}
		}

		/** The current line and those after it, as long as they are one plain line each: without copying them first. */
		private void skipPlainLines() {
			String text = whole;
			if (text == null) return; // joined from several
			while (true) {
				int blanks = 0;
				int n = text.length();
				while (blanks < n && (text.charAt(blanks) == ' ' || text.charAt(blanks) == '\t')) blanks++;
				if (blanks < n) {
					char c = text.charAt(blanks);
					if (c == '#' || c <= ' ' || c >= 127 || text.charAt(n - 1) == '\\' || !plain(text)) break;
				}
				if (nextLine == lines.size() && !lastLineEnds) break;
				mark(nextLine - 1);
				out.append(text, 0, blanks).append('\n');
				if (nextLine == lines.size()) {
					load();
					return;
				}
				text = lines.get(nextLine++);
			}
			nextLine--;
			load();
		}

		private static boolean plain(String text) {
			return !text.contains("/*") && text.indexOf('\0') < 0 && text.indexOf('\r') < 0 && text.indexOf('\f') < 0
				&& text.indexOf(0x0b) < 0 && text.indexOf(0x85) < 0 && text.indexOf(0x2028) < 0 && text.indexOf(0x2029) < 0;
		}

		/** Moves over a number, with everything jcpp takes for a part of one. */
		private void number() {
			if (line[at] == '0' && at + 1 < length && (line[at + 1] == 'x' || line[at + 1] == 'X')) {
				at += 2;
				while (at < length && Character.digit(line[at], 16) >= 0) at++;
				if (at < length && line[at] == '.') {
					at++;
					while (at < length && Character.digit(line[at], 16) >= 0) at++;
				}
				exponent('p', 'P');
			} else {
				digits();
				if (at < length && line[at] == '.') {
					at++;
					digits();
				}
				exponent('e', 'E');
			}
			while (at < length && isWord(line[at]) && line[at] != '$') at++; // a suffix, or a mistake
			if (at < length && line[at] >= 127) throw new Unsupported("character " + (int) line[at]);
		}

		private void digits() {
			while (at < length && line[at] >= '0' && line[at] <= '9') at++;
		}

		private void exponent(char lower, char upper) {
			if (at < length && (line[at] == lower || line[at] == upper)) {
				at++;
				if (at < length && (line[at] == '+' || line[at] == '-')) at++;
				digits();
			}
		}

		/** Moves over a sign that is more than one character, or that jcpp refuses. */
		private void special(char c, char next) {
			switch (c) {
				case '.' -> {
					if (next >= '0' && next <= '9') number();
					else at += next != '.' ? 1 : at + 2 < length && line[at + 2] == '.' ? 3 : 2;
				}
				case '"', '\'' -> quoted(c);
				case '/' -> at += next == '=' ? 2 : 1;
				case '&', '|' -> {
					if (next == c && at + 2 < length && line[at + 2] == '=') throw new Unsupported("" + c + c + "=");
					at += next == c || next == '=' ? 2 : 1;
				}
				default -> throw new Unsupported("" + c); // # and \
			}
		}

		/** jcpp writes C's other spellings of brackets, such as {@code <:}, as the brackets. */
		private static void refuseDigraph(char c, char next) {
			if (c == '<' && (next == ':' || next == '%') || c == '%' && (next == '>' || next == ':') || c == ':' && next == '>') {
				throw new Unsupported("" + c + next);
			}
		}

		/** Up to the closing quote, or the end of the line. */
		private void quoted(char quote) {
			at++;
			while (at < length) {
				char c = line[at++];
				if (c == quote) return;
				if (c == '\\' || isOtherBreak(c)) throw new Unsupported("a backslash in quotes");
			}
		}

		private void lineComment() {
			for (; at < length; at++) {
				if (isOtherBreak(line[at])) throw new Unsupported("character " + (int) line[at]);
			}
		}

		/** @param to gets the comment ({@code all}) or only its line breaks; may be null */
		private void blockComment(StringBuilder to, boolean all) {
			boolean atStart = lineStart;
			int start = at;
			at += 2;
			while (true) {
				for (; at < length; at++) {
					char c = line[at];
					if (c == '/' && line[at - 1] == '*' && at - 1 >= start + (start >= 0 ? 2 : 0)) {
						at++;
						if (to != null && all) to.append(line, Math.max(start, 0), at - Math.max(start, 0));
						lineStart = atStart;
						return;
					}
					if (isOtherBreak(c)) throw new Unsupported("character " + (int) c);
				}
				if (to != null) {
					if (all) to.append(line, Math.max(start, 0), length - Math.max(start, 0));
					for (int i = 0; i < breaks; i++) to.append('\n');
				}
				load();
				if (end) throw new Unsupported("a comment that does not end");
				start = -1;
				if (length > 0 && line[0] == '/') at = 1; // line[at - 1] is not from this comment's last line
			}
		}

		/** Moves to the end of the line; a comment can move that to a later line. */
		private void rest(StringBuilder to) {
			int copied = at;
			while (at < length) {
				char c = line[at];
				char next = at + 1 < length ? line[at + 1] : 0;
				if (c == '"' || c == '\'') {
					quoted(c);
				} else if (c == '/' && next == '/') {
					lineComment();
				} else if (c == '/' && next == '*') {
					if (to != null) to.append(line, copied, at - copied);
					blockComment(to, true);
					copied = at;
				} else if (isOtherBreak(c)) {
					throw new Unsupported("character " + (int) c);
				} else {
					at += c == '/' && next == '=' ? 2 : 1;
				}
			}
			if (to != null) to.append(line, copied, length - copied);
		}

		// ---- tokens --------------------------------------------------------------------------------------------------

		/** The next token of the file itself. @param keepBlanks give blanks and comments with their text */
		Token text(boolean keepBlanks) {
			if (at == length) {
				if (breaks == 0) return Token.AT_END;
				if (inDirective) return Token.AT_NEWLINE; // the directive ends its line itself
				load();
				return Token.AT_NEWLINE;
			}
			int start = at;
			char c = line[at];
			char next = at + 1 < length ? line[at + 1] : 0;
			if (c == ' ' || c == '\t') {
				do {
					at++;
				} while (at < length && (line[at] == ' ' || line[at] == '\t'));
				return keepBlanks ? new Token(Token.BLANK, new String(line, start, at - start)) : Token.SPACE;
			}
			if (c == '/' && next == '*') {
				StringBuilder comment = keepBlanks ? new StringBuilder() : null;
				blockComment(comment, true);
				return keepBlanks ? new Token(Token.BLANK, comment.toString()) : Token.SPACE;
			}
			if (c == '/' && next == '/') {
				lineComment();
				return keepBlanks ? new Token(Token.BLANK, new String(line, start, at - start)) : Token.SPACE;
			}
			if (c == '#') {
				at++;
				return Token.A_HASH;
			}
			lineStart = false;
			switch (kind(c)) {
				case LETTER -> {
					do {
						at++;
					} while (at < length && isWord(line[at]));
					return new Token(Token.NAME, new String(line, start, at - start));
				}
				case DIGIT -> {
					number();
					return new Token(Token.NUMBER, new String(line, start, at - start));
				}
				case SPECIAL -> {
					special(c, next);
					if (at == start + 1) return Token.sign(c);
					int type = c == '"' || c == '\'' ? Token.QUOTED : c == '.' && next != '.' ? Token.NUMBER : Token.SIGN;
					return new Token(type, new String(line, start, at - start));
				}
				case PLAIN -> {
					refuseDigraph(c, next);
					at++;
					if (next == c && (c == '+' || c == '-') || c == '-' && next == '>') {
						at++;
						return new Token(Token.SIGN, new String(line, start, 2));
					}
					if (next == '=' && "!*+-%<=>^".indexOf(c) >= 0 || next == c && (c == '<' || c == '>')) {
						at++;
						if (next != '=' && at < length && line[at] == '=') at++; // <<= and >>=
						return new Token(Token.SIGN, new String(line, start, at - start));
					}
					return Token.sign(c);
				}
				default -> throw new Unsupported("character " + (int) c);
			}
		}

		/** The next token: of the innermost expansion, or of the file. */
		private Token next() {
			if (returned != null) {
				Token token = returned;
				returned = null;
				return token;
			}
			while (source != null) {
				Token token = source.next();
				if (token != null) return token;
				if (source.macro == null) return Token.AT_END; // an argument ends where it ends
				source = source.parent;
			}
			return text(false);
		}

		private Token nextNotBlank() {
			Token token;
			do {
				token = next();
			} while (token.type == Token.BLANK);
			return token;
		}

		private boolean expanding(Macro macro) {
			for (Source s = source; s != null; s = s.parent) {
				if (s.macro == macro) return true;
			}
			return false;
		}

		// ---- macros --------------------------------------------------------------------------------------------------

		/** Writes what {@code macro} stands for, its name having just been read from the file. */
		private void expand(Macro macro) {
			if (!begin(macro)) out.append(macro.name);
			while (true) {
				Token token;
				if (returned != null) {
					token = returned;
					returned = null;
				} else if (source != null) {
					token = source.next();
					if (token == null) {
						source = source.parent;
						continue;
					}
				} else {
					return;
				}
				if (token.type == Token.NAME) {
					Macro inner = macros.get(token.text);
					if (inner != null && !expanding(inner) && begin(inner)) continue;
				}
				out.append(token.text);
			}
		}

		/** Reads the arguments and makes the expansion the source. @return false if this is not a use of the macro */
		private boolean begin(Macro macro) {
			if (macro.body == PLACE) throw new Unsupported(macro.name);
			Token[][] arguments = null;
			if (macro.takesArguments()) {
				while (true) {
					if (returned == null && source == null) {
						// The file: a token that is not a bracket stays in it.
						int start = at;
						boolean atStart = lineStart;
						Token token = text(false);
						if (token.is('(')) break;
						if (token.type == Token.BLANK || token.type == Token.NEWLINE && !inDirective) continue;
						if (token.type == Token.NEWLINE) throw new Unsupported("a macro without arguments in a directive");
						at = start;
						lineStart = atStart;
						return false;
					}
					Token token = next();
					if (token.is('(')) break;
					if (token.type != Token.BLANK && token.type != Token.NEWLINE) {
						if (source == null && token.type != Token.END) {
							giveBackToFile(token);
						} else {
							returned = token;
						}
						return false;
					}
				}
				arguments = arguments(macro);
			}
			source = new Source(source, macro, macro.body, arguments);
			return true;
		}

		/** {@link #next} left the last expansion and read this token from the file. */
		private void giveBackToFile(Token token) {
			if (token.type == Token.NEWLINE) throw new IllegalStateException();
			at -= token.text.length();
			// Before this token there were only blanks if the line starts with it.
			int i = at;
			while (i > 0 && (line[i - 1] == ' ' || line[i - 1] == '\t')) i--;
			lineStart = i == 0;
			if (token.type == Token.HASH && !lineStart) throw new Unsupported("#");
		}

		private Token[][] arguments(Macro macro) {
			Token token = nextNotBlank();
			if (token.is(')') && macro.parameters == 0) return null;
			List<Token[]> arguments = new ArrayList<>(macro.parameters);
			ArrayList<Token> argument = new ArrayList<>();
			int brackets = 0;
			boolean space = false;
			for (; ; token = next()) {
				switch (token.type) {
					case Token.BLANK -> {
						space = true;
						continue;
					}
					case Token.NEWLINE -> {
						if (inDirective) throw new Unsupported("macro arguments over several lines in a directive");
						space = true;
						continue;
					}
					case Token.END -> throw new Unsupported("macro arguments that do not end");
					case Token.HASH -> throw new Unsupported("a # in macro arguments");
				}
				if (token.is('(')) {
					brackets++;
				} else if (token.is(')')) {
					if (brackets-- == 0) {
						arguments.add(argument.toArray(new Token[0]));
						break;
					}
				} else if (token.is(',')) {
					if (brackets == 0) {
						arguments.add(argument.toArray(new Token[0]));
						argument.clear();
						space = false;
						continue;
					}
				} else if (space && !argument.isEmpty()) {
					argument.add(Token.SPACE);
				}
				argument.add(token);
				space = false;
			}
			if (arguments.size() != macro.parameters) throw new Unsupported("the wrong number of macro arguments");
			Token[][] expanded = new Token[arguments.size()][];
			for (int i = 0; i < expanded.length; i++) expanded[i] = expandArgument(arguments.get(i));
			return expanded;
		}

		private Token[] expandArgument(Token[] argument) {
			boolean names = false;
			for (Token token : argument) names |= token.type == Token.NAME && macros.get(token.text) != null;
			if (!names) return argument;
			source = new Source(source, null, argument, null);
			List<Token> expanded = new ArrayList<>();
			boolean space = false;
			for (Token token = nextExpanded(); token.type != Token.END; token = nextExpanded()) {
				if (token.type == Token.BLANK) {
					space = true;
					continue;
				}
				if (space && !expanded.isEmpty()) expanded.add(Token.SPACE);
				expanded.add(token);
				space = false;
			}
			source = source.parent;
			return expanded.toArray(new Token[0]);
		}

		private Token nextExpanded() {
			while (true) {
				Token token = next();
				if (token.type != Token.NAME) return token;
				Macro macro = macros.get(token.text);
				if (macro == null || expanding(macro) || !begin(macro)) return token;
			}
		}

		// ---- directives ----------------------------------------------------------------------------------------------

		private void directive() {
			at++;
			lineStart = false;
			inDirective = true;
			skipBlanks();
			if (at == length) {
				inDirective = false;
				loseLineBreaks();
				return;
			}
			int start = at;
			while (at < length && isWord(line[at])) at++;
			String name = name(start);
			boolean active = active();
			switch (name) {
				case "define" -> {
					if (active) define();
					else rest(null);
				}
				case "undef" -> {
					if (active) {
						int from = readName();
						macros.remove(line, from, at);
						skipBlanks();
					} else {
						rest(null);
					}
				}
				case "ifdef", "ifndef" -> {
					push();
					if (active) {
						int from = readName();
						boolean defined = macros.get(line, from, at, MacroTable.hash(line, from, at)) != null;
						setBranch(defined == name.equals("ifdef"));
						skipBlanks();
					} else {
						rest(null);
					}
				}
				case "if" -> {
					push();
					if (active) setBranch(condition());
					else rest(null);
				}
				case "elif" -> {
					int block = block();
					if ((block & AROUND) == 0) {
						rest(null);
					} else if ((block & BRANCH) != 0) {
						blocks[depth] = 0; // this and every later branch of the block
						rest(null);
					} else {
						setBranch(condition());
					}
				}
				case "else" -> {
					blocks[depth] = (byte) (block() ^ BRANCH | ELSE);
					rest(null);
				}
				case "endif" -> {
					if (depth == 0) throw new Unsupported("#endif without #if");
					depth--;
					rest(null);
				}
				case "line" -> rest(null);
				case "warning" -> {
					if (active) {
						moveToTop();
						return;
					}
					rest(null);
				}
				case "error", "include", "include_next", "pragma" -> {
					if (active) throw new Unsupported("#" + name);
					rest(null);
				}
				default -> throw new Unsupported("#" + name);
			}
			inDirective = false;
			endDirective();
		}

		private String name(int start) {
			// The common ones without making a String.
			int n = at - start;
			for (String known : NAMES) {
				if (known.length() == n) {
					int i = 0;
					while (i < n && known.charAt(i) == line[start + i]) i++;
					if (i == n) return known;
				}
			}
			throw new Unsupported("#" + new String(line, start, n));
		}

		private static final String[] NAMES = {"endif", "ifdef", "if", "define", "else", "elif", "ifndef", "undef", "warning", "error",
			"include", "line", "pragma", "include_next"};

		private void skipBlanks() {
			while (at < length) {
				char c = line[at];
				char next = at + 1 < length ? line[at + 1] : 0;
				if (c == ' ' || c == '\t') at++;
				else if (c == '/' && next == '*') blockComment(null, false);
				else if (c == '/' && next == '/') lineComment();
				else return;
			}
		}

		/** @return where the name starts; it ends at {@link #at} */
		private int readName() {
			skipBlanks();
			int start = at;
			if (at == length || kind(line[at]) != LETTER) throw new Unsupported("a directive without a name");
			while (at < length && isWord(line[at])) at++;
			if (at < length && line[at] >= 127) throw new Unsupported("character " + (int) line[at]);
			return start;
		}

		private void push() {
			byte block = (byte) (active() ? AROUND | BRANCH : BRANCH);
			if (++depth == blocks.length) blocks = java.util.Arrays.copyOf(blocks, depth * 2);
			blocks[depth] = block;
		}

		/** The block of an #elif or #else. */
		private int block() {
			if (depth == 0) throw new Unsupported("#else without #if");
			if ((blocks[depth] & ELSE) != 0) throw new Unsupported("a branch after #else");
			return blocks[depth];
		}

		private void setBranch(boolean active) {
			blocks[depth] = (byte) (active ? blocks[depth] | BRANCH : blocks[depth] & ~BRANCH);
		}

		/** #version and #extension, which {@link #clean} turned into #warning. */
		private void moveToTop() {
			skipBlanks();
			StringBuilder message = new StringBuilder("#warning ");
			rest(message);
			String text = message.toString();
			if (!shader || !text.startsWith(MARKER_START)) throw new Unsupported("#warning");
			if (text.startsWith(VERSION_MARKER)) text = text.replace(VERSION_MARKER, "#version ");
			else text = text.replace(EXTENSION_MARKER, "#extension ");
			top.append(text).append('\n');
			inDirective = false;
			loseLineBreaks();
		}

		private void define() {
			String key = definitions != null && whole != null && !whole.contains("/*") ? whole : null;
			if (key != null) {
				Macro known = definitions.get(key);
				if (known != null) {
					macros.put(known);
					at = length;
					return;
				}
			}
			int start = readName();
			String name = new String(line, start, at - start);
			if (name.equals("defined")) throw new Unsupported("a macro named 'defined'");
			List<String> parameters = null;
			if (at < length && line[at] == '(') {
				at++;
				parameters = parameters();
			}
			List<Token> body = new ArrayList<>();
			boolean space = false;
			skipBlanks();
			for (Token token = text(false); token.type != Token.NEWLINE; token = text(false)) {
				if (token.type == Token.END) throw new Unsupported("a directive without a line break");
				if (token.type == Token.HASH) throw new Unsupported("a # in a macro");
				if (token.type == Token.BLANK) {
					space = true;
					continue;
				}
				if (space) body.add(Token.SPACE);
				space = false;
				int parameter = token.type == Token.NAME && parameters != null ? parameters.indexOf(token.text) : -1;
				body.add(parameter < 0 ? token : new Token(Token.PARAMETER, token.text, parameter));
			}
			Macro macro = new Macro(name, parameters == null ? -1 : parameters.size(), body.toArray(new Token[0]));
			macros.put(macro);
			if (key != null) definitions.put(key, macro);
		}

		private List<String> parameters() {
			List<String> names = new ArrayList<>();
			skipBlanks();
			if (at < length && line[at] == ')') {
				at++;
				return names;
			}
			while (true) {
				int start = readName(); // not a name: "..." or a mistake
				names.add(new String(line, start, at - start));
				skipBlanks();
				if (at == length || line[at] != ',' && line[at] != ')') throw new Unsupported("macro parameters");
				if (line[at++] == ')') return names;
			}
		}

		// ---- conditions ----------------------------------------------------------------------------------------------

		private boolean condition() {
			returnedInCondition = null;
			boolean result = value(0) != 0;
			if (inCondition().type != Token.NEWLINE || source != null || returned != null) throw new Unsupported("text after a condition");
			return result;
		}

		private static final Token ZERO = new Token(Token.NUMBER, "0"), ONE = new Token(Token.NUMBER, "1");

		private Token inCondition() {
			if (returnedInCondition != null) {
				Token token = returnedInCondition;
				returnedInCondition = null;
				return token;
			}
			Token token;
			do {
				token = nextExpanded();
			} while (token.type == Token.BLANK);
			if (token.type != Token.NAME || !token.text.equals("defined")) return token;
			Token name = nextNotBlank();
			boolean bracket = name.is('(');
			if (bracket) name = nextNotBlank();
			if (name.type != Token.NAME) throw new Unsupported("defined without a name");
			if (bracket && !nextNotBlank().is(')')) throw new Unsupported("defined without a closing bracket");
			return macros.get(name.text) == null ? ZERO : ONE;
		}

		private static int priority(String sign) {
			return switch (sign) {
				case "*", "/", "%" -> 11;
				case "+", "-" -> 10;
				case "<<", ">>" -> 9;
				case "<", ">", "<=", ">=" -> 8;
				case "==", "!=" -> 7;
				case "&" -> 6;
				case "^" -> 5;
				case "|" -> 4;
				case "&&" -> 3;
				case "||" -> 2;
				case "?" -> 1;
				default -> 0;
			};
		}

		private long value(int priority) {
			Token token = inCondition();
			long left;
			if (token.type == Token.NUMBER) left = integer(token.text);
			else if (token.type == Token.NAME) left = 0;
			else if (token.is('!')) left = value(11) == 0 ? 1 : 0;
			else if (token.is('-')) left = -value(11);
			else if (token.is('~')) left = ~value(11);
			else if (token.is('(')) {
				left = value(0);
				if (!inCondition().is(')')) throw new Unsupported("a condition without a closing bracket");
			} else if (token.type == Token.NEWLINE || token.is(')')) {
				// A macro without a value, as in "#if MC_OS_WINDOWS": jcpp reports it and takes 0. Solas has one in each file.
				returnedInCondition = token;
				return 0;
			} else throw new Unsupported("a condition with " + token.text);

			while (true) {
				Token sign = inCondition();
				int own = sign.type == Token.SIGN ? priority(sign.text) : 0;
				if (own == 0 || priority >= own) {
					returnedInCondition = sign;
					return left;
				}
				long right = value(own);
				left = switch (sign.text) {
					case "*" -> left * right;
					case "/", "%" -> {
						if (right == 0) throw new Unsupported("a division by zero");
						yield sign.text.equals("/") ? left / right : left % right;
					}
					case "+" -> left + right;
					case "-" -> left - right;
					case "<<" -> left << (int) right;
					case ">>" -> left >> (int) right;
					case "<" -> left < right ? 1 : 0;
					case ">" -> left > right ? 1 : 0;
					case "<=" -> left <= right ? 1 : 0;
					case ">=" -> left >= right ? 1 : 0;
					case "==" -> left == right ? 1 : 0;
					case "!=" -> left != right ? 1 : 0;
					case "&" -> left & right;
					case "^" -> left ^ right;
					case "|" -> left | right;
					case "&&" -> left != 0 && right != 0 ? 1 : 0;
					case "||" -> left != 0 || right != 0 ? 1 : 0;
					case "?" -> {
						if (!inCondition().is(':')) throw new Unsupported("a condition with ? and no :");
						long otherwise = value(0);
						yield left != 0 ? right : otherwise;
					}
					default -> throw new IllegalStateException(sign.text);
				};
			}
		}

		/** The whole part of a number, as jcpp takes it in a condition. */
		private static long integer(String text) {
			int n = text.length();
			boolean hex = n > 2 && (text.charAt(1) == 'x' || text.charAt(1) == 'X');
			int i = hex ? 2 : 0;
			while (i < n && Character.digit(text.charAt(i), hex ? 16 : 10) >= 0) i++;
			int whole = i;
			boolean fraction = !hex && i < n && text.charAt(i) == '.';
			if (fraction) {
				i++;
				while (i < n && text.charAt(i) >= '0' && text.charAt(i) <= '9') i++;
			}
			if (i < n && "uUlLfF".indexOf(text.charAt(i)) >= 0) i++;
			if (i < n) throw new Unsupported("the number " + text);
			if (whole == 0) return 0;
			boolean octal = !hex && !fraction && text.charAt(0) == '0';
			try {
				return Long.parseLong(text.substring(hex ? 2 : 0, whole), hex ? 16 : octal ? 8 : 10);
			} catch (NumberFormatException e) {
				throw new Unsupported("the number " + text);
			}
		}
	}
}
