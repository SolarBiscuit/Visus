package net.irisshaders.iris.compat.sodium.mixin.shadow_map;

import dev.visus.render.ShadowRegionWalk;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import net.irisshaders.iris.compat.sodium.impl.ShadowRegionSearch;
import net.irisshaders.iris.compat.sodium.impl.ShadowRenderListHolder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Visus V-37: a region had one render list for both passes, so each pass had to rebuild what the other overwrote.
 * V-87: which of its sections the shadow search has to look at.
 */
@Mixin(value = RenderRegion.class, remap = false)
public class MixinRenderRegion implements ShadowRenderListHolder {
	@Shadow
	@Final
	private RenderSection[] sections;
	@Unique
	private ChunkRenderList visus$shadowRenderList;
	@Unique
	private final long[] visus$active = new long[ShadowRegionWalk.WORDS];

	@Override
	public ChunkRenderList visus$getShadowRenderList() {
		if (visus$shadowRenderList == null) {
			visus$shadowRenderList = new ChunkRenderList((RenderRegion) (Object) this);
		}
		return visus$shadowRenderList;
	}

	@Override
	public long[] visus$activeSections() {
		return visus$active;
	}

	@Override
	public void visus$sectionChanged(RenderSection section) {
		int index = section.getSectionIndex();
		// A section is reset once more after it left the region; by then its place can belong to another one.
		if (sections[index] != section) return;
		if (ShadowRegionSearch.isActive(section)) visus$active[index >> 6] |= 1L << index;
		else visus$active[index >> 6] &= ~(1L << index);
	}

	@Inject(method = "addSection", at = @At("TAIL"))
	private void visus$sectionAdded(RenderSection section, CallbackInfo ci) {
		visus$sectionChanged(section);
	}

	@Inject(method = "removeSection", at = @At("TAIL"))
	private void visus$sectionRemoved(RenderSection section, CallbackInfo ci) {
		int index = section.getSectionIndex();
		visus$active[index >> 6] &= ~(1L << index);
	}
}
