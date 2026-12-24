package dev.visus.glsl;

import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor;
import org.anarres.cpp.DefaultPreprocessorListener;
import org.anarres.cpp.Feature;
import org.anarres.cpp.Preprocessor;
import org.anarres.cpp.StringLexerSource;
import org.anarres.cpp.Token;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The own preprocessor must give jcpp's text, byte for byte, or refuse the file. */
class StreamingPreprocessorTest {
	private static final List<StringPair> DEFINES = List.of(new StringPair("MC_VERSION", "12001"), new StringPair("EMPTY", ""),
		new StringPair("QUALITY", "1.0"), new StringPair("SPACED", " a  /* b */ c "), new StringPair("SELF", "SELF + 1"));

	private static void same(String source) {
		assertEquals(JcppProcessor.jcpp(source, DEFINES), new StreamingPreprocessor(DEFINES).shader(source), source);
	}

	private static void refused(String source) {
		assertThrows(StreamingPreprocessor.Unsupported.class, () -> new StreamingPreprocessor(DEFINES).shader(source), source);
		// ... and then the file gets what jcpp gives, or fails as it did.
		assertEquals(outcome(() -> JcppProcessor.jcpp(source, DEFINES)), outcome(() -> new ShaderPreprocessor(DEFINES).process(source)));
	}

	private static String outcome(Supplier<String> run) {
		try {
			return run.get();
		} catch (RuntimeException e) {
			return "failed: " + e.getMessage() + ", " + e.getCause();
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"", "\n", "a", "a\nb", "\n\n\na\n\n",
		// #version and #extension move up, and lose their line breaks
		"#version 330 core // x\n\n\nvoid main() {}\n#extension GL_X : enable\n#if 0\n#extension GL_Y : enable\n#endif\n",
		"  #version 330 /* a */ compatibility\nx\n", "// #version 330\n/* #extension y */\nx\n",
		// continued lines
		"a \\\nb \\\nc\nd\n", "#define A 1 + \\\n  2\nA\n", "#if 0\nx \\\ny\nz\n#endif\nw\n", "// a \\\nb\nc\n", "a\\\n", "#if 0\n a\n b \\\n c\n d\n#endif\n",
		// comments
		"/* a\nb */ #define X 2\nX\n", "/**/x/***//*/ y */z\n", "/* a *\n/ b */ c\n", "#define A /* x */ 1 // y\nA A/* A */A // A\n",
		"#if 0\n /* a\n b */ c\n // d\n#endif /* e\n f */\ng\n", "#ifdef /* a */ MC_VERSION // b\nx\n#endif\n",
		// macros
		"#define F(a, b) a*b+a\nF(1,2) F (x, F(y,z)) F((1,2),3) F(,) F( a  b ,c/**/d)\n", "#define F() x\nF() F( ) F\nF ;F\n",
		"#define F(a) a\nF\n(1)\nF\n\n  x\nF /* y */ z\n", "#define A B\n#define B A\nA B\n", "SELF SELF\n", "EMPTY;SPACED;QUALITY\n",
		"#define F(x) G(x)\n#define G(x) F(x) x\nF(F(1)) G(2)\n", "#define A F\n#define F(x) [x]\nA(1) A (2) A x\n",
		"#define LP (\n#define F(x) [x]\n#define A F LP 1 )\nA\n", "#define P(a,b) a b\nP(P,(1,2)) P(P(1,2),3)\n",
		"#define A 1\n#undef A\nA\n#define A 2\nA\n#undef NONE\n", "#define F(a)a\nF(1)\n", "#define F (a)\nF(1)\n",
		"#define F(a) a\nF(1\n  + 2\n)\nx\n", "#define A\nA A.A xA Ax 1A A1 .A\n",
		// conditions
		"#if MC_VERSION >= 11300 && !defined(X) || defined EMPTY\na\n#elif 1\nb\n#else\nc\n#endif\n", "#if UNKNOWN\na\n#else\nb\n#endif\n",
		"#if 1 ? 2 : 0\na\n#endif\n", "#if -1 < 0 && ~0 == -1 && 7 / 2 * 2 == 6 && 1 << 3 == 8 && (5 & 3 ^ 1 | 8) == 8\na\n#endif\n",
		"#if QUALITY == 1 && 0x1F == 31 && 010 == 8 && 1.9 == 1 && 3u == 3 && .5 == 0\na\n#endif\n", "#if 1 && EMPTY\na\n#else\nb\n#endif\n",
		"#if (EMPTY)\na\n#else\nb\n#endif\n", "#if 0\n#if 1\na\n#else\nb\n#endif\n#elif 0\nc\n#elif 1\nd\n#elif 1\ne\n#else\nf\n#endif\ng\n",
		"#define F(x) (x > 1)\n#if F(2) && !F(1)\na\n#endif\n", "#define D defined X\n#if D\na\n#else\nb\n#endif\n", "#if 0\n#error x\n#include y\n#pragma z\n#endif\n",
		// text jcpp takes for odd tokens
		"don't \"x\n'a' \"b\" 1.5e-3f 0x1Fu 1e 1.x 1..2 a.b @ ` ~ ? ::\n", "a+++b---c<<=1>>=2<=>= == != ^^ &&|| && = %= -> += -=\n", "#\nx\n  #  \n\n\ny\n",
		"#if 0\n  don't\n\t\"a\n #endif\nb\n", "\t \ta\tb \n", "#line 5\nx\n", "..5.QUALITY ...5.QUALITY\n", "#if 0\nx", "#if 0\n#else\nx", "a\0b\n",
	})
	void givesTheTextOfJcpp(String source) {
		same(source);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"#define A a ## b\nA\n", "#define F(x) #x\nF(1)\n", "#define F(x, ...) x\nF(1)\n", "__LINE__\n", "#error x\n", "#pragma x\n", "#include \"x\"\n",
		"#endif\n", "#else\n", "#if 1\n#else\n#else\n#endif\n", "#unknown\n", "#ifdef A x\n#endif\n", "a<:1:>\n", "#if --1\n#endif\n", "#if 1 2\n#endif\n", "#if 1 / 0\n#endif\n", "#ifdef\n#endif\n",
		"#define F(x) x\nF(1,2)\n", "#define F(x) x\nF(1\n", "/* a\n", "a \"\\n\"\n", "a # b\n", "a\rb\n", "\u00e4\n", "a &&= b\n", "#define defined 1\n",
	})
	void leavesTheRestToJcpp(String source) {
		refused(source);
	}

	@Test
	void theMarkersOfIrisAreStillRefused() {
		assertThrows(RuntimeException.class, () -> new ShaderPreprocessor(DEFINES).process("#warning IRIS_JCPP_GLSL_VERSION 1\n"));
	}

	@Test
	void linesAndTextAreTheSame() {
		String text = "#version 330\na\n\n#if 1\nb\n#endif\n";
		assertEquals(new StreamingPreprocessor(DEFINES).shader(text), new StreamingPreprocessor(DEFINES).shader(Arrays.asList(text.split("\n"))));
	}

	@Test
	void oneFileDoesNotChangeTheNext() {
		StreamingPreprocessor preprocessor = new StreamingPreprocessor(DEFINES);
		assertEquals("\n1\n\n", preprocessor.shader("#define A 1\nA\n"));
		assertEquals("A\n\n", preprocessor.shader("A\n"));
		assertThrows(StreamingPreprocessor.Unsupported.class, () -> preprocessor.shader("b\n#error\n"));
		assertEquals("A\n\n", preprocessor.shader("A\n"));
	}

	/** What {@code PropertiesPreprocessor} gives it: no directive is moved, and nothing is added at the end. */
	@Test
	void plainTextGivesTheTextOfJcpp() throws Exception {
		for (int seed = 0; seed < 3000; seed++) {
			String source = new Program(new Random(seed)).text().replace("#version 330", "scale.a = 1");
			String result;
			try {
				result = new StreamingPreprocessor(DEFINES).text(source);
			} catch (StreamingPreprocessor.Unsupported e) {
				continue;
			}
			StringBuilder expected = new StringBuilder();
			try (Preprocessor jcpp = new Preprocessor()) {
				for (StringPair define : DEFINES) jcpp.addMacro(define.key(), define.value());
				jcpp.setListener(new DefaultPreprocessorListener());
				jcpp.addInput(new StringLexerSource(source, true));
				jcpp.addFeature(Feature.KEEPCOMMENTS);
				for (Token token = jcpp.token(); token.getType() != Token.EOF; token = jcpp.token()) expected.append(token.getText());
			}
			assertEquals(expected.toString(), result, "seed " + seed + ":\n" + source);
		}
	}

	/** Programs with macros, blocks, comments and continued lines in any order. Mistakes are rare, but there are some. */
	@Test
	void randomProgramsGiveTheTextOfJcpp() {
		int taken = 0;
		int programs = 12000;
		for (int seed = 0; seed < programs; seed++) {
			String source = new Program(new Random(seed)).text();
			String result;
			try {
				result = new StreamingPreprocessor(DEFINES).shader(source);
			} catch (StreamingPreprocessor.Unsupported e) {
				continue;
			}
			taken++;
			assertEquals(JcppProcessor.jcpp(source, DEFINES), result, "seed " + seed + ":\n" + source);
		}
		assertTrue(taken > programs * 0.6, "only " + taken + " of " + programs + " were taken");
	}

	static final class Program {
		private static final String[] NAMES = {"A", "B", "C", "F", "G", "H", "x", "y", "EMPTY", "SELF", "SPACED", "QUALITY", "MC_VERSION"};
		private static final String[] TEXT = {" ", " ", "  ", "\t", "+", "-", "*", "/", ",", ";", "(", ")", "{", "}", "[", "]", ".", "=", "==", "<", ">=", "<<", "&&",
			"||", "!", "?", ":", "%", "1", "0", "2.5", "1.0f", "0x1F", "3u", ".5", "1e3", "'", "\"s\"", "// c", "/* c */", "/* c\n d */", "\\\n", "vec3", "\n", "\n\n"};
		private final Random random;
		private final StringBuilder out = new StringBuilder();

		Program(Random random) {
			this.random = random;
		}

		private String pick(String[] from) {
			return from[random.nextInt(from.length)];
		}

		private boolean chance(int percent) {
			return random.nextInt(100) < percent;
		}

		String text() {
			if (chance(50)) out.append("#version 330").append(pick(new String[]{"\n", " core\n\n", " // a\n"}));
			int lines = 1 + random.nextInt(12);
			for (int i = 0; i < lines; i++) line(0);
			if (chance(10)) out.append(pick(NAMES)); // no line break at the end
			return out.toString();
		}

		private void line(int depth) {
			int kind = random.nextInt(100);
			if (chance(15)) out.append(pick(new String[]{" ", "\t", "  ", "/* a */ "}));
			if (kind < 25) define();
			else if (kind < 30) out.append("#undef ").append(pick(NAMES)).append('\n');
			else if (kind < 55 && depth < 4) block(depth);
			else if (kind < 57) out.append(pick(new String[]{"#extension GL_A : enable\n", "#\n", "#line 3\n", "#pragma x\n", "#error x\n", "#foo\n"}));
			else textLine();
		}

		private void define() {
			String hash = chance(10) ? "# " : "#";
			out.append(hash).append("define ").append(pick(NAMES));
			int parameters = chance(40) ? random.nextInt(3) : -1;
			if (parameters >= 0) out.append(new String[]{"()", "(a)", "(a, b)"}[parameters]);
			out.append(' ');
			int n = random.nextInt(6);
			for (int i = 0; i < n; i++) {
				if (chance(30) && parameters > 0) out.append(parameters == 2 && chance(50) ? "b" : "a");
				else if (chance(50)) use();
				else out.append(pick(TEXT).replace("\n", ""));
				if (chance(50)) out.append(' ');
			}
			out.append(chance(5) ? " \\\n 1\n" : "\n");
		}

		private void block(int depth) {
			String name = pick(NAMES);
			switch (random.nextInt(4)) {
				case 0 -> out.append("#ifdef ").append(name);
				case 1 -> out.append("#ifndef ").append(name).append(" // c");
				default -> out.append("#if ").append(condition(0));
			}
			out.append('\n');
			body(depth);
			while (chance(30)) {
				out.append("#elif ").append(condition(0)).append('\n');
				body(depth);
			}
			if (chance(50)) {
				out.append("#else\n");
				body(depth);
			}
			if (!chance(2)) out.append(chance(20) ? "  #endif // c\n" : "#endif\n");
		}

		private void body(int depth) {
			int lines = random.nextInt(4);
			for (int i = 0; i < lines; i++) line(depth + 1);
		}

		private String condition(int depth) {
			return switch (random.nextInt(depth > 3 ? 4 : 8)) {
				case 0 -> pick(NAMES);
				case 1 -> "defined " + pick(NAMES);
				case 2 -> "!defined(" + pick(NAMES) + ")";
				case 3 -> String.valueOf(random.nextInt(4));
				case 4 -> "(" + condition(depth + 1) + ")";
				case 5 -> "-" + condition(depth + 1);
				default -> condition(depth + 1) + pick(new String[]{" && ", " || ", "==", " != ", " < ", ">", ">=", "+", "-", " * ", " & ", "|", "^", "<<", chance(10) ? "/" : "+"})
					+ condition(depth + 1);
			};
		}

		private void use() {
			String name = pick(NAMES);
			out.append(name);
			if (chance(40)) {
				if (chance(20)) out.append(' ');
				out.append('(');
				int n = random.nextInt(3);
				for (int i = 0; i < n; i++) {
					if (i > 0) out.append(',');
					if (chance(40)) use();
					else out.append(pick(new String[]{"1", " x ", "(1, 2)", "a b", "", "/* c */ 3"}));
				}
				out.append(')');
			}
		}

		private void textLine() {
			int n = random.nextInt(8);
			for (int i = 0; i < n; i++) {
				if (chance(45)) use();
				else out.append(pick(TEXT));
				if (chance(40)) out.append(' ');
			}
			out.append('\n');
		}
	}
}
