package net.irisshaders.iris.compat.sodium.mixin.shader_overrides;

import dev.visus.config.VisusConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Visus (Emberbium 0.3.32+): under a shader pack, Emberbium draws a terrain layer that has several passes (solid and
 * cutout) front to back in distance bands, for early depth rejection. Each band is a separate begin/end of Visus's
 * terrain program. {@code compat.sodiumDistanceBands=false} in {@code visus.properties} draws each layer once, as
 * Embeddium does, so the two can be measured against each other (T4). The default keeps Emberbium's behaviour.
 *
 * <p>Applied only when {@code dev.visus.compat.sodium.SodiumShape} finds the bands; see
 * {@code IrisSodiumCompatMixinPlugin}.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
public class MixinSodiumWorldRendererDistanceBands {
	@Redirect(method = "drawChunkLayer", remap = false,
		at = @At(value = "INVOKE", target = "Lorg/embeddedt/embeddium/render/ShaderModBridge;areShadersEnabled()Z", remap = false))
	private boolean visus$distanceBandsUnderShaders() {
		return VisusConfig.get().sodiumDistanceBands && org.embeddedt.embeddium.render.ShaderModBridge.areShadersEnabled();
	}
}
