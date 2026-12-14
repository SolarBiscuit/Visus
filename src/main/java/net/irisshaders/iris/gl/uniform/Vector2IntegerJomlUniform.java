package net.irisshaders.iris.gl.uniform;

import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.state.ValueUpdateNotifier;
import org.joml.Vector2i;

import java.util.function.Supplier;

public class Vector2IntegerJomlUniform extends Uniform {
	/** Visus: one listener for the uniform's lifetime; {@code this::updateValue} in update() made a new one per call. */
	private final Runnable listener = this::updateValue;
	private final Supplier<Vector2i> value;
	// Visus (L3): a copy, not the supplier's object. A supplier that returns one mutable vector compared it with itself,
	// so the uniform was never uploaded again after the first time.
	private final Vector2i cachedValue = new Vector2i();
	private boolean hasValue;

	Vector2IntegerJomlUniform(int location, Supplier<Vector2i> value) {
		this(location, value, null);
	}

	Vector2IntegerJomlUniform(int location, Supplier<Vector2i> value, ValueUpdateNotifier notifier) {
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
		Vector2i newValue = value.get();

		if (!hasValue || !newValue.equals(cachedValue)) {
			hasValue = true;
			cachedValue.set(newValue);
			IrisRenderSystem.uniform2i(this.location, newValue.x, newValue.y);
		}
	}
}
