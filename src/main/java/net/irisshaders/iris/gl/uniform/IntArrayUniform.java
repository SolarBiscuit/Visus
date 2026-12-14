package net.irisshaders.iris.gl.uniform;

import net.irisshaders.iris.gl.IrisRenderSystem;

import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Visus: an {@code ivec2}, {@code ivec3} or {@code ivec4} uniform, filled by a writer into a reused array. It uploads
 * only when the value differs from the last upload, and never allocates after construction.
 */
public final class IntArrayUniform extends Uniform {
	private final Consumer<int[]> writer;
	private final int[] scratch;
	private final int[] cached;
	private boolean hasValue;

	IntArrayUniform(int location, int components, Consumer<int[]> writer) {
		super(location);
		if (components < 2 || components > 4) {
			throw new IllegalArgumentException("Unsupported int uniform size: " + components);
		}
		this.writer = writer;
		this.scratch = new int[components];
		this.cached = new int[components];
	}

	@Override
	public void update() {
		writer.accept(scratch);
		if (!store()) return;
		switch (cached.length) {
			case 2 -> IrisRenderSystem.uniform2i(location, cached[0], cached[1]);
			case 3 -> IrisRenderSystem.uniform3i(location, cached[0], cached[1], cached[2]);
			default -> IrisRenderSystem.uniform4i(location, cached[0], cached[1], cached[2], cached[3]);
		}
	}

	boolean store() {
		if (hasValue && Arrays.equals(scratch, cached)) return false;
		System.arraycopy(scratch, 0, cached, 0, cached.length);
		hasValue = true;
		return true;
	}

	int[] scratchForTest() {
		return scratch;
	}
}
