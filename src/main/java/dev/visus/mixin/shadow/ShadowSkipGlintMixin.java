package dev.visus.mixin.shadow;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.visus.config.VisusConfig;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Shadow skip list (architecture §4.4, from CoO): items report no enchantment glint while the shadow map renders, so
 * the glint layer (an extra draw per item) is not drawn there.
 */
@Mixin(ItemStack.class)
public abstract class ShadowSkipGlintMixin {
	// Visus 0.9.4: at HEAD (the item's own foil check is skipped while it would be thrown away), and only on the render
	// thread: hasFoil is also called off it (tooltips, other mods' workers), which must not see the shadow pass.
	@Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
	private void visus$noGlintInShadow(CallbackInfoReturnable<Boolean> cir) {
		if (ShadowRenderingState.areShadowsCurrentlyBeingRendered() && VisusConfig.get().skipGlintInShadow
			&& RenderSystem.isOnRenderThread()) {
			cir.setReturnValue(false);
		}
	}
}
