package dev.visus.api.impl;

import dev.visus.api.lod.DefineSink;
import dev.visus.api.lod.UniformContributor;
import dev.visus.api.lod.UniformSink;
import dev.visus.api.lod.UpdateFrequency;
import org.joml.Matrix4f;

import java.util.function.IntSupplier;

/**
 * Distant Horizons behind the LOD API (architecture §4.5): its pack defines, uniforms and depth samplers come through
 * the same {@link UniformContributor} path as any API user's. Registered first, so it emits the defines where Oculus
 * 1.8.0 wrote them and, under the first-claim rule, keeps the {@code dh*} names while Distant Horizons is installed.
 * Without Distant Horizons it claims nothing, and Visus adds its built-in defaults (or a stand-in mod adds its own).
 *
 * <p>The defines and their order are exactly those of Oculus 1.8.0's
 * {@code StandardMacros.createStandardEnvironmentDefines}; the uniforms have the same names, types, frequencies and
 * values as its {@code CommonUniforms} and {@code MatrixUniforms} registrations, and the samplers those of
 * {@code IrisSamplers.addRenderTargetSamplers}. DH's programs, framebuffers and lifecycle stay in {@code iris.compat.dh}.
 *
 * <p>No Minecraft or GL types, so it is unit-tested directly.
 */
public final class DhLodAdapter implements UniformContributor {
	/** What the adapter reads; the game implementation wraps {@code DHCompat}. */
	public interface Source {
		/** Distant Horizons is installed: the adapter claims the {@code dh*} uniforms and samplers. */
		boolean installed();

		/** Distant Horizons is installed and rendering: {@code DISTANT_HORIZONS} is defined. */
		boolean rendering();

		float nearPlane();

		float farPlane();

		int renderDistance();

		/** Writes DH's projection into {@code dst} without allocating. */
		void projection(Matrix4f dst);

		int depthTexture();

		int depthTextureNoTranslucent();
	}

	private static final String[] BLOCK_NAMES = {
		"UNKNOWN", "LEAVES", "STONE", "WOOD", "METAL", "DIRT", "LAVA", "DEEPSLATE", "SNOW", "SAND", "TERRACOTTA",
		"NETHER_STONE", "WATER", "GRASS", "AIR", "ILLUMINATED"
	};

	private final Source source;
	private final IntSupplier depthTexture;
	private final IntSupplier depthTextureNoTranslucent;
	/** Visus 0.15.7 (PM-28): one inverse for all programs, made again when the projection changed. Render thread only. */
	private final Matrix4f inverted = new Matrix4f(), inverse = new Matrix4f();
	private boolean inverseValid;

	public DhLodAdapter(Source source) {
		this.source = source;
		// One supplier object for both names, so the bridge binds them to one texture unit, as Oculus does.
		this.depthTexture = source::depthTexture;
		this.depthTextureNoTranslucent = source::depthTextureNoTranslucent;
	}

	private Matrix4f inverse(Matrix4f projection) {
		if (!inverseValid || projection.properties() != inverted.properties() || !projection.equals(inverted)) {
			inverted.set(projection);
			projection.invert(inverse);
			inverseValid = true;
		}
		return inverse;
	}

	@Override
	public void defines(DefineSink sink) {
		if (source.rendering()) {
			sink.define("DISTANT_HORIZONS");
		}
		for (int i = 0; i < BLOCK_NAMES.length; i++) {
			sink.define("DH_BLOCK_" + BLOCK_NAMES[i], String.valueOf(i));
		}
	}

	@Override
	public void uniforms(UniformSink sink) {
		if (!source.installed()) return;

		sink.float1("dhFarPlane", UpdateFrequency.PER_FRAME, source::farPlane);
		sink.float1("dhNearPlane", UpdateFrequency.PER_FRAME, source::nearPlane);
		sink.int1("dhRenderDistance", UpdateFrequency.PER_FRAME, source::renderDistance);

		// Per program, as Oculus's MatrixUniforms: each program keeps its own previous value.
		Matrix4f current = new Matrix4f();
		Matrix4f latest = new Matrix4f();
		float[] previous = new float[16];
		new Matrix4f().get(previous);
		sink.mat4("dhProjection", UpdateFrequency.PER_FRAME, dst -> {
			source.projection(current);
			current.get(dst);
		});
		sink.mat4("dhProjectionInverse", UpdateFrequency.PER_FRAME, dst -> {
			source.projection(current);
			inverse(current).get(dst);
		});
		sink.mat4("dhPreviousProjection", UpdateFrequency.PER_FRAME, dst -> {
			System.arraycopy(previous, 0, dst, 0, 16);
			source.projection(latest);
			latest.get(previous);
		});

		sink.sampler("dhDepthTex", depthTexture);
		sink.sampler("dhDepthTex0", depthTexture);
		sink.sampler("dhDepthTex1", depthTextureNoTranslucent);
	}
}
