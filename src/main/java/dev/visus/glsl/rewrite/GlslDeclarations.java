package dev.visus.glsl.rewrite;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What a preprocessed GLSL text declares outside functions, in order: the index the rewriter will work on. Each entry
 * points at its tokens, so a rewrite can replace exactly those. Written from the GLSL 4.60 grammar (chapter 9).
 */
public final class GlslDeclarations {
	public enum Kind {
		/** One name of a declaration: a uniform, an input, an output, a constant or a global. */
		VARIABLE,
		/** A type without a name after it, nearly always {@code struct S {...};}. */
		TYPE,
		/** An interface block: {@code uniform Block {...} name;}. */
		BLOCK,
		FUNCTION,
		PROTOTYPE,
		/** {@code layout(...) in;} */
		DEFAULTS,
		/** {@code invariant gl_Position;} */
		REQUALIFIED,
		PRECISION,
		/** A line with a # */
		DIRECTIVE,
		/** A lone semicolon. */
		EMPTY
	}

	/**
	 * Every number is the index of a token; a part is empty if both its numbers are the same.
	 *
	 * @param start      the first token; the same for all names of one declaration
	 * @param type       the first token of the type, after the qualifiers; for a block, its name
	 * @param typeEnd    the token after the type, including its own array brackets
	 * @param name       the name, or -1; for a block, the name of its instance
	 * @param afterName  the token after the name: array brackets, or a function's parameter list
	 * @param afterArray the token after those
	 * @param end        the token after the whole declaration
	 */
	public record Declaration(Kind kind, int start, int type, int typeEnd, int name, int afterName, int afterArray, int end) {
	}

	/** The text is not GLSL this reads. */
	public static final class Unreadable extends RuntimeException {
		Unreadable(String what) {
			super(what, null, false, false);
		}
	}

	private static final Set<String> QUALIFIERS = Set.of("const", "in", "out", "inout", "uniform", "buffer", "shared", "attribute", "varying",
		"centroid", "patch", "sample", "flat", "smooth", "noperspective", "highp", "mediump", "lowp", "invariant", "precise", "coherent",
		"volatile", "restrict", "readonly", "writeonly", "subroutine", "layout");

	private final GlslTokens tokens;
	private final List<Declaration> found = new ArrayList<>();
	private int at;

	private GlslDeclarations(GlslTokens tokens) {
		this.tokens = tokens;
	}

	/** @throws Unreadable if the text does not follow the grammar outside functions */
	public static List<Declaration> of(GlslTokens tokens) {
		GlslDeclarations reader = new GlslDeclarations(tokens);
		while (reader.at < tokens.count()) reader.declaration();
		return reader.found;
	}

	private void add(Kind kind, int start, int type, int typeEnd, int name, int afterName, int afterArray) {
		found.add(new Declaration(kind, start, type, typeEnd, name, afterName, afterArray, at));
	}

	private void declaration() {
		int start = at;
		if (tokens.type(at) == GlslTokens.DIRECTIVE) {
			at++;
			add(Kind.DIRECTIVE, start, at, at, -1, at, at);
			return;
		}
		if (tokens.is(at, ';')) {
			at++;
			add(Kind.EMPTY, start, at, at, -1, at, at);
			return;
		}
		if (tokens.is(at, "precision")) {
			at += 3;
			expect(';');
			add(Kind.PRECISION, start, start + 2, start + 3, -1, start + 3, start + 3);
			return;
		}

		while (tokens.type(at) == GlslTokens.NAME && QUALIFIERS.contains(tokens.get(at))) {
			boolean brackets = tokens.is(at, "layout") || tokens.is(at, "subroutine");
			at++;
			if (brackets && tokens.is(at, '(')) skipBrackets();
		}
		int type = at;
		if (type > start && tokens.is(at, ';')) {
			at++;
			add(Kind.DEFAULTS, start, type, type, -1, type, type);
			return;
		}
		if (tokens.type(at) != GlslTokens.NAME) throw unreadable();
		boolean struct = tokens.is(at, "struct");
		at++;
		if (struct) {
			if (tokens.type(at) == GlslTokens.NAME) at++;
			if (!tokens.is(at, '{')) throw unreadable();
			skipBrackets();
		} else if (type > start && tokens.is(at, '{')) {
			block(start, type);
			return;
		} else if (type > start && (tokens.is(at, ';') || tokens.is(at, ','))) {
			requalified(start, type);
			return;
		}
		arrays();
		int typeEnd = at;
		if (tokens.is(at, ';')) {
			at++;
			add(Kind.TYPE, start, type, typeEnd, -1, typeEnd, typeEnd);
			return;
		}
		int name = name();
		if (tokens.is(at, '(')) {
			function(start, type, typeEnd, name);
			return;
		}
		int first = found.size();
		while (true) {
			int afterName = at;
			arrays();
			int afterArray = at;
			if (tokens.is(at, '=')) skipValue();
			add(Kind.VARIABLE, start, type, typeEnd, name, afterName, afterArray);
			if (tokens.is(at, ';')) break;
			expect(',');
			name = name();
		}
		at++;
		endsHere(first);
	}

	/** The names of one declaration all end where it ends. */
	private void endsHere(int first) {
		for (int i = first; i < found.size(); i++) {
			Declaration d = found.get(i);
			found.set(i, new Declaration(d.kind, d.start, d.type, d.typeEnd, d.name, d.afterName, d.afterArray, at));
		}
	}

	private void block(int start, int type) {
		skipBrackets();
		int typeEnd = at;
		int name = tokens.type(at) == GlslTokens.NAME ? at++ : -1;
		int afterName = at;
		if (name >= 0) arrays();
		int afterArray = at;
		expect(';');
		add(Kind.BLOCK, start, type, typeEnd, name, afterName, afterArray);
	}

	private void requalified(int start, int type) {
		int first = found.size();
		int name = type;
		while (true) {
			add(Kind.REQUALIFIED, start, type, type, name, at, at);
			if (tokens.is(at, ';')) break;
			expect(',');
			name = name();
		}
		at++;
		endsHere(first);
	}

	private void function(int start, int type, int typeEnd, int name) {
		int parameters = at;
		skipBrackets();
		int afterParameters = at;
		boolean body = tokens.is(at, '{');
		if (body) skipBrackets();
		else expect(';');
		add(body ? Kind.FUNCTION : Kind.PROTOTYPE, start, type, typeEnd, name, parameters, afterParameters);
	}

	private int name() {
		if (tokens.type(at) != GlslTokens.NAME) throw unreadable();
		return at++;
	}

	private void arrays() {
		while (tokens.is(at, '[')) skipBrackets();
	}

	/** To the comma or semicolon after an initial value. */
	private void skipValue() {
		at++;
		while (!tokens.is(at, ',') && !tokens.is(at, ';')) {
			if (at >= tokens.count()) throw unreadable();
			if (tokens.is(at, '(') || tokens.is(at, '[') || tokens.is(at, '{')) skipBrackets();
			else at++;
		}
	}

	private void skipBrackets() {
		int after = tokens.afterBracket(at);
		if (after < 0) throw unreadable();
		at = after;
	}

	private void expect(char sign) {
		if (!tokens.is(at, sign)) throw unreadable();
		at++;
	}

	private Unreadable unreadable() {
		int from = Math.max(0, at - 8);
		return new Unreadable("token " + at + ", after: " + tokens.join(Math.min(from, tokens.count()), Math.min(at + 1, tokens.count())));
	}
}
