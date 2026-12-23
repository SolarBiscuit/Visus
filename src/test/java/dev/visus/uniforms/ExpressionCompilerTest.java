package dev.visus.uniforms;

import kroppeb.stareval.expression.Expression;
import kroppeb.stareval.function.FunctionContext;
import kroppeb.stareval.function.FunctionReturn;
import kroppeb.stareval.function.Type;
import kroppeb.stareval.parser.Parser;
import kroppeb.stareval.resolver.ExpressionResolver;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.parsing.IrisFunctions;
import net.irisshaders.iris.parsing.IrisOptions;
import net.irisshaders.iris.parsing.MatrixType;
import net.irisshaders.iris.parsing.VectorType;
import net.irisshaders.iris.uniforms.custom.cached.BooleanCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.Float2VectorCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.Float3VectorCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.Float4MatrixCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.Float4VectorCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.FloatCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.Int2VectorCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.Int3VectorCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.IntCachedUniform;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Visus 0.14.0: a compiled custom uniform gives the same bits as stareval's tree, frame after frame. */
class ExpressionCompilerTest {
	/** Named uniforms with random values. */
	private static final class Variables implements FunctionContext {
		final Map<String, CachedUniform> uniforms = new LinkedHashMap<>();
		final Random random;

		Variables(long seed) {
			random = new Random(seed);
		}

		private float nextFloat() {
			return switch (random.nextInt(12)) {
				case 0 -> 0.0f;
				case 1 -> -0.0f;
				case 2 -> Float.NaN;
				case 3 -> Float.POSITIVE_INFINITY;
				case 4 -> random.nextInt(5) - 2;
				default -> (random.nextFloat() - 0.5f) * 200;
			};
		}

		private int nextInt() {
			return random.nextInt(8) == 0 ? random.nextInt() : random.nextInt(9) - 4;
		}

		void add(String name, Type type) {
			UniformUpdateFrequency f = UniformUpdateFrequency.PER_FRAME;
			CachedUniform u;
			if (type == Type.Float) u = new FloatCachedUniform(name, f, this::nextFloat);
			else if (type == Type.Int) u = new IntCachedUniform(name, f, this::nextInt);
			else if (type == Type.Boolean) u = new BooleanCachedUniform(name, f, random::nextBoolean);
			else if (type == VectorType.VEC2) u = new Float2VectorCachedUniform(name, f, () -> new Vector2f(nextFloat(), nextFloat()));
			else if (type == VectorType.VEC3) u = new Float3VectorCachedUniform(name, f, () -> new Vector3f(nextFloat(), nextFloat(), nextFloat()));
			else if (type == VectorType.VEC4) u = new Float4VectorCachedUniform(name, f, () -> new Vector4f(nextFloat(), nextFloat(), nextFloat(), nextFloat()));
			else if (type == VectorType.I_VEC2) u = new Int2VectorCachedUniform(name, f, () -> new Vector2i(nextInt(), nextInt()));
			else if (type == VectorType.I_VEC3) u = new Int3VectorCachedUniform(name, f, () -> new Vector3i(nextInt(), nextInt(), nextInt()));
			else u = new Float4MatrixCachedUniform(name, f, () -> new Matrix4f().m00(nextFloat()).m13(nextFloat()).m30(nextFloat()));
			uniforms.put(name, u);
		}

		Type type(String name) {
			CachedUniform u = uniforms.get(name);
			return u == null ? null : u.getType();
		}

		void update() {
			uniforms.values().forEach(CachedUniform::update);
		}

		@Override
		public Expression getVariable(String name) {
			return uniforms.get(name);
		}

		@Override
		public boolean hasVariable(String name) {
			return uniforms.containsKey(name);
		}
	}

	private static Expression resolve(Type type, String source, Variables variables) throws Exception {
		return new ExpressionResolver(IrisFunctions.functions, variables::type).resolveExpression(type, Parser.parse(source, IrisOptions.options));
	}

	private static Object value(Type type, FunctionReturn r) {
		if (type == Type.Float) return Float.floatToIntBits(r.floatReturn);
		if (type == Type.Int) return r.intReturn;
		if (type == Type.Boolean) return r.booleanReturn;
		return String.valueOf(bits(r.objectReturn));
	}

	private static Object bits(Object v) {
		if (v instanceof Vector2f a) return Arrays.asList(Float.floatToIntBits(a.x), Float.floatToIntBits(a.y));
		if (v instanceof Vector3f a) return Arrays.asList(Float.floatToIntBits(a.x), Float.floatToIntBits(a.y), Float.floatToIntBits(a.z));
		if (v instanceof Vector4f a) return Arrays.asList(Float.floatToIntBits(a.x), Float.floatToIntBits(a.y), Float.floatToIntBits(a.z), Float.floatToIntBits(a.w));
		return v;
	}

	/** Every source resolved twice (functions like smooth keep a state per call), one side compiled, over some frames. */
	private static void assertSame(List<String> sources, List<Type> types, Variables variables, int frames) throws Throwable {
		List<Expression> expected = new ArrayList<>();
		List<Expression> toCompile = new ArrayList<>();
		for (int i = 0; i < sources.size(); i++) {
			expected.add(resolve(types.get(i), sources.get(i), variables));
			toCompile.add(resolve(types.get(i), sources.get(i), variables));
		}
		List<Expression> compiled = ExpressionCompiler.compile(toCompile, types, variables);
		FunctionReturn a = new FunctionReturn();
		FunctionReturn b = new FunctionReturn();
		for (int frame = 0; frame < frames; frame++) {
			variables.update();
			for (int i = 0; i < sources.size(); i++) {
				Type type = types.get(i);
				expected.get(i).evaluateTo(variables, a);
				Object want = value(type, a);
				compiled.get(i).evaluateTo(variables, b);
				assertEquals(want, value(type, b), "frame " + frame + ": " + sources.get(i));
			}
		}
	}

	/** Random sources of a given type. */
	private static final class Generator {
		final Random random;

		Generator(long seed) {
			random = new Random(seed);
		}

		private String pick(String... options) {
			return options[random.nextInt(options.length)];
		}

		String make(Type type, int depth) {
			if (type == Type.Float) return makeFloat(depth);
			if (type == Type.Int) return makeInt(depth);
			if (type == Type.Boolean) return makeBoolean(depth);
			return makeVector(depth);
		}

		String makeFloat(int depth) {
			if (depth <= 0) {
				return pick("f0", "f1", "f2", "0.5", "2.0", "0.0", "v3.x", "v3.z", "m.0.x");
			}
			String a = makeFloat(depth - 1);
			String b = makeFloat(depth - 1);
			return switch (random.nextInt(14)) {
				case 0 -> "(" + a + " + " + b + ")";
				case 1 -> "(" + a + " - " + b + ")";
				case 2 -> "(" + a + " * " + b + ")";
				case 3 -> "(" + a + " / " + b + ")";
				case 4 -> pick("sin", "cos", "sqrt", "exp", "log", "floor", "ceil", "abs", "frac", "signum") + "(" + a + ")";
				case 5 -> pick("min", "max", "pow", "atan2", "fmod") + "(" + a + ", " + b + ")";
				case 6 -> pick("min", "max") + "(" + a + ", " + b + ", " + makeFloat(depth - 1) + ", f1)";
				case 7 -> pick("clamp", "mix") + "(" + a + ", " + b + ", " + makeFloat(depth - 1) + ")";
				case 8 -> "if(" + makeBoolean(depth - 1) + ", " + a + ", " + b + ")";
				case 9 -> "if(" + makeBoolean(depth - 1) + ", " + a + ", " + makeBoolean(depth - 1) + ", " + b + ", " + makeFloat(depth - 1) + ")";
				case 10 -> "smooth(" + a + ", " + pick("0.0", "2.0", "f2") + ")";
				case 11 -> "smooth(" + random.nextInt(50) + ", " + a + ", 6, 12)";
				case 12 -> "(-" + a + ")";
				default -> "smooth(" + a + ", f1, " + b + ")";
			};
		}

		String makeInt(int depth) {
			if (depth <= 0) {
				return pick("i0", "i1", "3", "1", "0", "7");
			}
			String a = makeInt(depth - 1);
			String b = makeInt(depth - 1);
			return switch (random.nextInt(8)) {
				case 0 -> "(" + a + " + " + b + ")";
				case 1 -> "(" + a + " * " + b + ")";
				case 2 -> "(" + a + " % " + b + ")";
				case 3 -> "fmod(" + a + ", " + b + ")";
				case 4 -> pick("min", "max") + "(" + a + ", " + b + ", i1)";
				case 5 -> "clamp(" + a + ", " + b + ", 5)";
				case 6 -> "if(" + makeBoolean(depth - 1) + ", " + a + ", " + b + ")";
				default -> "(" + a + " - " + b + ")";
			};
		}

		String makeBoolean(int depth) {
			if (depth <= 0) {
				return pick("b0", "b1");
			}
			return switch (random.nextInt(7)) {
				case 0 -> "(" + makeFloat(depth - 1) + pick(" < ", " > ", " <= ", " >= ") + makeFloat(depth - 1) + ")";
				case 1 -> "(" + makeInt(depth - 1) + pick(" < ", " == ", " != ") + makeInt(depth - 1) + ")";
				case 2 -> "(" + makeBoolean(depth - 1) + pick(" && ", " || ") + makeBoolean(depth - 1) + ")";
				case 3 -> "(!" + makeBoolean(depth - 1) + ")";
				case 4 -> "in(" + makeFloat(depth - 1) + ", 0.0, " + makeFloat(depth - 1) + ", 2.0)";
				case 5 -> "between(" + makeFloat(depth - 1) + ", " + makeFloat(depth - 1) + ", f1)";
				default -> "(" + makeVector(depth - 1) + pick(" == ", " != ") + "v3)";
			};
		}

		String makeVector(int depth) {
			if (depth <= 0) {
				return pick("v3", "vec3(f0, f1, 1.0)");
			}
			return switch (random.nextInt(4)) {
				case 0 -> "(" + makeVector(depth - 1) + pick(" + ", " * ") + makeVector(depth - 1) + ")";
				case 1 -> "vec3(" + makeFloat(depth - 1) + ", " + makeFloat(depth - 1) + ", " + makeFloat(depth - 1) + ")";
				case 2 -> "if(" + makeBoolean(depth - 1) + ", " + makeVector(depth - 1) + ", " + makeVector(depth - 1) + ")";
				default -> "max(" + makeVector(depth - 1) + ", v3)";
			};
		}
	}

	private static Variables variables(long seed) {
		Variables v = new Variables(seed);
		for (String name : new String[]{"f0", "f1", "f2"}) v.add(name, Type.Float);
		for (String name : new String[]{"i0", "i1"}) v.add(name, Type.Int);
		for (String name : new String[]{"b0", "b1"}) v.add(name, Type.Boolean);
		v.add("v3", VectorType.VEC3);
		v.add("m", MatrixType.MAT4);
		return v;
	}

	@Test
	void tenThousandRandomExpressionsGiveTheSameBits() throws Throwable {
		Generator generator = new Generator(140);
		Variables variables = variables(141);
		Type[] kinds = {Type.Float, Type.Float, Type.Int, Type.Boolean, VectorType.VEC3};
		int made = 0;
		int unresolved = 0;
		while (made < 10_000) {
			List<String> sources = new ArrayList<>();
			List<Type> types = new ArrayList<>();
			while (sources.size() < 250) {
				Type type = kinds[generator.random.nextInt(kinds.length)];
				String source = generator.make(type, 1 + generator.random.nextInt(3));
				try {
					resolve(type, source, variables);
				} catch (RuntimeException e) {
					// Ambiguous for stareval itself, or a function it does not have.
					if (unresolved++ < 5) System.out.println("Not resolved: " + source + ": " + e.getMessage());
					continue;
				}
				sources.add(source);
				types.add(type);
			}
			assertSame(sources, types, variables, 4);
			made += sources.size();
		}
		System.out.println("Random expressions compared: " + made + ", not resolved by stareval: " + unresolved);
		assertTrue(unresolved < made / 5, unresolved + " of the generated sources did not resolve");
	}

	@Test
	void smoothInABranchNotTakenKeepsItsState() throws Throwable {
		List<String> sources = List.of("if(b0, smooth(f0, 2.0), 1.0)", "if(b0 && smooth(f0, 2.0) > 1.0, 1.0, smooth(f1, 3.0))");
		assertSame(sources, List.of(Type.Float, Type.Float), variables(5), 200);
	}

	@Test
	void anExpressionTooLongForOneMethodIsSplit() throws Throwable {
		StringBuilder source = new StringBuilder("f0");
		for (int i = 0; i < 300; i++) {
			source.append(i % 3 == 0 ? " + f1" : i % 3 == 1 ? " * 0.99" : " - f2");
		}
		assertSame(List.of(source.toString()), List.of(Type.Float), variables(6), 10);
	}

	@Test
	void aZeroDivisorOrAnEmptyRangeDoesNotThrow() throws Throwable {
		// Before 0.14.0: ArithmeticException and IllegalArgumentException, in the middle of a frame.
		FunctionReturn r = new FunctionReturn();
		Variables v = variables(7);
		for (String source : new String[]{"i0 % 0", "fmod(i0, 0)", "randomInt(0)"}) {
			resolve(Type.Int, source, v).evaluateTo(v, r);
			assertEquals(0, r.intReturn, source);
		}
		resolve(Type.Int, "randomInt(5, 5)", v).evaluateTo(v, r);
		assertEquals(5, r.intReturn);
	}

	@Test
	void randomAndSmoothAreNotPure() throws Exception {
		Variables v = variables(8);
		for (String source : new String[]{"random()", "random(0.0, 1.0)", "smooth(f0, 1.0)", "1.0 + random()"}) {
			assertFalse(UniformExpression.isPure(resolve(Type.Float, source, v)), source);
		}
		assertFalse(UniformExpression.isPure(resolve(Type.Int, "randomInt(4)", v)));
		assertTrue(UniformExpression.isPure(resolve(Type.Float, "sin(f0) + f1", v)));
	}

	/**
	 * The custom uniforms of real packs. Their files are not in the repository: set VISUS_PACK_PROPERTIES to a folder
	 * with preprocessed shaders.properties files (offline_t1.py leaves them in ~/.cache/visus-offline-t1/&lt;version&gt;).
	 */
	@Test
	void theUniformsOfRealPacksGiveTheSameBits() throws Throwable {
		String folder = System.getenv("VISUS_PACK_PROPERTIES");
		assumeTrue(folder != null, "VISUS_PACK_PROPERTIES is not set");
		Map<String, Type> builtIn = builtInUniforms();
		List<Path> files;
		try (Stream<Path> walk = Files.walk(Path.of(folder))) {
			files = walk.filter(p -> p.getFileName().toString().equals("preprocessed.properties")).sorted().toList();
		}
		assertTrue(files.size() >= 5, "packs: " + files);
		Map<String, Type> names = Map.of("float", Type.Float, "int", Type.Int, "bool", Type.Boolean,
			"vec2", VectorType.VEC2, "vec3", VectorType.VEC3, "vec4", VectorType.VEC4);
		Pattern line = Pattern.compile("(?:uniform|variable)\\.(\\w+)\\.(\\w+)\\s*=\\s*(.+)");
		int total = 0;
		List<String> skipped = new ArrayList<>();
		for (Path file : files) {
			Variables variables = new Variables(9);
			builtIn.forEach(variables::add);
			List<String> sources = new ArrayList<>();
			List<Type> types = new ArrayList<>();
			List<String[]> found = new ArrayList<>();
			for (String l : Files.readString(file).replaceAll("\\\\\\s*\\n", " ").split("\\R")) {
				Matcher m = line.matcher(l.trim());
				if (m.matches()) {
					found.add(new String[]{m.group(1), m.group(2), m.group(3)});
					// Other custom uniforms are inputs here; their values are random too.
					variables.add(m.group(2), names.get(m.group(1)));
				}
			}
			for (String[] f : found) {
				// Defines the game fills in (IrisDefines); their values do not matter here.
				Matcher define = Pattern.compile("\\b(?:BIOME|CAT|PPT)_\\w+").matcher(f[2]);
				while (define.find()) variables.add(define.group(), Type.Int);
				try {
					resolve(names.get(f[0]), f[2], variables);
				} catch (RuntimeException e) {
					// As in the game, which logs and drops it: a uniform of a newer Iris, like endFlashIntensity.
					skipped.add(f[1] + ": " + e.getMessage());
					continue;
				}
				sources.add(f[2]);
				types.add(names.get(f[0]));
			}
			assertSame(sources, types, variables, 50);
			total += sources.size();
		}
		System.out.println("Pack expressions compared: " + total + " from " + files.size() + " packs");
		assertTrue(total > 100 && skipped.size() < 10, total + " compared, skipped " + skipped);
	}

	/** Name and type of every uniform Iris defines, read from the source. */
	private static Map<String, Type> builtInUniforms() throws Exception {
		Map<String, Type> kinds = Map.of("1f", Type.Float, "1i", Type.Int, "1b", Type.Boolean, "2i", VectorType.I_VEC2,
			"2f", VectorType.VEC2, "3d", VectorType.VEC3, "3f", VectorType.VEC3, "Truncated3f", VectorType.VEC3,
			"3i", VectorType.I_VEC3, "4f", VectorType.VEC4);
		Pattern call = Pattern.compile("uniform(1f|1i|1b|2i|2f|3d|3f|Truncated3f|3i|4f)\\([\\w.]+, \"(\\w+)\"");
		Map<String, Type> result = new LinkedHashMap<>();
		try (Stream<Path> walk = Files.walk(Path.of("src/main/java/net/irisshaders/iris/uniforms"))) {
			for (Path p : walk.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
				Matcher m = call.matcher(Files.readString(p));
				while (m.find()) result.put(m.group(2), kinds.get(m.group(1)));
			}
		}
		for (String m : new String[]{"gbufferModelView", "gbufferProjection", "shadowModelView", "shadowProjection"}) {
			result.put(m, MatrixType.MAT4);
			result.put(m + "Inverse", MatrixType.MAT4);
		}
		result.put("gbufferPreviousModelView", MatrixType.MAT4);
		result.put("gbufferPreviousProjection", MatrixType.MAT4);
		return result;
	}
}
