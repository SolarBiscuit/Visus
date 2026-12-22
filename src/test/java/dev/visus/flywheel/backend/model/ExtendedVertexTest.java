package dev.visus.flywheel.backend.model;

import dev.engine_room.flywheel.backend.gl.array.VertexAttribute;
import dev.visus.flywheel.backend.IrisInternalVertex;
import net.irisshaders.iris.vertices.NormI8;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/** Visus 0.12.0: Flywheel's extra vertex data reaches vertex_ext_input.vert as it left the mesh (V-44, V-69). */
class ExtendedVertexTest {
	/** unpackTangentX..W of vertex_ext_input.vert. */
	private static float shaderTangent(int packed, int component) {
		return ((packed >> (component * 8)) & 255) * 0.007874016f - 1.0f;
	}

	@Test
	void tangentsRoundTrip() {
		// Since 0.9.2 every component >= 0 came out as +1.
		for (int i = -127; i <= 127; i++) {
			float x = i / 127.0f;
			for (float w : new float[]{-1.0f, 1.0f}) {
				int packed = IrisExtVertexView.repackTangent(NormI8.pack(x, -x, x * 0.5f, w));
				assertEquals(x, shaderTangent(packed, 0), 0.01f);
				assertEquals(-x, shaderTangent(packed, 1), 0.01f);
				assertEquals(x * 0.5f, shaderTangent(packed, 2), 0.01f);
				assertEquals(w, shaderTangent(packed, 3), 0.001f);
			}
		}
		assertEquals(-1.0f, shaderTangent(IrisExtVertexView.repackTangent(0x80), 0), 0.001f, "-128 stays at -1");
	}

	@Test
	void midBlockRoundTripsAndKeepsTheEmission() {
		for (int b = -128; b <= 127; b++) {
			int packed = IrisExtVertexView.repackMidBlock((b & 255) | (-b & 255) << 8 | 15 << 24);
			assertEquals(b / 64.0f, (packed & 255) * 0.015625f - 2.0f);
			assertEquals((byte) -b / 64.0f, ((packed >> 8) & 255) * 0.015625f - 2.0f);
			assertEquals(15, packed >>> 24);
		}
	}

	@Test
	void theExtendedAttributeIsAnInteger() {
		// location 5 is an ivec4: position, color, tex, light, normal, extend.
		assertInstanceOf(VertexAttribute.Int.class, IrisInternalVertex.EXT_ATTRIBUTES.get(5));
		assertEquals(52, IrisInternalVertex.EXT_STRIDE);
	}
}
