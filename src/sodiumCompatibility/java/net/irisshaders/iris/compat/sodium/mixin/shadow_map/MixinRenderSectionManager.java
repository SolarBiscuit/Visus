package net.irisshaders.iris.compat.sodium.mixin.shadow_map;

import dev.visus.render.ShadowListReuse;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkUpdateType;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import me.jellysquid.mods.sodium.client.render.viewport.Viewport;
import net.irisshaders.iris.compat.sodium.impl.ShadowGraphState;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.minecraft.client.Camera;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayDeque;
import java.util.Map;

@Mixin(RenderSectionManager.class)
public class MixinRenderSectionManager implements ShadowGraphState {
	@Shadow
	private @NotNull SortedRenderLists renderLists;
	@Shadow(remap = false)
	private Map<ChunkUpdateType, ArrayDeque<RenderSection>> rebuildLists;
	@Shadow(remap = false)
	private boolean needsUpdate;
	@Unique
	private @NotNull SortedRenderLists shadowRenderLists = SortedRenderLists.empty();
	@Unique
	private boolean visus$shadowPassSeen;
	// Visus V-37: the shadow list is kept while the terrain is the same and ShadowListReuse says it covers the view.
	// It stays last: Mixin drops initializers if the last one is on two lines (MixinInitializerTest).
	@Unique
	private boolean visus$shadowStale = true;

	@Redirect(method = "createTerrainRenderList", at = @At(value = "FIELD", target = "Lme/jellysquid/mods/sodium/client/render/chunk/RenderSectionManager;renderLists:Lme/jellysquid/mods/sodium/client/render/chunk/lists/SortedRenderLists;"), remap = false)
	private void useShadowRenderList(RenderSectionManager instance, SortedRenderLists value) {
		if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
			shadowRenderLists = value;
		} else {
			renderLists = value;
		}
	}

	@Inject(method = "update", at = @At(value = "INVOKE", target = "Lme/jellysquid/mods/sodium/client/render/chunk/RenderSectionManager;createTerrainRenderList(Lnet/minecraft/client/Camera;Lme/jellysquid/mods/sodium/client/render/viewport/Viewport;IZ)V", shift = At.Shift.AFTER), cancellable = true, remap = false)
	private void cancelIfShadow(Camera camera, Viewport viewport, int frame, boolean spectator, CallbackInfo ci) {
		if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
			// Sections still waiting to be built are only queued by a search: keep searching until the queue is empty.
			visus$shadowStale = false;
			for (ArrayDeque<RenderSection> waiting : rebuildLists.values()) {
				if (!waiting.isEmpty()) visus$shadowStale = true;
			}
			ci.cancel();
		}
	}

	@Inject(method = {"onSectionAdded", "onSectionRemoved", "uploadChunks", "scheduleRebuild"}, at = @At("TAIL"), remap = false)
	private void visus$terrainChanged(CallbackInfo ci) {
		visus$shadowStale = true;
	}

	/** Called for more than terrain changes (settings, vanilla's own requests), so both lists are rebuilt. */
	@Inject(method = "markGraphDirty", at = @At("HEAD"), remap = false)
	private void visus$everythingChanged(CallbackInfo ci) {
		visus$shadowStale = true;
	}

	/** Visus V-37: more far sections for a list that is kept while the camera moves a little. */
	@Inject(method = "getSearchDistance", at = @At("RETURN"), cancellable = true, remap = false)
	private void visus$growSearchDistance(CallbackInfoReturnable<Float> cir) {
		if (ShadowListReuse.padding > 0.0f && ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
			cir.setReturnValue(cir.getReturnValueF() + ShadowListReuse.padding);
		}
	}

	@Override
	public boolean visus$beginShadowPass() {
		visus$shadowPassSeen = true;
		return visus$shadowStale;
	}

	@Override
	public void visus$markMainList() {
		needsUpdate = true;
	}

	@Override
	public void visus$beginMainPass() {
		if (!visus$shadowPassSeen) {
			// V-66b: no shadow pass since the last frame. The list would hold on to regions that are gone.
			shadowRenderLists = SortedRenderLists.empty();
			visus$shadowStale = true;
		}
		visus$shadowPassSeen = false;
	}

	@Redirect(method = {
		"getRenderLists",
		"getVisibleChunkCount",
		"renderLayer"
	}, at = @At(value = "FIELD", target = "Lme/jellysquid/mods/sodium/client/render/chunk/RenderSectionManager;renderLists:Lme/jellysquid/mods/sodium/client/render/chunk/lists/SortedRenderLists;"), remap = false)
	private SortedRenderLists useShadowRenderList2(RenderSectionManager instance) {
		return ShadowRenderingState.areShadowsCurrentlyBeingRendered() ? shadowRenderLists : renderLists;
	}

	@Redirect(method = {
		"resetRenderLists"
	}, at = @At(value = "FIELD", target = "Lme/jellysquid/mods/sodium/client/render/chunk/RenderSectionManager;renderLists:Lme/jellysquid/mods/sodium/client/render/chunk/lists/SortedRenderLists;"), remap = false)
	private void useShadowRenderList3(RenderSectionManager instance, SortedRenderLists value) {
		if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) shadowRenderLists = value;
		else renderLists = value;
	}
}
