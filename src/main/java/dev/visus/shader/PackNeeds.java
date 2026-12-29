package dev.visus.shader;

import net.irisshaders.iris.gl.shader.ShaderCompileException;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A shader pack asks for something the graphics driver does not have, as on macOS (OpenGL 4.1). Neither the pack nor Visus
 * is broken then, so the player is told what is missing instead of being asked for a report.
 */
public final class PackNeeds extends IllegalStateException {
	public final String what;
	public final String openGl;

	/** @param what in plain words, for the message; @param openGl the version that brought it */
	public PackNeeds(String what, String openGl, String detail) {
		super(detail);
		this.what = what;
		this.openGl = openGl;
	}

	/** The one among the causes, or null: programs wrap what goes wrong while they are built. */
	public static PackNeeds in(Throwable e) {
		for (int depth = 0; e != null && depth < 10; e = e.getCause(), depth++) {
			if (e instanceof PackNeeds needs) return needs;
		}
		return null;
	}

	/** What chat and toast say when a pack did not load. */
	public static MutableComponent message(Throwable e) {
		PackNeeds needs = in(e);
		if (needs != null) return Component.translatable("visus.load.failure.unsupported", needs.what, needs.openGl);
		return Component.translatable(e instanceof ShaderCompileException ? "iris.load.failure.shader" : "iris.load.failure.generic");
	}
}
