package net.irisshaders.iris.gl.texture;

import com.mojang.blaze3d.systems.RenderSystem;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import net.irisshaders.iris.mixin.GlStateManagerAccessor;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryUtil;

import java.util.function.BooleanSupplier;

public interface DepthCopyStrategy {
	/** For two textures allocated with the same internal format. Otherwise use {@link #forTextures}. */
	static DepthCopyStrategy fastest(boolean combinedStencilRequired) {
		return choose(hasCopyImage(), combinedStencilRequired, () -> true);
	}

	/**
	 * Visus 0.17.5: the fastest copy this driver accepts from {@code sourceTexture} to {@code destTexture}. Both must be
	 * allocated, and what {@code destTexture} holds in its first texel is overwritten.
	 *
	 * <p>{@code glCopyImageSubData} needs matching internal formats. Vanilla asks for its depth buffer without a size
	 * ({@code GL_DEPTH_COMPONENT}) and the copies have a sized format. Some drivers compare what they allocated, which is
	 * the same; Mesa compares what was asked for and refuses every copy. So the driver is asked once, here.
	 */
	static DepthCopyStrategy forTextures(boolean combinedStencilRequired, int sourceTexture, int destTexture) {
		return choose(hasCopyImage(), combinedStencilRequired, () -> Gl43CopyImage.accepts(sourceTexture, destTexture));
	}

	static DepthCopyStrategy choose(boolean hasCopyImage, boolean combinedStencilRequired, BooleanSupplier copyImageAccepted) {
		if (hasCopyImage && copyImageAccepted.getAsBoolean()) {
			return new Gl43CopyImage();
		}

		if (combinedStencilRequired) {
			return new Gl30BlitFbCombinedDepthStencil();
		} else {
			return new Gl20CopyTexture();
		}
	}

	private static boolean hasCopyImage() {
		// Check whether glCopyImageSubData is available by checking the function directly...
		// Gl.getCapabilities().OpenGL43 can be false even if OpenGL 4.3 functions are supported,
		// because Minecraft requests an OpenGL 3.2 forward compatible function.
		//
		// Perhaps calling GL43.isAvailable would be a different option, but we only need one
		// function, so we just check for that function.
		return GL.getCapabilities().glCopyImageSubData != MemoryUtil.NULL;
	}

	boolean needsDestFramebuffer();

	/**
	 * Executes the copy. May or may not clobber GL_READ_FRAMEBUFFER and GL_DRAW_FRAMEBUFFER bindings - the caller is
	 * responsible for ensuring that they are restored to sensible values, or that the previous values are not relied
	 * on. The callee is responsible for ensuring that texture bindings are not modified.
	 *
	 * @param destFb The destination framebuffer. If {@link #needsDestFramebuffer()} returns false, then this param
	 *               will not be used, and it can be null.
	 */
	void copy(GlFramebuffer sourceFb, int sourceTexture, GlFramebuffer destFb, int destTexture, int width, int height);

	// FB -> T
	class Gl20CopyTexture implements DepthCopyStrategy {
		private Gl20CopyTexture() {
			// private
		}

		@Override
		public boolean needsDestFramebuffer() {
			return false;
		}

		@Override
		public void copy(GlFramebuffer sourceFb, int sourceTexture, GlFramebuffer destFb, int destTexture, int width, int height) {
			sourceFb.bindAsReadBuffer();

			int previousTexture = GlStateManagerAccessor.getTEXTURES()[GlStateManagerAccessor.getActiveTexture()].binding;

			IrisRenderSystem.copyTexSubImage2D(
				destTexture,
				// target
				GL20C.GL_TEXTURE_2D,
				// level
				0,
				// xoffset, yoffset
				0, 0,
				// x, y
				0, 0,
				// width
				width,
				// height
				height);

			RenderSystem.bindTexture(previousTexture);
		}
	}

	// FB -> FB
	class Gl30BlitFbCombinedDepthStencil implements DepthCopyStrategy {
		private Gl30BlitFbCombinedDepthStencil() {
			// private
		}

		@Override
		public boolean needsDestFramebuffer() {
			return true;
		}

		@Override
		public void copy(GlFramebuffer sourceFb, int sourceTexture, GlFramebuffer destFb, int destTexture, int width, int height) {
			IrisRenderSystem.blitFramebuffer(sourceFb.getId(), destFb.getId(), 0, 0, width, height,
				0, 0, width, height,
				GL30C.GL_DEPTH_BUFFER_BIT | GL30C.GL_STENCIL_BUFFER_BIT,
				GL30C.GL_NEAREST);
		}
	}

	// T -> T
	// Fastest
	class Gl43CopyImage implements DepthCopyStrategy {
		private Gl43CopyImage() {
			// private
		}

		/** Copies one texel to see whether the driver refuses. A refusal is an answer here, so it is kept out of the log. */
		private static boolean accepts(int sourceTexture, int destTexture) {
			GLCapabilities caps = GL.getCapabilities();
			boolean reporting = (caps.OpenGL43 || caps.GL_KHR_debug) && GL11C.glIsEnabled(GL43C.GL_DEBUG_OUTPUT);
			if (reporting) {
				GL11C.glDisable(GL43C.GL_DEBUG_OUTPUT);
			}

			// Errors left by earlier calls are not about this copy.
			for (int i = 0; i < 8 && GL11C.glGetError() != GL11C.GL_NO_ERROR; i++) {
				// drained
			}
			copyImage(sourceTexture, destTexture, 1, 1);
			boolean accepted = GL11C.glGetError() == GL11C.GL_NO_ERROR;

			if (reporting) {
				GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT);
			}
			return accepted;
		}

		@Override
		public boolean needsDestFramebuffer() {
			return false;
		}

		@Override
		public void copy(GlFramebuffer sourceFb, int sourceTexture, GlFramebuffer destFb, int destTexture, int width, int height) {
			copyImage(sourceTexture, destTexture, width, height);
		}

		private static void copyImage(int sourceTexture, int destTexture, int width, int height) {
			GL43C.glCopyImageSubData(
				sourceTexture,
				GL43C.GL_TEXTURE_2D,
				0,
				0,
				0,
				0,
				destTexture,
				GL43C.GL_TEXTURE_2D,
				0,
				0,
				0,
				0,
				width,
				height,
				1
			);
		}
	}
}
