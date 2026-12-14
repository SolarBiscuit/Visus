package net.irisshaders.iris.gl.uniform;

import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.state.ValueUpdateNotifier;

import java.util.Arrays;
import java.util.function.Supplier;

public class Vector4ArrayUniform extends Uniform {
	/** Visus: one listener for the uniform's lifetime; {@code this::updateValue} in update() made a new one per call. */
	private final Runnable listener = this::updateValue;
	private final Supplier<float[]> value;
	// Visus: an owned copy (see Vector2Uniform); a supplier that refills one array was never uploaded again.
	private final float[] cachedValue = new float[4];
	private boolean hasValue;

	Vector4ArrayUniform(int location, Supplier<float[]> value) {
		this(location, value, null);
	}

	Vector4ArrayUniform(int location, Supplier<float[]> value, ValueUpdateNotifier notifier) {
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

	private void updateValue() {
		float[] newValue = value.get();

		if (store(newValue)) {
			IrisRenderSystem.uniform4f(location, cachedValue[0], cachedValue[1], cachedValue[2], cachedValue[3]);
		}
	}

	/** Visus: true (and the first four values copied) if they differ from the last uploaded ones. */
	boolean store(float[] newValue) {
		if (hasValue && Arrays.equals(newValue, 0, 4, cachedValue, 0, 4)) {
			return false;
		}
		System.arraycopy(newValue, 0, cachedValue, 0, 4);
		hasValue = true;
		return true;
	}
}
