package dev.visus.glsl;

/** A {@code #define}. Never changes, so files and threads can share it. */
final class Macro {
	final String name;
	/** The number of parameters, or -1 for a macro without a parameter list. */
	final int parameters;
	final Token[] body;

	Macro(String name, int parameters, Token[] body) {
		this.name = name;
		this.parameters = parameters;
		this.body = body;
	}

	boolean takesArguments() {
		return parameters >= 0;
	}
}
