package net.irisshaders.iris.pipeline;

import com.mojang.blaze3d.platform.GlStateManager;
import net.irisshaders.batchedentityrendering.impl.RenderBuffersExt;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.GlResource;
import net.irisshaders.iris.pathways.HandRenderer;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.irisshaders.iris.uniforms.SystemTimeUniforms;
import net.irisshaders.iris.texture.pbr.PBRTextureManager;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL20C;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public class PipelineManager {
	private final Function<NamespacedId, WorldRenderingPipeline> pipelineFactory;
	private final Map<NamespacedId, WorldRenderingPipeline> pipelinesPerDimension = new HashMap<>();
	private WorldRenderingPipeline pipeline = new VanillaRenderingPipeline();
	private int versionCounterForSodiumShaderReload = 0;
	// Visus V-05: how many LevelRenderer#renderLevel calls are on the stack (more than one with Immersive Portals).
	private int levelRenderDepth = 0;
	// Visus 0.15.4 (PM-24): when unused PBR textures go; 0 when nothing is to be checked. Not at once: making them again takes
	// about a second, which someone who turns shaders off and on to compare would see each time.
	private static final long PBR_KEEP_MS = 30_000;
	private long pbrCheckAt;

	public PipelineManager(Function<NamespacedId, WorldRenderingPipeline> pipelineFactory) {
		this.pipelineFactory = pipelineFactory;
	}

	public WorldRenderingPipeline preparePipeline(NamespacedId currentDimension) {
		if (!pipelinesPerDimension.containsKey(currentDimension)) {
			SystemTimeUniforms.COUNTER.reset();
			SystemTimeUniforms.TIMER.reset();

			Iris.logger.info("Creating pipeline for dimension {}", currentDimension);
			dev.visus.compile.LoadPhases.begin();
			pipeline = pipelineFactory.apply(currentDimension);
			dev.visus.compile.LoadPhases.mark("terrain and setup");
			pipelinesPerDimension.put(currentDimension, pipeline);
			pbrCheckAt = Util.getMillis() + PBR_KEEP_MS;

			if (WorldRenderingSettings.INSTANCE.isReloadRequired()) {
				if (Minecraft.getInstance().levelRenderer != null) {
					Minecraft.getInstance().levelRenderer.allChanged();
				}

				WorldRenderingSettings.INSTANCE.clearReloadRequired();
			}

			// Visus (V-13): the pipeline is built and installed, so LOD listeners may use it (and may request a
			// reload; it runs at the next frame boundary). NeoVoxy #30 came from doing this inside the constructor.
			dev.visus.api.impl.LodHooks.onPipelineCreated(pipeline);
			net.irisshaders.iris.pipeline.transform.TransformPatcher.visus$releaseParsedPrograms();
			dev.visus.compile.LoadPhases.end();
			dev.visus.compile.TransformCaches.logLoad();
		} else {
			pipeline = pipelinesPerDimension.get(currentDimension);
		}

		return pipeline;
	}

	@Nullable
	public WorldRenderingPipeline getPipelineNullable() {
		return pipeline;
	}

	public Optional<WorldRenderingPipeline> getPipeline() {
		return Optional.ofNullable(pipeline);
	}

	/**
	 * Visus V-05: the current pipeline, or the stateless {@link NoOpPipeline} when none is prepared (between
	 * {@link #destroyPipeline()} and the next {@link #preparePipeline}). Never null, so render hooks that run outside
	 * {@code renderLevel} or after a mid-frame reload cannot throw "this.pipeline is null" (Iris #2560).
	 */
	public WorldRenderingPipeline getPipelineOrNoOp() {
		WorldRenderingPipeline current = pipeline;
		return current != null ? current : NoOpPipeline.INSTANCE;
	}

	/** Visus V-05: called by the LevelRenderer mixin at the start of {@code renderLevel}. */
	public void onLevelRenderStart() {
		levelRenderDepth++;
	}

	/** Visus V-05: called by the LevelRenderer mixin at the end of {@code renderLevel}. */
	public void onLevelRenderEnd() {
		if (levelRenderDepth > 0) {
			levelRenderDepth--;
		}
		// After a level: its terrain programs, which may be the only ones that sample them, are made while the first is drawn.
		if (pbrCheckAt != 0 && levelRenderDepth == 0 && Util.getMillis() >= pbrCheckAt) {
			pbrCheckAt = 0;
			visus$freeUnusedPbr();
		}
	}

	/**
	 * Visus 0.15.4 (PM-24): the PBR copies of the atlases (1 GB in RatPack) used to stay after shaders were turned off, or
	 * after a change to a pack without PBR, until the next resource reload. They are made again when a program asks.
	 */
	private void visus$freeUnusedPbr() {
		for (WorldRenderingPipeline used : pipelinesPerDimension.values()) {
			if (used instanceof IrisRenderingPipeline iris && iris.visus$bindsPbr()) {
				return;
			}
		}
		PBRTextureManager.INSTANCE.clear();
	}

	/** Visus V-05: true while a level is being rendered, when destroying the pipeline would break the frame. */
	public boolean isRenderingLevel() {
		return levelRenderDepth > 0;
	}

	/** Visus V-05: called at a frame boundary, where no level render can be in progress. */
	public void clearLevelRenderState() {
		levelRenderDepth = 0;
	}

	/**
	 * In IrisChunkProgramOverrides#getProgramOverride,
	 * it uses version counter to check whether to reload sodium shaders.
	 * This fixes a compat issue with Immersive Portals(#1188).
	 * Immersive Portals may load multiple client dimensions at the same time,
	 * and every dimension corresponds to a IrisChunkProgramOverrides object.
	 * Multiple dimensions (mod dimensions that fallback to overworld shaders) may use the same pipeline.
	 * This ensures that the sodium shader for each dimension will get properly reloaded.
	 */
	public int getVersionCounterForSodiumShaderReload() {
		return versionCounterForSodiumShaderReload;
	}

	/**
	 * Destroys all the current pipelines.
	 *
	 * <p>This method is <b>EXTREMELY DANGEROUS!</b> It is a huge potential source of hard-to-trace inconsistencies
	 * in program state. You must make sure that you <i>immediately</i> re-prepare the pipeline after destroying
	 * it to prevent the program from falling into an inconsistent state.</p>
	 *
	 * <p>In particular, </p>
	 *
	 * @see <a href="https://github.com/IrisShaders/Iris/issues/1330">this GitHub issue</a>
	 */
	public void destroyPipeline() {
		boolean destroyedAny = !pipelinesPerDimension.isEmpty();

		pipelinesPerDimension.forEach((dimensionId, pipeline) -> {
			Iris.logger.info("Destroying pipeline {}", dimensionId);
			// Visus (V-13): LOD listeners release what they built from this pipeline first.
			dev.visus.api.impl.LodHooks.onPipelineDestroyed(pipeline);
			resetTextureState();
			pipeline.destroy();
		});

		pipelinesPerDimension.clear();
		pipeline = null;
		dev.visus.render.ExtendedVertexData.forgetTextReads();
		versionCounterForSodiumShaderReload++;

		if (destroyedAny) {
			// Visus (V-43): the remembered render orders hold the old pipeline's render types.
			if (Minecraft.getInstance().renderBuffers() instanceof RenderBuffersExt buffers) {
				buffers.visus$forgetRenderOrder();
			}
			HandRenderer.INSTANCE.getBufferSource().forgetRenderOrder();
			// Visus (V-19): the T5 soak compares this count across rebuilds; it must not grow.
			Iris.logger.info("[leak] live GL resources after pipeline destroy: {}", GlResource.liveCount());
		}
	}

	private void resetTextureState() {
		// Unbind all textures
		//
		// This is necessary because we don't want destroyed render target textures to remain bound to certain texture
		// units. Vanilla appears to properly rebind all textures as needed, and we do so too, so this does not cause
		// issues elsewhere.
		//
		// Without this code, there will be weird issues when reloading certain shaderpacks.
		for (int i = 0; i < 16; i++) {
			GlStateManager.glActiveTexture(GL20C.GL_TEXTURE0 + i);
			GlStateManager._bindTexture(0);
		}

		// Set the active texture unit to unit 0
		//
		// This seems to be what most code expects. It's a sane default in any case.
		GlStateManager.glActiveTexture(GL20C.GL_TEXTURE0);
	}
}
