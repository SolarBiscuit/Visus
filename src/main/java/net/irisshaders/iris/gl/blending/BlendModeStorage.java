package net.irisshaders.iris.gl.blending;

import com.mojang.blaze3d.platform.GlStateManager;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.mixin.GlStateManagerAccessor;
import net.irisshaders.iris.mixin.statelisteners.BooleanStateAccessor;

public class BlendModeStorage {
	private static boolean originalBlendEnable;
	// Visus 0.11.0: the saved blend function as four ints, not a BlendMode per override.
	private static int originalSrcRgb;
	private static int originalDstRgb;
	private static int originalSrcAlpha;
	private static int originalDstAlpha;
	private static boolean blendLocked;

	public static boolean isBlendLocked() {
		return blendLocked;
	}

	/** Saves the current blend state, unless the blend mode is already locked. */
	private static void saveOriginal() {
		if (!blendLocked) {
			GlStateManager.BlendState blendState = GlStateManagerAccessor.getBLEND();

			originalBlendEnable = ((BooleanStateAccessor) blendState.mode).isEnabled();
			deferBlendFunc(blendState.srcRgb, blendState.dstRgb, blendState.srcAlpha, blendState.dstAlpha);
		}
	}

	public static void overrideBlend(BlendMode override) {
		saveOriginal();

		blendLocked = false;

		if (override == null) {
			GlStateManager._disableBlend();
		} else {
			GlStateManager._enableBlend();
			GlStateManager._blendFuncSeparate(override.srcRgb(), override.dstRgb(), override.srcAlpha(), override.dstAlpha());
		}

		blendLocked = true;
	}

	public static void overrideBufferBlend(int index, BlendMode override) {
		saveOriginal();

		if (override == null) {
			IrisRenderSystem.disableBufferBlend(index);
		} else {
			IrisRenderSystem.enableBufferBlend(index);
			IrisRenderSystem.blendFuncSeparatei(index, override.srcRgb(), override.dstRgb(), override.srcAlpha(), override.dstAlpha());
		}

		blendLocked = true;
	}

	public static void deferBlendModeToggle(boolean enabled) {
		originalBlendEnable = enabled;
	}

	public static void deferBlendFunc(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
		originalSrcRgb = srcRgb;
		originalDstRgb = dstRgb;
		originalSrcAlpha = srcAlpha;
		originalDstAlpha = dstAlpha;
	}

	/** For tests: the blend function {@link #restoreBlend()} would set. */
	static BlendMode savedBlendFunc() {
		return new BlendMode(originalSrcRgb, originalDstRgb, originalSrcAlpha, originalDstAlpha);
	}

	public static void restoreBlend() {
		if (!blendLocked) {
			return;
		}

		blendLocked = false;

		if (originalBlendEnable) {
			GlStateManager._enableBlend();
		} else {
			GlStateManager._disableBlend();
		}

		GlStateManager._blendFuncSeparate(originalSrcRgb, originalDstRgb, originalSrcAlpha, originalDstAlpha);
	}
}
