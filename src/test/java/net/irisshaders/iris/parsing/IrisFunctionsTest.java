package net.irisshaders.iris.parsing;

import kroppeb.stareval.expression.Expression;
import kroppeb.stareval.function.FunctionContext;
import kroppeb.stareval.function.FunctionReturn;
import kroppeb.stareval.function.Type;
import kroppeb.stareval.parser.Parser;
import kroppeb.stareval.resolver.ExpressionResolver;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Custom-uniform expression functions (Visus 0.9.5 and 0.9.7): variadic min/max read every argument, the variadic if
 * evaluates its else value once, and nested vector calls of the same function do not share one result vector.
 */
class IrisFunctionsTest {
	private static final FunctionContext NO_VARIABLES = new FunctionContext() {
		@Override
		public Expression getVariable(String name) {
			return null;
		}

		@Override
		public boolean hasVariable(String name) {
			return false;
		}
	};

	private static FunctionReturn eval(Type type, String source) throws Exception {
		ExpressionResolver resolver = new ExpressionResolver(IrisFunctions.functions, name -> null);
		Expression expression = resolver.resolveExpression(type, Parser.parse(source, IrisOptions.options));
		FunctionReturn result = new FunctionReturn();
		expression.evaluateTo(NO_VARIABLES, result);
		return result;
	}

	@Test
	void variadicMinAndMaxReadEveryArgument() throws Exception {
		// Before 0.9.5 the loop read the second argument each time: min(3, 2, 1) gave 2 and max(1, 2, 3) gave 2.
		assertEquals(1.0f, eval(Type.Float, "min(3.0, 2.0, 1.0)").floatReturn);
		assertEquals(3.0f, eval(Type.Float, "max(1.0, 2.0, 3.0)").floatReturn);
		assertEquals(1, eval(Type.Int, "min(3, 2, 1)").intReturn);
		assertEquals(3, eval(Type.Int, "max(1, 2, 3)").intReturn);
	}

	@Test
	void variadicIfPicksTheFirstTrueBranchOrTheElse() throws Exception {
		assertEquals(2.0f, eval(Type.Float, "if(1.0 > 2.0, 1.0, 2.0 > 1.0, 2.0, 3.0)").floatReturn);
		assertEquals(3.0f, eval(Type.Float, "if(1.0 > 2.0, 1.0, 1.0 > 2.0, 2.0, 3.0)").floatReturn);
		assertEquals(1.0f, eval(Type.Float, "if(2.0 > 1.0, 1.0, 1.0 > 2.0, 2.0, 3.0)").floatReturn);
	}

	@Test
	void nestedVectorCallsDoNotShareTheirResult() throws Exception {
		// Before 0.9.7 both inner adds wrote into one shared vector, so this gave (11,21,31) * 2.
		Vector3f v = (Vector3f) eval(VectorType.VEC3,
			"add(add(vec3(1.0, 2.0, 3.0), vec3(1.0, 1.0, 1.0)), add(vec3(10.0, 20.0, 30.0), vec3(1.0, 1.0, 1.0)))").objectReturn;
		assertEquals(new Vector3f(13.0f, 24.0f, 35.0f), v);

		Vector3f n = (Vector3f) eval(VectorType.VEC3,
			"subtract(negate(vec3(1.0, 2.0, 3.0)), negate(vec3(10.0, 20.0, 30.0)))").objectReturn;
		assertEquals(new Vector3f(9.0f, 18.0f, 27.0f), n);
	}
}
