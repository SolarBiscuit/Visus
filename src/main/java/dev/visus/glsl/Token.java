package dev.visus.glsl;

/** One piece of source text. Used only where a macro or an {@code #if} needs one; plain text is copied as it is. */
final class Token {
	static final int END = 0;
	static final int NEWLINE = 1;
	/** Blanks and comments. */
	static final int BLANK = 2;
	static final int NAME = 3;
	static final int NUMBER = 4;
	/** An operator or a bracket. */
	static final int SIGN = 5;
	/** Text in quotes. */
	static final int QUOTED = 6;
	/** A {@code #}, at the start of a line or not. */
	static final int HASH = 7;
	/** In a macro's body: its parameter number {@link #parameter}. */
	static final int PARAMETER = 8;

	static final Token SPACE = new Token(BLANK, " ");
	static final Token AT_END = new Token(END, "");
	static final Token AT_NEWLINE = new Token(NEWLINE, "\n");
	static final Token A_HASH = new Token(HASH, "#");
	private static final Token[] SIGNS = new Token[128];

	static {
		for (char c = 33; c < 127; c++) SIGNS[c] = new Token(SIGN, String.valueOf(c));
	}

	final int type;
	final String text;
	final int parameter;

	Token(int type, String text) {
		this(type, text, -1);
	}

	Token(int type, String text, int parameter) {
		this.type = type;
		this.text = text;
		this.parameter = parameter;
	}

	static Token sign(char c) {
		return SIGNS[c];
	}

	boolean is(char sign) {
		return this == SIGNS[sign];
	}
}
