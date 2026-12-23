package dev.visus.flywheel.flywheel;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** V-38. */
class InverseMvpTest {
	private static final Matrix4f PROJECTION = new Matrix4f().setPerspective(1.2f, 1.7f, 0.05f, 1024);
	private static final Matrix4f VIEW = new Matrix4f().rotateX(0.4f).rotateY(2.1f);

	@Test
	void undoesTheProjection() {
		Matrix4f inverse = new InverseMvp().of(PROJECTION, VIEW);
		Vector4f p = new Vector4f(12, -7, 30, 1);
		Vector4f back = inverse.transform(PROJECTION.transform(VIEW.transform(new Vector4f(p))));
		back.div(back.w);
		assertTrue(back.distance(p) < 0.01f, back.toString());
	}

	@Test
	void followsBothMatricesAndOnlyThem() {
		InverseMvp inverse = new InverseMvp();
		Matrix4f first = new Matrix4f(inverse.of(PROJECTION, VIEW));
		inverse.of(new Matrix4f(PROJECTION), new Matrix4f(VIEW));
		assertEquals(1, inverse.computed, "equal matrices");
		Matrix4f changed = new Matrix4f(PROJECTION);
		inverse.of(changed, VIEW);
		changed.m00(changed.m00() * 1.5f); // the caller's matrix changed in place
		assertTrue(!first.equals(inverse.of(changed, VIEW)), "projection");
		Matrix4f second = new Matrix4f(inverse.of(changed, VIEW));
		assertTrue(!second.equals(inverse.of(changed, new Matrix4f(VIEW).rotateY(0.1f))), "model view");
		assertEquals(3, inverse.computed);
	}
}
