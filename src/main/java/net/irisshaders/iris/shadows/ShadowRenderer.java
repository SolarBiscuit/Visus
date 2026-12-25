package net.irisshaders.iris.shadows;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import dev.visus.config.VisusConfig;
import dev.visus.render.FrameProbe;
import dev.visus.render.HashOrderGrouper;
import dev.visus.render.ShadowListReuse;
import net.irisshaders.batchedentityrendering.impl.BatchingDebugMessageHelper;
import net.irisshaders.batchedentityrendering.impl.DrawCallTrackingRenderBuffers;
import net.irisshaders.batchedentityrendering.impl.FullyBufferedMultiBufferSource;
import net.irisshaders.batchedentityrendering.impl.MemoryTrackingRenderBuffers;
import net.irisshaders.batchedentityrendering.impl.RenderBuffersExt;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.compat.dh.DHCompat;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gui.option.IrisVideoSettings;
import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.shaderpack.properties.PackShadowDirectives;
import net.irisshaders.iris.shaderpack.properties.ShadowCullState;
import net.irisshaders.iris.shadows.frustum.BoxCuller;
import net.irisshaders.iris.shadows.frustum.CullEverythingFrustum;
import net.irisshaders.iris.shadows.frustum.FrustumHolder;
import net.irisshaders.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import net.irisshaders.iris.shadows.frustum.advanced.ReversedAdvancedShadowCullingFrustum;
import net.irisshaders.iris.shadows.frustum.fallback.BoxCullingFrustum;
import net.irisshaders.iris.shadows.frustum.fallback.NonCullingFrustum;
import net.irisshaders.iris.uniforms.CameraUniforms;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.uniforms.CelestialUniforms;
import net.irisshaders.iris.uniforms.custom.CustomUniforms;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.ARBTextureSwizzle;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ShadowRenderer {
	// Visus 0.15.4 (PM-19): entities of one type together, without the arrays a list sort makes. It was a sort by the type's
	// identity hash, so the order between types was a different one in every launch anyway.
	private final HashOrderGrouper<EntityType<?>, Entity> entitiesByType = new HashOrderGrouper<>();
	// Visus 0.15.4 (PM-19): the projection depends on the pack's settings and Distant Horizons' distance only. Never written
	// to once it is made, because PROJECTION hands it out.
	private Matrix4f shadowProjection;
	private float projectionNear, projectionFar;
	public static boolean ACTIVE = false;
	public static List<BlockEntity> visibleBlockEntities;
	public static int renderDistance;
	public static Matrix4f MODELVIEW;
	public static Matrix4f PROJECTION;
	public static Frustum FRUSTUM;
	private final float halfPlaneLength;
	private final float nearPlane, farPlane;
	private final float voxelDistance;
	private final float renderDistanceMultiplier;
	private final float entityShadowDistanceMultiplier;
	private final int resolution;
	private final float intervalSize;
	private final Float fov;
	private final ShadowRenderTargets targets;
	private final ShadowCullState packCullingState;
	private final ShadowCompositeRenderer compositeRenderer;
	private final boolean shouldRenderTerrain;
	private final boolean shouldRenderTranslucent;
	private final boolean shouldRenderEntities;
	private final boolean shouldRenderPlayer;
	private final boolean shouldRenderBlockEntities;
	private final boolean shouldRenderDH;
	private final float sunPathRotation;
	private final RenderBuffers buffers;
	private final RenderBuffersExt renderBuffersExt;
	private final List<MipmapPass> mipmapPasses = new ArrayList<>();
	private final String debugStringOverall;
	private final boolean separateHardwareSamplers;
	private final boolean shouldRenderLightBlockEntities;
	private boolean packHasVoxelization;
	private FrustumHolder terrainFrustumHolder;
	private FrustumHolder entityFrustumHolder;
	private String debugStringTerrain = "(unavailable)";
	private int renderedShadowEntities = 0;
	private int renderedShadowBlockEntities = 0;
	// Visus 0.10.0 (A§5 L9): holders reused across frames instead of allocated in every shadow pass. Render thread only.
	private final CelestialUniforms celestial;
	private final Vector4f scratchLightPosition = new Vector4f();
	private final Vector3f scratchLight = new Vector3f();
	private final ShadowListReuse terrainList = new ShadowListReuse();
	private final List<BlockEntity> visibleBlockEntitiesScratch = new ArrayList<>();
	private final List<Entity> renderedEntitiesScratch = new ArrayList<>(32);
	private PoseStack shadowModelView = new PoseStack();
	private BoxCuller blockEntityCuller;
	private double blockEntityCullerDistance;

	public ShadowRenderer(ProgramSource shadow, PackDirectives directives,
						  ShadowRenderTargets shadowRenderTargets, ShadowCompositeRenderer compositeRenderer, CustomUniforms customUniforms, boolean separateHardwareSamplers) {

		this.separateHardwareSamplers = separateHardwareSamplers;

		final PackShadowDirectives shadowDirectives = directives.getShadowDirectives();

		this.halfPlaneLength = shadowDirectives.getDistance();
		this.nearPlane = shadowDirectives.getNearPlane();
		this.farPlane = shadowDirectives.getFarPlane();

		this.voxelDistance = shadowDirectives.getVoxelDistance();
		this.renderDistanceMultiplier = shadowDirectives.getDistanceRenderMul();
		this.entityShadowDistanceMultiplier = shadowDirectives.getEntityShadowDistanceMul();
		this.resolution = shadowDirectives.getResolution();
		this.intervalSize = shadowDirectives.getIntervalSize();
		this.shouldRenderTerrain = shadowDirectives.shouldRenderTerrain();
		this.shouldRenderTranslucent = shadowDirectives.shouldRenderTranslucent();
		this.shouldRenderEntities = shadowDirectives.shouldRenderEntities();
		this.shouldRenderPlayer = shadowDirectives.shouldRenderPlayer();
		this.shouldRenderBlockEntities = shadowDirectives.shouldRenderBlockEntities();
		this.shouldRenderLightBlockEntities = shadowDirectives.shouldRenderLightBlockEntities();
		this.shouldRenderDH = shadowDirectives.isDhShadowEnabled().orElse(false);

		this.compositeRenderer = compositeRenderer;

		debugStringOverall = "half plane = " + halfPlaneLength + " meters @ " + resolution + "x" + resolution;

		this.terrainFrustumHolder = new FrustumHolder();
		this.entityFrustumHolder = new FrustumHolder();

		this.fov = shadowDirectives.getFov();
		this.targets = shadowRenderTargets;

		if (shadow != null) {
			// Assume that the shader pack is doing voxelization if a geometry shader is detected.
			// Also assume voxelization if image load / store is detected.
			this.packHasVoxelization = shadow.getGeometrySource().isPresent();
			this.packCullingState = shadowDirectives.getCullingState();
		} else {
			this.packHasVoxelization = false;
			this.packCullingState = ShadowCullState.DEFAULT;
		}

		this.sunPathRotation = directives.getSunPathRotation();
		this.celestial = new CelestialUniforms(this.sunPathRotation);

		this.buffers = new RenderBuffers();

		if (this.buffers instanceof RenderBuffersExt) {
			this.renderBuffersExt = (RenderBuffersExt) buffers;
			this.renderBuffersExt.visus$shrinkVanillaBuffers();
		} else {
			this.renderBuffersExt = null;
		}

		configureSamplingSettings(shadowDirectives);
	}

	/** Visus V-75: the shadow buffers are drawn by the shadow programs only, so what none of them reads is not computed. */
	public void setProgramsRead(boolean midTexCoord, boolean tangent) {
		if (renderBuffersExt != null) {
			renderBuffersExt.visus$setRead(midTexCoord, tangent);
		}
	}

	public static PoseStack createShadowModelView(float sunPathRotation, float intervalSize) {
		return createShadowModelView(sunPathRotation, intervalSize, new PoseStack());
	}

	/**
	 * Visus: the same, into {@code modelView}, which must have nothing pushed. The pose is reset to identity before
	 * use (by {@link ShadowMatrices#createBaselineModelViewMatrix}), so one stack can be reused.
	 */
	public static PoseStack createShadowModelView(float sunPathRotation, float intervalSize, PoseStack modelView) {
		// Determine the camera position
		Vector3d cameraPos = CameraUniforms.getUnshiftedCameraPosition();

		double cameraX = cameraPos.x;
		double cameraY = cameraPos.y;
		double cameraZ = cameraPos.z;

		ShadowMatrices.createModelViewMatrix(modelView, getShadowAngle(), intervalSize, sunPathRotation, cameraX, cameraY, cameraZ);

		return modelView;
	}

	private static ClientLevel getLevel() {
		return Objects.requireNonNull(Minecraft.getInstance().level);
	}

	private static float getSkyAngle() {
		return getLevel().getTimeOfDay(CapturedRenderingState.INSTANCE.getTickDelta());
	}

	private static float getSunAngle() {
		float skyAngle = getSkyAngle();

		if (skyAngle < 0.75F) {
			return skyAngle + 0.25F;
		} else {
			return skyAngle - 0.75F;
		}
	}

	private static float getShadowAngle() {
		float shadowAngle = getSunAngle();

		if (!CelestialUniforms.isDay()) {
			shadowAngle -= 0.5F;
		}

		return shadowAngle;
	}

	public void setUsesImages(boolean usesImages) {
		this.packHasVoxelization = packHasVoxelization || usesImages;
	}

	private void configureSamplingSettings(PackShadowDirectives shadowDirectives) {
		final ImmutableList<PackShadowDirectives.DepthSamplingSettings> depthSamplingSettings =
			shadowDirectives.getDepthSamplingSettings();

		final Int2ObjectMap<PackShadowDirectives.SamplingSettings> colorSamplingSettings =
			shadowDirectives.getColorSamplingSettings();

		RenderSystem.activeTexture(GL20C.GL_TEXTURE4);

		configureDepthSampler(targets.getDepthTexture().getTextureId(), depthSamplingSettings.get(0));

		configureDepthSampler(targets.getDepthTextureNoTranslucents().getTextureId(), depthSamplingSettings.get(1));

		for (int i = 0; i < targets.getNumColorTextures(); i++) {
			if (targets.get(i) != null) {
				int glTextureId = targets.get(i).getMainTexture();

				configureSampler(glTextureId, colorSamplingSettings.computeIfAbsent(i, a -> new PackShadowDirectives.SamplingSettings()));
			}
		}

		RenderSystem.activeTexture(GL20C.GL_TEXTURE0);
	}

	private void configureDepthSampler(int glTextureId, PackShadowDirectives.DepthSamplingSettings settings) {
		if (settings.getHardwareFiltering() && !separateHardwareSamplers) {
			// We have to do this or else shadow hardware filtering breaks entirely!
			IrisRenderSystem.texParameteri(glTextureId, GL20C.GL_TEXTURE_2D, GL20C.GL_TEXTURE_COMPARE_MODE, GL30C.GL_COMPARE_REF_TO_TEXTURE);
		}

		// Workaround for issues with old shader packs like Chocapic v4.
		// They expected the driver to put the depth value in z, but it's supposed to only
		// be available in r. So we set up the swizzle to fix that.
		IrisRenderSystem.texParameteriv(glTextureId, GL20C.GL_TEXTURE_2D, ARBTextureSwizzle.GL_TEXTURE_SWIZZLE_RGBA,
			new int[]{GL30C.GL_RED, GL30C.GL_RED, GL30C.GL_RED, GL30C.GL_ONE});

		configureSampler(glTextureId, settings);
	}

	private void configureSampler(int glTextureId, PackShadowDirectives.SamplingSettings settings) {
		if (settings.getMipmap()) {
			int filteringMode = settings.getNearest() ? GL20C.GL_NEAREST_MIPMAP_NEAREST : GL20C.GL_LINEAR_MIPMAP_LINEAR;
			mipmapPasses.add(new MipmapPass(glTextureId, filteringMode));
		}

		if (!settings.getNearest()) {
			// Make sure that things are smoothed
			IrisRenderSystem.texParameteri(glTextureId, GL20C.GL_TEXTURE_2D, GL20C.GL_TEXTURE_MIN_FILTER, GL20C.GL_LINEAR);
			IrisRenderSystem.texParameteri(glTextureId, GL20C.GL_TEXTURE_2D, GL20C.GL_TEXTURE_MAG_FILTER, GL20C.GL_LINEAR);
		} else {
			IrisRenderSystem.texParameteri(glTextureId, GL20C.GL_TEXTURE_2D, GL20C.GL_TEXTURE_MIN_FILTER, GL20C.GL_NEAREST);
			IrisRenderSystem.texParameteri(glTextureId, GL20C.GL_TEXTURE_2D, GL20C.GL_TEXTURE_MAG_FILTER, GL20C.GL_NEAREST);
		}
	}

	private void generateMipmaps() {
		RenderSystem.activeTexture(GL20C.GL_TEXTURE4);

		for (MipmapPass mipmapPass : mipmapPasses) {
			setupMipmappingForTexture(mipmapPass.texture(), mipmapPass.targetFilteringMode());
		}

		RenderSystem.activeTexture(GL20C.GL_TEXTURE0);
	}

	private void setupMipmappingForTexture(int texture, int filteringMode) {
		IrisRenderSystem.generateMipmaps(texture, GL20C.GL_TEXTURE_2D);
		IrisRenderSystem.texParameteri(texture, GL20C.GL_TEXTURE_2D, GL20C.GL_TEXTURE_MIN_FILTER, filteringMode);
	}

	private FrustumHolder createShadowFrustum(float renderMultiplier, FrustumHolder holder) {
		// TODO: Cull entities / block entities with Advanced Frustum Culling even if voxelization is detected.
		// Visus 0.10.0: the F3 text is kept as constants and parts (FrustumHolder formats it on demand), the light
		// direction comes from one CelestialUniforms and a scratch vector. The frustum objects themselves are still
		// built per frame (see VISUS-ARCHITECTURE.md A§5 L9 for why).
		int renderDistanceBlocks = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
		if ((packCullingState == ShadowCullState.DEFAULT && packHasVoxelization) || packCullingState == ShadowCullState.DISTANCE) {
			double distance = halfPlaneLength * renderMultiplier;
			boolean setByPack = packCullingState == ShadowCullState.DISTANCE; // otherwise voxelization was detected

			if (distance <= 0 || distance > renderDistanceBlocks) {
				return holder.setCapped(new NonCullingFrustum(), renderDistanceBlocks, Minecraft.getInstance().isLocalServer(),
					setByPack ? "disabled (set by shader pack)" : "disabled (voxelization detected)");
			} else {
				BoxCuller boxCuller = new BoxCuller(distance);
				holder.setDistance(new BoxCullingFrustum(boxCuller), distance, "(set by shader pack)",
					setByPack ? "distance only (set by shader pack)" : "distance only (voxelization detected)");
			}
		} else {
			BoxCuller boxCuller;

			boolean isReversed = packCullingState == ShadowCullState.REVERSED;

			// Assume render multiplier is meant to be 1 if reversed culling is on
			if (isReversed && renderMultiplier < 0) renderMultiplier = 1.0f;

			double distance = (isReversed ? voxelDistance : halfPlaneLength) * renderMultiplier;
			String setter = "(set by shader pack)";

			if (renderMultiplier < 0) {
				distance = IrisVideoSettings.shadowDistance * 16;
				setter = "(set by user)";
			}

			String cullingInfo = isReversed ? "Reversed Frustum Culling enabled" : "Advanced Frustum Culling enabled";
			boolean capped = distance >= renderDistanceBlocks && !isReversed;

			if (capped) {
				boxCuller = null;
			} else {
				if (distance == 0.0 && !isReversed) {
					return holder.setDistance(new CullEverythingFrustum(), distance, setter, "no shadows rendered");
				}

				boxCuller = new BoxCuller(distance);
			}

			Vector4f shadowLightPosition = celestial.getShadowLightPositionInWorldSpace(scratchLightPosition);

			Vector3f shadowLightVectorFromOrigin =
				new Vector3f(shadowLightPosition.x(), shadowLightPosition.y(), shadowLightPosition.z());

			shadowLightVectorFromOrigin.normalize();

			Frustum frustum;
			if (isReversed) {
				frustum = new ReversedAdvancedShadowCullingFrustum(CapturedRenderingState.INSTANCE.getGbufferModelView(),
					(shouldRenderDH && DHCompat.hasRenderingEnabled()) ? DHCompat.getProjection() : CapturedRenderingState.INSTANCE.getGbufferProjection(), shadowLightVectorFromOrigin, boxCuller, new BoxCuller(halfPlaneLength * renderMultiplier));
			} else {
				frustum = new AdvancedShadowCullingFrustum(CapturedRenderingState.INSTANCE.getGbufferModelView(),
					(shouldRenderDH && DHCompat.hasRenderingEnabled()) ? DHCompat.getProjection() : CapturedRenderingState.INSTANCE.getGbufferProjection(), shadowLightVectorFromOrigin, boxCuller);
			}
			return capped
				? holder.setCapped(frustum, renderDistanceBlocks, Minecraft.getInstance().isLocalServer(), cullingInfo)
				: holder.setDistance(frustum, distance, setter, cullingInfo);
		}

		return holder;
	}

	public void setupShadowViewport() {
		// Set up the viewport
		RenderSystem.viewport(0, 0, resolution, resolution);
	}

	/** Visus V-37: whether the terrain list of an earlier pass can be used, and how much a new one is grown. */
	private void visus$beginTerrainList(double cameraX, double cameraY, double cameraZ) {
		if (!ShadowListReuse.supported || !VisusConfig.get().reuseShadowTerrainList || !FrameProbe.Feature.REUSE.on || (shouldRenderDH && DHCompat.hasRenderingEnabled())) {
			ShadowListReuse.searchAlways();
			return;
		}

		int renderDistanceBlocks = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
		ClientLevel level = getLevel();
		double across = Math.sqrt(2.0) * (renderDistanceBlocks + 16);
		double up = Math.max(Math.abs(cameraY - level.getMinBuildHeight()), Math.abs(cameraY - level.getMaxBuildHeight()));
		Vector4f light = celestial.getShadowLightPositionInWorldSpace(scratchLightPosition);
		terrainList.begin(CapturedRenderingState.INSTANCE.getGbufferModelView(), CapturedRenderingState.INSTANCE.getGbufferProjection(),
			cameraX, cameraY, cameraZ, scratchLight.set(light.x(), light.y(), light.z()).normalize(), (float) Math.sqrt(across * across + up * up),
			renderDistanceBlocks * 4096.0 + IrisVideoSettings.shadowDistance);
	}

	/** Visus 0.9.4: puts the state renderShadows changes back after an exception in the pass. */
	private void visus$abortShadowPass(LevelRendererAccessor levelRenderer, RenderBuffers playerBuffers, boolean smartCull, boolean cullingStateSaved) {
		ACTIVE = false;
		ShadowListReuse.searchAlways();
		visibleBlockEntities = null;
		dev.visus.flywheel.flywheel.RenderLayerEventStateManager.setRenderingShadow(false);
		// Visus 0.12.0 (V-51): occlusion culling, the player's projection and the shadow batches were left as they were.
		Minecraft.getInstance().smartCull = smartCull;
		IrisRenderSystem.visus$restorePlayerProjectionIfReplaced();
		if (playerBuffers != null) {
			levelRenderer.setRenderBuffers(playerBuffers);
		}
		visibleBlockEntitiesScratch.clear();
		renderedEntitiesScratch.clear();
		try {
			if (renderBuffersExt != null) {
				renderBuffersExt.visus$resetLevelRendering();
			}
			if (cullingStateSaved && levelRenderer instanceof CullingDataCache) {
				((CullingDataCache) levelRenderer).restoreState();
			}
			RenderSystem.enableCull();
			Minecraft client = Minecraft.getInstance();
			client.getMainRenderTarget().bindWrite(false);
			RenderSystem.viewport(0, 0, client.getMainRenderTarget().width, client.getMainRenderTarget().height);
		} catch (RuntimeException e) {
			Iris.logger.error("Visus: could not restore the state after a failed shadow pass", e);
		}
	}

	public void renderShadows(LevelRendererAccessor levelRenderer, Camera playerCamera) {
		if (IrisVideoSettings.getOverriddenShadowDistance(IrisVideoSettings.shadowDistance) == 0) {
			return;
		}

		Minecraft client = Minecraft.getInstance();

		levelRenderer.getLevel().getProfiler().popPush("shadows");
		ACTIVE = true;
		// Visus 0.9.4: if anything in the pass throws (a mod's block entity or entity renderer, typically), the shadow
		// state is put back before the exception leaves: ACTIVE, the player's render buffers, the main target and
		// viewport, and Flywheel's shadow flag. Before, every later frame ran as if still in the shadow pass.
		RenderBuffers playerBuffers = null;
		boolean completed = false;
		final boolean wasChunkCullingEnabled = client.smartCull;
		boolean cullingStateSaved = false;
		try {

			renderDistance = (int) ((halfPlaneLength * renderDistanceMultiplier) / 16);

			if (renderDistanceMultiplier < 0) {
				renderDistance = IrisVideoSettings.shadowDistance;
			}


			visibleBlockEntitiesScratch.clear();
			visibleBlockEntities = visibleBlockEntitiesScratch;

			// NB: We store the previous player buffers in order to be able to allow mods rendering entities in the shadow pass (Flywheel) to use the shadow buffers instead.
			playerBuffers = levelRenderer.getRenderBuffers();
			levelRenderer.setRenderBuffers(buffers);

			setupShadowViewport();

			// Create our camera. Visus 0.10.0: one PoseStack reused; a pass that threw may have left poses pushed, and
			// then the stack is replaced.
			if (!shadowModelView.clear()) {
				shadowModelView = new PoseStack();
			}
			PoseStack modelView = createShadowModelView(this.sunPathRotation, this.intervalSize, shadowModelView);
			MODELVIEW = new Matrix4f(modelView.last().pose());

			levelRenderer.getLevel().getProfiler().push("terrain_setup");

			if (levelRenderer instanceof CullingDataCache) {
				((CullingDataCache) levelRenderer).saveState();
				cullingStateSaved = true;
			}

			levelRenderer.getLevel().getProfiler().push("initialize frustum");

			terrainFrustumHolder = createShadowFrustum(renderDistanceMultiplier, terrainFrustumHolder);

			FRUSTUM = terrainFrustumHolder.getFrustum();

			// Determine the player camera position
			Vector3d cameraPos = CameraUniforms.getUnshiftedCameraPosition();

			double cameraX = cameraPos.x();
			double cameraY = cameraPos.y();
			double cameraZ = cameraPos.z();

			// Center the frustum on the player camera position
			terrainFrustumHolder.getFrustum().prepare(cameraX, cameraY, cameraZ);
			visus$beginTerrainList(cameraX, cameraY, cameraZ);

			levelRenderer.getLevel().getProfiler().pop();

			// Disable chunk occlusion culling - it's a bit complex to get this properly working with shadow rendering
			// as-is, however in the future it will be good to work on restoring it for a nice performance boost.
			//
			// TODO: Get chunk occlusion working with shadows
			client.smartCull = false;

			// Always schedule a terrain update with vanilla's renderer. The Sodium family has a list of its own for this pass
			// and asks ShadowListReuse (Visus V-37).
			// We have to ensure that we don't regenerate clouds every frame, since that's what needsUpdate ends up doing.
			// This took up to 10% of the frame time before we applied this fix! That's really bad!
			boolean regenerateClouds = levelRenderer.shouldRegenerateClouds();
			if (!ShadowListReuse.supported) {
				((LevelRenderer) levelRenderer).needsUpdate();
			}
			levelRenderer.setShouldRegenerateClouds(regenerateClouds);

			// Execute the vanilla terrain setup / culling routines using our shadow frustum.
			levelRenderer.invokeSetupRender(playerCamera, terrainFrustumHolder.getFrustum(), false, false);
			ShadowListReuse.searchAlways();

			// Don't forget to increment the frame counter! This variable is arbitrary and only used in terrain setup,
			// and if it's not incremented, the vanilla culling code will get confused and think that it's already seen
			// chunks during traversal, and break rendering in concerning ways.
			//worldRenderer.setFrameId(worldRenderer.getFrameId() + 1);

			client.smartCull = wasChunkCullingEnabled;

			levelRenderer.getLevel().getProfiler().popPush("terrain");


			// Set up our orthographic projection matrix and load it into RenderSystem
			float near = nearPlane < 0 ? -DHCompat.getRenderDistance() : nearPlane;
			float far = farPlane < 0 ? DHCompat.getRenderDistance() : farPlane;
			if (shadowProjection == null || near != projectionNear || far != projectionFar) {
				// If FOV is not null, the pack wants a perspective based projection matrix. (This is to support legacy packs)
				shadowProjection = this.fov != null ? ShadowMatrices.createPerspectiveMatrix(this.fov) : ShadowMatrices.createOrthoMatrix(halfPlaneLength, near, far);
				projectionNear = near;
				projectionFar = far;
			}
			Matrix4f shadowProjection = this.shadowProjection;

			IrisRenderSystem.setShadowProjection(shadowProjection);

			PROJECTION = shadowProjection;

			// Disable backface culling
			// This partially works around an issue where if the front face of a mountain isn't visible, it casts no
			// shadow.
			//
			// However, it only partially resolves issues of light leaking into caves.
			//
			// TODO: Better way of preventing light from leaking into places where it shouldn't
			RenderSystem.disableCull();

			// Render all opaque terrain unless pack requests not to
			if (shouldRenderTerrain) {
				levelRenderer.invokeRenderChunkLayer(RenderType.solid(), modelView, cameraX, cameraY, cameraZ, shadowProjection);
				levelRenderer.invokeRenderChunkLayer(RenderType.cutout(), modelView, cameraX, cameraY, cameraZ, shadowProjection);
				levelRenderer.invokeRenderChunkLayer(RenderType.cutoutMipped(), modelView, cameraX, cameraY, cameraZ, shadowProjection);
			}

			// Reset our viewport in case Sodium overrode it
			RenderSystem.viewport(0, 0, resolution, resolution);

			levelRenderer.getLevel().getProfiler().popPush("entities");

			// Get the current tick delta. Normally this is the same as client.getTickDelta(), but when the game is paused,
			// it is set to a fixed value.
			final float tickDelta = CapturedRenderingState.INSTANCE.getTickDelta();

			// Create a constrained shadow frustum for entities to avoid rendering faraway entities in the shadow pass,
			// if the shader pack has requested it. Otherwise, use the same frustum as for terrain.
			boolean hasEntityFrustum = false;

			if (entityShadowDistanceMultiplier == 1.0F || entityShadowDistanceMultiplier < 0.0F) {
				entityFrustumHolder.copyFrom(terrainFrustumHolder);
			} else {
				hasEntityFrustum = true;
				entityFrustumHolder = createShadowFrustum(renderDistanceMultiplier * entityShadowDistanceMultiplier, entityFrustumHolder);
			}

			Frustum entityShadowFrustum = entityFrustumHolder.getFrustum();
			entityShadowFrustum.prepare(cameraX, cameraY, cameraZ);

			// Render nearby entities
			//
			// Note: We must use a separate BuilderBufferStorage object here, or else very weird things will happen during
			// rendering.
			if (renderBuffersExt != null) {
				renderBuffersExt.beginLevelRendering();
			}

			if (buffers instanceof DrawCallTrackingRenderBuffers) {
				((DrawCallTrackingRenderBuffers) buffers).resetDrawCounts();
			}

			MultiBufferSource.BufferSource bufferSource = buffers.bufferSource();
			EntityRenderDispatcher dispatcher = levelRenderer.getEntityRenderDispatcher();

			if (shouldRenderEntities) {
				renderedShadowEntities = renderEntities(levelRenderer, dispatcher, bufferSource, modelView, tickDelta, entityShadowFrustum, cameraX, cameraY, cameraZ);
			} else if (shouldRenderPlayer) {
				renderedShadowEntities = renderPlayerEntity(levelRenderer, dispatcher, bufferSource, modelView, tickDelta, entityShadowFrustum, cameraX, cameraY, cameraZ);
			}

			levelRenderer.getLevel().getProfiler().popPush("build blockentities");

			if (shouldRenderBlockEntities) {
				renderedShadowBlockEntities = ShadowRenderingState.renderBlockEntities(this, bufferSource, modelView, playerCamera, cameraX, cameraY, cameraZ, tickDelta, hasEntityFrustum, false);
			} else if (shouldRenderLightBlockEntities) {
				renderedShadowBlockEntities = ShadowRenderingState.renderBlockEntities(this, bufferSource, modelView, playerCamera, cameraX, cameraY, cameraZ, tickDelta, hasEntityFrustum, true);
			}

			levelRenderer.getLevel().getProfiler().popPush("draw entities");

			// NB: Don't try to draw the translucent parts of entities afterwards in the shadow pass. It'll cause problems since some
			// shader packs assume that everything drawn afterwards is actually translucent and should cast a colored
			// shadow...
			if (bufferSource instanceof FullyBufferedMultiBufferSource fullyBufferedMultiBufferSource)
				fullyBufferedMultiBufferSource.readyUp();

			bufferSource.endBatch();

			copyPreTranslucentDepth(levelRenderer);

			levelRenderer.getLevel().getProfiler().popPush("translucent terrain");

			// TODO: Prevent these calls from scheduling translucent sorting...
			// It doesn't matter a ton, since this just means that they won't be sorted in the normal rendering pass.
			// Just something to watch out for, however...
			if (shouldRenderTranslucent) {
				levelRenderer.invokeRenderChunkLayer(RenderType.translucent(), modelView, cameraX, cameraY, cameraZ, shadowProjection);
			}

			// Note: Apparently tripwire isn't rendered in the shadow pass.
			// levelRenderer.invokeRenderChunkLayer(RenderType.tripwire(), modelView, cameraX, cameraY, cameraZ, shadowProjection);

			if (renderBuffersExt != null) {
				renderBuffersExt.endLevelRendering();
			}

			IrisRenderSystem.restorePlayerProjection();

			debugStringTerrain = ((LevelRenderer) levelRenderer).getChunkStatistics();

			levelRenderer.getLevel().getProfiler().popPush("generate mipmaps");

			generateMipmaps();

			levelRenderer.getLevel().getProfiler().popPush("restore gl state");

			// Restore backface culling
			RenderSystem.enableCull();

			Minecraft.getInstance().getMainRenderTarget().bindWrite(false);

			// Restore the old viewport
			RenderSystem.viewport(0, 0, client.getMainRenderTarget().width, client.getMainRenderTarget().height);

			if (levelRenderer instanceof CullingDataCache) {
				((CullingDataCache) levelRenderer).restoreState();
				cullingStateSaved = false;
			}

			compositeRenderer.renderAll();
			// Visus 0.9.7: shadowcomp leaves its own framebuffer and shadow-resolution viewport; put back the main target
			// state set just above, which the rest of renderLevel expects.
			client.getMainRenderTarget().bindWrite(false);
			RenderSystem.viewport(0, 0, client.getMainRenderTarget().width, client.getMainRenderTarget().height);

			levelRenderer.setRenderBuffers(playerBuffers);

			visibleBlockEntities = null;
			visibleBlockEntitiesScratch.clear(); // drop the references until the next pass
			ACTIVE = false;
			completed = true;
		} finally {
			if (!completed) {
				visus$abortShadowPass(levelRenderer, playerBuffers, wasChunkCullingEnabled, cullingStateSaved);
			}
		}

		levelRenderer.getLevel().getProfiler().pop();
		levelRenderer.getLevel().getProfiler().popPush("updatechunks");
	}

	public int renderBlockEntities(MultiBufferSource.BufferSource bufferSource, PoseStack modelView, Camera camera, double cameraX, double cameraY, double cameraZ, float tickDelta, boolean hasEntityFrustum, boolean lightsOnly) {
		getLevel().getProfiler().push("build blockentities");

		int shadowBlockEntities = 0;
		BoxCuller culler = null;
		if (hasEntityFrustum) {
			// Visus 0.10.0: one culler serves every frame. 0.12.0 (V-51): the same distance as the entity frustum; it can
			// follow the user's shadow distance, so the culler is rebuilt when it changes.
			double distance = ShadowCullDistance.blockEntities(halfPlaneLength, renderDistanceMultiplier * entityShadowDistanceMultiplier,
				(packCullingState == ShadowCullState.DEFAULT && packHasVoxelization) || packCullingState == ShadowCullState.DISTANCE,
				packCullingState == ShadowCullState.REVERSED, IrisVideoSettings.shadowDistance * 16);
			if (distance != Double.POSITIVE_INFINITY) {
				if (blockEntityCuller == null || blockEntityCullerDistance != distance) {
					blockEntityCuller = new BoxCuller(distance);
					blockEntityCullerDistance = distance;
				}
				culler = blockEntityCuller;
				culler.setPosition(cameraX, cameraY, cameraZ);
			}
		}

		List<BlockEntity> blockEntities = visibleBlockEntities;
		for (int i = 0, n = blockEntities.size(); i < n; i++) {
			BlockEntity entity = blockEntities.get(i);
			if (lightsOnly && entity.getBlockState().getLightEmission() == 0) {
				continue;
			}

			BlockPos pos = entity.getBlockPos();
			if (culler != null) {
				if (culler.isCulled(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1, pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1)) {
					continue;
				}
			}
			modelView.pushPose();
			modelView.translate(pos.getX() - cameraX, pos.getY() - cameraY, pos.getZ() - cameraZ);
			Minecraft.getInstance().getBlockEntityRenderDispatcher().render(entity, tickDelta, modelView, bufferSource);
			modelView.popPose();

			shadowBlockEntities++;
		}

		getLevel().getProfiler().pop();

		return shadowBlockEntities;
	}

	private int renderEntities(LevelRendererAccessor levelRenderer, EntityRenderDispatcher dispatcher, MultiBufferSource.BufferSource bufferSource, PoseStack modelView, float tickDelta, Frustum frustum, double cameraX, double cameraY, double cameraZ) {
		levelRenderer.getLevel().getProfiler().push("cull");

		List<Entity> renderedEntities = renderedEntitiesScratch;
		renderedEntities.clear();

		int limit = VisusConfig.get().shadowEntityDistance;
		double limitSquared = limit > 0 ? (double) limit * limit : Double.POSITIVE_INFINITY;

		// TODO: I'm sure that this can be improved / optimized.
		for (Entity entity : getLevel().entitiesForRendering()) {
			if (entity.distanceToSqr(cameraX, cameraY, cameraZ) > limitSquared || !dispatcher.shouldRender(entity, frustum, cameraX, cameraY, cameraZ) || entity.isSpectator()) {
				continue;
			}

			entitiesByType.add(entity.getType(), entity);
		}

		levelRenderer.getLevel().getProfiler().popPush("sort");

		// Sort the entities by type first in order to allow vanilla's entity batching system to work better.
		entitiesByType.drainInto(renderedEntities);

		levelRenderer.getLevel().getProfiler().popPush("build entity geometry");

		for (int i = 0, n = renderedEntities.size(); i < n; i++) {
			float realTickDelta = CapturedRenderingState.INSTANCE.getRealTickDelta();
			levelRenderer.invokeRenderEntity(renderedEntities.get(i), cameraX, cameraY, cameraZ, realTickDelta, modelView, bufferSource);
		}

		levelRenderer.getLevel().getProfiler().pop();

		int rendered = renderedEntities.size();
		renderedEntities.clear(); // drop the references until the next pass
		return rendered;
	}

	private int renderPlayerEntity(LevelRendererAccessor levelRenderer, EntityRenderDispatcher dispatcher, MultiBufferSource.BufferSource bufferSource, PoseStack modelView, float tickDelta, Frustum frustum, double cameraX, double cameraY, double cameraZ) {
		levelRenderer.getLevel().getProfiler().push("cull");

		Entity player = Minecraft.getInstance().player;

		int shadowEntities = 0;

		if (!dispatcher.shouldRender(player, frustum, cameraX, cameraY, cameraZ) || player.isSpectator()) {
			levelRenderer.getLevel().getProfiler().pop();
			return 0;
		}

		levelRenderer.getLevel().getProfiler().popPush("build geometry");

		if (!player.getPassengers().isEmpty()) {
			for (int i = 0; i < player.getPassengers().size(); i++) {
				float realTickDelta = CapturedRenderingState.INSTANCE.getRealTickDelta();
				levelRenderer.invokeRenderEntity(player.getPassengers().get(i), cameraX, cameraY, cameraZ, realTickDelta, modelView, bufferSource);
				shadowEntities++;
			}
		}

		if (player.getVehicle() != null) {
			float realTickDelta = CapturedRenderingState.INSTANCE.getRealTickDelta();
			levelRenderer.invokeRenderEntity(player.getVehicle(), cameraX, cameraY, cameraZ, realTickDelta, modelView, bufferSource);
			shadowEntities++;
		}

		float realTickDelta = CapturedRenderingState.INSTANCE.getRealTickDelta();
		levelRenderer.invokeRenderEntity(player, cameraX, cameraY, cameraZ, realTickDelta, modelView, bufferSource);

		shadowEntities++;

		levelRenderer.getLevel().getProfiler().pop();

		return shadowEntities;
	}

	private void copyPreTranslucentDepth(LevelRendererAccessor levelRenderer) {
		levelRenderer.getLevel().getProfiler().popPush("translucent depth copy");

		targets.copyPreTranslucentDepth();
	}

	public void addDebugText(List<String> messages) {
		if (IrisVideoSettings.getOverriddenShadowDistance(IrisVideoSettings.shadowDistance) == 0) {
			messages.add("[" + Iris.MODNAME + "] Shadow Maps: off, shadow distance 0");
			return;
		}

		if (Iris.getIrisConfig().areDebugOptionsEnabled()) {
			messages.add("[" + Iris.MODNAME + "] Shadow Maps: " + debugStringOverall);
			messages.add("[" + Iris.MODNAME + "] Shadow Distance Terrain: " + terrainFrustumHolder.getDistanceInfo() + " Entity: " + entityFrustumHolder.getDistanceInfo());
			messages.add("[" + Iris.MODNAME + "] Shadow Culling Terrain: " + terrainFrustumHolder.getCullingInfo() + " Entity: " + entityFrustumHolder.getCullingInfo());
			messages.add("[" + Iris.MODNAME + "] Shadow Terrain: " + debugStringTerrain
				+ (shouldRenderTerrain ? "" : " (no terrain) ") + (shouldRenderTranslucent ? "" : "(no translucent)")
				+ (ShadowListReuse.supported ? ", " + ShadowListReuse.debugText() : ""));
			messages.add("[" + Iris.MODNAME + "] Shadow Entities: " + getEntitiesDebugString());
			messages.add("[" + Iris.MODNAME + "] Shadow Block Entities: " + getBlockEntitiesDebugString());

			if (buffers instanceof DrawCallTrackingRenderBuffers drawCallTracker && (shouldRenderEntities || shouldRenderPlayer)) {
				messages.add("[" + Iris.MODNAME + "] Shadow Entity Batching: " + BatchingDebugMessageHelper.getDebugMessage(drawCallTracker));
			}
		} else {
			messages.add("[" + Iris.MODNAME + "] Shadow info: " + debugStringTerrain);
			messages.add("[" + Iris.MODNAME + "] E: " + renderedShadowEntities);
			messages.add("[" + Iris.MODNAME + "] BE: " + renderedShadowBlockEntities);
		}
	}

	private String getEntitiesDebugString() {
		return (shouldRenderEntities || shouldRenderPlayer) ? (renderedShadowEntities + "/" + Minecraft.getInstance().level.getEntityCount()) : "disabled by pack";
	}

	private String getBlockEntitiesDebugString() {
		return (shouldRenderBlockEntities || shouldRenderLightBlockEntities) ? renderedShadowBlockEntities + "" : "disabled by pack"; // TODO: + "/" + MinecraftClient.getInstance().world.blockEntities.size();
	}

	public void destroy() {
		targets.destroy();
		((MemoryTrackingRenderBuffers) buffers).freeAndDeleteBuffers();
	}

	private record MipmapPass(int texture, int targetFilteringMode) {


	}
}
