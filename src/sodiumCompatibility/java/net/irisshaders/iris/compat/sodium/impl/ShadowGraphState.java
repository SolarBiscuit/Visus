package net.irisshaders.iris.compat.sodium.impl;

/** Visus V-37: implemented on RenderSectionManager. */
public interface ShadowGraphState {
	/**
	 * Start of a shadow pass.
	 *
	 * @return whether sections were added, removed or rebuilt, or were waiting to be built, since the shadow list was made
	 */
	boolean visus$beginShadowPass();

	/** Marks only the player's list for a rebuild. */
	void visus$markMainList();

	/** Start of a main pass: drops the shadow list if no shadow pass has used it since the last one. */
	void visus$beginMainPass();
}
