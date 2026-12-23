package net.irisshaders.iris.shadows;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Was a private {@code main()} harness inside ShadowMatrices that nothing ran, and its check was inverted (it printed
 * "failed" when the matrices matched). The model-view case needs PoseStack/Axis and stays for an in-game tier.
 */
class ShadowMatricesTest {
	private static void assertMatrix(Matrix4f expected, Matrix4f actual) {
		assertTrue(expected.equals(actual, 0.0005f), () -> "expected\n" + expected + "got\n" + actual);
	}

	@Test
	void gridSnappingKeepsItsPrecisionFarOut() {
		for (double cell = 0.01; cell < 2; cell += 0.13) {
			assertEquals((float) cell, ShadowMatrices.visus$offsetInCell(5_000_000 + cell, 2), 1e-6f);
			assertEquals((float) -cell, ShadowMatrices.visus$offsetInCell(-5_000_000 - cell, 2), 1e-6f);
		}
	}

	@Test
	void orthoHalfPlane32() {
		assertMatrix(new Matrix4f(
			0.03125f, 0f, 0f, 0f,
			0f, 0.03125f, 0f, 0f,
			0f, 0f, -0.007814026437699795f, 0f,
			0f, 0f, -1.000390648841858f, 1f), ShadowMatrices.createOrthoMatrix(32.0f, 0.05f, 256.0f));
	}

	@Test
	void orthoHalfPlane110() {
		assertMatrix(new Matrix4f(
			0.00909090880304575f, 0, 0, 0,
			0, 0.00909090880304575f, 0, 0,
			0, 0, -0.007814026437699795f, 0,
			0, 0, -1.000390648841858f, 1), ShadowMatrices.createOrthoMatrix(110.0f, 0.05f, 256.0f));
	}

	@Test
	void perspectiveFov90() {
		assertMatrix(new Matrix4f(
			1.0f, 0.0f, 0.0f, 0.0f,
			0.0f, 1.0f, 0.0f, 0.0f,
			0.0f, 0.0f, -1.0003906f, -1.0f,
			0.0f, 0.0f, -0.10001954f, 0.0f), ShadowMatrices.createPerspectiveMatrix(90.0f));
	}
}
