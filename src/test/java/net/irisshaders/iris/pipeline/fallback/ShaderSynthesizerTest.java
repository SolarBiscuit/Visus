package net.irisshaders.iris.pipeline.fallback;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.irisshaders.iris.gl.blending.AlphaTests;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Visus 0.12.0 (V-49): the fog of the program used when a pack has none, as vanilla: mix(color, fog, fogValue * fog.a). */
class ShaderSynthesizerTest {
	@Test
	void fogAlphaScalesTheFog() {
		ShaderAttributeInputs inputs = new ShaderAttributeInputs(DefaultVertexFormat.POSITION_TEX, false, false, false, false);
		for (FogMode mode : new FogMode[]{FogMode.PER_VERTEX, FogMode.PER_FRAGMENT}) {
			String fragment = ShaderSynthesizer.fsh(inputs, mode, AlphaTests.OFF, false, false);
			assertTrue(fragment.contains("color.rgb = mix(color.rgb, FogColor.rgb, (1.0 - fogFactor) * FogColor.a);"), fragment);
		}
	}
}
