package dev.visus.debug;

import com.google.common.collect.ImmutableList;
import dev.visus.glsl.ShaderPreprocessor;
import io.github.douira.glsl_transformer.ast.print.PrintType;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.include.IncludeGraph;
import net.irisshaders.iris.shaderpack.include.IncludeProcessor;
import net.irisshaders.iris.test.IrisTests;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An error names the file and line the author wrote, with the pack broken_lines: files in files, macros, a skipped branch. */
class PackErrorsTest {
	private static final AbsolutePackPath PROGRAM = AbsolutePackPath.fromAbsolutePath("/composite.fsh");

	@BeforeAll
	static void config() throws Exception {
		IrisTests.ensureConfig();
	}

	private record Loaded(PackSource source, String text) {
	}

	private static Loaded load() {
		IncludeProcessor includes = new IncludeProcessor(new IncludeGraph(IrisTests.getTestShaderPackPath("broken_lines"), ImmutableList.of(PROGRAM)));
		List<String> lines = includes.getIncludedFile(PROGRAM);
		ShaderPreprocessor preprocessor = new ShaderPreprocessor(IrisTests.TEST_ENVIRONMENT_DEFINES);
		String text = preprocessor.process(lines);
		return new Loaded(new PackSource("/composite.fsh", lines, includes.visus$origins(PROGRAM), preprocessor.origins(lines, text)), text);
	}

	private static int lineWith(String text, String part) {
		List<String> lines = text.lines().toList();
		for (int i = 0; i < lines.size(); i++) if (lines.get(i).contains(part)) return i + 1;
		throw new AssertionError(part + " is not in\n" + text);
	}

	private static String written(Loaded pack, String part) {
		return pack.source.written().get(pack.source.index(lineWith(pack.text, part))).toString();
	}

	@Test
	void everyLineKnowsItsFile() {
		Loaded pack = load();
		assertEquals("/composite.fsh:1", written(pack, "#version"));
		assertEquals("/composite.fsh:4", written(pack, "uniform sampler2D"));
		assertEquals("/lib/curve.glsl:2", written(pack, "float curve"));
		assertEquals("/lib/curve.glsl:4", written(pack, "3.0 - 2.0"));
		assertEquals("/lib/light.glsl:4", written(pack, "float shade"), "a line changed by macros");
		assertEquals("/lib/light.glsl:5", written(pack, "undeclaredName"));
		assertEquals("/composite.fsh:13", written(pack, "texture(colortex0"));
		assertFalse(pack.text.contains("unused"));
	}

	/** Lines the preprocessor changes must not shift the ones after them, also when a file needs jcpp. */
	@Test
	void eachPlainLineMapsToItself() {
		List<String> lines = List.of("#version 330", "", "/* a", "b */ int one;", "#define F(x) x", "F(int", "two);", "#if 0", "int no;", "#endif",
			"int \\", "three;", "#extension GL_ARB_gpu_shader5 : enable", "int four;");
		ShaderPreprocessor preprocessor = new ShaderPreprocessor(IrisTests.TEST_ENVIRONMENT_DEFINES);
		String text = preprocessor.process(lines);
		int[] origins = preprocessor.origins(lines, text);
		assertEquals(0, origins[lineWith(text, "#version") - 1]);
		assertEquals(12, origins[lineWith(text, "#extension") - 1]);
		assertEquals(3, origins[lineWith(text, "int one") - 1]);
		assertEquals(5, origins[lineWith(text, "two") - 1]);
		assertEquals(10, origins[lineWith(text, "three") - 1]);
		assertEquals(13, origins[lineWith(text, "int four") - 1]);

		List<String> forJcpp = List.of("#version 330", "#define G(a) a##b", "int G(x);", "int five;");
		String viaJcpp = preprocessor.process(forJcpp);
		assertEquals(3, preprocessor.origins(forJcpp, viaJcpp)[lineWith(viaJcpp, "int five") - 1]);
	}

	@Test
	void parseError() {
		Loaded pack = load();
		String broken = pack.text.replace("(3.0 - 2.0 * x)", "(3.0 - 2.0 * x");
		RuntimeException e = assertThrows(RuntimeException.class, () -> new SingleASTTransformer<>(tree -> {
		}).transform(broken));
		String log = e.getMessage() + "\n" + (e.getCause() == null ? "" : e.getCause().getMessage());
		List<PackErrors.Place> places = PackErrors.parsed(pack.source, PackErrors.parserLog(log));
		assertEquals(1, places.size(), log);
		assertEquals("/lib/curve.glsl:4", places.get(0).where());
		assertTrue(places.get(0).exact());
		assertFalse(places.get(0).message().contains("expecting {"), places.get(0).message());
	}

	@Test
	void driverError() {
		Loaded pack = load();
		SingleASTTransformer<?> printer = new SingleASTTransformer<>(tree -> {
		});
		printer.setPrintType(PrintType.SIMPLE);
		// What the rewriting does to every program: new lines on top, and other names for what GLSL 330 core does not have.
		String sent = printer.transform(pack.text).replaceFirst("\n", "\nuniform mat4 iris_ModelViewMat;\nuniform float iris_FogDensity;\n");
		int line = lineWith(sent, "undeclaredName");
		for (String log : List.of("0(" + line + ") : error C1503: undefined variable \"undeclaredName\"\n",
			"ERROR: 0:" + line + ": 'undeclaredName' : undeclared identifier \nERROR: 1 compilation errors. No code generated.\n",
			"0:" + line + "(38): error: `undeclaredName' undeclared\n",
			"ERROR: 0:" + line + ": 'undeclaredName' : undeclared identifier \nERROR: 0:" + line + ": '' : compilation terminated \n")) {
			List<PackErrors.Place> places = PackErrors.compiled(pack.source, pack.text, sent, PackErrors.driverLog(log));
			assertEquals(1, places.size(), log);
			assertEquals("/lib/light.glsl:5", places.get(0).where());
			assertFalse(places.get(0).exact());
			assertTrue(places.get(0).message().contains("undeclaredName"));
		}
		// A statement written over two lines is the first of them.
		assertEquals("/composite.fsh:14", PackErrors.compiled(pack.source, pack.text, sent,
			List.of(new PackErrors.Complaint(lineWith(sent, "color.rgb = applyLight"), "x"))).get(0).where());
		// Code the pack did not write has no place in it.
		assertEquals(List.of(), PackErrors.compiled(pack.source, pack.text, sent, List.of(new PackErrors.Complaint(lineWith(sent, "iris_FogDensity"), "x"))));
	}

	@Test
	void warningsAreNoErrors() {
		assertEquals(List.of(new PackErrors.Complaint(7, "error C0000: syntax error")),
			PackErrors.driverLog("0(3) : warning C7050: \"a\" might be used before being initialized\n0(7) : error C0000: syntax error\n"));
	}
}
