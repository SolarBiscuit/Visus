package dev.visus.shader;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.visus.Visus;
import dev.visus.config.VisusConfig;
import dev.visus.render.FrameProbe;
import dev.visus.shader.ModShaderRules.Blend;
import dev.visus.shader.ModShaderRules.Place;
import dev.visus.shader.ModShaderRules.Way;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.blending.DepthColorStorage;
import net.irisshaders.iris.mixin.GlStateManagerAccessor;
import net.irisshaders.iris.mixin.statelisteners.BooleanStateAccessor;
import net.irisshaders.iris.pathways.HandRenderer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.programs.FallbackShader;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11C;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Shaders of other mods under a shader pack (V-15). A pack knows nothing of them, so Oculus lets them draw nothing.
 *
 * <p>{@link #choose} sees every draw through a vertex buffer, where the real vertex format is known, and swaps in the
 * pack's program. Whatever still applies a mod's shader goes through {@link #beforeApply}, {@link #afterApply} and
 * {@link #beforeClear}. Outside the world (menus, HUD, glowing outlines) nothing here acts. Render thread only.
 */
public final class ModShaders {
	private static Way mode = Way.OFF;
	private static Map<String, Way> list = Map.of();
	/** Raised when the settings change; each shader then looks its way up again. */
	private static int generation;
	private static boolean configured;

	/** The layer is bound for a mod's shader, until its clear. */
	private static boolean redirected;

	private ModShaders() {
	}

	/** The pack's program for this draw, or the shader itself. */
	public static ShaderInstance choose(ShaderInstance shader, VertexFormat format) {
		if (FrameProbe.SWITCH && !FrameProbe.Feature.MOD_SHADERS.on) return shader;
		if (shader == null || shader instanceof ExtendedShader || shader instanceof FallbackShader) return shader;
		IrisRenderingPipeline pipeline = overriding();
		if (pipeline == null) return shader;
		ModShader mod = of(shader);
		if (mod.vanilla) return shader;
		mod.format = format;
		if (mod.way != Way.PACK || format == null) return shader;

		Place place = place(pipeline);
		ShaderKey key = ModShaderRules.packKey(format, place, blend());
		ShaderInstance program = key == null ? null : pipeline.getShaderMap().getShader(key);
		if (program == null) return shader;
		drawn(mod, place, Way.PACK, key);
		return program;
	}

	/** At the start of {@code ShaderInstance.apply}, before the shader binds anything. */
	public static void beforeApply(ShaderInstance shader) {
		if (redirected) release(); // the shader before this one was never cleared
		IrisRenderingPipeline pipeline = overriding();
		if (pipeline != null && way(of(shader)) == Way.OWN) pipeline.visus$modShaderLayer().prepare(place(pipeline));
	}

	/** At the end of {@code ShaderInstance.apply}. */
	public static void afterApply(ShaderInstance shader) {
		IrisRenderingPipeline pipeline = overriding();
		if (pipeline == null) {
			if (shouldOverrideShaders()) DepthColorStorage.disableDepthColor();
			return;
		}
		ModShader mod = of(shader);
		Way way = way(mod);
		if (!mod.vanilla) drawn(mod, place(pipeline), way, null);
		switch (way) {
			case OWN -> {
				pipeline.visus$modShaderLayer().bind();
				redirected = true;
			}
			default -> DepthColorStorage.disableDepthColor();
		}
	}

	/** At the start of {@code ShaderInstance.clear}. */
	public static void beforeClear() {
		if (redirected) {
			release();
		} else if (shouldOverrideShaders()) {
			DepthColorStorage.unlockDepthColor();
		}
	}

	/** A program of the pack is applied: what the layer knows of the scene's depth is out of date. */
	public static void onPackProgram() {
		if (redirected) release();
		ModShaderLayer.sceneChanged = true;
	}

	/** A mod's shader was applied and never cleared (see {@link dev.visus.gl.GlStateLocks}). */
	public static void releaseLeaked() {
		if (redirected) release();
	}

	private static void release() {
		redirected = false;
		ModShaderLayer.restoreBlend();
		Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
	}

	/** What happens to a shader that reached {@code apply} itself. */
	private static Way way(ModShader mod) {
		if (mod.vanilla || ShadowRenderer.ACTIVE || FrameProbe.SWITCH && !FrameProbe.Feature.MOD_SHADERS.on) return Way.OFF;
		// PACK gets here when no program fits, or when the mod draws without going through drawWithShader.
		return mod.way == Way.PACK ? Way.OWN : mod.way;
	}

	private static ModShader of(ShaderInstance shader) {
		ModShader.Holder holder = (ModShader.Holder) shader;
		ModShader mod = holder.visus$modShader();
		if (mod == null) {
			if (!configured) configure(VisusConfig.get().modShaderMode, VisusConfig.get().modShaderList);
			mod = ModShader.named(shader.getName());
			holder.visus$setModShader(mod);
		}
		if (mod.generation != generation) {
			Way listed = ModShaderRules.listed(list, mod.name);
			if (listed == null) listed = mode == Way.PACK ? ModShaderRules.listed(ModShaderRules.EXCEPTIONS, mod.name) : null;
			mod.way = listed == null ? mode : listed;
			mod.generation = generation;
		}
		return mod;
	}

	private static void drawn(ModShader mod, Place place, Way way, ShaderKey key) {
		mod.places |= 1 << place.ordinal();
		mod.draws[way.ordinal()]++;
		if (!mod.logged) {
			mod.logged = true;
			Visus.LOGGER.info("[mod shaders] {} drawn: place {}, format {}, way {}{}", mod.name, place.name().toLowerCase(java.util.Locale.ROOT),
				mod.format == null ? "unknown" : mod.format.getElementAttributeNames(), way.id(), key == null ? "" : " (" + key.getName() + ")");
		}
	}

	private static boolean shouldOverrideShaders() {
		return Iris.getPipelineManager().getPipelineNullable() instanceof net.irisshaders.iris.pipeline.ShaderRenderingPipeline p && p.shouldOverrideShaders();
	}

	private static IrisRenderingPipeline overriding() {
		WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
		return pipeline instanceof IrisRenderingPipeline p && p.shouldOverrideShaders() ? p : null;
	}

	private static Place place(IrisRenderingPipeline pipeline) {
		if (ShadowRenderer.ACTIVE) return Place.SHADOW;
		if (HandRenderer.INSTANCE.isActive()) return HandRenderer.INSTANCE.isRenderingSolid() ? Place.HAND_SOLID : Place.HAND_WATER;
		WorldRenderingPhase phase = pipeline.getPhase();
		return switch (phase) {
			case SKY, SUNSET, CUSTOM_SKY, SUN, MOON, STARS, VOID -> Place.SKY;
			case RAIN_SNOW -> Place.WEATHER;
			case BLOCK_ENTITIES -> Place.BLOCK_ENTITY;
			case ENTITIES -> Place.ENTITY;
			default -> Place.WORLD;
		};
	}

	private static Blend blend() {
		GlStateManager.BlendState state = GlStateManagerAccessor.getBLEND();
		if (!((BooleanStateAccessor) state.mode).isEnabled()) return Blend.NONE;
		return state.dstRgb == GL11C.GL_ONE ? Blend.GLOW : Blend.MIX;
	}

	/** Sets the ways; takes effect with the next draw. */
	public static void configure(Way newMode, Map<String, Way> newList) {
		configured = true;
		mode = newMode;
		list = newList;
		generation++;
	}

	public static Way mode() {
		return configured ? mode : VisusConfig.get().modShaderMode;
	}

	public static Map<String, Way> list() {
		return configured ? list : VisusConfig.get().modShaderList;
	}

	/** Every mod shader drawn in the world under a pack so far. */
	public static List<ModShader> seen() {
		return ModShader.all().stream().filter(mod -> !mod.vanilla).toList();
	}

	/** For automated tests: changes the settings for this session and tells what was drawn how often. */
	public static JsonObject op(String newMode, String newList, boolean reset) {
		List<String> problems = new ArrayList<>();
		if (newMode != null || newList != null) {
			Way way = newMode == null ? mode() : Way.parse(newMode);
			if (way == null) throw new IllegalArgumentException("mode is off, pack or own, not " + newMode);
			Map<String, Way> ways = newList == null ? list() : ModShaderRules.parseList(newList, problems);
			if (!problems.isEmpty()) throw new IllegalArgumentException(problems.toString());
			configure(way, ways);
		}
		JsonObject out = new JsonObject();
		out.addProperty("mode", mode().id());
		List<ModShader> seen = seen();
		out.addProperty("seen", seen.size());
		int drawn = 0;
		JsonObject shaders = new JsonObject();
		for (ModShader mod : seen) {
			JsonObject s = new JsonObject();
			long sum = 0;
			for (Way way : Way.values()) {
				sum += mod.draws[way.ordinal()];
				s.addProperty(way.id(), mod.draws[way.ordinal()]);
				if (reset) mod.draws[way.ordinal()] = 0;
			}
			if (sum > 0) drawn++;
			s.addProperty("places", mod.placeNames());
			s.addProperty("format", mod.format == null ? "unknown" : mod.format.getElementAttributeNames().toString());
			shaders.add(mod.name, s);
		}
		out.addProperty("drawn", drawn);
		out.add("shaders", shaders);
		if (Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline p) {
			out.addProperty("layer_passes", p.visus$modShaderLayer().lastSyncs());
		}
		return out;
	}

	/** For the F3 screen. */
	public static String debugLine() {
		int[] count = new int[Way.values().length];
		List<ModShader> seen = seen();
		for (ModShader mod : seen) count[mod.way.ordinal()]++;
		StringBuilder s = new StringBuilder("Mod shaders: ").append(seen.size()).append(" seen");
		for (Way way : Way.values()) if (count[way.ordinal()] > 0) s.append(", ").append(count[way.ordinal()]).append(' ').append(way.id());
		return s.toString();
	}
}
