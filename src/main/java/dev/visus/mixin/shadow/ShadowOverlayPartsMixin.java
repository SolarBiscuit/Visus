package dev.visus.mixin.shadow;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.visus.config.VisusConfig;
import dev.visus.render.FrameProbe;
import dev.visus.render.ShadowOverlayParts;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Visus V-88: the clothing layers of villagers and zombie villagers draw only the parts in the shadow map that can
 * change the outline. See {@link ShadowOverlayParts}.
 */
@Mixin(VillagerProfessionLayer.class)
public abstract class ShadowOverlayPartsMixin<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
	@Shadow
	@Final
	private ResourceManager resourceManager;
	@Unique
	private ShadowOverlayParts visus$parts;
	/** The first layer of the villager being drawn. */
	@Unique
	private ResourceLocation visus$type;

	private ShadowOverlayPartsMixin(RenderLayerParent<T, M> parent) {
		super(parent);
	}

	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"))
	private void visus$begin(CallbackInfo ci) {
		visus$type = null;
	}

	@Redirect(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/VillagerProfessionLayer;renderColoredCutoutModel(Lnet/minecraft/client/model/EntityModel;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFF)V"),
		require = 0)
	private void visus$outlineOnlyInShadow(EntityModel<T> model, ResourceLocation texture, PoseStack poseStack, MultiBufferSource buffer, int light, T entity,
										   float red, float green, float blue) {
		if (visus$type == null) visus$type = texture;
		if (!ShadowRenderingState.areShadowsCurrentlyBeingRendered() || !FrameProbe.Feature.OVERLAYS.active(VisusConfig.get().skipHiddenOverlaysInShadow)) {
			renderColoredCutoutModel(model, texture, poseStack, buffer, light, entity, red, green, blue);
			return;
		}
		if (visus$parts == null) visus$parts = new ShadowOverlayParts(resourceManager);
		ModelPart[] hidden = visus$parts.hidden(model, getTextureLocation(entity), visus$type, texture);
		if (hidden == ShadowOverlayParts.ALL) return;
		long skippedBefore = 0;
		for (int i = 0; i < hidden.length; i++) {
			if (hidden[i].skipDraw) skippedBefore |= 1L << i;
			hidden[i].skipDraw = true;
		}
		try {
			renderColoredCutoutModel(model, texture, poseStack, buffer, light, entity, red, green, blue);
		} finally {
			for (int i = 0; i < hidden.length; i++) hidden[i].skipDraw = (skippedBefore >>> i & 1) != 0;
		}
	}
}
