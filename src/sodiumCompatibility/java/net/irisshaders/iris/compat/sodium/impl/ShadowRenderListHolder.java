package net.irisshaders.iris.compat.sodium.impl;

import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;

/** Visus V-37: implemented on RenderRegion, whose own list belongs to the player's view. */
public interface ShadowRenderListHolder {
	ChunkRenderList visus$getShadowRenderList();
}
