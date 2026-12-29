package dev.visus.shader;

import com.google.common.collect.ImmutableSet;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import net.irisshaders.iris.gl.program.Program;
import net.irisshaders.iris.gl.program.ProgramBuilder;
import net.irisshaders.iris.gl.texture.DepthBufferFormat;
import net.irisshaders.iris.mixin.GlStateManagerAccessor;
import net.irisshaders.iris.mixin.statelisteners.BooleanStateAccessor;
import net.irisshaders.iris.pathways.FullScreenQuadRenderer;
import net.irisshaders.iris.targets.DepthTexture;
import net.irisshaders.iris.texture.TextureInfoCache;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

/**
 * A screen-sized layer that mod shaders draw into ({@code own}), laid over the picture after the pack's final pass. The
 * pack's buffers are not touched. It costs nothing until a mod's shader needs it.
 *
 * <p><b>Color:</b> alpha is not coverage but how much of the picture behind stays visible, so the layer starts at
 * {@code (0, 0, 0, 1)}. Any blend function {@code (src, dst)} of a mod then works on the layer with {@code (0, dst)} for
 * alpha: opaque drawing makes it 0, glow leaves it alone. The end is {@code layer + picture * alpha}.
 *
 * <p><b>Depth:</b> the layer has its own. {@link #sync} takes over the scene's depth where it is nearer and empties the layer
 * there, because something was drawn in front since. That runs before a group of draws and in {@link #settle}, so terrain
 * hides a mod's sky and the hand hides everything. Both depth textures have the same format, so equal stays equal.
 *
 * <p><b>Glass and water</b> write depth too, but must not hide what is behind them. Nothing solid is drawn after them, so the
 * layer is emptied for the last time right before; from then on {@link #sync} takes over the depth only. What is seen through
 * glass keeps its own color: the layer is laid over the picture and cannot be tinted.
 */
public final class ModShaderLayer {
	private static final String VERTEX = """
		#version 330 core
		layout(location = 0) in vec3 iris_Position;
		void main() {
			gl_Position = vec4(iris_Position.xy * 2.0 - 1.0, 0.0, 1.0);
		}
		""";
	private static final String SYNC = """
		#version 330 core
		uniform sampler2D sceneDepth;
		layout(location = 0) out vec4 color;
		void main() {
			gl_FragDepth = texelFetch(sceneDepth, ivec2(gl_FragCoord.xy), 0).r;
			color = vec4(0.0, 0.0, 0.0, 1.0);
		}
		""";
	private static final String LAY = """
		#version 330 core
		uniform sampler2D layer;
		layout(location = 0) out vec4 color;
		void main() {
			color = texelFetch(layer, ivec2(gl_FragCoord.xy), 0);
		}
		""";
	/** Mods that draw one object at a time between other things would otherwise pay for a full-screen pass each. */
	private static final int MAX_SYNCS = 12;

	/** Something of the scene was drawn since the last {@link #sync}. */
	static boolean sceneChanged;

	private static boolean blendChanged;
	private static int srcRgb, dstRgb, srcAlpha, dstAlpha;

	private int width, height, sceneDepth;
	private DepthBufferFormat depthFormat;
	private int color;
	private DepthTexture depth;
	private GlFramebuffer framebuffer;
	private Program sync, lay;
	private boolean used;
	/** Glass and water are being drawn, or were. */
	private boolean settled;
	private ModShaderRules.Place place;
	private int syncs;
	/** For tests: full-screen passes of the last frame with the layer. */
	private int lastSyncs;

	/** A new frame. Forgets what an interrupted one left. */
	public void begin() {
		used = false;
		settled = false;
		syncs = 0;
	}

	/** All solid things are drawn, the solid hand too: glass and water come next. */
	public void settle() {
		if (used) {
			State state = STATE.save();
			int unit = GlStateManager._getActiveTexture();
			sync();
			GlStateManager._activeTexture(unit);
			state.restore();
			Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
		}
		settled = true;
	}

	/** Before a mod's shader binds its own state: makes the layer ready for a draw. */
	void prepare(ModShaderRules.Place at) {
		boolean first = !used;
		if (!first && !(sceneChanged || at != place) || syncs >= MAX_SYNCS) return;
		State state = STATE.save();
		int unit = GlStateManager._getActiveTexture();
		if (first) {
			ensureSize();
			framebuffer.bind();
			GlStateManager._colorMask(true, true, true, true);
			GlStateManager._depthMask(true);
			GlStateManager._clearColor(0, 0, 0, 1);
			GlStateManager._clearDepth(1);
			GlStateManager._clear(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT, false);
			GlStateManager._clearColor(0, 0, 0, 0);
			used = true;
		}
		place = at;
		sync();
		GlStateManager._activeTexture(unit);
		state.restore();
		Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
	}

	private void sync() {
		framebuffer.bind();
		sync.use();
		FullScreenQuadRenderer.INSTANCE.begin();
		GlStateManager._disableBlend();
		GlStateManager._colorMask(!settled, !settled, !settled, !settled);
		GlStateManager._enableDepthTest();
		GlStateManager._depthMask(true);
		GlStateManager._depthFunc(GL11C.GL_LESS);
		FullScreenQuadRenderer.INSTANCE.renderQuad();
		GlStateManager._depthFunc(GL11C.GL_LEQUAL);
		FullScreenQuadRenderer.INSTANCE.end();
		Program.unbind();
		sceneChanged = false;
		syncs++;
	}

	/** After a mod's shader has set its state: the draw goes into the layer. */
	void bind() {
		framebuffer.bind();
		GlStateManager.BlendState blend = GlStateManagerAccessor.getBLEND();
		boolean enabled = ((BooleanStateAccessor) blend.mode).isEnabled();
		srcRgb = blend.srcRgb;
		dstRgb = blend.dstRgb;
		srcAlpha = blend.srcAlpha;
		dstAlpha = blend.dstAlpha;
		blendChanged = true;
		blendOff = !enabled;
		if (enabled) {
			GlStateManager._blendFuncSeparate(srcRgb, dstRgb, GL11C.GL_ZERO, forAlpha(dstRgb));
		} else {
			GlStateManager._enableBlend();
			GlStateManager._blendFuncSeparate(GL11C.GL_ONE, GL11C.GL_ZERO, GL11C.GL_ZERO, GL11C.GL_ZERO);
		}
	}

	private static boolean blendOff;

	/** The alpha part has no color to multiply with; the closest is the alpha of the same side. */
	static int forAlpha(int factor) {
		return switch (factor) {
			case GL11C.GL_SRC_COLOR -> GL11C.GL_SRC_ALPHA;
			case GL11C.GL_ONE_MINUS_SRC_COLOR -> GL11C.GL_ONE_MINUS_SRC_ALPHA;
			default -> factor;
		};
	}

	static void restoreBlend() {
		if (!blendChanged) return;
		blendChanged = false;
		GlStateManager._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
		if (blendOff) GlStateManager._disableBlend();
	}

	/** Lays the layer over the finished picture. The main framebuffer is bound before and after. */
	public void finish() {
		if (!used) return;
		used = false;
		lastSyncs = syncs;
		syncs = 0;
		Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
		lay.use();
		FullScreenQuadRenderer.INSTANCE.begin();
		GlStateManager._colorMask(true, true, true, true);
		GlStateManager._enableBlend();
		GlStateManager._blendFuncSeparate(GL11C.GL_ONE, GL11C.GL_SRC_ALPHA, GL11C.GL_ZERO, GL11C.GL_ONE);
		FullScreenQuadRenderer.INSTANCE.renderQuad();
		FullScreenQuadRenderer.INSTANCE.end();
		Program.unbind();
		GlStateManager._activeTexture(GL30C.GL_TEXTURE0);
		RenderSystem.bindTexture(0);
		RenderSystem.disableBlend();
		RenderSystem.defaultBlendFunc();
	}

	private void ensureSize() {
		RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
		sceneDepth = main.getDepthTextureId();
		DepthBufferFormat format = DepthBufferFormat.fromGlEnumOrDefault(TextureInfoCache.INSTANCE.getInfo(sceneDepth).getSizedDepthFormat());
		if (framebuffer != null && width == main.width && height == main.height && format == depthFormat) return;

		destroyTargets();
		width = main.width;
		height = main.height;
		depthFormat = format;
		color = IrisRenderSystem.createTexture(GL11C.GL_TEXTURE_2D);
		IrisRenderSystem.texImage2D(color, GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA8, width, height, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, null);
		IrisRenderSystem.texParameteri(color, GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
		IrisRenderSystem.texParameteri(color, GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		depth = new DepthTexture("visus mod shader layer depth", width, height, format);
		framebuffer = new GlFramebuffer();
		framebuffer.addColorAttachment(0, color);
		framebuffer.addDepthAttachment(depth.getTextureId());
		framebuffer.drawBuffers(new int[]{0});
		if (sync == null) {
			sync = program("visusModShaderSync", SYNC, "sceneDepth", true);
			lay = program("visusModShaderLay", LAY, "layer", false);
		}
	}

	private Program program(String name, String fragment, String sampler, boolean scene) {
		ProgramBuilder builder = ProgramBuilder.begin(name, VERTEX, null, fragment, ImmutableSet.of());
		builder.addDynamicSampler(() -> scene ? sceneDepth : color, sampler);
		return builder.build();
	}

	public int lastSyncs() {
		return lastSyncs;
	}

	private void destroyTargets() {
		if (framebuffer != null) framebuffer.destroy();
		if (depth != null) depth.destroy();
		if (color != 0) GlStateManager._deleteTexture(color);
		framebuffer = null;
		depth = null;
		color = 0;
	}

	public void destroy() {
		destroyTargets();
		if (sync != null) sync.destroy();
		if (lay != null) lay.destroy();
		sync = null;
		lay = null;
		used = false;
	}

	private static final State STATE = new State();

	/** The state a full-screen pass changes and a mod may already have set for its draw. One instance, no allocation. */
	private static final class State {
		private boolean blend, depthTest, depthMask, red, green, blue, alpha;
		private int srcRgb, dstRgb, srcAlpha, dstAlpha, depthFunc;

		State save() {
			GlStateManager.BlendState b = GlStateManagerAccessor.getBLEND();
			blend = ((BooleanStateAccessor) b.mode).isEnabled();
			srcRgb = b.srcRgb;
			dstRgb = b.dstRgb;
			srcAlpha = b.srcAlpha;
			dstAlpha = b.dstAlpha;
			GlStateManager.DepthState d = GlStateManagerAccessor.getDEPTH();
			depthTest = ((BooleanStateAccessor) d.mode).isEnabled();
			depthMask = d.mask;
			depthFunc = d.func;
			GlStateManager.ColorMask c = GlStateManagerAccessor.getCOLOR_MASK();
			red = c.red;
			green = c.green;
			blue = c.blue;
			alpha = c.alpha;
			return this;
		}

		void restore() {
			GlStateManager._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
			if (blend) GlStateManager._enableBlend();
			else GlStateManager._disableBlend();
			GlStateManager._depthFunc(depthFunc);
			if (depthTest) GlStateManager._enableDepthTest();
			else GlStateManager._disableDepthTest();
			GlStateManager._depthMask(depthMask);
			GlStateManager._colorMask(red, green, blue, alpha);
		}
	}
}
