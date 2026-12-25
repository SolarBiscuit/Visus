package net.irisshaders.iris.pipeline.programs;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.irisshaders.iris.vertices.IrisVertexFormats;
import net.minecraft.client.renderer.ShaderInstance;

import java.util.function.Function;

/**
 * A specialized map mapping {@link ShaderKey} to {@link ShaderInstance}.
 * Avoids much of the complexity / overhead of an EnumMap while ultimately
 * fulfilling the same function.
 */
public class ShaderMap {
	private final ShaderInstance[] shaders;

	public ShaderMap(Function<ShaderKey, ShaderInstance> factory) {
		// Visus compile service (architecture §5 L2, ported from RatOptimization): before the programs are built one
		// by one, each waiting for its own link, warm up all of their links in parallel; the real builds then find
		// them in the driver's cache. Also times the build for the summary line.
		dev.visus.compile.ShaderBuild.beginBuild("Visus pipeline");
		try {
			dev.visus.compile.ShaderBuild.warm(ShaderKey.values(), factory::apply);

			ShaderKey[] ids = ShaderKey.values();

			this.shaders = new ShaderInstance[ids.length];

			for (int i = 0; i < ids.length; i++) {
				this.shaders[i] = factory.apply(ids[i]);
			}
		} finally {
			dev.visus.compile.ShaderBuild.endBuild();
		}
	}

	public ShaderInstance getShader(ShaderKey id) {
		return shaders[id.ordinal()];
	}

	private static boolean isExtended(VertexFormat format) {
		return format == IrisVertexFormats.ENTITY || format == IrisVertexFormats.TERRAIN || format == IrisVertexFormats.GLYPH;
	}

	/**
	 * Visus V-75: whether a shadow program drawn with an extended format reads the attribute. The linked programs are
	 * asked, so an attribute that is declared but unused (the driver removes it) counts as not read.
	 */
	public boolean shadowReads(String attribute) {
		for (ShaderKey key : ShaderKey.values()) {
			ShaderInstance shader = shaders[key.ordinal()];
			if (shader != null && key.isShadow() && isExtended(key.getVertexFormat())
				&& GlStateManager._glGetAttribLocation(shader.getId(), attribute) != -1) {
				return true;
			}
		}
		return false;
	}

	/** Visus 0.15.4 (PM-18): whether a program outside the shadow pass that draws text reads the attribute. */
	public boolean textReads(String attribute) {
		for (ShaderKey key : ShaderKey.values()) {
			ShaderInstance shader = shaders[key.ordinal()];
			if (shader != null && !key.isShadow() && key.getVertexFormat() == IrisVertexFormats.GLYPH
				&& GlStateManager._glGetAttribLocation(shader.getId(), attribute) != -1) {
				return true;
			}
		}
		return false;
	}
}
