package net.irisshaders.iris.gl.uniform;

import com.mojang.blaze3d.systems.RenderSystem;
import net.irisshaders.iris.gl.state.ValueUpdateNotifier;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.function.Supplier;

public class MatrixUniform extends Uniform {
	/** Visus: one listener for the uniform's lifetime; {@code this::updateValue} in update() made a new one per call. */
	private final Runnable listener = this::updateValue;
	private final FloatBuffer buffer = BufferUtils.createFloatBuffer(16);
	private final Supplier<Matrix4f> value;
	/** Visus: one matrix, copied into with set(); before, every change allocated a new one. */
	private final Matrix4f cachedValue = new Matrix4f();
	private boolean hasValue;

	MatrixUniform(int location, Supplier<Matrix4f> value) {
		super(location);

		this.value = value;
	}

	MatrixUniform(int location, Supplier<Matrix4f> value, ValueUpdateNotifier notifier) {
		super(location, notifier);

		this.value = value;
	}

	@Override
	public void update() {
		updateValue();

		if (notifier != null) {
			notifier.setListener(listener);
		}
	}

	public void updateValue() {
		Matrix4f newValue = value.get();

		if (!hasValue || !newValue.equals(cachedValue)) {
			cachedValue.set(newValue);
			hasValue = true;

			cachedValue.get(buffer);
			buffer.rewind();

			RenderSystem.glUniformMatrix4(location, false, buffer);
		}
	}
}
