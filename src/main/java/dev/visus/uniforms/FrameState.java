package dev.visus.uniforms;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Visus 0.14.0: the per-frame values every program of a pipeline shares: camera tracker, held items, smoothed values
 * and matrix inverses. Each program used to have its own set, all doing the same work each frame, and a program built
 * later started from other values (its own camera shift, smoothing from scratch).
 *
 * <p>Owned by the pipeline's {@code FrameUpdateNotifier}, which every program already gets, so it lives exactly as
 * long as the pipeline. Render thread only.
 */
public final class FrameState {
	private final Map<Object, Object> values = new HashMap<>();

	/**
	 * The value kept under {@code key}, made by {@code create} the first time. The key must hold everything the value
	 * depends on. {@code create} may itself ask for shared values.
	 */
	@SuppressWarnings("unchecked")
	public <T> T shared(Object key, Supplier<T> create) {
		Object value = values.get(key);
		if (value == null) {
			value = create.get();
			values.put(key, value);
		}
		return (T) value;
	}

	public int size() {
		return values.size();
	}
}
