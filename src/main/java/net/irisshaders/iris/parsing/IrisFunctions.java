package net.irisshaders.iris.parsing;

import kroppeb.stareval.expression.Expression;
import kroppeb.stareval.function.AbstractTypedFunction;
import kroppeb.stareval.function.B2BFunction;
import kroppeb.stareval.function.BB2BFunction;
import kroppeb.stareval.function.F2FFunction;
import kroppeb.stareval.function.F2IFunction;
import kroppeb.stareval.function.FF2BFunction;
import kroppeb.stareval.function.FF2FFunction;
import kroppeb.stareval.function.FFF2BFunction;
import kroppeb.stareval.function.FFF2FFunction;
import kroppeb.stareval.function.FunctionContext;
import kroppeb.stareval.function.FunctionResolver;
import kroppeb.stareval.function.FunctionReturn;
import kroppeb.stareval.function.I2IFunction;
import kroppeb.stareval.function.II2BFunction;
import kroppeb.stareval.function.II2IFunction;
import kroppeb.stareval.function.III2BFunction;
import kroppeb.stareval.function.III2IFunction;
import kroppeb.stareval.function.Type;
import kroppeb.stareval.function.TypedFunction;
import kroppeb.stareval.function.TypedFunction.Parameter;
import kroppeb.stareval.function.V2FFunction;
import kroppeb.stareval.function.V2IFunction;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.joml.Vector4f;
import org.joml.Vector4i;

import java.util.Arrays;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * #   sin(x)
 * #   cos(x)
 * #   asin(x)
 * #   acos(x)
 * #   tan(x)
 * #   atan(x)
 * #   atan2(y, x)
 * #   torad(deg)
 * #   todeg(rad)
 * #   min(x, y ,...)
 * #   max(x, y, ...)
 * #   clamp(x, min, max)                             Limits a value to be between min and max values
 * #   abs(x)
 * #   floor(x)
 * #   ceil(x)
 * #   exp(x)
 * #   frac(x)
 * #   log(x)
 * #   pow(x)
 * #   random()
 * #   round(x)
 * #   signum(x)
 * #   sqrt(x)
 * #   fmod(x, y)                                     Similar to Math.floorMod()
 * #   if(cond, val, [cond2, val2, ...], val_else)    Select a value based one or more conditions
 * #   smooth([id], val, [fadeInTime, [fadeOutTime]]) Smooths a variable with custom fade-in time.
 * #                                                  The "id" must be unique, if not specified it is generated automatically
 * #                                                  Default fade time is 1 sec.
 * <p>
 * # Boolean functions
 * #   between(x, min, max)                           Check if a value is between min and max values
 * #   equals(x, y, epsilon)                          Compare two float values with error margin
 * #   in(x, val1, val2, ...)                         Check if a value equals one of several values
 */
public class IrisFunctions {
	public static final FunctionResolver functions;
	static final FunctionResolver.Builder builder = new FunctionResolver.Builder();

	static {
		{
			// Unary ops
			{
				// negate
				IrisFunctions.<I2IFunction>addVectorizable("negate", (a) -> -a);
				IrisFunctions.<F2FFunction>add("negate", (a) -> -a);

				IrisFunctions.addUnaryOpJOML("negate", VectorType.VEC2, Vector2f::negate);
				IrisFunctions.addUnaryOpJOML("negate", VectorType.VEC3, Vector3f::negate);
				IrisFunctions.addUnaryOpJOML("negate", VectorType.VEC4, Vector4f::negate);
			}
		}
		{
			// binary ops
			{
				// add
				IrisFunctions.<II2IFunction>addVectorizable("add", Integer::sum);
				IrisFunctions.<FF2FFunction>add("add", Float::sum);

				IrisFunctions.addBinaryOpJOML("add", VectorType.VEC2, Vector2f::add);
				IrisFunctions.addBinaryOpJOML("add", VectorType.VEC3, Vector3f::add);
				IrisFunctions.addBinaryOpJOML("add", VectorType.VEC4, Vector4f::add);
			}

			{
				// subtract
				IrisFunctions.<II2IFunction>addVectorizable("subtract", (a, b) -> a - b);
				IrisFunctions.<FF2FFunction>add("subtract", (a, b) -> a - b);

				IrisFunctions.addBinaryOpJOML("subtract", VectorType.VEC2, Vector2f::sub);
				IrisFunctions.addBinaryOpJOML("subtract", VectorType.VEC3, Vector3f::sub);
				IrisFunctions.addBinaryOpJOML("subtract", VectorType.VEC4, Vector4f::sub);
			}

			{
				// multiply
				IrisFunctions.<II2IFunction>addVectorizable("multiply", (a, b) -> a * b);
				IrisFunctions.<FF2FFunction>add("multiply", (a, b) -> a * b);

				IrisFunctions.addBinaryOpJOML("multiply", VectorType.VEC2, Vector2f::mul);
				IrisFunctions.addBinaryOpJOML("multiply", VectorType.VEC3, Vector3f::mul);
				IrisFunctions.addBinaryOpJOML("multiply", VectorType.VEC4, Vector4f::mul);
			}

			{
				// divide
				IrisFunctions.<FF2FFunction>add("divide", (a, b) -> a / b);

				IrisFunctions.addBinaryOpJOML("divide", VectorType.VEC2, Vector2f::div);
				IrisFunctions.addBinaryOpJOML("divide", VectorType.VEC3, Vector3f::div);
				IrisFunctions.addBinaryOpJOML("divide", VectorType.VEC4, Vector4f::div);
			}

			{
				// remainder
				// Visus 0.14.0: 0 for a zero divisor (undefined in GLSL). It threw ArithmeticException, which ended the frame.
				IrisFunctions.<II2IFunction>addVectorizable("remainder", (a, b) -> b == 0 ? 0 : a % b);
				IrisFunctions.<FF2FFunction>add("remainder", (a, b) -> a % b);

				// IrisFunctions.addBinaryOpJOML("multiply", VectorType.VEC2, Vector2f::??);
				// IrisFunctions.addBinaryOpJOML("multiply", VectorType.VEC3, Vector3f::??);
				// IrisFunctions.addBinaryOpJOML("multiply", VectorType.VEC4, Vector4f::??);
			}
		}
		{
			IrisFunctions.<II2BFunction>addBooleanVectorizable("equals", (a, b) -> a == b);
			IrisFunctions.<FF2BFunction>add("equals", (a, b) -> a == b);

			IrisFunctions.addBinaryToBooleanOpJOML("equals", VectorType.VEC2, false, Vector2f::equals);
			IrisFunctions.addBinaryToBooleanOpJOML("equals", VectorType.VEC3, false, Vector3f::equals);
			IrisFunctions.addBinaryToBooleanOpJOML("equals", VectorType.VEC4, false, Vector4f::equals);

			IrisFunctions.<II2BFunction>addBooleanVectorizable("notEquals", (a, b) -> a != b);
			IrisFunctions.<FF2BFunction>add("notEquals", (a, b) -> a != b);

			IrisFunctions.addBinaryToBooleanOpJOML("notEquals", VectorType.VEC2, true, Vector2f::equals);
			IrisFunctions.addBinaryToBooleanOpJOML("notEquals", VectorType.VEC3, true, Vector3f::equals);
			IrisFunctions.addBinaryToBooleanOpJOML("notEquals", VectorType.VEC4, true, Vector4f::equals);

			IrisFunctions.<II2BFunction>add("lessThanOrEquals", (a, b) -> a <= b);
			IrisFunctions.<FF2BFunction>add("lessThanOrEquals", (a, b) -> a <= b);

			IrisFunctions.<II2BFunction>add("moreThanOrEquals", (a, b) -> a >= b);
			IrisFunctions.<FF2BFunction>add("moreThanOrEquals", (a, b) -> a >= b);

			IrisFunctions.<II2BFunction>add("lessThan", (a, b) -> a < b);
			IrisFunctions.<FF2BFunction>add("lessThan", (a, b) -> a < b);

			IrisFunctions.<II2BFunction>add("moreThan", (a, b) -> a > b);
			IrisFunctions.<FF2BFunction>add("moreThan", (a, b) -> a > b);
		}
		{

			IrisFunctions.<BB2BFunction>addVectorizable("equals", (a, b) -> a == b);
			IrisFunctions.<BB2BFunction>addVectorizable("notEquals", (a, b) -> a != b);
			IrisFunctions.<BB2BFunction>addVectorizable("and", (a, b) -> a && b);
			IrisFunctions.<BB2BFunction>addVectorizable("or", (a, b) -> a || b);
			IrisFunctions.<B2BFunction>addVectorizable("not", (a) -> !a);
		}

		{
			// these are also vectorizable in glsl
			// http://learnwebgl.brown37.net/12_shader_language/documents/webgl-reference-card-1_0.pdf
			// page 4

			{
				// Angle & Trigonometry Functions

				// optifine
				IrisFunctions.<F2FFunction>add("torad", (a) -> (float) Math.toRadians(a));
				IrisFunctions.<F2FFunction>add("todeg", (a) -> (float) Math.toDegrees(a));

				IrisFunctions.<F2FFunction>add("radians", (a) -> (float) Math.toRadians(a));
				IrisFunctions.<F2FFunction>add("degrees", (a) -> (float) Math.toDegrees(a));


				IrisFunctions.<F2FFunction>add("sin", (a) -> (float) Math.sin(a));
				IrisFunctions.<F2FFunction>add("cos", (a) -> (float) Math.cos(a));
				IrisFunctions.<F2FFunction>add("tan", (a) -> (float) Math.tan(a));
				IrisFunctions.<F2FFunction>add("asin", (a) -> (float) Math.asin(a));
				IrisFunctions.<F2FFunction>add("acos", (a) -> (float) Math.acos(a));
				IrisFunctions.<F2FFunction>add("atan", (a) -> (float) Math.atan(a));
				IrisFunctions.<FF2FFunction>add("atan", (y, x) -> (float) Math.atan2(y, x));
				// optifine
				IrisFunctions.<FF2FFunction>add("atan2", (y, x) -> (float) Math.atan2(y, x));
			}
			{
				// Exponential Functions
				IrisFunctions.<FF2FFunction>add("pow", (a, b) -> (float) Math.pow(a, b));
				IrisFunctions.<F2FFunction>add("exp", (a) -> (float) Math.exp(a));
				IrisFunctions.<F2FFunction>add("log", (a) -> (float) Math.log(a));
				// java does not have built ins: https://bugs.java.com/bugdatabase/view_bug.do?bug_id=4851627
				IrisFunctions.<F2FFunction>add("exp2", (a) -> (float) Math.pow(2, a));
				IrisFunctions.<F2FFunction>add("log2", (a) -> (float) (Math.log(a) / Math.log(2)));

				IrisFunctions.<F2FFunction>add("sqrt", (a) -> (float) Math.sqrt(a));
				// IrisFunctions.<F2FFunction>addVectorizable("inversesqrt", (a) -> (float) Math.(a));

				// optifine
				IrisFunctions.<F2FFunction>add("log10", (a) -> (float) Math.log10(a));

				// TODO the base may be static so doing `log(2, x)` would be slower than `log(x)/log(2)`
				IrisFunctions.<FF2FFunction>add("log",
					(base, value) -> (float) (Math.log(value) / Math.log(base)));

				// cause I want consistency
				IrisFunctions.<F2FFunction>add("exp10", (a) -> (float) Math.pow(10, a));

			}

			{
				// Common Functions
				IrisFunctions.<I2IFunction>addVectorizable("abs", Math::abs);
				IrisFunctions.<F2FFunction>add("abs", Math::abs);

				IrisFunctions.addUnaryOpJOML("abs", VectorType.VEC2, Vector2f::absolute);
				IrisFunctions.addUnaryOpJOML("abs", VectorType.VEC3, Vector3f::absolute);
				IrisFunctions.addUnaryOpJOML("abs", VectorType.VEC4, Vector4f::absolute);


				IrisFunctions.<F2FFunction>add("sign", Math::signum);
				// IrisFunctions.addUnaryOpJOML("abs", VectorType.VEC2, Vector2f::??);
				// IrisFunctions.addUnaryOpJOML("abs", VectorType.VEC3, Vector3f::??);
				// IrisFunctions.addUnaryOpJOML("abs", VectorType.VEC4, Vector4f::??);

				// optifine
				IrisFunctions.<F2FFunction>add("signum", Math::signum);
				// IrisFunctions.addUnaryOpJOML("abs", VectorType.VEC2, Vector2f::??);
				// IrisFunctions.addUnaryOpJOML("abs", VectorType.VEC3, Vector3f::??);
				// IrisFunctions.addUnaryOpJOML("abs", VectorType.VEC4, Vector4f::??);

				// because my type checker can handle (float) -> float and (float) -> int,
				// floor doesn't require a cast to int, but does not cause issues if the float is too big and
				// casting to float and back would change the result

				IrisFunctions.<F2FFunction>add("floor", (a) -> (float) Math.floor(a));
				IrisFunctions.<F2IFunction>add("floor", (a) -> (int) Math.floor(a));

				IrisFunctions.addUnaryOpJOML("floor", VectorType.VEC2, Vector2f::floor);
				IrisFunctions.addUnaryOpJOML("floor", VectorType.VEC3, Vector3f::floor);
				IrisFunctions.addUnaryOpJOML("floor", VectorType.VEC4, Vector4f::floor);

				IrisFunctions.<F2FFunction>add("ceil", (a) -> (float) Math.ceil(a));
				IrisFunctions.<F2IFunction>add("ceil", (a) -> (int) Math.ceil(a));

				IrisFunctions.addUnaryOpJOML("ceil", VectorType.VEC2, Vector2f::ceil);
				IrisFunctions.addUnaryOpJOML("ceil", VectorType.VEC3, Vector3f::ceil);
				IrisFunctions.addUnaryOpJOML("ceil", VectorType.VEC4, Vector4f::ceil);

				IrisFunctions.<F2FFunction>add("frac", (a) -> (float) (a - Math.floor(a)));

				// IrisFunctions.addUnaryOpJOML("frac", VectorType.VEC2, Vector2f::??);
				// IrisFunctions.addUnaryOpJOML("frac", VectorType.VEC3, Vector3f::??);
				// IrisFunctions.addUnaryOpJOML("frac", VectorType.VEC4, Vector4f::??);

				// optifine
				// TODO: why does Math.round give an int?
				// IrisFunctions.<F2FFunction>addVectorizable("round", (a) -> (float) Math.round(a));
				// TODO maybe add round with a specifyable precission?
				// IrisFunctions.<F2IFunction>addVectorizable("round", (a) -> (int) Math.round(a));


				// mod is also already an operator

				// TODO: min and max require vararg for optifine compat
				// TODO: glsl has vecn min(vecn a, float b)
				IrisFunctions.<II2IFunction>addVectorizable("min", Math::min);
				IrisFunctions.<FF2FFunction>add("min", Math::min);

				IrisFunctions.addBinaryOpJOML("min", VectorType.VEC2, Vector2f::min);
				IrisFunctions.addBinaryOpJOML("min", VectorType.VEC3, Vector3f::min);
				IrisFunctions.addBinaryOpJOML("min", VectorType.VEC4, Vector4f::min);

				IrisFunctions.<II2IFunction>addVectorizable("max", Math::max);
				IrisFunctions.<FF2FFunction>add("max", Math::max);

				IrisFunctions.addBinaryOpJOML("max", VectorType.VEC2, Vector2f::max);
				IrisFunctions.addBinaryOpJOML("max", VectorType.VEC3, Vector3f::max);
				IrisFunctions.addBinaryOpJOML("max", VectorType.VEC4, Vector4f::max);

				{
					// Fake vararg
					for (int length = 3; length <= 16; length++) {
						{
							// min float
							Type[] inputs = new Type[length];
							Arrays.fill(inputs, Type.Float);
							IrisFunctions.add("min", new AbstractTypedFunction(Type.Float, inputs) {
								@Override
								public Inline inline() {
									return Inline.MIN;
								}

								@Override
								public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
									params[0].evaluateTo(context, functionReturn);
									float min = functionReturn.floatReturn;
									for (int i = 1; i < params.length; i++) {
										params[i].evaluateTo(context, functionReturn); // Visus 0.9.5: params[i] (was params[1])
										min = Math.min(min, functionReturn.floatReturn);
									}
									functionReturn.floatReturn = min;
								}
							});
						}
						{
							// max float
							Type[] inputs = new Type[length];
							Arrays.fill(inputs, Type.Float);
							IrisFunctions.add("max", new AbstractTypedFunction(Type.Float, inputs) {
								@Override
								public Inline inline() {
									return Inline.MAX;
								}

								@Override
								public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
									params[0].evaluateTo(context, functionReturn);
									float max = functionReturn.floatReturn;
									for (int i = 1; i < params.length; i++) {
										params[i].evaluateTo(context, functionReturn); // Visus 0.9.5: params[i] (was params[1])
										max = Math.max(max, functionReturn.floatReturn);
									}
									functionReturn.floatReturn = max;
								}
							});
						}
						{
							// min int
							Type[] inputs = new Type[length];
							Arrays.fill(inputs, Type.Int);
							IrisFunctions.addVectorizable("min", new AbstractTypedFunction(Type.Int, inputs) {
								@Override
								public Inline inline() {
									return Inline.MIN;
								}

								@Override
								public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
									params[0].evaluateTo(context, functionReturn);
									int min = functionReturn.intReturn;
									for (int i = 1; i < params.length; i++) {
										params[i].evaluateTo(context, functionReturn); // Visus 0.9.5: params[i] (was params[1])
										min = Math.min(min, functionReturn.intReturn);
									}
									functionReturn.intReturn = min;
								}
							});
						}
						{
							// max int
							Type[] inputs = new Type[length];
							Arrays.fill(inputs, Type.Int);
							IrisFunctions.addVectorizable("max", new AbstractTypedFunction(Type.Int, inputs) {
								@Override
								public Inline inline() {
									return Inline.MAX;
								}

								@Override
								public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
									params[0].evaluateTo(context, functionReturn);
									int max = functionReturn.intReturn;
									for (int i = 1; i < params.length; i++) {
										params[i].evaluateTo(context, functionReturn); // Visus 0.9.5: params[i] (was params[1])
										max = Math.max(max, functionReturn.intReturn);
									}
									functionReturn.intReturn = max;
								}
							});
						}
					}
				}

				// if max < min => undefined behaviour
				// TODO: glsl has vecn mix(vecn x, float min, float max)
				IrisFunctions.<III2IFunction>addVectorizable("clamp",
					(val, min, max) -> Math.max(min, Math.min(max, val)));
				IrisFunctions.<FFF2FFunction>add("clamp",
					(val, min, max) -> Math.max(min, Math.min(max, val)));
				IrisFunctions.addTernaryOpJOML("clamp", VectorType.VEC2, (val, min, max, dest) -> {
					val.min(max, dest);
					dest.max(min);
				});
				IrisFunctions.addTernaryOpJOML("clamp", VectorType.VEC3, (val, min, max, dest) -> {
					val.min(max, dest);
					dest.max(min);
				});
				IrisFunctions.addTernaryOpJOML("clamp", VectorType.VEC4, (val, min, max, dest) -> {
					val.min(max, dest);
					dest.max(min);
				});

				// TODO: glsl has vecn mix(vecn x, vecn y, float a)
				IrisFunctions.<FFF2FFunction>add("mix", (x, y, a) -> x + (y - x) * a);
				// TODO flaot vector lerp

				// TODO: glsl has vecn step(float edge, vecn x)
				IrisFunctions.<II2IFunction>addVectorizable("edge", (edge, x) -> (x < edge) ? 0 : 1);
				IrisFunctions.<FF2FFunction>add("edge", (edge, x) -> (x < edge) ? 0 : 1);
				// TODO float vector step
				// TODO: smooth step
			}

			{
				// Geometric Functions
				// TODO: Geometric Functions
			}

			{
				// Matrix Functions
				// TODO: Add matrices
			}

			{
				// Vector Relational Functions
				// TODO: These might clash with the operators
				// Although we can have multiple return values so
			}


			{
				{
					// fmod
					IrisFunctions.<II2IFunction>addVectorizable("fmod", (a, b) -> b == 0 ? 0 : Math.floorMod(a, b)); // Visus 0.14.0: as remainder
					IrisFunctions.<FF2FFunction>add("fmod", (a, b) -> (a % b + b) % b);
				}
				{
					Random random = new Random();
					// randomInt(), randomInt(int bound), randomInt(int inclusiveMin, int exclusiveMax)
					// Visus 0.14.0: not pure, and an empty range gives its lower end (it threw during the frame).
					addVectorizable("randomInt", new V2IFunction() {
						@Override
						public int eval() {
							return random.nextInt();
						}

						@Override
						public boolean isPure() {
							return false;
						}
					});
					addVectorizable("randomInt", new I2IFunction() {
						@Override
						public int eval(int bound) {
							return bound > 0 ? random.nextInt(bound) : 0;
						}

						@Override
						public boolean isPure() {
							return false;
						}
					});
					addVectorizable("randomInt", new II2IFunction() {
						@Override
						public int eval(int min, int max) {
							return min < max ? random.nextInt(min, max) : min;
						}

						@Override
						public boolean isPure() {
							return false;
						}
					});

					// random, random(float min, float max)
					add("random", new V2FFunction() {
						@Override
						public float eval() {
							return random.nextFloat();
						}

						@Override
						public boolean isPure() {
							return false;
						}
					});
					add("random", new FF2FFunction() {
						@Override
						public float eval(float min, float max) {
							return min + random.nextFloat() * (max - min);
						}

						@Override
						public boolean isPure() {
							return false;
						}
					});
				}
				{
					// IF
					// if(boolean, primitive, primitive) -> primitive
					// if(boolean, xvec, xvec) -> xvec
					// TODO: REDO: if(bvec, xvec, xvec) -> xvec
					// TODO: optifine requires vararg
					for (Type.Primitive type : Type.AllPrimitives) {
						add("if", new AbstractTypedFunction(type, new Type[]{Type.Boolean, type, type}) {
							@Override
							public Inline inline() {
								return Inline.IF;
							}

							@Override
							public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
								params[0].evaluateTo(context, functionReturn);

								params[
									functionReturn.booleanReturn ? 1 : 2
									].evaluateTo(context, functionReturn);

							}
						});
					}

					for (Type type : VectorType.AllVectorTypes) {
						add("if", new AbstractTypedFunction(type, new Type[]{Type.Boolean, type, type}) {
							@Override
							public Inline inline() {
								return Inline.IF;
							}

							@Override
							public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
								params[0].evaluateTo(context, functionReturn);

								params[
									functionReturn.booleanReturn ? 1 : 2
									].evaluateTo(context, functionReturn);

							}
						});
					}

					{
						// FAKE vararg
						for (int length = 2; length <= 16; length++) {
							// Visus 0.12.0 (V-47): vectors too. Their loop registered the three-argument if 15 more times, so
							// if(c1, v1, c2, v2, v3) did not resolve.
							for (Type type : (Iterable<Type>) Stream.<Type>concat(Arrays.stream(Type.AllPrimitives), Arrays.stream(VectorType.AllVectorTypes))::iterator) {
								Type[] params = new Type[length * 2 + 1];
								for (int i = 0; i < length * 2; i += 2) {
									params[i] = Type.Boolean;
									params[i + 1] = type;
								}
								params[length * 2] = type;
								int finalLength = length * 2;
								add("if", new AbstractTypedFunction(type, params) {
									@Override
									public Inline inline() {
										return Inline.IF;
									}

									@Override
									public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
										for (int i = 0; i < finalLength; i += 2) {
											params[i].evaluateTo(context, functionReturn);
											if (functionReturn.booleanReturn) {
												params[i + 1].evaluateTo(context, functionReturn);
												return;
											}
										}
										// Visus 0.9.7: the else value once, after every condition failed. It was evaluated after each
										// failed condition, which advanced a smooth() in it several times per update.
										params[finalLength].evaluateTo(context, functionReturn);
									}
								});
							}
						}
					}
				}
				{
					// smooth

					// smooth(target)
					builder.addDynamicFunction("smooth", Type.Float, () ->
						new AbstractTypedFunction(
							Type.Float,
							new Parameter[]{
								new Parameter(Type.Float, false), // target
							},
							0,
							false
						) {
							private final SmoothFloat smoothFloat = new SmoothFloat();

							@Override
							public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
								params[0].evaluateTo(context, functionReturn);
								float target = functionReturn.floatReturn;
								functionReturn.floatReturn = smoothFloat.updateAndGet(
									target,
									1,
									1
								);
							}
						});

					// smooth(id, target)
					builder.addDynamicFunction("smooth", Type.Float, () ->
						new AbstractTypedFunction(
							Type.Float,
							new Parameter[]{
								new Parameter(Type.Float, true), // id for backward compat with optifine
								new Parameter(Type.Float, false), // target
							},
							1,
							false
						) {
							private final SmoothFloat smoothFloat = new SmoothFloat();

							@Override
							public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
								params[1].evaluateTo(context, functionReturn);
								float target = functionReturn.floatReturn;
								functionReturn.floatReturn = smoothFloat.updateAndGet(
									target,
									1,
									1
								);
							}
						});

					// smooth(target, fadeTime)
					builder.addDynamicFunction("smooth", Type.Float, () ->
						new AbstractTypedFunction(
							Type.Float,
							new Parameter[]{
								new Parameter(Type.Float, false), // target
								new Parameter(Type.Float, false), // fadeTime
							},
							0,
							false
						) {
							private final SmoothFloat smoothFloat = new SmoothFloat();

							@Override
							public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
								params[0].evaluateTo(context, functionReturn);
								float target = functionReturn.floatReturn;

								params[1].evaluateTo(context, functionReturn);
								float fadeTime = functionReturn.floatReturn;

								functionReturn.floatReturn = smoothFloat.updateAndGet(
									target,
									fadeTime,
									fadeTime
								);
							}
						});

					// smooth(id, target, fadeTime)
					builder.addDynamicFunction("smooth", Type.Float, () ->
						new AbstractTypedFunction(
							Type.Float,
							new Parameter[]{
								new Parameter(Type.Float, true), // id for backward compat with optifine
								new Parameter(Type.Float, false), // target
								new Parameter(Type.Float, false), // fadeTime
							},
							1,
							false
						) {
							private final SmoothFloat smoothFloat = new SmoothFloat();

							@Override
							public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
								params[1].evaluateTo(context, functionReturn);
								float target = functionReturn.floatReturn;

								params[2].evaluateTo(context, functionReturn);
								float fadeTime = functionReturn.floatReturn;

								functionReturn.floatReturn = smoothFloat.updateAndGet(
									target,
									fadeTime,
									fadeTime
								);
							}
						});

					// smooth(target, fadeUpTime, fadeDownTime)
					builder.addDynamicFunction("smooth", Type.Float, () ->
						new AbstractTypedFunction(
							Type.Float,
							new Parameter[]{
								new Parameter(Type.Float, false), // target
								new Parameter(Type.Float, false), // fadeUpTime
								new Parameter(Type.Float, false), // fadeDownTime
							},
							0,
							false
						) {
							private final SmoothFloat smoothFloat = new SmoothFloat();

							@Override
							public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
								params[0].evaluateTo(context, functionReturn);
								float target = functionReturn.floatReturn;

								params[1].evaluateTo(context, functionReturn);
								float fadeUpTime = functionReturn.floatReturn;
								params[2].evaluateTo(context, functionReturn);
								float fadeDownTime = functionReturn.floatReturn;

								functionReturn.floatReturn = smoothFloat.updateAndGet(
									target,
									fadeUpTime,
									fadeDownTime
								);
							}
						});

					// smooth(id, target, fadeUpTime, fadeDownTime)
					builder.addDynamicFunction("smooth", Type.Float, () ->
						new AbstractTypedFunction(
							Type.Float,
							new Parameter[]{
								new Parameter(Type.Float, true), // id for backward compat with optifine
								new Parameter(Type.Float, false), // target
								new Parameter(Type.Float, false), // fadeUpTime
								new Parameter(Type.Float, false), // fadeDownTime
							},
							1,
							false
						) {
							private final SmoothFloat smoothFloat = new SmoothFloat();

							@Override
							public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
								params[1].evaluateTo(context, functionReturn);
								float target = functionReturn.floatReturn;

								params[2].evaluateTo(context, functionReturn);
								float fadeUpTime = functionReturn.floatReturn;
								params[3].evaluateTo(context, functionReturn);
								float fadeDownTime = functionReturn.floatReturn;

								functionReturn.floatReturn = smoothFloat.updateAndGet(
									target,
									fadeUpTime,
									fadeDownTime
								);
							}
						});
				}
			}
		}

		// casts
		{
			addImplicitCast(Type.Int, Type.Float, TypedFunction.Inline.INT_TO_FLOAT, r -> {
				r.floatReturn = r.intReturn;
			});
			// this is actually done by round i think
			addExplicitCast(Type.Float, Type.Int, TypedFunction.Inline.FLOAT_TO_INT, r -> {
				r.intReturn = (int) r.floatReturn;
			});
		}

		// boolean functions
		{
			IrisFunctions.<III2BFunction>add("between", (a, min, max) -> a >= min && a <= max);
			IrisFunctions.<FFF2BFunction>add("between", (a, min, max) -> a >= min && a <= max);

			IrisFunctions.<FFF2BFunction>add("equals", (a, b, epsilon) -> Math.abs(a - b) <= epsilon);

			// TODO: varargs
			// TODO also for other types
			{
				// FAKE vararg
				for (int length = 2; length <= 32; length++) {
					Type[] params = new Type[length];
					Arrays.fill(params, Type.Float);
					int finalLength = length;
					IrisFunctions.add("in", new AbstractTypedFunction(
						Type.Boolean,
						params
					) {
						@Override
						public Inline inline() {
							return Inline.IN;
						}

						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							float value = functionReturn.floatReturn;
							for (int i = 1; i < finalLength; i++) {
								params[i].evaluateTo(context, functionReturn);
								if (functionReturn.floatReturn == value) {
									functionReturn.booleanReturn = true;
									return;
								}
							}
							functionReturn.booleanReturn = false;
						}
					});
				}
			}
		}

		// create vectors
		{
			for (Type.Primitive type : new Type.Primitive[]{Type.Boolean, Type.Int}) {
				for (int size = 2; size <= 4; size++) {
					TypedFunction function = new VectorConstructor(type, size);
					// TODO make it possible to do `vec3(vec2(0),0)`
					add(
						Character.toLowerCase(
							type.getClass().getSimpleName().charAt(0)
						) + "vec" + size, function);
				}
			}

			// Visus 0.10.0: one instance per call site (dynamic), so each call site reuses its own result vector instead of
			// allocating one per evaluation. Shared instances would alias the operands of a nested call (see addBinaryOpJOML).
			builder.addDynamicFunction("vec2", VectorType.VEC2, () -> new AbstractTypedFunction(
				VectorType.VEC2,
				new Type[]{Type.Float, Type.Float}
			) {
				private final Vector2f result = new Vector2f();

				@Override
				public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
					params[0].evaluateTo(context, functionReturn);
					float x = functionReturn.floatReturn;

					params[1].evaluateTo(context, functionReturn);
					float y = functionReturn.floatReturn;

					functionReturn.objectReturn = result.set(x, y);
				}
			});

			// Visus 0.10.0: one instance per call site (dynamic), so each call site reuses its own result vector instead of
			// allocating one per evaluation. Shared instances would alias the operands of a nested call (see addBinaryOpJOML).
			builder.addDynamicFunction("vec3", VectorType.VEC3, () -> new AbstractTypedFunction(
				VectorType.VEC3,
				new Type[]{Type.Float, Type.Float, Type.Float}
			) {
				private final Vector3f result = new Vector3f();

				@Override
				public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
					params[0].evaluateTo(context, functionReturn);
					float x = functionReturn.floatReturn;

					params[1].evaluateTo(context, functionReturn);
					float y = functionReturn.floatReturn;

					params[2].evaluateTo(context, functionReturn);
					float z = functionReturn.floatReturn;

					functionReturn.objectReturn = result.set(x, y, z);
				}
			});

			// Visus 0.10.0: one instance per call site (dynamic), so each call site reuses its own result vector instead of
			// allocating one per evaluation. Shared instances would alias the operands of a nested call (see addBinaryOpJOML).
			builder.addDynamicFunction("vec4", VectorType.VEC4, () -> new AbstractTypedFunction(
				VectorType.VEC4,
				new Type[]{Type.Float, Type.Float, Type.Float, Type.Float}
			) {
				private final Vector4f result = new Vector4f();

				@Override
				public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
					params[0].evaluateTo(context, functionReturn);
					float x = functionReturn.floatReturn;

					params[1].evaluateTo(context, functionReturn);
					float y = functionReturn.floatReturn;

					params[2].evaluateTo(context, functionReturn);
					float z = functionReturn.floatReturn;

					params[3].evaluateTo(context, functionReturn);
					float w = functionReturn.floatReturn;

					functionReturn.objectReturn = result.set(x, y, z, w);
				}
			});
		}

		// accessors
		{
			// is this the best way to do these?
			String[][] accessNames = new String[][]{
				new String[]{"0", "r", "x", "s"},
				new String[]{"1", "g", "y", "t"},
				new String[]{"2", "b", "z", "p"},
				new String[]{"3", "a", "w", "q"}
			};

			{
				// access$0
				for (String access : accessNames[0]) {
					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Float,
						new Type[]{VectorType.VEC2}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.floatReturn = ((Vector2f) functionReturn.objectReturn).x;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Int,
						new Type[]{VectorType.I_VEC2}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.intReturn = ((Vector2i) functionReturn.objectReturn).x;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Float,
						new Type[]{VectorType.VEC3}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.floatReturn = ((Vector3f) functionReturn.objectReturn).x;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Int,
						new Type[]{VectorType.I_VEC3}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.intReturn = ((Vector3i) functionReturn.objectReturn).x;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Float,
						new Type[]{VectorType.VEC4}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.floatReturn = ((Vector4f) functionReturn.objectReturn).x;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Int,
						new Type[]{VectorType.I_VEC4}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.intReturn = ((Vector4i) functionReturn.objectReturn).x;
						}
					});
				}
			}

			{
				// access$1
				for (String access : accessNames[1]) {
					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Float,
						new Type[]{VectorType.VEC2}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.floatReturn = ((Vector2f) functionReturn.objectReturn).y;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Int,
						new Type[]{VectorType.I_VEC2}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.intReturn = ((Vector2i) functionReturn.objectReturn).y;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Float,
						new Type[]{VectorType.VEC3}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.floatReturn = ((Vector3f) functionReturn.objectReturn).y;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Int,
						new Type[]{VectorType.I_VEC3}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.intReturn = ((Vector3i) functionReturn.objectReturn).y;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Float,
						new Type[]{VectorType.VEC4}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.floatReturn = ((Vector4f) functionReturn.objectReturn).y;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Int,
						new Type[]{VectorType.I_VEC4}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.intReturn = ((Vector4i) functionReturn.objectReturn).y;
						}
					});
				}
			}

			{
				// access$2
				for (String access : accessNames[2]) {
					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Float,
						new Type[]{VectorType.VEC3}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.floatReturn = ((Vector3f) functionReturn.objectReturn).z;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Int,
						new Type[]{VectorType.I_VEC3}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.intReturn = ((Vector3i) functionReturn.objectReturn).z;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Float,
						new Type[]{VectorType.VEC4}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.floatReturn = ((Vector4f) functionReturn.objectReturn).z;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Int,
						new Type[]{VectorType.I_VEC4}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.intReturn = ((Vector4i) functionReturn.objectReturn).z;
						}
					});
				}
			}

			{
				// access$3
				for (String access : accessNames[3]) {
					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Float,
						new Type[]{VectorType.VEC4}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.floatReturn = ((Vector4f) functionReturn.objectReturn).w;
						}
					});

					IrisFunctions.add("<access$" + access + ">", new AbstractTypedFunction(
						Type.Int,
						new Type[]{VectorType.I_VEC4}
					) {
						@Override
						public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
							params[0].evaluateTo(context, functionReturn);
							functionReturn.intReturn = ((Vector4i) functionReturn.objectReturn).w;
						}
					});
				}
			}

			{
				// matrix access
				for (int i = 0; i < 4; i++) {
					for (String access : accessNames[i]) {
						int finalI = i;
						// Visus 0.10.0: per call site, one column vector reused instead of a new one per evaluation.
						builder.addDynamicFunction("<access$" + access + ">", VectorType.VEC4, () -> new AbstractTypedFunction(
							VectorType.VEC4,
							new Type[]{MatrixType.MAT4}
						) {
							private final Vector4f column = new Vector4f();

							@Override
							public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
								params[0].evaluateTo(context, functionReturn);
								functionReturn.objectReturn = ((Matrix4f) functionReturn.objectReturn).getColumn(finalI, column);
							}
						});
					}
				}
			}
		}

		functions = builder.build();
	}

	static <T extends TypedFunction> void addVectorized(String name, T function) {
		if (function.getReturnType() instanceof Type.Primitive) {
			// Visus 0.9.7: one instance per call site. VectorizedFunction keeps its operands in fields, so a nested
			// call of the same function (one shared instance) overwrote the outer call's operands.
			for (int size = 2; size <= 4; size++) {
				final int n = size;
				builder.addDynamicFunction(name, new VectorizedFunction(function, n).getReturnType(), () -> new VectorizedFunction(function, n));
			}
		} else {
			throw new IllegalArgumentException(name + " is not vectorizable");
		}
	}

	static <T extends TypedFunction> void addVectorizable(String name, T function) {
		add(name, function);
		addVectorized(name, function);
	}

	static <T extends TypedFunction> void addBooleanVectorizable(String name, T function) {
		assert function.getReturnType().equals(Type.Boolean);
		add(name, function);
		if (function.getReturnType() instanceof Type.Primitive) {
			// Visus 0.9.7: one instance per call site, as for addVectorized.
			for (int size = 2; size <= 4; size++) {
				final int n = size;
				builder.addDynamicFunction(name, new BooleanVectorizedFunction(function, n).getReturnType(), () -> new BooleanVectorizedFunction(function, n));
			}
		} else {
			throw new IllegalArgumentException(name + " is not vectorizable");
		}
	}

	static <T> void addUnaryOpJOML(String name, VectorType.JOMLVector<T> type, BiConsumer<T, T> function) {
		// Visus 0.9.7: one instance per call site (dynamic). The shared instance returned the same vector to
		// both operands of a nested call: add(add(a, b), add(c, d)) gave (c + d) + (c + d).
		builder.addDynamicFunction(name, type, () -> new AbstractTypedFunction(
			type,
			new Type[]{type}
		) {
			final private T vector = type.create();

			@SuppressWarnings("unchecked")
			@Override
			public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
				params[0].evaluateTo(context, functionReturn);
				T a = (T) functionReturn.objectReturn;

				function.accept(a, this.vector);
				functionReturn.objectReturn = this.vector;
			}
		});
	}

	static <T> void addBinaryOpJOML(String name, VectorType.JOMLVector<T> type, TriConsumer<T, T, T> function) {
		// Visus 0.9.7: one instance per call site (dynamic). The shared instance returned the same vector to
		// both operands of a nested call: add(add(a, b), add(c, d)) gave (c + d) + (c + d).
		builder.addDynamicFunction(name, type, () -> new AbstractTypedFunction(
			type,
			new Type[]{type, type}
		) {
			final private T vector = type.create();

			@SuppressWarnings("unchecked")
			@Override
			public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
				params[0].evaluateTo(context, functionReturn);
				T a = (T) functionReturn.objectReturn;

				params[1].evaluateTo(context, functionReturn);
				T b = (T) functionReturn.objectReturn;

				function.accept(a, b, this.vector);
				functionReturn.objectReturn = this.vector;
			}
		});
	}

	static <T> void addTernaryOpJOML(String name, VectorType.JOMLVector<T> type, QuadConsumer<T, T, T, T> function) {
		// Visus 0.9.7: one instance per call site (dynamic). The shared instance returned the same vector to
		// both operands of a nested call: add(add(a, b), add(c, d)) gave (c + d) + (c + d).
		builder.addDynamicFunction(name, type, () -> new AbstractTypedFunction(
			type,
			new Type[]{type, type, type}
		) {
			final private T vector = type.create();

			@SuppressWarnings("unchecked")
			@Override
			public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
				params[0].evaluateTo(context, functionReturn);
				T a = (T) functionReturn.objectReturn;

				params[1].evaluateTo(context, functionReturn);
				T b = (T) functionReturn.objectReturn;

				params[2].evaluateTo(context, functionReturn);
				T c = (T) functionReturn.objectReturn;

				function.accept(a, b, c, this.vector);
				functionReturn.objectReturn = this.vector;
			}
		});
	}

	static <T> void addBinaryToBooleanOpJOML(
		String name,
		VectorType.JOMLVector<T> type,
		boolean inverted,
		ObjectObject2BooleanFunction<T, T> function) {
		// Visus 0.12.0 (V-47): returns a boolean. It was declared as the vector type under the name "equal", which no
		// operator uses, so == and != on vectors did not resolve.
		builder.add(name, new AbstractTypedFunction(
			Type.Boolean,
			new Type[]{type, type}
		) {
			@SuppressWarnings("unchecked")
			@Override
			public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
				params[0].evaluateTo(context, functionReturn);
				T a = (T) functionReturn.objectReturn;

				params[1].evaluateTo(context, functionReturn);
				T b = (T) functionReturn.objectReturn;

				functionReturn.booleanReturn = function.apply(a, b) != inverted;
			}
		});
	}

	static <T extends TypedFunction> void add(String name, T function) {
		builder.add(name, function);
	}

	static void addCast(final String name, final Type from, final Type to, final TypedFunction.Inline inline, final Consumer<FunctionReturn> function) {
		add(name, new TypedFunction() {
			@Override
			public Inline inline() {
				return inline;
			}

			@Override
			public Type getReturnType() {
				return to;
			}

			@Override
			public Parameter[] getParameters() {
				return new Parameter[]{new Parameter(from)};
			}

			@Override
			public void evaluateTo(Expression[] params, FunctionContext context, FunctionReturn functionReturn) {
				params[0].evaluateTo(context, functionReturn);
				function.accept(functionReturn);
			}
		});
	}

	static void addImplicitCast(final Type from, final Type to, final TypedFunction.Inline inline, final Consumer<FunctionReturn> function) {
		addCast("<cast>", from, to, inline, function);
		addExplicitCast(from, to, inline, function);
	}

	static void addExplicitCast(final Type from, final Type to, final TypedFunction.Inline inline, final Consumer<FunctionReturn> function) {
		addCast("to" + to.getClass().getSimpleName(), from, to, inline, function);
	}

	public static void main(String[] args) {
		functions.logAllFunctions();
	}

	interface ObjectObject2BooleanFunction<T, U> {
		boolean apply(T t, U u);
	}

	interface TriConsumer<T, U, V> {
		void accept(T t, U u, V v);
	}

	interface QuadConsumer<T, U, V, W> {
		void accept(T t, U u, V v, W w);
	}
}

