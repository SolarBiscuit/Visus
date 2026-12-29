package dev.visus.shader;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.vertices.IrisVertexFormats;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * How a shader of another mod is drawn while a shader pack is in use (V-15): which way, and for {@link Way#PACK} which of
 * the pack's programs. No game state in here, so it can be tested without the game.
 */
public final class ModShaderRules {
	/** What happens to a mod's shader under a shader pack. */
	public enum Way {
		/** It draws nothing, as in Oculus. */
		OFF,
		/** The pack's program for the same vertex format draws instead. The mod's own effect is lost. */
		PACK,
		/** The mod's shader draws into a layer of its own, laid over the finished picture ({@link ModShaderLayer}). */
		OWN;

		public String id() {
			return name().toLowerCase(Locale.ROOT);
		}

		public static Way parse(String s) {
			if (s == null) return null;
			for (Way way : values()) {
				if (way.id().equals(s.trim().toLowerCase(Locale.ROOT))) return way;
			}
			return null;
		}
	}

	/** Where in the frame a draw happens, as {@code MixinGameRenderer} tells them apart for the game's own shaders. */
	public enum Place { SKY, SHADOW, WEATHER, HAND_SOLID, HAND_WATER, BLOCK_ENTITY, ENTITY, WORLD }

	/** How a draw is mixed with what is behind it. GLOW adds light only and never hides anything. */
	public enum Blend { NONE, MIX, GLOW }

	/** The game's own core shaders of 1.20.1. A mod can put a shader into the {@code minecraft} namespace; it has another name. */
	private static final Set<String> VANILLA = Set.of(("blit_screen particle position position_color position_color_lightmap position_color_normal "
		+ "position_color_tex position_color_tex_lightmap position_tex position_tex_color position_tex_color_normal position_tex_lightmap_color "
		+ "rendertype_armor_cutout_no_cull rendertype_armor_entity_glint rendertype_armor_glint rendertype_beacon_beam rendertype_crumbling "
		+ "rendertype_cutout rendertype_cutout_mipped rendertype_end_gateway rendertype_end_portal rendertype_energy_swirl rendertype_entity_alpha "
		+ "rendertype_entity_cutout rendertype_entity_cutout_no_cull rendertype_entity_cutout_no_cull_z_offset rendertype_entity_decal "
		+ "rendertype_entity_glint rendertype_entity_glint_direct rendertype_entity_no_outline rendertype_entity_shadow "
		+ "rendertype_entity_smooth_cutout rendertype_entity_solid rendertype_entity_translucent rendertype_entity_translucent_cull "
		+ "rendertype_entity_translucent_emissive rendertype_eyes rendertype_glint rendertype_glint_direct rendertype_glint_translucent "
		+ "rendertype_gui rendertype_gui_ghost_recipe_overlay rendertype_gui_overlay rendertype_gui_text_highlight "
		+ "rendertype_item_entity_translucent_cull rendertype_leash rendertype_lightning rendertype_lines rendertype_outline rendertype_solid "
		+ "rendertype_text rendertype_text_background rendertype_text_background_see_through rendertype_text_intensity "
		+ "rendertype_text_intensity_see_through rendertype_text_see_through rendertype_translucent rendertype_translucent_moving_block "
		+ "rendertype_translucent_no_crumbling rendertype_tripwire rendertype_water_mask").split(" "));

	/**
	 * What the pack's program draws wrong, chosen by the pictures of 2026-12-29. The first two have a texture that only their
	 * shader turns into the right picture; the others get their picture from the shader alone. The user's list goes first.
	 */
	static final Map<String, Way> EXCEPTIONS = Map.of(
		"botania:doppleganger", Way.OWN,
		"creeperoverhaul:rendertype_energy_swirl", Way.OWN,
		"botania:starfield", Way.OWN,
		"rats:rendertype_ratlantis_portal", Way.OWN,
		"voidscape:voidsky/sky", Way.OWN,
		"voidscape:voidsky/entity", Way.OWN,
		"voidscape:voidsky/wings", Way.OWN);

	private ModShaderRules() {
	}

	/** @param name {@code ShaderInstance.getName()}: without a namespace for {@code minecraft} */
	public static boolean isVanilla(String name) {
		return VANILLA.contains(name);
	}

	/** The name with its namespace, as the settings and the log write it. */
	public static String fullName(String name) {
		return name.indexOf(':') < 0 ? "minecraft:" + name : name;
	}

	/**
	 * Reads {@code modShaders.perShader}: {@code botania:starfield=own, some_mod:*=off}.
	 *
	 * @param problems gets one line for each entry that is not understood; the others still count
	 */
	public static Map<String, Way> parseList(String text, List<String> problems) {
		Map<String, Way> out = new LinkedHashMap<>();
		if (text == null) return out;
		for (String entry : text.split(",")) {
			String e = entry.trim().toLowerCase(Locale.ROOT);
			if (e.isEmpty()) continue;
			int eq = e.lastIndexOf('=');
			Way way = eq < 0 ? null : Way.parse(e.substring(eq + 1));
			String name = eq < 0 ? "" : e.substring(0, eq).trim();
			if (way == null || !name.matches("[a-z0-9_.-]+:([a-z0-9_./-]+|\\*)")) {
				problems.add("modShaders.perShader: \"" + entry.trim() + "\" is not <mod>:<shader>=off|pack|own");
				continue;
			}
			out.put(name, way);
		}
		return out;
	}

	/** The way for one shader: its own entry, then {@code mod:*}, or null without either. */
	public static Way listed(Map<String, Way> list, String fullName) {
		Way way = list.get(fullName);
		return way != null ? way : list.get(fullName.substring(0, fullName.indexOf(':') + 1) + "*");
	}

	/**
	 * The pack program that can draw this vertex format, or null. The format has to match exactly: a program with other
	 * attributes would read colors as texture coordinates.
	 */
	public static ShaderKey packKey(VertexFormat format, Place place, Blend blend) {
		if (place == Place.SHADOW) {
			return blend == Blend.GLOW ? null : shadowKey(format);
		}
		boolean sky = place == Place.SKY;
		boolean mixed = blend != Blend.NONE;

		if (format == DefaultVertexFormat.NEW_ENTITY || format == IrisVertexFormats.ENTITY) {
			return switch (place) {
				case HAND_SOLID -> ShaderKey.HAND_CUTOUT_DIFFUSE;
				case HAND_WATER -> blend == Blend.GLOW ? ShaderKey.HAND_WATER_BRIGHT : ShaderKey.HAND_WATER_DIFFUSE;
				case BLOCK_ENTITY -> blend == Blend.GLOW ? ShaderKey.ENTITIES_EYES : mixed ? ShaderKey.BE_TRANSLUCENT : ShaderKey.BLOCK_ENTITY_DIFFUSE;
				default -> blend == Blend.GLOW ? ShaderKey.ENTITIES_EYES : mixed ? ShaderKey.ENTITIES_TRANSLUCENT : ShaderKey.ENTITIES_CUTOUT_DIFFUSE;
			};
		} else if (format == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP || format == IrisVertexFormats.GLYPH) {
			return switch (place) {
				case HAND_SOLID, HAND_WATER -> ShaderKey.HAND_TEXT;
				case BLOCK_ENTITY -> ShaderKey.TEXT_BE;
				default -> ShaderKey.TEXT;
			};
		} else if (format == DefaultVertexFormat.PARTICLE) {
			return place == Place.WEATHER ? ShaderKey.WEATHER : mixed ? ShaderKey.PARTICLES_TRANS : ShaderKey.PARTICLES;
		} else if (format == DefaultVertexFormat.POSITION_COLOR_TEX) {
			// The only program with this order of attributes. Everything seen with it is a glow (V-92).
			return sky ? null : ShaderKey.MEKANISM_FLAME;
		} else if (format == DefaultVertexFormat.POSITION_TEX_COLOR) {
			return sky ? ShaderKey.SKY_TEXTURED_COLOR : ShaderKey.TEXTURED_COLOR;
		} else if (format == DefaultVertexFormat.POSITION_TEX) {
			return sky ? ShaderKey.SKY_TEXTURED : ShaderKey.TEXTURED;
		} else if (format == DefaultVertexFormat.POSITION_COLOR) {
			return sky ? ShaderKey.SKY_BASIC_COLOR : blend == Blend.GLOW ? ShaderKey.LIGHTNING : ShaderKey.BASIC_COLOR;
		} else if (sky) {
			return null;
		} else if (format == DefaultVertexFormat.POSITION_COLOR_LIGHTMAP) {
			return ShaderKey.LEASH;
		} else if (format == DefaultVertexFormat.POSITION_COLOR_NORMAL) {
			return ShaderKey.LINES;
		} else if (format == IrisVertexFormats.TERRAIN) {
			return place == Place.BLOCK_ENTITY || place == Place.ENTITY ? ShaderKey.MOVING_BLOCK
				: mixed ? ShaderKey.TERRAIN_TRANSLUCENT : ShaderKey.TERRAIN_CUTOUT;
		}
		return null;
	}

	private static ShaderKey shadowKey(VertexFormat format) {
		if (format == DefaultVertexFormat.NEW_ENTITY || format == IrisVertexFormats.ENTITY) return ShaderKey.SHADOW_ENTITIES_CUTOUT;
		if (format == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP || format == IrisVertexFormats.GLYPH) return ShaderKey.SHADOW_TEXT;
		if (format == DefaultVertexFormat.PARTICLE) return ShaderKey.SHADOW_PARTICLES;
		if (format == DefaultVertexFormat.POSITION_COLOR_TEX) return ShaderKey.MEKANISM_FLAME_SHADOW;
		if (format == DefaultVertexFormat.POSITION_TEX_COLOR) return ShaderKey.SHADOW_TEX_COLOR;
		if (format == DefaultVertexFormat.POSITION_TEX) return ShaderKey.SHADOW_TEX;
		if (format == DefaultVertexFormat.POSITION_COLOR) return ShaderKey.SHADOW_BASIC_COLOR;
		if (format == DefaultVertexFormat.POSITION_COLOR_LIGHTMAP) return ShaderKey.SHADOW_LEASH;
		if (format == DefaultVertexFormat.POSITION_COLOR_NORMAL) return ShaderKey.SHADOW_LINES;
		if (format == IrisVertexFormats.TERRAIN) return ShaderKey.SHADOW_TERRAIN_CUTOUT;
		return null;
	}
}
