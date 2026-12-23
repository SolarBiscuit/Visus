package net.irisshaders.iris.compat.sodium.mixin.shadow_map;

import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import me.jellysquid.mods.sodium.client.render.chunk.lists.VisibleChunkCollector;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import net.irisshaders.iris.compat.sodium.impl.ShadowRenderListHolder;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = VisibleChunkCollector.class, remap = false)
public class MixinVisibleChunkCollector {
	@Redirect(method = "visit", at = @At(value = "INVOKE", target = "Lme/jellysquid/mods/sodium/client/render/chunk/region/RenderRegion;getRenderList()Lme/jellysquid/mods/sodium/client/render/chunk/lists/ChunkRenderList;"))
	private ChunkRenderList visus$listOfThisPass(RenderRegion region) {
		return ShadowRenderingState.areShadowsCurrentlyBeingRendered()
			? ((ShadowRenderListHolder) region).visus$getShadowRenderList() : region.getRenderList();
	}
}
