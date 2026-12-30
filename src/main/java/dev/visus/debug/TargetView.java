package dev.visus.debug;

import com.google.common.collect.ImmutableSet;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.program.Program;
import net.irisshaders.iris.gl.program.ProgramBuilder;
import net.irisshaders.iris.gl.program.ProgramSamplers;
import net.irisshaders.iris.gl.program.ProgramUniforms;
import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.texture.InternalTextureFormat;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.pathways.FullScreenQuadRenderer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shadows.ShadowRenderTargets;
import net.irisshaders.iris.targets.RenderTarget;
import net.irisshaders.iris.targets.RenderTargets;
import net.minecraft.client.Minecraft;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shows one of the pack's buffers in place of the picture (Visus 0.17.0, {@code /visus view}). It is drawn when the frame is
 * done, so a buffer shows what the last pass left in it. A shadow map keeps its square shape. Values that are not numbers are
 * magenta, a common cause of black or flickering spots.
 */
public final class TargetView {
	private static final String VERTEX = """
		#version 330 core
		layout(location = 0) in vec3 iris_Position;
		void main() {
			gl_Position = vec4(iris_Position.xy * 2.0 - 1.0, 0.0, 1.0);
		}
		""";
	private static final String FRAGMENT = """
		#version 330 core
		uniform PREFIXsampler2D target;
		uniform vec2 viewSize;
		uniform vec2 shownSize;
		uniform vec4 look; // channel (-1: color), lowest and highest value shown, far plane of a depth buffer or 0
		layout(location = 0) out vec4 color;
		void main() {
			vec2 at = (gl_FragCoord.xy - 0.5 * (viewSize - shownSize)) / shownSize;
			if (any(lessThan(at, vec2(0.0))) || any(greaterThanEqual(at, vec2(1.0)))) {
				color = vec4(0.05, 0.05, 0.05, 1.0);
				return;
			}
			vec4 value = vec4(texelFetch(target, ivec2(at * vec2(textureSize(target, 0))), 0));
			if (look.w > 0.0) value.r = 0.1 * look.w / (look.w + 0.05 - (value.r * 2.0 - 1.0) * (look.w - 0.05));
			vec3 shown = look.x < 0.0 ? value.rgb : vec3(value[int(look.x)]);
			if (any(isnan(shown)) || any(isinf(shown))) color = vec4(1.0, 0.0, 1.0, 1.0);
			else color = vec4((shown - look.y) / (look.z - look.y), 1.0);
		}
		""";
	static final List<String> CHANNELS = List.of("rgb", "r", "g", "b", "a");
	private static final int FLOAT = 0, INT = 1, UINT = 2;
	private static final String[] PREFIXES = {"", "i", "u"};

	/**
	 * What to show.
	 *
	 * @param range false: 0 to 1, and a depth buffer as distance
	 */
	record Choice(String target, String channels, boolean range, float min, float max) {
	}

	/** One of the pack's buffers as it is now. */
	record Buffer(int texture, String format, int width, int height, int kind, boolean depth, boolean shadow) {
	}

	private static Choice choice;
	private static Buffer shown;
	private static final Program[] programs = new Program[3];
	private static GlSampler sampler;
	private static final Vector2f viewSize = new Vector2f(), shownSize = new Vector2f();
	private static final Vector4f look = new Vector4f();

	private TargetView() {
	}

	static void show(Choice next) {
		choice = next;
		shown = null;
	}

	static Choice choice() {
		return choice;
	}

	/** What is on the screen now, for its label; null when nothing is. */
	static Buffer shown() {
		return choice == null ? null : shown;
	}

	/** The names that {@link #find} knows for the pack in use. */
	static List<String> names() {
		List<String> names = new ArrayList<>();
		if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)) return names;
		RenderTargets targets = pipeline.visus$renderTargets();
		for (int i = 0; i < targets.getRenderTargetCount(); i++) if (targets.get(i) != null) names.add("colortex" + i);
		for (int i = 0; i < (targets.visus$hasDepthTextureNoHand() ? 3 : 2); i++) names.add("depthtex" + i);
		ShadowRenderTargets shadow = pipeline.visus$shadowRenderTargetsIfCreated();
		if (shadow != null) {
			names.add("shadowtex0");
			names.add("shadowtex1");
			for (int i = 0; i < shadow.getRenderTargetCount(); i++) if (shadow.get(i) != null) names.add("shadowcolor" + i);
		}
		return names;
	}

	/** A buffer by the name shaders use, or null if the pack has none. */
	static Buffer find(IrisRenderingPipeline pipeline, String name) {
		int digits = name.length();
		while (digits > 0 && Character.isDigit(name.charAt(digits - 1))) digits--;
		if (digits == name.length() || name.length() - digits > 3) return null;
		int index = Integer.parseInt(name.substring(digits));
		RenderTargets targets = pipeline.visus$renderTargets();
		ShadowRenderTargets shadow = pipeline.visus$shadowRenderTargetsIfCreated();
		int width = targets.getCurrentWidth(), height = targets.getCurrentHeight();
		switch (name.substring(0, digits)) {
			case "colortex" -> {
				return index < targets.getRenderTargetCount() ? color(targets.get(index), false) : null;
			}
			case "shadowcolor" -> {
				return shadow != null && index < shadow.getRenderTargetCount() ? color(shadow.get(index), true) : null;
			}
			case "depthtex" -> {
				return switch (index) {
					case 0 -> new Buffer(targets.getDepthTexture(), "depth", width, height, FLOAT, true, false);
					case 1 -> new Buffer(targets.getDepthTextureNoTranslucents().getTextureId(), "depth", width, height, FLOAT, true, false);
					case 2 -> !targets.visus$hasDepthTextureNoHand() ? null : new Buffer(targets.getDepthTextureNoHand().getTextureId(), "depth", width, height, FLOAT, true, false);
					default -> null;
				};
			}
			case "shadowtex" -> {
				if (shadow == null || index > 1) return null;
				int size = shadow.getResolution();
				return new Buffer((index == 0 ? shadow.getDepthTexture() : shadow.getDepthTextureNoTranslucents()).getTextureId(), "depth",
					size, size, FLOAT, true, true);
			}
			default -> {
				return null;
			}
		}
	}

	private static Buffer color(RenderTarget target, boolean shadow) {
		if (target == null) return null;
		InternalTextureFormat format = target.getInternalFormat();
		return new Buffer(target.getMainTexture(), format.name(), target.getWidth(), target.getHeight(), kind(format), false, shadow);
	}

	static int kind(InternalTextureFormat format) {
		if (!format.getPixelFormat().isInteger()) return FLOAT;
		return format.name().endsWith("UI") ? UINT : INT;
	}

	/** The part of the screen the buffer fills: all of it, or the largest square for a shadow map. */
	static void fit(Buffer buffer, int width, int height, Vector2f to) {
		if (buffer.shadow) to.set(Math.min(width, height));
		else to.set(width, height);
	}

	/** After the last pass. The main framebuffer is bound afterwards. */
	public static void draw(IrisRenderingPipeline pipeline) {
		if (choice == null) return;
		Buffer buffer = shown = find(pipeline, choice.target);
		if (buffer == null) return;
		com.mojang.blaze3d.pipeline.RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
		viewSize.set(main.width, main.height);
		fit(buffer, main.width, main.height, shownSize);
		boolean distance = buffer.depth && !buffer.shadow && !choice.range;
		// Distance in blocks, white at the render distance. The far plane is further away: 4 times, or much more with a mod for distant terrain.
		net.minecraft.client.renderer.GameRenderer renderer = Minecraft.getInstance().gameRenderer;
		look.set(CHANNELS.indexOf(buffer.depth ? "r" : choice.channels) - 1, choice.range ? choice.min : 0,
			choice.range ? choice.max : distance ? Math.max(16, renderer.getRenderDistance()) : 1, distance ? renderer.getDepthFar() : 0);

		main.bindWrite(true);
		Program program = programs[buffer.kind];
		if (program == null) program = programs[buffer.kind] = build(PREFIXES[buffer.kind]);
		program.use();
		FullScreenQuadRenderer.INSTANCE.begin();
		GlStateManager._colorMask(true, true, true, true);
		RenderSystem.disableBlend();
		FullScreenQuadRenderer.INSTANCE.renderQuad();
		FullScreenQuadRenderer.INSTANCE.end();
		ProgramUniforms.clearActiveUniforms();
		ProgramSamplers.clearActiveSamplers();
		Program.unbind();
		GlStateManager._activeTexture(GL30C.GL_TEXTURE0);
		RenderSystem.bindTexture(0);
		RenderSystem.defaultBlendFunc();
	}

	private static Program build(String prefix) {
		if (sampler == null) sampler = new GlSampler(false, false, false, false); // reads a shadow map without comparing
		ProgramBuilder builder = ProgramBuilder.begin("visusTargetView" + prefix, VERTEX, null, FRAGMENT.replace("PREFIX", prefix), ImmutableSet.of());
		builder.addDynamicSampler(TextureType.TEXTURE_2D, () -> shown.texture, sampler, "target");
		builder.uniform2f(UniformUpdateFrequency.PER_FRAME, "viewSize", () -> viewSize);
		builder.uniform2f(UniformUpdateFrequency.PER_FRAME, "shownSize", () -> shownSize);
		builder.uniform4f(UniformUpdateFrequency.PER_FRAME, "look", () -> look);
		return builder.build();
	}

	/** With the pipeline it was made for; the choice stays. */
	public static void destroy() {
		for (int i = 0; i < programs.length; i++) {
			if (programs[i] != null) programs[i].destroy();
			programs[i] = null;
		}
		if (sampler != null) sampler.destroy();
		sampler = null;
		shown = null;
	}

	/** For the label on the screen. */
	static String describe() {
		if (choice == null) return null;
		Buffer shown = TargetView.shown;
		if (shown == null && Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline) shown = find(pipeline, choice.target);
		if (shown == null) return choice.target + ": not used by this shader pack";
		String text = choice.target + "  " + shown.format + "  " + shown.width + "x" + shown.height;
		if (!shown.depth) text += "  " + choice.channels;
		if (choice.range) text += String.format(Locale.ROOT, "  %s to %s", choice.min, choice.max);
		else if (shown.depth && !shown.shadow) text += "  as distance";
		return text;
	}
}
