package net.irisshaders.iris.compat.sodium.mixin.shadow_map;

import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import net.irisshaders.iris.compat.sodium.impl.ShadowRenderListHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Visus V-37: a region had one render list for both passes, so each pass had to rebuild what the other overwrote. */
@Mixin(value = RenderRegion.class, remap = false)
public class MixinRenderRegion implements ShadowRenderListHolder {
	@Unique
	private ChunkRenderList visus$shadowRenderList;

	@Override
	public ChunkRenderList visus$getShadowRenderList() {
		if (visus$shadowRenderList == null) {
			visus$shadowRenderList = new ChunkRenderList((RenderRegion) (Object) this);
		}
		return visus$shadowRenderList;
	}
}
