package net.irisshaders.iris.parsing;

import kroppeb.stareval.expression.Expression;
import kroppeb.stareval.function.FunctionContext;
import kroppeb.stareval.function.FunctionReturn;
import kroppeb.stareval.function.Type;
import kroppeb.stareval.parser.Parser;
import kroppeb.stareval.resolver.ExpressionResolver;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
	void basicOperators() throws Exception {
		// From upstream's IrisFunctionsTest (src/disabledTest). Its numbers used as booleans ("1 && 0") never resolved here.
		assertEquals(2, eval(Type.Int, "1 + 1").intReturn);
		assertFalse(eval(Type.Boolean, "1 > 0 && 0 > 1").booleanReturn);
		assertTrue(eval(Type.Boolean, "if(1 > 0, 1 > 0, 0 > 1)").booleanReturn);
	}

	@Test
	void vectorsCompareToABoolean() throws Exception {
		// Visus 0.12.0 (V-47): == and != on float vectors did not resolve.
		assertTrue(eval(Type.Boolean, "vec2(1.0, 2.0) == vec2(1.0, 2.0)").booleanReturn);
		assertFalse(eval(Type.Boolean, "vec3(1.0, 2.0, 3.0) == vec3(1.0, 2.0, 4.0)").booleanReturn);
		assertTrue(eval(Type.Boolean, "vec4(1.0, 2.0, 3.0, 4.0) != vec4(1.0, 2.0, 3.0, 5.0)").booleanReturn);
		assertFalse(eval(Type.Boolean, "vec2(1.0, 2.0) != vec2(1.0, 2.0)").booleanReturn);
		assertEquals(7.0f, eval(Type.Float, "if(vec2(1.0, 2.0) == vec2(1.0, 2.0), 7.0, 8.0)").floatReturn);
	}

	@Test
	void variadicIfTakesVectors() throws Exception {
		String source = "if(%s, vec2(1.0, 1.0), %s, vec2(2.0, 2.0), vec2(3.0, 3.0))";
		assertEquals(new Vector2f(1, 1), eval(VectorType.VEC2, source.formatted("2.0 > 1.0", "2.0 > 1.0")).objectReturn);
		assertEquals(new Vector2f(2, 2), eval(VectorType.VEC2, source.formatted("1.0 > 2.0", "2.0 > 1.0")).objectReturn);
		assertEquals(new Vector2f(3, 3), eval(VectorType.VEC2, source.formatted("1.0 > 2.0", "1.0 > 2.0")).objectReturn);
		assertEquals(new Vector2f(3, 3), eval(VectorType.VEC2, "if(1.0 > 2.0, vec2(1.0, 1.0), vec2(3.0, 3.0))").objectReturn);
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

	@Test
	void vectorConstructorsReuseOneResultPerCallSite() throws Exception {
		// Visus 0.10.0: vec2/vec3/vec4 write into a vector owned by their call site instead of a new one per evaluation.
		ExpressionResolver resolver = new ExpressionResolver(IrisFunctions.functions, name -> null);
		Expression expression = resolver.resolveExpression(VectorType.VEC4, Parser.parse("vec4(1.0, 2.0, 3.0, 4.0)", IrisOptions.options));
		FunctionReturn first = new FunctionReturn();
		expression.evaluateTo(NO_VARIABLES, first);
		Object firstVector = first.objectReturn;
		FunctionReturn second = new FunctionReturn();
		expression.evaluateTo(NO_VARIABLES, second);
		assertSame(firstVector, second.objectReturn);
		assertEquals(new Vector4f(1.0f, 2.0f, 3.0f, 4.0f), second.objectReturn);

		// Two call sites in one expression still get two vectors.
		Vector2f sum = (Vector2f) eval(VectorType.VEC2, "add(vec2(1.0, 2.0), vec2(10.0, 20.0))").objectReturn;
		assertEquals(new Vector2f(11.0f, 22.0f), sum);
		Vector4f sum4 = (Vector4f) eval(VectorType.VEC4, "add(vec4(1.0, 2.0, 3.0, 4.0), vec4(1.0, 1.0, 1.0, 1.0))").objectReturn;
		assertEquals(new Vector4f(2.0f, 3.0f, 4.0f, 5.0f), sum4);
	}
}
