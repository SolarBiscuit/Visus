package net.irisshaders.iris.test.shaderpack;

import net.irisshaders.iris.shaderpack.parsing.ConstDirectiveParser;
import net.irisshaders.iris.shaderpack.parsing.DispatchingDirectiveHolder;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.test.IrisTests;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Upstream Iris test; it reads the directive as ProgramSet does, without a ShaderPack (which needs a GL driver). */
public class AmbientOcclusionBoundsTest {
	@Test
	void testAmbientOcclusionBounds() throws IOException {
		String source = Files.readString(IrisTests.getTestShaderPackPath("ambient_occlusion_out_of_bounds").resolve("gbuffers_basic.fsh"));
		PackDirectives directives = new PackDirectives(Set.of(), ShaderProperties.empty());
		DispatchingDirectiveHolder holder = new DispatchingDirectiveHolder();
		directives.acceptDirectivesFrom(holder);
		ConstDirectiveParser.findDirectives(source).forEach(holder::processDirective);

		assertEquals(1.0f, directives.getAmbientOcclusionLevel()); // the pack asks for 2.0
	}
}
