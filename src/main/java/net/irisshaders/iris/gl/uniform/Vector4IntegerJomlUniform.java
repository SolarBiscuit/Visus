package net.irisshaders.iris.gl.uniform;

import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.state.ValueUpdateNotifier;
import org.joml.Vector4i;

import java.util.function.Supplier;

public class Vector4IntegerJomlUniform extends Uniform {
	/** Visus: one listener for the uniform's lifetime; {@code this::updateValue} in update() made a new one per call. */
	private final Runnable listener = this::updateValue;
	private final Supplier<Vector4i> value;
	// Visus (L3): a copy, not the supplier's object. A supplier that returns one mutable vector compared it with itself,
	// so the uniform was never uploaded again after the first time.
	private final Vector4i cachedValue = new Vector4i();
	private boolean hasValue;

	Vector4IntegerJomlUniform(int location, Supplier<Vector4i> value) {
		this(location, value, null);
	}

	Vector4IntegerJomlUniform(int location, Supplier<Vector4i> value, ValueUpdateNotifier notifier) {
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
		Vector4i newValue = value.get();

		if (!hasValue || !newValue.equals(cachedValue)) {
			hasValue = true;
			cachedValue.set(newValue);
			IrisRenderSystem.uniform4i(this.location, newValue.x, newValue.y, newValue.z, newValue.w);
		}
	}
}
