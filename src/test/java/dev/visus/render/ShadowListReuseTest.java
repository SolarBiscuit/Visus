package dev.visus.render;

import net.irisshaders.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** V-37: a kept shadow terrain list is a superset of what the current view needs, and it is really kept. */
class ShadowListReuseTest {
	private static final float REACH = 480;

	private static final class View {
		float yaw, pitch, fov = 70, sun = 0.9f;
		double x = 100, y = 80, z = -300;

		View copy() {
			View v = new View();
			v.yaw = yaw; v.pitch = pitch; v.fov = fov; v.sun = sun; v.x = x; v.y = y; v.z = z;
			return v;
		}

		Matrix4f view() {
			return new Matrix4f().rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw));
		}

		Matrix4f projection() {
			return new Matrix4f().setPerspective((float) Math.toRadians(fov), 16f / 9f, 0.05f, 1024);
		}

		Vector3f light() {
			return new Vector3f((float) Math.cos(sun), (float) Math.sin(sun), 0.3f).normalize();
		}

		AdvancedShadowCullingFrustum frustum() {
			return new AdvancedShadowCullingFrustum(view(), projection(), light(), null);
		}

		void begin(ShadowListReuse reuse) {
			reuse.begin(view(), projection(), x, y, z, light(), REACH, 1);
		}
	}

	@AfterEach
	void reset() {
		ShadowListReuse.searchAlways();
	}

	/** Two passes with the same view, so the second is calm and builds a grown list. */
	private static ShadowListReuse calmList(View v) {
		ShadowListReuse reuse = new ShadowListReuse();
		v.begin(reuse);
		assertTrue(ShadowListReuse.viewOutgrown, "no list yet");
		assertEquals(0, ShadowListReuse.padding);
		v.begin(reuse);
		assertEquals(ShadowListReuse.PADDING, ShadowListReuse.padding);
		ShadowListReuse.listBuilt(false);
		return reuse;
	}

	@Test
	void aKeptListHoldsEveryCaster() {
		Random random = new Random(11);
		int kept = 0, casters = 0;
		for (int round = 0; round < 4000; round++) {
			View old = new View();
			old.yaw = random.nextFloat() * 360;
			old.pitch = random.nextFloat() * 170 - 85;
			old.sun = 0.1f + random.nextFloat() * 2.9f;
			ShadowListReuse reuse = calmList(old);
			AdvancedShadowCullingFrustum oldFrustum = old.frustum();

			View now = old.copy();
			// Often one kind of movement alone, and up to far more than a list can cover.
			float size = (float) Math.pow(random.nextFloat(), 3);
			int only = random.nextInt(5);
			if (only == 0 || only == 4) {
				now.yaw += (random.nextFloat() - 0.5f) * 40 * size;
				now.pitch += (random.nextFloat() - 0.5f) * 40 * size;
			}
			if (only == 1 || only == 4) now.fov += (random.nextFloat() - 0.5f) * 40 * size;
			if (only == 2 || only == 4) now.sun += (random.nextFloat() - 0.5f) * size;
			if (only == 3 || only == 4) {
				now.x += (random.nextFloat() - 0.5f) * 200 * size;
				now.y += (random.nextFloat() - 0.5f) * 200 * size;
				now.z += (random.nextFloat() - 0.5f) * 200 * size;
			}
			now.begin(reuse);
			if (ShadowListReuse.viewOutgrown) continue;
			kept++;

			// A lit point in the current view, and a caster on its way to the light, both inside loaded terrain.
			Matrix4f inverse = now.projection().mul(now.view()).invert();
			Vector3f light = now.light();
			for (int i = 0; i < 60; i++) {
				// Edges and corners of the view are where a list that is too small shows first.
				float edgeX = i % 2 == 0 ? Math.signum(random.nextFloat() - 0.5f) : random.nextFloat() * 2 - 1;
				float edgeY = i % 3 == 0 ? Math.signum(random.nextFloat() - 0.5f) : random.nextFloat() * 2 - 1;
				Vector3f point = inverse.transformProject(new Vector3f(edgeX, edgeY, 0)).normalize().mul(random.nextFloat() * REACH);
				point.fma(random.nextFloat() * REACH, light);
				if (point.length() > REACH) continue;
				casters++;
				double cx = now.x + point.x - old.x, cy = now.y + point.y - old.y, cz = now.z + point.z - old.z;
				float p = ShadowListReuse.PADDING;
				// The section holding the point, anywhere around it.
				float ox = random.nextFloat() * 16, oy = random.nextFloat() * 16, oz = random.nextFloat() * 16;
				assertTrue(oldFrustum.checkCornerVisibilityBool((float) cx - ox - p, (float) cy - oy - p, (float) cz - oz - p,
					(float) cx - ox + 16 + p, (float) cy - oy + 16 + p, (float) cz - oz + 16 + p), "round " + round);
			}
		}
		assertTrue(kept > 500 && casters > 10_000, kept + " lists, " + casters + " casters");
	}

	/** Each kind of movement alone: a small one keeps the list, one past the padding does not. */
	@Test
	void everyKindOfMovementCounts() {
		java.util.List<java.util.function.BiConsumer<View, Float>> kinds = java.util.List.of(
			(v, f) -> v.x += 7 * f, (v, f) -> v.y += 7 * f, (v, f) -> v.z += 7 * f, (v, f) -> v.yaw += 0.5f * f, (v, f) -> v.pitch += 0.5f * f,
			(v, f) -> v.fov += 0.5f * f, (v, f) -> v.sun += 0.007f * f);
		for (int i = 0; i < kinds.size(); i++) {
			View v = new View();
			ShadowListReuse reuse = calmList(v);
			View small = v.copy(), large = v.copy();
			kinds.get(i).accept(small, 1f);
			kinds.get(i).accept(large, 3f);
			small.begin(reuse);
			assertFalse(ShadowListReuse.viewOutgrown, "small movement " + i);
			large.begin(reuse);
			assertTrue(ShadowListReuse.viewOutgrown, "large movement " + i);
		}
	}

	@Test
	void aStillViewKeepsItsListWhileTheSunMoves() {
		View v = new View();
		ShadowListReuse reuse = calmList(v);
		int built = 0, passes = 600; // 10 s at 60 fps; the sun turns 0.3 degrees a second
		for (int i = 0; i < passes; i++) {
			v.sun += (float) Math.toRadians(0.3 / 60);
			v.begin(reuse);
			if (ShadowListReuse.viewOutgrown) {
				ShadowListReuse.listBuilt(false);
				built++;
			}
		}
		assertTrue(built > 0 && built <= 10, built + " lists in 10 s");
	}

	@Test
	void turningFastBuildsExactLists() {
		View v = new View();
		ShadowListReuse reuse = calmList(v);
		for (int i = 0; i < 5; i++) {
			v.yaw += 2;
			v.begin(reuse);
			assertTrue(ShadowListReuse.viewOutgrown);
			assertTrue(ShadowListReuse.viewChanged);
			assertEquals(0, ShadowListReuse.padding, "a list that will not be kept is not grown");
			ShadowListReuse.listBuilt(false);
		}
	}

	@Test
	void changingTerrainBuildsExactLists() {
		View v = new View();
		ShadowListReuse reuse = calmList(v);
		v.begin(reuse);
		ShadowListReuse.listBuilt(true);
		v.begin(reuse);
		assertEquals(0, ShadowListReuse.padding);
		v.begin(reuse);
		assertEquals(ShadowListReuse.PADDING, ShadowListReuse.padding);
	}

	@Test
	void aBrokenOrDifferentFrustumIsNeverCovered() {
		View v = new View();
		ShadowListReuse reuse = calmList(v);
		v.begin(reuse);
		assertFalse(ShadowListReuse.viewOutgrown);
		assertFalse(ShadowListReuse.viewChanged);
		reuse.begin(v.view(), v.projection(), v.x, v.y, v.z, v.light(), REACH, 2);
		assertTrue(ShadowListReuse.viewOutgrown, "another render distance");
		reuse.begin(v.view(), new Matrix4f().zero(), v.x, v.y, v.z, v.light(), REACH, 1);
		assertTrue(ShadowListReuse.viewOutgrown, "NaN corners");
		assertTrue(ShadowListReuse.viewChanged);
	}
}
