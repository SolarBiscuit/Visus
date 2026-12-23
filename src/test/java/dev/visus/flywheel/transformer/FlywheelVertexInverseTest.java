package dev.visus.flywheel.transformer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** V-38: no matrix inverse per vertex, and the uniform is declared exactly when it is used. */
class FlywheelVertexInverseTest {
	private static final String FLYWHEEL = """
		#version 330
		vec4 flw_vertexPos; vec2 flw_vertexTexCoord; vec4 flw_vertexColor; vec3 flw_vertexNormal; vec2 flw_vertexLight;
		uniform mat4 flw_viewProjection;
		void main() { flw_vertexPos = vec4(1.0); }
		""";

	private static String patch(String position) {
		String pack = "#version 330 compatibility\nvoid main() { gl_Position = " + position + "; }\n";
		return new GlslTransformerVertPatcher().patch(pack, FLYWHEEL, false, false, null, true).replaceAll("\\s+", "");
	}

	@Test
	void theInverseIsAUniform() {
		String glsl = patch("gl_ModelViewProjectionMatrix * gl_Vertex");
		assertFalse(glsl.contains("inverse("), glsl);
		assertEquals(2, glsl.split("uniformmat4visus_InvMVP;", -1).length, glsl);
		assertTrue(glsl.contains("visus_InvMVP*flw_viewProjection*flw_vertexPos"), glsl);
	}

	@Test
	void ftransformNeedsNone() {
		assertFalse(patch("ftransform()").contains("visus_InvMVP"));
	}
}
