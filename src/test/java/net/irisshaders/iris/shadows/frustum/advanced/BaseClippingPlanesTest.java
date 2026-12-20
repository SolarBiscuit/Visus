package net.irisshaders.iris.shadows.frustum.advanced;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** V-04: clip planes for every depth convention, and the infinite far plane. */
class BaseClippingPlanesTest {
	private static final float FOV = (float) Math.toRadians(70);
	private static final float ASPECT = 16.0f / 9.0f;
	private static final float NEAR = 0.05f;

	private static boolean inside(BaseClippingPlanes p, float x, float y, float z) {
		Vector4f point = new Vector4f(x, y, z, 1.0f);

		for (int i = 0; i < 6; i++) {
			if (!p.isDegenerate(i) && p.getPlanes()[i].dot(point) < 0) {
				return false;
			}
		}

		return true;
	}

	private static void assertBoundsFrustum(Matrix4f projection, boolean expectFarPlane) {
		BaseClippingPlanes p = new BaseClippingPlanes(new Matrix4f(), projection);

		for (int i = 0; i < 4; i++) {
			assertFalse(p.isDegenerate(i), "side plane " + i);
		}

		assertTrue(inside(p, 0, 0, -10), "a point straight ahead is inside");
		assertTrue(inside(p, 1, -1, -50), "a point slightly off-centre is inside");
		assertFalse(inside(p, 0, 0, 10), "a point behind the camera is outside");
		assertFalse(inside(p, 100, 0, -10), "a point far to the side is outside");

		if (expectFarPlane) {
			assertFalse(inside(p, 0, 0, -5000), "a point beyond the far plane is outside");
		}
	}

	@Test
	void openGlDepthRange() {
		assertBoundsFrustum(new Matrix4f().setPerspective(FOV, ASPECT, NEAR, 1000.0f, false), true);
	}

	@Test
	void zeroToOneDepthRange() {
		assertBoundsFrustum(new Matrix4f().setPerspective(FOV, ASPECT, NEAR, 1000.0f, true), true);
	}

	@Test
	void reversedZInfiniteFar() {
		// JOML: zNear = +Inf with zZeroToOne gives the reversed-Z infinite projection used by MC 26.x.
		assertBoundsFrustum(new Matrix4f().setPerspective(FOV, ASPECT, Float.POSITIVE_INFINITY, NEAR, true), false);
	}

	@Test
	void exactInfiniteFarPlaneIsFlaggedAndIgnored() {
		// Exact infinite-far OpenGL projection (m22 = -1, m32 = -2n): far - w has a zero normal.
		Matrix4f infinite = new Matrix4f().setPerspective(FOV, ASPECT, NEAR, 1000.0f, false);
		infinite.m22(-1.0f).m32(-2.0f * NEAR);
		BaseClippingPlanes p = new BaseClippingPlanes(new Matrix4f(), infinite);
		boolean anyDegenerate = false;

		for (int i = 0; i < 6; i++) {
			anyDegenerate |= p.isDegenerate(i);
		}

		assertTrue(anyDegenerate, "the infinite far plane must be flagged");
		assertBoundsFrustum(infinite, false);
	}

	@Test
	void finiteProjectionsHaveNoDegeneratePlanes() {
		for (Matrix4f m : new Matrix4f[]{
			new Matrix4f().setPerspective(FOV, ASPECT, NEAR, 512.0f, false),
			new Matrix4f().setPerspective(FOV, ASPECT, NEAR, 200_000.0f, false),
			new Matrix4f().setOrtho(-100, 100, -100, 100, -200, 200)}) {
			BaseClippingPlanes p = new BaseClippingPlanes(new Matrix4f(), m);

			for (int i = 0; i < 6; i++) {
				assertFalse(p.isDegenerate(i), "plane " + i + " of " + m);
			}
		}
	}

	/** Visus 0.11.0: the plane scratch is shared, so a frustum must not change when the next one is built. */
	@Test
	void aFrustumKeepsItsPlanesWhenTheNextOneIsBuilt() {
		java.util.Random random = new java.util.Random(101);
		AdvancedShadowCullingFrustum previous = null;
		boolean[] previousResults = null;

		for (int frame = 0; frame < 50; frame++) {
			Matrix4f view = new Matrix4f().rotateXYZ(random.nextFloat() * 6, random.nextFloat() * 6, 0);
			Matrix4f projection = new Matrix4f().setPerspective(FOV, ASPECT, NEAR, 300.0f + frame, false);
			org.joml.Vector3f light = new org.joml.Vector3f(random.nextFloat() - 0.5f, 1, random.nextFloat() - 0.5f).normalize();

			// The scratch gives bit-identical planes to the 0.10.0 arithmetic.
			Matrix4f transform = new Matrix4f(projection).mul(view).transpose();
			Vector4f[] planes = new BaseClippingPlanes().set(new Matrix4f(), new Matrix4f()).set(view, projection).getPlanes();
			for (int i = 0; i < 6; i++) {
				float sign = i % 2 == 0 ? -1 : 1;
				Vector4f old = new Vector4f(i / 2 == 0 ? sign : 0, i / 2 == 1 ? sign : 0, i / 2 == 2 ? sign : 0, 1.0F);
				old.mul(transform);
				old.normalize();
				org.junit.jupiter.api.Assertions.assertEquals(old, planes[i], "plane " + i);
			}

			AdvancedShadowCullingFrustum frustum = new AdvancedShadowCullingFrustum(view, projection, light, null);
			if (previous != null) {
				org.junit.jupiter.api.Assertions.assertArrayEquals(previousResults, cull(previous), "frame " + frame);
			}
			previous = frustum;
			previousResults = cull(frustum);
		}
	}

	private static boolean[] cull(AdvancedShadowCullingFrustum frustum) {
		java.util.Random boxes = new java.util.Random(7);
		boolean[] visible = new boolean[400];
		for (int i = 0; i < visible.length; i++) {
			float x = boxes.nextFloat() * 400 - 200, y = boxes.nextFloat() * 400 - 200, z = boxes.nextFloat() * 400 - 200;
			visible[i] = frustum.fastAabbTest(x, y, z, x + 16, y + 16, z + 16) != 0;
		}
		return visible;
	}

	@Test
	void zeroOrNanNormalIsDegenerate() {
		assertTrue(BaseClippingPlanes.isDegenerate(new Vector4f(Float.NaN, 0, 0, 1)));
		assertTrue(BaseClippingPlanes.isDegenerate(new Vector4f(0, 0, 0, 1)));
		assertFalse(BaseClippingPlanes.isDegenerate(new Vector4f(0, 0, 1, 0)));
	}
}
