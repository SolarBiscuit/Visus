package net.irisshaders.iris.gl.uniform;

import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.state.ValueUpdateNotifier;
import org.joml.Vector2f;

import java.util.function.Supplier;

public class Vector2Uniform extends Uniform {
	/** Visus: one listener for the uniform's lifetime; {@code this::updateValue} in update() made a new one per call. */
	private final Runnable listener = this::updateValue;
	private final Supplier<Vector2f> value;
	// Visus: a copy, not the supplier's object. iris_ScreenSize's supplier returns one Vector2f that it mutates, so
	// keeping its reference compared the object with itself and the uniform was never uploaded again after a resize.
	private final Vector2f cachedValue = new Vector2f();
	private boolean hasValue;

	Vector2Uniform(int location, Supplier<Vector2f> value) {
		super(location);

		this.value = value;
	}

	Vector2Uniform(int location, Supplier<Vector2f> value, ValueUpdateNotifier notifier) {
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
		Vector2f newValue = value.get();

		if (store(newValue)) {
			IrisRenderSystem.uniform2f(this.location, newValue.x, newValue.y);
		}
	}

	/** Visus: true (and the value copied) if it differs from the last uploaded one. */
	boolean store(Vector2f newValue) {
		if (hasValue && cachedValue.x == newValue.x && cachedValue.y == newValue.y) {
			return false;
		}
		cachedValue.set(newValue);
		hasValue = true;
		return true;
	}
}
