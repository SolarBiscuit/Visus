package net.irisshaders.iris.mixin.entity_render_context;

import com.mojang.blaze3d.vertex.PoseStack;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SolidBucketItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemRenderer.class, priority = 1010)
public abstract class MixinItemRenderer {
	@Inject(method = "render", at = @At(value = "HEAD"))
	private void changeId(ItemStack pItemRenderer0, ItemDisplayContext pItemTransforms$TransformType1, boolean pBoolean2, PoseStack pPoseStack3, MultiBufferSource pMultiBufferSource4, int pInt5, int pInt6, BakedModel pBakedModel7, CallbackInfo ci) {
		// Visus 0.12.0 (V-68): always saved, so the RETURN below pairs with it. The block entity id was saved for block items
		// only but always put back, so any other item drawn by a block entity set that entity's id to 0.
		CapturedRenderingState state = CapturedRenderingState.INSTANCE;
		dev.visus.render.RenderIdStack.ITEM.push(state.getCurrentRenderedBlockEntity(), state.getCurrentRenderedItem());
		iris$setupId(pItemRenderer0);
	}

	@Unique
	private void iris$setupId(ItemStack pItemRenderer0) {
		if (WorldRenderingSettings.INSTANCE.getItemIds() == null) return;

		if (pItemRenderer0.getItem() instanceof BlockItem blockItem && !(pItemRenderer0.getItem() instanceof SolidBucketItem)) {
			if (WorldRenderingSettings.INSTANCE.getBlockStateIds() == null) return;

			CapturedRenderingState.INSTANCE.setCurrentBlockEntity(1);

			CapturedRenderingState.INSTANCE.setCurrentRenderedItem(WorldRenderingSettings.INSTANCE.getBlockStateIds().getOrDefault(blockItem.getBlock().defaultBlockState(), 0));
		} else {
			// Visus 0.10.0 (V-35): cached per item instead of a NamespacedId per render.
			CapturedRenderingState.INSTANCE.setCurrentRenderedItem(dev.visus.render.RenderIds.item(WorldRenderingSettings.INSTANCE.getItemIds(), pItemRenderer0.getItem()));
		}
	}

	@Inject(method = "render", at = @At(value = "RETURN"))
	private void changeId3(CallbackInfo ci) {
		dev.visus.render.RenderIdStack saved = dev.visus.render.RenderIdStack.ITEM;
		saved.pop();
		CapturedRenderingState.INSTANCE.setCurrentBlockEntity(saved.first());
		CapturedRenderingState.INSTANCE.setCurrentRenderedItem(saved.second());
	}
}
