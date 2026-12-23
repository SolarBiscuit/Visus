package dev.visus.flywheel.flywheel;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * V-38: {@code inverse(projection * modelView)} for Flywheel's vertex programs, which computed it for every vertex. Worked out in
 * double once per pair of matrices; the main and shadow pass each keep theirs. Render thread only.
 */
final class InverseMvp {
	private final Matrix4f projection = new Matrix4f(), modelView = new Matrix4f(), result = new Matrix4f();
	private final Matrix4d product = new Matrix4d(), scratch = new Matrix4d();
	private boolean known;
	int computed; // for the test

	/** The returned matrix is overwritten by the next call with other matrices. */
	Matrix4f of(Matrix4fc projection, Matrix4fc modelView) {
		if (!known || !this.projection.equals(projection) || !this.modelView.equals(modelView)) {
			this.projection.set(projection);
			this.modelView.set(modelView);
			product.set(projection).mul(scratch.set(modelView)).invert();
			result.set(product);
			known = true;
			computed++;
		}
		return result;
	}
}
