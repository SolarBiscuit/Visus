package net.irisshaders.iris.uniforms;

import com.mojang.math.Axis;
import net.irisshaders.iris.shadows.ShadowMatrices;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.util.Random;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Visus 0.10.0 rewrote the per-frame matrix and celestial suppliers to write into owned objects. These tests hold
 * the new code to the old arithmetic, bit for bit, and check that it no longer allocates.
 */
class FrameUniformMathTest {
	private static final com.sun.management.ThreadMXBean THREADS =
		(com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

	private static Matrix4f random(Random r) {
		Matrix4f m = new Matrix4f();
		m.rotate(r.nextFloat() * 6.28f, r.nextFloat(), r.nextFloat() + 0.1f, r.nextFloat())
			.translate(r.nextFloat() * 200 - 100, r.nextFloat() * 200 - 100, r.nextFloat() * 200 - 100)
			.scale(0.5f + r.nextFloat());
		return m;
	}

	private static void assertBits(Matrix4f expected, Matrix4f actual) {
		float[] e = expected.get(new float[16]);
		float[] a = actual.get(new float[16]);
		for (int i = 0; i < 16; i++) {
			assertEquals(Float.floatToIntBits(e[i]), Float.floatToIntBits(a[i]), "element " + i);
		}
	}

	private static void assertBits(Vector4f expected, Vector4f actual) {
		assertEquals(Float.floatToIntBits(expected.x), Float.floatToIntBits(actual.x));
		assertEquals(Float.floatToIntBits(expected.y), Float.floatToIntBits(actual.y));
		assertEquals(Float.floatToIntBits(expected.z), Float.floatToIntBits(actual.z));
		assertEquals(Float.floatToIntBits(expected.w), Float.floatToIntBits(actual.w));
	}

	/** Bytes this thread allocates running {@code body} {@code n} times, after a warm-up. */
	private static long allocated(int n, Runnable body) {
		for (int i = 0; i < 20_000; i++) body.run();
		long before = THREADS.getCurrentThreadAllocatedBytes();
		for (int i = 0; i < n; i++) body.run();
		return THREADS.getCurrentThreadAllocatedBytes() - before;
	}

	@Test
	void invertedMatchesTheCopyAndInvertItReplaced() {
		Random r = new Random(1);
		Matrix4f[] source = {new Matrix4f()};
		MatrixUniforms.Inverted inverted = new MatrixUniforms.Inverted(() -> source[0]);
		for (int i = 0; i < 500; i++) {
			source[0] = random(r);
			assertBits(new Matrix4f(source[0]).invert(), inverted.get());
		}
	}

	@Test
	void previousReturnsTheParentsLastValueStartingAtIdentity() {
		Random r = new Random(2);
		Matrix4f[] source = {null};
		MatrixUniforms.Previous previous = new MatrixUniforms.Previous(() -> source[0]);
		Matrix4f last = new Matrix4f();
		for (int i = 0; i < 200; i++) {
			source[0] = random(r);
			assertBits(last, previous.get());
			last = new Matrix4f(source[0]);
		}
	}

	@Test
	void orthoIntoMatchesTheAllocatingVersion() {
		Random r = new Random(3);
		Matrix4f dst = new Matrix4f();
		for (int i = 0; i < 200; i++) {
			float half = 16 + r.nextFloat() * 300;
			float near = r.nextFloat() * 10 - 5;
			float far = 50 + r.nextFloat() * 500;
			assertBits(ShadowMatrices.createOrthoMatrix(half, near, far), ShadowMatrices.createOrthoMatrix(half, near, far, dst));
		}
	}

	@Test
	void celestialPositionsMatchTheAxisVersion() {
		Random r = new Random(4);
		CelestialUniforms.Frame scratch = new CelestialUniforms.Frame();
		Vector4f dst = new Vector4f();
		for (int i = 0; i < 500; i++) {
			Matrix4f modelView = random(r);
			float sunPathRotation = r.nextFloat() * 120 - 60;
			float skyAngle = r.nextFloat();
			float y = r.nextBoolean() ? 100.0F : -100.0F;

			// The code before 0.10.0 (getCelestialPosition and getUpPosition), with their inputs passed in.
			Matrix4f celestial = new Matrix4f(modelView);
			celestial.rotate(Axis.YP.rotationDegrees(-90.0F));
			celestial.rotate(Axis.ZP.rotationDegrees(sunPathRotation));
			celestial.rotate(Axis.XP.rotationDegrees(skyAngle * 360.0F));
			Vector4f expected = celestial.transform(new Vector4f(0.0F, y, 0.0F, 0.0F));
			assertBits(expected, CelestialUniforms.celestialPosition(modelView, sunPathRotation, skyAngle, y, scratch, dst));

			Matrix4f preCelestial = new Matrix4f(modelView);
			preCelestial.rotate(Axis.YP.rotationDegrees(-90.0F));
			Vector4f up = preCelestial.transform(new Vector4f(0.0F, 100.0F, 0.0F, 0.0F));
			assertBits(up, CelestialUniforms.upPosition(modelView, scratch, dst));
		}
	}

	@Test
	void cameraIntAndFractMatchTheAllocatingVersions() {
		Random r = new Random(5);
		Vector3i i3 = new Vector3i();
		Vector3f f3 = new Vector3f();
		for (int i = 0; i < 500; i++) {
			Vector3d p = new Vector3d(r.nextDouble() * 6e7 - 3e7, r.nextDouble() * 600 - 64, r.nextDouble() * 6e7 - 3e7);
			assertEquals(CameraUniforms.getCameraPositionInt(p), CameraUniforms.positionInt(p, i3));
			assertEquals(CameraUniforms.getCameraPositionFract(p), CameraUniforms.positionFract(p, f3));
		}
	}

	@Test
	void theSuppliersNoLongerAllocate() {
		Random r = new Random(6);
		Matrix4f source = random(r);
		Supplier<Matrix4f> parent = () -> source;
		MatrixUniforms.Inverted inverted = new MatrixUniforms.Inverted(parent);
		MatrixUniforms.Previous previous = new MatrixUniforms.Previous(parent);
		CelestialUniforms.Frame scratch = new CelestialUniforms.Frame();
		Vector4f dst = new Vector4f();
		Matrix4f ortho = new Matrix4f();

		int n = 100_000;
		long bytes = allocated(n, () -> {
			inverted.get();
			previous.get();
			ShadowMatrices.createOrthoMatrix(160f, -0.05f, 256f, ortho);
			CelestialUniforms.celestialPosition(source, 25f, 0.3f, 100f, scratch, dst);
			CelestialUniforms.upPosition(source, scratch, dst);
		});
		// The same work as it was written before, for the record in the test output.
		long oldBytes = allocated(n, () -> {
			new Matrix4f(source).invert();
			new Matrix4f(source);
			new Matrix4f(source);
			ShadowMatrices.createOrthoMatrix(160f, -0.05f, 256f);
			Matrix4f c = new Matrix4f(source);
			c.rotate(Axis.YP.rotationDegrees(-90.0F)).rotate(Axis.ZP.rotationDegrees(25f)).rotate(Axis.XP.rotationDegrees(0.3f * 360.0F));
			c.transform(new Vector4f(0.0F, 100.0F, 0.0F, 0.0F));
			new Matrix4f(source).rotate(Axis.YP.rotationDegrees(-90.0F)).transform(new Vector4f(0.0F, 100.0F, 0.0F, 0.0F));
		});
		System.out.printf("FrameUniformMath: %.1f bytes per set before, %.1f after%n", (double) oldBytes / n, (double) bytes / n);
		assertTrue(bytes < 4096, "allocated " + bytes + " bytes in " + n + " calls");
	}
}
