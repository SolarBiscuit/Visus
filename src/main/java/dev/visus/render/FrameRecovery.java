package dev.visus.render;

import dev.visus.Visus;
import net.irisshaders.batchedentityrendering.impl.RenderBuffersExt;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.layer.GbufferPrograms;
import net.minecraft.client.Minecraft;

/**
 * Visus 0.12.0 (V-65): called at the start of every game loop turn, between frames. If a mod swallowed an exception thrown
 * while the level was being rendered, begin/end pairs stay open, and every later frame fails on them
 * ("GbufferPrograms in weird state", "Wrapping function stack not empty"). Nothing can be open here, so they are closed.
 */
public final class FrameRecovery {
	private static boolean warned;

	private FrameRecovery() {
	}

	public static void beforeFrame(Minecraft client) {
		boolean recovered = GbufferPrograms.visus$resetAfterFailedFrame();
		// Null until the game's constructor has finished.
		if (client.renderBuffers() instanceof RenderBuffersExt buffers) {
			recovered |= buffers.visus$resetLevelRendering();
		}
		RenderIdStack.ENTITY.clear();
		RenderIdStack.ITEM.clear();
		if (!recovered) return;

		Iris.getPipelineManager().clearLevelRenderState();
		if (!warned) {
			warned = true;
			Visus.LOGGER.warn("The last frame ended in the middle of the level render, probably because a renderer threw and another mod "
				+ "caught it; the render state was reset (logged once).");
		}
	}
}
