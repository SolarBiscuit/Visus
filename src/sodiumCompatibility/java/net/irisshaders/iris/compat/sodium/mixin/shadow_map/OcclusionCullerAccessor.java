package net.irisshaders.iris.compat.sodium.mixin.shadow_map;

import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.occlusion.OcclusionCuller;
import me.jellysquid.mods.sodium.client.render.viewport.Viewport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Visus V-87: the distance and frustum test of Sodium's own search. */
@Mixin(value = OcclusionCuller.class, remap = false)
public interface OcclusionCullerAccessor {
	@Invoker("isSectionVisible")
	static boolean visus$isSectionVisible(RenderSection section, Viewport viewport, float distance) {
		throw new AssertionError();
	}
}
