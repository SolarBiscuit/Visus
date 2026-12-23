package dev.visus.mixin.render;

import com.mojang.blaze3d.platform.Window;
import dev.visus.render.FrameProbe;
import dev.visus.render.FrameProbeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** For {@link FrameProbe}: the wait at the buffer swap. Does nothing unless the probe is on. */
@Mixin(Window.class)
public class WindowSwapMixin {
	@Unique
	private long visus$swapStart;

	@Inject(method = "updateDisplay", at = @At("HEAD"))
	private void visus$beforeSwap(CallbackInfo ci) {
		if (!FrameProbe.ENABLED) return;
		FrameProbeHooks.beforeSwap();
		visus$swapStart = System.nanoTime();
	}

	@Inject(method = "updateDisplay", at = @At("RETURN"))
	private void visus$afterSwap(CallbackInfo ci) {
		if (FrameProbe.ENABLED) FrameProbe.swap += System.nanoTime() - visus$swapStart;
	}
}
