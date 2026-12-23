package net.irisshaders.iris.compat.sodium.impl;

import dev.visus.render.ShadowListReuse;
import me.jellysquid.mods.sodium.client.render.viewport.frustum.Frustum;

/** Visus V-37: a shadow frustum tested with boxes grown by some blocks, see {@link ShadowListReuse}. */
public record PaddedFrustum(Frustum frustum, float padding) implements Frustum {
	public static Frustum of(Frustum frustum) {
		return ShadowListReuse.padding > 0.0f ? new PaddedFrustum(frustum, ShadowListReuse.padding) : frustum;
	}

	@Override
	public boolean testAab(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
		return frustum.testAab(minX - padding, minY - padding, minZ - padding, maxX + padding, maxY + padding, maxZ + padding);
	}
}
