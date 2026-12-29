package dev.visus.shader;

import com.mojang.blaze3d.vertex.VertexFormat;
import dev.visus.shader.ModShaderRules.Place;
import dev.visus.shader.ModShaderRules.Way;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What Visus knows about one shader that is not the pack's. Kept in the shader itself, so a draw needs no search. A resource
 * reload makes every shader anew; the new one gets what is known under its name.
 */
public final class ModShader {
	/** On every {@code ShaderInstance} (mixin). */
	public interface Holder {
		/** Null until the shader is first drawn in the world under a pack. */
		ModShader visus$modShader();

		void visus$setModShader(ModShader shader);
	}

	private static final Map<String, ModShader> BY_NAME = new LinkedHashMap<>();

	final String name;
	final boolean vanilla;
	/** The way in use, for the settings of {@link #generation}. */
	Way way = Way.OFF;
	int generation = -1;

	/** The format of the last draw, for the log and the tests; null when the mod did not draw through a vertex buffer. */
	VertexFormat format;
	/** One bit per {@link Place} seen. */
	int places;
	/** Draws by what happened: hidden, pack, own. The order is that of {@link Way}. */
	final long[] draws = new long[Way.values().length];
	boolean logged;

	private ModShader(String name, boolean vanilla) {
		this.name = name;
		this.vanilla = vanilla;
	}

	/** @param name as the shader gives it, with or without a namespace */
	static ModShader named(String name) {
		return BY_NAME.computeIfAbsent(name, n -> new ModShader(ModShaderRules.fullName(n), ModShaderRules.isVanilla(n)));
	}

	/** Every shader drawn in the world under a pack so far, the game's own included. */
	static Collection<ModShader> all() {
		return BY_NAME.values();
	}

	String placeNames() {
		StringBuilder s = new StringBuilder();
		for (Place place : Place.values()) {
			if ((places & 1 << place.ordinal()) != 0) s.append(s.length() == 0 ? "" : ", ").append(place.name().toLowerCase(java.util.Locale.ROOT));
		}
		return s.toString();
	}
}
