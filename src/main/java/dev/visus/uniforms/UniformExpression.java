package dev.visus.uniforms;

import kroppeb.stareval.expression.CallExpression;
import kroppeb.stareval.expression.Expression;
import kroppeb.stareval.expression.VariableExpression;
import kroppeb.stareval.function.FunctionContext;
import kroppeb.stareval.function.FunctionReturn;
import kroppeb.stareval.function.Type;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Visus 0.14.0: the expression a custom uniform evaluates: stareval's tree until {@link #compileAll} replaces it with
 * the compiled one. If compiling fails, the tree stays.
 */
public final class UniformExpression implements Expression {
	/** Evaluate both ways and compare (tests). Expressions with a state of their own ({@code smooth}, random) are left out. */
	public static final boolean VERIFY = Boolean.getBoolean("visus.uniforms.verify");
	public static final VerifyLog VERIFIED = new VerifyLog("custom uniform");
	private static final Logger LOGGER = LoggerFactory.getLogger("Visus");

	private final String name;
	private final Type type;
	private final Expression source;
	private Expression active;

	public UniformExpression(String name, Type type, Expression source) {
		this.name = name;
		this.type = type;
		this.source = source;
		this.active = source;
	}

	@Override
	public void evaluateTo(FunctionContext context, FunctionReturn functionReturn) {
		active.evaluateTo(context, functionReturn);
	}

	@Override
	public void listVariables(Collection<? super VariableExpression> variables) {
		source.listVariables(variables);
	}

	public boolean isCompiled() {
		return active != source;
	}

	/** Compiles every expression in {@code uniforms} into one class. Returns false, with a log line, if that failed. */
	public static boolean compileAll(List<UniformExpression> uniforms, FunctionContext context, boolean verify) {
		if (uniforms.isEmpty()) {
			return true;
		}
		try {
			long start = System.nanoTime();
			List<Expression> sources = new ArrayList<>(uniforms.size());
			List<Type> types = new ArrayList<>(uniforms.size());
			for (UniformExpression u : uniforms) {
				sources.add(u.source);
				types.add(u.type);
			}
			List<Expression> compiled = ExpressionCompiler.compile(sources, types, context);
			for (int i = 0; i < compiled.size(); i++) {
				UniformExpression u = uniforms.get(i);
				u.active = verify && isPure(u.source) ? u.verifying(compiled.get(i)) : compiled.get(i);
			}
			LOGGER.info("Compiled {} custom uniforms in {} ms", uniforms.size(), (System.nanoTime() - start) / 1_000_000);
			return true;
		} catch (Throwable t) {
			LOGGER.warn("Custom uniforms could not be compiled; evaluating them the slower way", t);
			return false;
		}
	}

	/** True if evaluating twice gives the same value and changes nothing. */
	static boolean isPure(Expression expression) {
		if (expression instanceof CallExpression call) {
			if (!call.getFunction().isPure()) {
				return false;
			}
			for (Expression argument : call.getArguments()) {
				if (!isPure(argument)) {
					return false;
				}
			}
		}
		return true;
	}

	private Expression verifying(Expression compiled) {
		FunctionReturn expected = new FunctionReturn();
		return new Expression() {
			@Override
			public void evaluateTo(FunctionContext context, FunctionReturn functionReturn) {
				source.evaluateTo(context, expected);
				// Both ways use the same function objects, which own their result vectors.
				Object object = copy(expected.objectReturn);
				compiled.evaluateTo(context, functionReturn);
				boolean same;
				if (type instanceof Type.Float) {
					same = Float.floatToIntBits(expected.floatReturn) == Float.floatToIntBits(functionReturn.floatReturn);
				} else if (type instanceof Type.Int) {
					same = expected.intReturn == functionReturn.intReturn;
				} else if (type instanceof Type.Boolean) {
					same = expected.booleanReturn == functionReturn.booleanReturn;
				} else {
					same = object == null ? functionReturn.objectReturn == null : object.equals(functionReturn.objectReturn);
				}
				VERIFIED.check(same, () -> name + " (" + type + ")");
			}

			@Override
			public void listVariables(Collection<? super VariableExpression> variables) {
				source.listVariables(variables);
			}
		};
	}

	private static Object copy(Object value) {
		if (value instanceof Vector2f v) return new Vector2f(v);
		if (value instanceof Vector3f v) return new Vector3f(v);
		if (value instanceof Vector4f v) return new Vector4f(v);
		return value;
	}
}
