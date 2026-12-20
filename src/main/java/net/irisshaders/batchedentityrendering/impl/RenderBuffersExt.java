package net.irisshaders.batchedentityrendering.impl;

public interface RenderBuffersExt {
	void beginLevelRendering();

	void endLevelRendering();

	/** Visus 0.11.0 (V-43): see FullyBufferedMultiBufferSource. */
	default void visus$forgetRenderOrder() {
	}
}
