package dev.visus.shader;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.visus.shader.ModShaderRules.Blend;
import dev.visus.shader.ModShaderRules.Place;
import dev.visus.shader.ModShaderRules.Way;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.vertices.IrisVertexFormats;
import org.lwjgl.opengl.GL11C;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The checks of {@link ModShaderRulesTest}, which runs each public method in a class loader of its own. */
public class ModShaderRulesChecks {
	private static final List<VertexFormat> FORMATS = List.of(DefaultVertexFormat.NEW_ENTITY, IrisVertexFormats.ENTITY,
		DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, IrisVertexFormats.GLYPH, DefaultVertexFormat.PARTICLE, DefaultVertexFormat.POSITION_COLOR_TEX,
		DefaultVertexFormat.POSITION_TEX_COLOR, DefaultVertexFormat.POSITION_TEX, DefaultVertexFormat.POSITION_COLOR,
		DefaultVertexFormat.POSITION_COLOR_LIGHTMAP, DefaultVertexFormat.POSITION_COLOR_NORMAL, IrisVertexFormats.TERRAIN);

	/** The extended formats begin like the game's own, so either buffer works with a program made for the extended one. */
	private static List<String> begin(VertexFormat format) {
		if (format == IrisVertexFormats.ENTITY) format = DefaultVertexFormat.NEW_ENTITY;
		if (format == IrisVertexFormats.GLYPH) format = DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP;
		return format.getElementAttributeNames();
	}

	public static void theProgramReadsTheSameAttributesInTheSameOrder() {
		int found = 0;
		for (VertexFormat format : FORMATS) {
			for (Place place : Place.values()) {
				for (Blend blend : Blend.values()) {
					ShaderKey key = ModShaderRules.packKey(format, place, blend);
					if (key == null) continue;
					found++;
					assertEquals(begin(format), begin(key.getVertexFormat()), format.getElementAttributeNames() + " " + place + " " + blend + " -> " + key);
					assertEquals(place == Place.SHADOW, key.isShadow(), place + " -> " + key);
				}
			}
		}
		assertTrue(found > 200, "most combinations have a program: " + found);
	}

	public static void extendedFormatsBeginLikeTheirOriginals() {
		assertEquals(DefaultVertexFormat.NEW_ENTITY.getElementAttributeNames(),
			IrisVertexFormats.ENTITY.getElementAttributeNames().stream().filter(DefaultVertexFormat.NEW_ENTITY.getElementAttributeNames()::contains).toList());
		assertEquals(DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP.getElementAttributeNames(), IrisVertexFormats.GLYPH.getElementAttributeNames().subList(0, 4));
	}

	public static void anUnknownFormatGetsNoProgram() {
		VertexFormat same = new VertexFormat(com.google.common.collect.ImmutableMap.of("Position", DefaultVertexFormat.ELEMENT_POSITION, "UV0", DefaultVertexFormat.ELEMENT_UV0,
			"Lifetime", DefaultVertexFormat.ELEMENT_UV0));
		for (Place place : Place.values()) {
			for (Blend blend : Blend.values()) {
				assertNull(ModShaderRules.packKey(same, place, blend));
				assertNull(ModShaderRules.packKey(DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, place, blend));
			}
		}
	}

	public static void placeAndBlendDecide() {
		VertexFormat entity = IrisVertexFormats.ENTITY;
		assertEquals(ShaderKey.BLOCK_ENTITY_DIFFUSE, ModShaderRules.packKey(entity, Place.BLOCK_ENTITY, Blend.NONE));
		assertEquals(ShaderKey.BE_TRANSLUCENT, ModShaderRules.packKey(entity, Place.BLOCK_ENTITY, Blend.MIX));
		assertEquals(ShaderKey.ENTITIES_EYES, ModShaderRules.packKey(entity, Place.ENTITY, Blend.GLOW));
		assertEquals(ShaderKey.HAND_CUTOUT_DIFFUSE, ModShaderRules.packKey(entity, Place.HAND_SOLID, Blend.NONE));
		assertEquals(ShaderKey.SHADOW_ENTITIES_CUTOUT, ModShaderRules.packKey(entity, Place.SHADOW, Blend.MIX));
		assertNull(ModShaderRules.packKey(entity, Place.SHADOW, Blend.GLOW), "a glow casts no shadow");
		assertEquals(ShaderKey.SKY_TEXTURED, ModShaderRules.packKey(DefaultVertexFormat.POSITION_TEX, Place.SKY, Blend.MIX));
		assertEquals(ShaderKey.WEATHER, ModShaderRules.packKey(DefaultVertexFormat.PARTICLE, Place.WEATHER, Blend.MIX));
		assertEquals(ShaderKey.PARTICLES_TRANS, ModShaderRules.packKey(DefaultVertexFormat.PARTICLE, Place.WORLD, Blend.MIX));
	}

	public static void namesOfTheGame() {
		assertTrue(ModShaderRules.isVanilla("rendertype_entity_cutout"));
		assertFalse(ModShaderRules.isVanilla("botania:mana_pool"));
		assertFalse(ModShaderRules.isVanilla("some_mods_shader_in_the_wrong_place"));
		assertEquals("minecraft:odd", ModShaderRules.fullName("odd"));
	}

	public static void theListTakesWhatItUnderstands() {
		List<String> problems = new ArrayList<>();
		Map<String, Way> list = ModShaderRules.parseList(" botania:starfield = own, Voidscape:voidsky/sky=OFF,watut:*=pack, nonsense, a:b=blue, =own,,", problems);
		assertEquals(Map.of("botania:starfield", Way.OWN, "voidscape:voidsky/sky", Way.OFF, "watut:*", Way.PACK), list);
		assertEquals(3, problems.size(), problems.toString());
		assertEquals(Way.OWN, ModShaderRules.listed(list, "botania:starfield"));
		assertEquals(Way.PACK, ModShaderRules.listed(list, "watut:particle"));
		assertNull(ModShaderRules.listed(list, "botania:halo"));
		assertNull(Way.parse("buffer"), "Iris' way was tried and dropped (VIS-078)");
	}

	/** Names as the shader files of the mods have them; seen in the game on 2026-12-29. */
	public static void theExceptionsAreDrawnByTheirOwnShader() {
		for (String name : new String[]{"botania:doppleganger", "botania:starfield", "creeperoverhaul:rendertype_energy_swirl", "rats:rendertype_ratlantis_portal",
			"voidscape:voidsky/sky", "voidscape:voidsky/entity", "voidscape:voidsky/wings"}) {
			assertEquals(Way.OWN, ModShaderRules.listed(ModShaderRules.EXCEPTIONS, name), name);
		}
		assertNull(ModShaderRules.listed(ModShaderRules.EXCEPTIONS, "botania:pylon"));
	}

	/** A resource reload makes new shaders with the old names: until 0.16.2 each reload counted and logged them again. */
	public static void aReloadedShaderIsNotANewOne() {
		ModShader pylon = ModShader.named("botania:pylon");
		assertSame(pylon, ModShader.named("botania:pylon"));
		assertNotSame(pylon, ModShader.named("botania:halo"));
		assertEquals(1, ModShader.all().stream().filter(mod -> mod.name.equals("botania:pylon")).count());
	}

	public static void theLayersAlphaFollowsTheColorFactor() {
		assertEquals(GL11C.GL_ONE_MINUS_SRC_ALPHA, ModShaderLayer.forAlpha(GL11C.GL_ONE_MINUS_SRC_ALPHA));
		assertEquals(GL11C.GL_ONE_MINUS_SRC_ALPHA, ModShaderLayer.forAlpha(GL11C.GL_ONE_MINUS_SRC_COLOR));
		assertEquals(GL11C.GL_ONE, ModShaderLayer.forAlpha(GL11C.GL_ONE));
	}
}
