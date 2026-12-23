package kroppeb.stareval.function;

import kroppeb.stareval.expression.Expression;

import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.Locale;

public interface TypedFunction {

	static String format(TypedFunction function, String name) {
		return String.format(Locale.ROOT, "%s %s(%s) (priority: %d, pure:%s)",
			function.getReturnType().toString(),
			name,
			Arrays.stream(function.getParameters())
				.map(param -> param.constant() ? "const " + param.type() : param.type().toString())
				.collect(Collectors.joining(", ")),
			function.priority(),
			function.isPure() ? "yes" : "no"
		);
	}

	Type getReturnType();

	Parameter[] getParameters();

	void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn);

	default boolean isPure() {
		return true;
	}

	default int priority() {
		return 0;
	}

	/** Visus 0.14.0: what this function does, for the few the compiler writes out instead of calling. */
	enum Inline {
		/** Not written out: called through {@link #evaluateTo}, or {@code eval} for the primitive interfaces. */
		NONE,
		/** {@code if(condition, value, …, else)} */
		IF,
		/** {@code Math.min} over two or more arguments of the return type */
		MIN,
		/** {@code Math.max} over two or more arguments of the return type */
		MAX,
		/** {@code in(value, a, b, …)}: true if a float equals any of the others */
		IN,
		INT_TO_FLOAT,
		FLOAT_TO_INT
	}

	default Inline inline() {
		return Inline.NONE;
	}

	class Parameter {
		private final Type type;
		private final boolean isConstant;

		public Parameter(Type type, boolean isConstant) {
			this.type = type;
			this.isConstant = isConstant;
		}

		public Parameter(Type type) {
			this(type, false);
		}

		public Type type() {
			return this.type;
		}

		public boolean constant() {
			return this.isConstant;
		}
	}
}

