package net.irisshaders.iris.test.shaderpack;

import com.google.common.collect.ImmutableMap;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.option.OptionAnnotatedSource;
import net.irisshaders.iris.shaderpack.option.OptionSet;
import net.irisshaders.iris.shaderpack.option.values.MutableOptionValues;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;
import net.irisshaders.iris.test.IrisTests;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class OptionApplyTest {
	@Test
	void testOptions() throws IOException {
		Path root = IrisTests.getTestShaderPackPath("options");
		String basicVsh = Files.readString(root.resolve("gbuffers_basic.vsh"));
		String basicFsh = Files.readString(root.resolve("gbuffers_basic.fsh"));

		OptionAnnotatedSource basicVshAnnotated = new OptionAnnotatedSource(basicVsh);
		OptionAnnotatedSource basicFshAnnotated = new OptionAnnotatedSource(basicFsh);

		// TODO: Separate includes will need more complex boolean define reference behavior
		OptionSet basicVshSet = basicVshAnnotated.getOptionSet(
			AbsolutePackPath.fromAbsolutePath("/basic.vsh"),
			basicVshAnnotated.getBooleanDefineReferences().keySet());
		OptionSet basicFshSet = basicFshAnnotated.getOptionSet(
			AbsolutePackPath.fromAbsolutePath("/basic.fsh"),
			basicFshAnnotated.getBooleanDefineReferences().keySet());

		OptionSet.Builder setBuilder = OptionSet.builder();

		setBuilder.addAll(basicVshSet);
		setBuilder.addAll(basicFshSet);

		OptionSet options = setBuilder.build();

		Map<String, String> changes = ImmutableMap.of(
			"SHADOWS", "false",
			"ambientOcclusionLevel", "0.0",
			"shadowDistance", "64",
			"ANNOYING_STUFF", "true",
			"GODRAYS", "16"
		);

		OptionValues values = new MutableOptionValues(options, changes);

		// Upstream printed these; Visus checks them.
		String vsh = basicVshAnnotated.apply(values);
		String fsh = basicFshAnnotated.apply(values);
		Assertions.assertTrue(vsh.contains("#define GODRAYS 16 "), vsh);
		Assertions.assertTrue(vsh.contains("#define ANNOYING_STUFF"), vsh);
		Assertions.assertFalse(vsh.contains("//#define ANNOYING_STUFF"), vsh);
		Assertions.assertTrue(vsh.contains("const int shadowDistance = 64;"), vsh);
		Assertions.assertTrue(fsh.contains("const int shadowDistance = 64;"), fsh);
		Assertions.assertTrue(fsh.contains("const float ambientOcclusionLevel = 0.0;"), fsh);
	}

	@Test
	void testWeirdDefine() {
		testTrivial(
			"#define NAME fine // [fine notfine]",
			ImmutableMap.of("NAME", "notfine"),
			"#define NAME notfine // OptionAnnotatedSource: Changed option\n"
		);
	}

	@Test
	void testWeirdDefine2() {
		testTrivial(
			"#define MODE_DEFAULT MODE_D // [MODE_A MODE_D]",
			ImmutableMap.of("MODE_DEFAULT", "MODE_A"),
			"#define MODE_DEFAULT MODE_A // OptionAnnotatedSource: Changed option\n"
		);
	}

	@Test
	void testNormalDefine() {
		testTrivial(
			"   #define    OPTION       A // [A B C]",
			ImmutableMap.of("OPTION", "C"),
			"#define OPTION C // OptionAnnotatedSource: Changed option\n"
		);
	}

	private void testTrivial(String base, ImmutableMap<String, String> changes, String expected) {
		OptionAnnotatedSource source = new OptionAnnotatedSource(base);
		OptionSet options = source.getOptionSet(
			AbsolutePackPath.fromAbsolutePath("/<hardcoded>"),
			source.getBooleanDefineReferences().keySet());
		OptionValues values = new MutableOptionValues(options, changes);

		Assertions.assertEquals(expected, source.apply(values));
	}
}
