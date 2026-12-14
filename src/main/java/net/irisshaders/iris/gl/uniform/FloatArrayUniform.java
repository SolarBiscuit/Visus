package net.irisshaders.iris.gl.uniform;

import net.irisshaders.iris.gl.IrisRenderSystem;
import org.lwjgl.opengl.GL20C;

import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Visus: a float uniform of 2, 3, 4, 9 ({@code mat3}) or 16 ({@code mat4}) components, filled by a writer into a
 * reused array. It uploads only when the value differs from the last upload, and never allocates after construction.
 */
public final class FloatArrayUniform extends Uniform {
	private final Consumer<float[]> writer;
	private final float[] scratch;
	private final float[] cached;
	private boolean hasValue;

	FloatArrayUniform(int location, int components, Consumer<float[]> writer) {
		super(location);
		if (components != 2 && components != 3 && components != 4 && components != 9 && components != 16) {
			throw new IllegalArgumentException("Unsupported float uniform size: " + components);
		}
		this.writer = writer;
		this.scratch = new float[components];
		this.cached = new float[components];
	}

	@Override
	public void update() {
		writer.accept(scratch);
		if (!store()) return;
		switch (cached.length) {
			case 2 -> IrisRenderSystem.uniform2f(location, cached[0], cached[1]);
			case 3 -> IrisRenderSystem.uniform3f(location, cached[0], cached[1], cached[2]);
			case 4 -> IrisRenderSystem.uniform4f(location, cached[0], cached[1], cached[2], cached[3]);
			case 9 -> GL20C.glUniformMatrix3fv(location, false, cached);
			default -> GL20C.glUniformMatrix4fv(location, false, cached);
		}
	}

	/** True (and the scratch values kept) if they differ from the last uploaded ones. */
	boolean store() {
		if (hasValue && Arrays.equals(scratch, cached)) return false;
		System.arraycopy(scratch, 0, cached, 0, cached.length);
		hasValue = true;
		return true;
	}

	float[] scratchForTest() {
		return scratch;
	}
}
