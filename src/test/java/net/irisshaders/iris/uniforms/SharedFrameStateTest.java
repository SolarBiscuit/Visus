package net.irisshaders.iris.uniforms;

import dev.visus.uniforms.FrameState;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Visus 0.14.0: what programs share gives the values each of them computed for itself. */
class SharedFrameStateTest {
	/** The tracker as it was in 0.13.3: new vectors each frame. */
	private static final class OldTracker {
		final Vector3d shift = new Vector3d();
		Vector3d previous = new Vector3d(), current = new Vector3d(), previousRaw = new Vector3d(), currentRaw = new Vector3d();

		private static double shift(double value, double prev) {
			return Math.abs(value) > 30000 || Math.abs(value - prev) > 1000 ? -(value - (value % 30000)) : 0.0;
		}

		void update(Vector3d camera) {
			previous = current;
			previousRaw = currentRaw;
			current = new Vector3d(camera).add(shift);
			currentRaw = new Vector3d(camera);
			double dX = shift(current.x, previous.x);
			double dZ = shift(current.z, previous.z);
			if (dX != 0.0 || dZ != 0.0) {
				shift.add(dX, 0, dZ);
				current.add(dX, 0, dZ);
				previous.add(dX, 0, dZ);
			}
		}
	}

	@Test
	void theTrackerGivesTheSamePositionsWithoutNewVectors() {
		CameraUniforms.CameraPositionTracker tracker = new CameraUniforms.CameraPositionTracker(new FrameUpdateNotifier());
		OldTracker old = new OldTracker();
		Random random = new Random(3);
		Vector3d camera = new Vector3d(100, 64, -200);
		Vector3d kept = tracker.getCurrentCameraPosition();
		for (int frame = 0; frame < 20_000; frame++) {
			if (random.nextInt(500) == 0) camera.add((random.nextDouble() - 0.5) * 200_000, 0, (random.nextDouble() - 0.5) * 200_000);
			else camera.add(random.nextGaussian() * 8, random.nextGaussian(), random.nextGaussian() * 8);
			old.update(camera);
			tracker.update(camera);
			assertEquals(old.current, tracker.getCurrentCameraPosition(), "frame " + frame);
			assertEquals(old.previous, tracker.getPreviousCameraPosition(), "frame " + frame);
			assertEquals(old.previousRaw, tracker.getPreviousCameraPositionUnshifted(), "frame " + frame);
		}
		assertSame(kept, tracker.getCurrentCameraPosition());
	}

	@Test
	void anInverseFollowsItsMatrixWithinAFrame() {
		Matrix4f source = new Matrix4f();
		MatrixUniforms.Inverted inverse = new MatrixUniforms.Inverted(() -> source);
		Random random = new Random(4);
		for (int i = 0; i < 2000; i++) {
			switch (random.nextInt(5)) {
				case 0 -> source.setPerspective(1 + random.nextFloat(), 1.7f, 0.05f, 100 + random.nextInt(900));
				case 1 -> source.identity().rotateXYZ(random.nextFloat(), random.nextFloat(), 0).translate(1, 2, random.nextFloat());
				case 2 -> source.setOrtho(-10, 10, -10, 10, -100, 100 + random.nextFloat());
				case 3 -> source.assume(0); // the same values, but JOML inverts them another way
				default -> {
				}
			}
			assertEquals(new Matrix4f(source).invert(), inverse.get());
		}
	}

	@Test
	void aValueIsMadeOncePerKey() {
		FrameState state = new FrameState();
		Object first = state.shared("a", Object::new);
		assertSame(first, state.shared("a", Object::new));
		assertNotSame(first, state.shared("b", Object::new));
		// A shared value may use another one while it is made.
		Object outer = state.shared("outer", () -> new Object[]{state.shared("inner", Object::new)});
		assertSame(((Object[]) outer)[0], state.shared("inner", Object::new));
		assertEquals(4, state.size());
	}
}
