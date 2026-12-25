package net.irisshaders.iris.compat.sodium.impl;

import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;

/** Implemented on RenderRegion. */
public interface ShadowRenderListHolder {
	/** Visus V-37: the region's own list belongs to the player's view. */
	ChunkRenderList visus$getShadowRenderList();

	/** Visus V-87: a bit for each section that has something to draw or waits to be built. */
	long[] visus$activeSections();

	/** Visus V-87: one of those two may have changed. */
	void visus$sectionChanged(RenderSection section);
}
