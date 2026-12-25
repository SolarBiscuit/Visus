package net.irisshaders.iris.compat.sodium.mixin.shadow_map;

import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import net.irisshaders.iris.compat.sodium.impl.ShadowRegionSearch;
import net.irisshaders.iris.compat.sodium.impl.ShadowRenderListHolder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Visus V-87: tells the region when a section got or lost something to draw or to build. */
@Mixin(value = RenderSection.class, remap = false)
public class MixinRenderSection {
	@Shadow
	@Final
	private RenderRegion region;

	@Inject(method = "setInfo", at = @At("TAIL"), require = 0)
	private void visus$infoChanged(CallbackInfo ci) {
		ShadowRegionSearch.infoTracked = true;
		((ShadowRenderListHolder) region).visus$sectionChanged((RenderSection) (Object) this);
	}

	@Inject(method = "setPendingUpdate", at = @At("TAIL"), require = 0)
	private void visus$updateChanged(CallbackInfo ci) {
		ShadowRegionSearch.updatesTracked = true;
		((ShadowRenderListHolder) region).visus$sectionChanged((RenderSection) (Object) this);
	}
}
