package net.irisshaders.iris.test.shaderpack;

import com.google.common.collect.ImmutableList;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.include.FileNode;
import net.irisshaders.iris.shaderpack.include.IncludeGraph;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.parsing.ConstDirectiveParser;
import net.irisshaders.iris.shaderpack.parsing.DispatchingDirectiveHolder;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.test.IrisTests;
import org.joml.Vector2f;
import org.joml.Vector3i;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Visus 0.15.0: a mistake in one line of a pack is logged. Each of these stopped the pack from loading before. */
class PackMistakesTest {
	private static Map<Integer, AbsolutePackPath> includes(String... lines) {
		return new FileNode(AbsolutePackPath.fromAbsolutePath("/world0/final.fsh"), ImmutableList.copyOf(lines)).getIncludes();
	}

	@Test
	void includeWithoutAFile() {
		assertEquals(Map.of(4, AbsolutePackPath.fromAbsolutePath("/lib/a.glsl")),
			includes("#include", "#include ", "#include \"", "#include \"\"", "#include \"/lib/a.glsl\""));
	}

	private static List<Object> directives(String source) {
		List<Object> found = new ArrayList<>();
		DispatchingDirectiveHolder holder = new DispatchingDirectiveHolder();
		holder.acceptConstVec2Directive("a", v -> found.add(new Vector2f(v)));
		holder.acceptConstIVec3Directive("b", v -> found.add(new Vector3i(v)));
		holder.acceptConstVec4Directive("c", v -> found.add(new Vector4f(v)));
		ConstDirectiveParser.findDirectives(source).forEach(holder::processDirective);
		return found;
	}

	@Test
	void constantsWithAWrongValue() {
		for (String value : new String[]{"0", "vec", "vec2", "vec2(", "vec2)", "vec2()", "vec2(1.0)", "vec2(x, y)", "ivec3", "ivec3(1, 2)", "vec4(1.0)"}) {
			assertEquals(List.of(), directives("const vec2 a = " + value + ";\nconst ivec3 b = " + (value.startsWith("vec2(x") ? "ivec3(x, y, z)" : value)
				+ ";\nconst vec4 c = " + value + ";\n"), value);
		}
	}

	@Test
	void aFourthNumberIsMissing() {
		assertEquals(List.of(), directives("const vec4 c = vec4(1, 2, 3);\n"));
	}

	@Test
	void constantsStillReadAsBefore() {
		assertEquals(List.of(new Vector2f(1, 0.5f), new Vector3i(1, 2, 3), new Vector4f(1, 2, 3, 4)),
			directives("const vec2 a = vec2(1.0, 0.5);\nconst ivec3 b = ivec3( 1,2 , 3 );\nconst vec4 c = vec4(1, 2, 3, 4);\n"));
		// Wrong types and spare arguments were logged and then used; packs may rely on it.
		assertEquals(List.of(new Vector3i(8, 8, 1), new Vector2f(1, 2)), directives("const ivec3 b = uvec3(8, 8, 1);\nconst vec2 a = vec2(1, 2, 3);\n"));
	}

	private static ShaderProperties properties(Path folder, String text) throws Exception {
		IrisTests.ensureConfig();
		return new ShaderProperties(text, new ShaderPackOptions(new IncludeGraph(folder, ImmutableList.of()), Map.of()), IrisTests.TEST_ENVIRONMENT_DEFINES);
	}

	@Test
	void linesOfShadersProperties(@TempDir Path folder) throws Exception {
		ShaderProperties read = properties(folder, """
			image.first = none rgba rgba8
			image.second = none rgba rgba8 unsigned_byte true false many
			blend.composite = one zero
			blend.final = no such mode at
			flip.composite = true
			texture.composite = a.png
			program.composite = true
			indirect.composite = 1
			image.good = sampler rgba rgba8 unsigned_byte true false 4 4
			""");
		assertEquals(1, read.getIrisCustomImages().size());
		assertEquals("sampler", read.getIrisCustomImages().get(0).samplerName());
		assertTrue(read.getBlendModeOverrides().isEmpty());
	}

	@Test
	void whatIrisRefusesOnPurposeStillStopsTheLoad(@TempDir Path folder) {
		assertThrows(RuntimeException.class, () -> properties(folder, "particles.ordering = sideways\n"));
	}
}
