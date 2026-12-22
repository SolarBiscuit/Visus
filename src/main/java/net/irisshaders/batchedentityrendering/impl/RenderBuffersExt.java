package net.irisshaders.batchedentityrendering.impl;

public interface RenderBuffersExt {
	void beginLevelRendering();

	void endLevelRendering();

	/**
	 * Visus 0.12.0 (V-65): drops everything a frame or shadow pass that threw left behind: open begin/end pairs, the
	 * wrapping functions and the batches never drawn. Does nothing if no pair is open.
	 *
	 * @return whether a pair was open
	 */
	default boolean visus$resetLevelRendering() {
		return false;
	}

	/** Visus 0.11.0 (V-43): see FullyBufferedMultiBufferSource. */
	default void visus$forgetRenderOrder() {
	}
}
