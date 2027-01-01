package net.irisshaders.iris.compat.sodium.mixin.shadow_map;

import dev.visus.config.VisusConfig;
import dev.visus.render.FrameProbe;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.render.chunk.occlusion.OcclusionCuller;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegionManager;
import me.jellysquid.mods.sodium.client.render.viewport.Viewport;
import net.irisshaders.iris.compat.sodium.impl.ShadowRegionSearch;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Visus V-87, apart from {@link MixinRenderSectionManager} for its priority (0.17.4): a redirect takes the call away, and a
 * mod that hooks the same call stops the game if it comes later (Brute Force Culling Revived 2.2.8, priority 1000).
 */
@Mixin(value = RenderSectionManager.class, priority = 1500)
public class MixinRenderSectionManagerRegionSearch {
	@Shadow(remap = false)
	@Final
	private RenderRegionManager regions;
	// These two stay last: Mixin drops initializers if the last one is on two lines (MixinInitializerTest).
	@Unique
	private final ShadowRegionSearch visus$regionSearch = new ShadowRegionSearch();
	@Unique
	private boolean visus$regionsStale = true;

	/**
	 * Visus V-87: the shadow pass has no use for occlusion culling, so its sections are found by region. Sodium's collector
	 * still makes the lists.
	 */
	@Redirect(method = "createTerrainRenderList", at = @At(value = "INVOKE", target = "Lme/jellysquid/mods/sodium/client/render/chunk/occlusion/OcclusionCuller;findVisible(Lme/jellysquid/mods/sodium/client/render/chunk/occlusion/OcclusionCuller$Visitor;Lme/jellysquid/mods/sodium/client/render/viewport/Viewport;FZI)V"), remap = false, require = 0)
	private void visus$searchByRegion(OcclusionCuller culler, OcclusionCuller.Visitor visitor, Viewport viewport, float distance, boolean occlusion, int frame) {
		if (!ShadowRenderingState.areShadowsCurrentlyBeingRendered() || occlusion
			|| !FrameProbe.Feature.REGIONS.active(VisusConfig.get().shadowRegionSearch) || !ShadowRegionSearch.infoTracked || !ShadowRegionSearch.updatesTracked) {
			culler.findVisible(visitor, viewport, distance, occlusion, frame);
			return;
		}
		if (visus$regionsStale) {
			visus$regionSearch.setRegions(regions.getLoadedRegions());
			visus$regionsStale = false;
		}
		if (ShadowRegionSearch.verify) visus$regionSearch.verify(culler, viewport, distance, frame);
		visus$regionSearch.search(visitor, viewport, distance);
	}

	@Inject(method = {"onSectionAdded", "onSectionRemoved"}, at = @At("TAIL"), remap = false)
	private void visus$regionsChanged(CallbackInfo ci) {
		visus$regionsStale = true;
	}
}
