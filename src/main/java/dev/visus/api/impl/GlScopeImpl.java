package dev.visus.api.impl;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import dev.visus.api.gl.GlScope;
import dev.visus.gl.BindTracker;
import dev.visus.render.FrameProbe;
import dev.visus.render.FrameProbeHooks;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.buffer.ShaderStorageBufferHolder;
import net.irisshaders.iris.gl.sampler.SamplerLimits;
import net.irisshaders.iris.mixin.GlStateManagerAccessor;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

import java.util.Set;
import java.util.TreeSet;

/**
 * A raw-GL scope (fixes NeoVoxy #29, GL state drift). On close the real GL state is made equal to what Minecraft's
 * {@code GlStateManager} cache, Iris's sampler cache and Visus's {@link BindTracker} believe it is, whatever raw GL
 * ran inside: blend (enable and function), depth (test, function, mask), colour mask, active texture and the textures
 * of the units a program can read, sampler objects, the program, the viewport, cull, scissor, the framebuffers last bound
 * through {@code GlStateManager}, and the pack's shader storage buffers (Iris binds those once per pipeline). Per-buffer blend state changed
 * through the scope's own methods is put back exactly as it was. The units and
 * bindings an owner got from {@code SamplerUnits} are its own and are left as they are.
 *
 * <p>Visus 0.17.0 (PM-21): opening a scope asks the driver nothing; every value comes from those caches. With
 * {@code -Dvisus.scope.verify=true} the caches are compared with the driver whenever a scope opens, and each kind of
 * difference is logged once. Only the per-buffer blend methods still read the driver, on the first use of a buffer.
 *
 * <p>One instance, reused (scopes do not nest), so opening and closing does not allocate. Render thread only.
 */
final class GlScopeImpl implements GlScope {
	private static final int MAX_BUFFERS = 8;
	/** Render thread. The game suite switches it with {@code visus:feature}. */
	static boolean verify = Boolean.getBoolean("visus.scope.verify");
	/** For the game suite ({@code visus:stats}): scopes compared with the driver, and the differences found. */
	static int verified;
	static final Set<String> DIFFERENCES = new TreeSet<>();

	private boolean open;
	private boolean probed;
	private String owner;
	private int drawFramebuffer;
	private int readFramebuffer;
	private boolean cull;
	// Visus 0.9.7: scissor test and box, saved at open (raw GL in the scope could leave scissoring on).
	private boolean scissor;
	private final int[] scissorBox = new int[4];
	private int touchedBuffers;
	private final int[] srcRgb = new int[MAX_BUFFERS];
	private final int[] dstRgb = new int[MAX_BUFFERS];
	private final int[] srcAlpha = new int[MAX_BUFFERS];
	private final int[] dstAlpha = new int[MAX_BUFFERS];
	private final boolean[] blendEnabled = new boolean[MAX_BUFFERS];

	GlScope open(String owner) {
		if (open) {
			throw new IllegalStateException("A Visus GL scope is already open (by " + this.owner + "); scopes do not nest");
		}
		open = true;
		this.owner = owner;
		touchedBuffers = 0;
		drawFramebuffer = BindTracker.lastDrawFramebuffer();
		readFramebuffer = BindTracker.lastReadFramebuffer();
		cull = GlStateManagerAccessor.getCULL().enable.enabled;
		scissor = GlStateManagerAccessor.getSCISSOR().mode.enabled;
		if (!BindTracker.lastScissorBox(scissorBox)) {
			// Nothing has set a box yet: read it this once.
			GL11C.glGetIntegerv(GL11C.GL_SCISSOR_BOX, scissorBox);
			BindTracker.onScissorBox(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
		}
		if (verify) verify(owner);
		if (FrameProbe.ENABLED) {
			probed = FrameProbeHooks.begin(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline
				&& !pipeline.isBeforeTranslucent ? FrameProbe.Part.LOD_WATER : FrameProbe.Part.LOD);
		}
		return this;
	}

	private void verify(String owner) {
		verified++;
		compare(owner, "draw framebuffer", drawFramebuffer, GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING));
		compare(owner, "read framebuffer", readFramebuffer, GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING));
		compare(owner, "cull", cull ? 1 : 0, GL11C.glGetInteger(GL11C.GL_CULL_FACE));
		compare(owner, "scissor test", scissor ? 1 : 0, GL11C.glGetInteger(GL11C.GL_SCISSOR_TEST));
		int[] box = new int[4];
		GL11C.glGetIntegerv(GL11C.GL_SCISSOR_BOX, box);
		for (int i = 0; i < 4; i++) compare(owner, "scissor box [" + i + "]", scissorBox[i], box[i]);
	}

	private static void compare(String owner, String what, int cached, int driver) {
		if (cached != driver && DIFFERENCES.add(what)) {
			Iris.logger.warn("[gl scope] " + what + " is " + driver + " in the driver but " + cached + " in the cache, when " + owner + " opened its scope");
		}
	}

	private void touch(int buffer) {
		if (!open) throw new IllegalStateException("The Visus GL scope is closed");
		if (buffer < 0 || buffer >= MAX_BUFFERS) throw new IllegalArgumentException("draw buffer " + buffer + " is outside 0.." + (MAX_BUFFERS - 1));
		int bit = 1 << buffer;
		if ((touchedBuffers & bit) != 0) return;
		touchedBuffers |= bit;
		srcRgb[buffer] = GL30C.glGetIntegeri(GL14C.GL_BLEND_SRC_RGB, buffer);
		dstRgb[buffer] = GL30C.glGetIntegeri(GL14C.GL_BLEND_DST_RGB, buffer);
		srcAlpha[buffer] = GL30C.glGetIntegeri(GL14C.GL_BLEND_SRC_ALPHA, buffer);
		dstAlpha[buffer] = GL30C.glGetIntegeri(GL14C.GL_BLEND_DST_ALPHA, buffer);
		blendEnabled[buffer] = GL30C.glIsEnabledi(GL11C.GL_BLEND, buffer);
	}

	@Override
	public void blendFuncSeparatei(int buffer, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
		// Visus 0.12.0 (V-64): without GL 4.0 or ARB_draw_buffers_blend the call is a null function pointer.
		if (!IrisRenderSystem.supportsBufferBlending()) {
			throw new UnsupportedOperationException("This driver has no per-buffer blend functions (GL 4.0 or ARB_draw_buffers_blend)");
		}
		touch(buffer);
		IrisRenderSystem.blendFuncSeparatei(buffer, srcRgb, dstRgb, srcAlpha, dstAlpha);
	}

	@Override
	public void enableBlendi(int buffer) {
		touch(buffer);
		GL30C.glEnablei(GL11C.GL_BLEND, buffer);
	}

	@Override
	public void disableBlendi(int buffer) {
		touch(buffer);
		GL30C.glDisablei(GL11C.GL_BLEND, buffer);
	}

	@Override
	public void close() {
		if (!open) return;
		open = false;
		owner = null;

		// Global blend first (glBlendFuncSeparate sets every buffer), then the buffers changed through this scope.
		GlStateManager.BlendState blend = GlStateManagerAccessor.getBLEND();
		setEnabled(GL11C.GL_BLEND, blend.mode.enabled);
		GL14C.glBlendFuncSeparate(blend.srcRgb, blend.dstRgb, blend.srcAlpha, blend.dstAlpha);
		boolean perBufferFunctions = touchedBuffers != 0 && IrisRenderSystem.supportsBufferBlending();
		for (int i = 0; i < MAX_BUFFERS; i++) {
			if ((touchedBuffers & (1 << i)) == 0) continue;
			if (perBufferFunctions) IrisRenderSystem.blendFuncSeparatei(i, srcRgb[i], dstRgb[i], srcAlpha[i], dstAlpha[i]);
			if (blendEnabled[i]) GL30C.glEnablei(GL11C.GL_BLEND, i);
			else GL30C.glDisablei(GL11C.GL_BLEND, i);
		}
		touchedBuffers = 0;

		GlStateManager.DepthState depth = GlStateManagerAccessor.getDEPTH();
		setEnabled(GL11C.GL_DEPTH_TEST, depth.mode.enabled);
		GL11C.glDepthFunc(depth.func);
		GL11C.glDepthMask(depth.mask);

		GlStateManager.ColorMask mask = GlStateManagerAccessor.getCOLOR_MASK();
		GL11C.glColorMask(mask.red, mask.green, mask.blue, mask.alpha);

		setEnabled(GL11C.GL_CULL_FACE, cull);
		setEnabled(GL11C.GL_SCISSOR_TEST, scissor);
		GL11C.glScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);

		GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
		GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, readFramebuffer);
		GL11C.glViewport(GlStateManager.Viewport.x(), GlStateManager.Viewport.y(), GlStateManager.Viewport.width(),
			GlStateManager.Viewport.height());

		GL20C.glUseProgram(BindTracker.lastProgram());

		GlStateManager.TextureState[] textures = GlStateManagerAccessor.getTEXTURES();
		Set<Integer> reserved = VisusApiImpl.INSTANCE.samplerUnitsImpl().reservedTextureUnits();
		// Visus 0.17.0 (PM-21): the cache has 128 entries (MixinGlStateManager). No program reads a unit at or above the
		// driver's maximum (32 on common drivers), so the rest were about 200 calls per scope for nothing.
		int units = Math.min(textures.length, SamplerLimits.get().getMaxTextureUnits());
		for (int i = 0; i < units; i++) {
			if (!reserved.isEmpty() && reserved.contains(i)) continue; // an API owner's unit (V-64)
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + i);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, textures[i].binding);
		}
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + GlStateManagerAccessor.getActiveTexture());
		IrisRenderSystem.visus$reapplySamplers();

		// The pack's shader storage buffers are bound once, when its pipeline is built, and must stay bound.
		if (Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline) {
			ShaderStorageBufferHolder buffers = pipeline.visus$shaderStorageBuffers();
			if (buffers != null && !pipeline.visus$isDestroyed()) buffers.setupBuffers();
		}

		// Vanilla re-binds its vertex arrays only when it thinks they changed.
		BufferUploader.invalidate();
		if (probed) {
			probed = false;
			FrameProbeHooks.finish();
		}
	}

	private static void setEnabled(int cap, boolean enabled) {
		if (enabled) GL11C.glEnable(cap);
		else GL11C.glDisable(cap);
	}
}
