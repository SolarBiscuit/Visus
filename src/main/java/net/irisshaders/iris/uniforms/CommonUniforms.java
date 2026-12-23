package net.irisshaders.iris.uniforms;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.irisshaders.iris.compat.dh.DHCompat;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.gl.state.StateUpdateNotifiers;
import net.irisshaders.iris.gl.uniform.DynamicUniformHolder;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.helpers.JomlConversions;
import net.irisshaders.iris.layer.GbufferPrograms;
import net.irisshaders.iris.mixin.GlStateManagerAccessor;
import net.irisshaders.iris.mixin.statelisteners.BooleanStateAccessor;
import net.irisshaders.iris.mixin.texture.TextureAtlasAccessor;
import net.irisshaders.iris.shaderpack.IdMap;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.texture.TextureInfoCache;
import net.irisshaders.iris.texture.TextureInfoCache.TextureInfo;
import net.irisshaders.iris.texture.TextureTracker;
import net.irisshaders.iris.uniforms.transforms.SmoothedFloat;
import net.irisshaders.iris.uniforms.transforms.SmoothedVec2f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Math;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3d;
import org.joml.Vector4f;
import org.joml.Vector4i;

import static net.irisshaders.iris.gl.uniform.UniformUpdateFrequency.ONCE;
import static net.irisshaders.iris.gl.uniform.UniformUpdateFrequency.PER_FRAME;
import static net.irisshaders.iris.gl.uniform.UniformUpdateFrequency.PER_TICK;

public final class CommonUniforms {
	private static final Minecraft client = Minecraft.getInstance();
	private static final Vector2i ZERO_VECTOR_2i = new Vector2i();
	private static final Vector4i ZERO_VECTOR_4i = new Vector4i(0, 0, 0, 0);
	private static final Vector3d ZERO_VECTOR_3d = new Vector3d();

	static {
		GbufferPrograms.init();
	}

	private CommonUniforms() {
		// no construction allowed
	}

	// Needs to use a LocationalUniformHolder as we need it for the common uniforms
	public static void addDynamicUniforms(DynamicUniformHolder uniforms, FogMode fogMode) {
		ExternallyManagedUniforms.addExternallyManagedUniforms117(uniforms);
		FogUniforms.addFogUniforms(uniforms, fogMode);
		IrisInternalUniforms.addFogUniforms(uniforms, fogMode);

		// This is a fallback for when entityId via attributes cannot be used. (lightning)
		uniforms.uniform1i("entityId", CapturedRenderingState.INSTANCE::getCurrentRenderedEntity, StateUpdateNotifiers.fallbackEntityNotifier);

		// TODO: OptiFine doesn't think that atlasSize is a "dynamic" uniform,
		//       but we do. How will custom uniforms depending on atlasSize work?
		//
		// Note: on 1.17+ we don't need to reset this when textures are bound, since
		// the shader will always be setup (and therefore uniforms will be re-uploaded)
		// after the texture is changed and before rendering starts.
		// Visus: the vector suppliers here write into one vector each (the uniform copies it) instead of a new one
		// per call. gtextureSize and blendFunc run on every program bind and every texture or blend change.
		Vector2i atlasSizeValue = new Vector2i();
		Vector2i gtextureSizeValue = new Vector2i();
		Vector4i blendFuncValue = new Vector4i();
		uniforms.uniform2i("atlasSize", () -> {
			int glId = RenderSystem.getShaderTexture(0);

			AbstractTexture texture = TextureTracker.INSTANCE.getTexture(glId);
			if (texture instanceof TextureAtlas atlas) {
				TextureAtlasAccessor atlasAccessor = (TextureAtlasAccessor) atlas;
				return atlasSizeValue.set(atlasAccessor.callGetWidth(), atlasAccessor.callGetHeight());
			}

			return ZERO_VECTOR_2i;
		}, listener -> {
		});

		uniforms.uniform2i("gtextureSize", () -> {
			int glId = GlStateManagerAccessor.getTEXTURES()[0].binding;

			TextureInfo info = TextureInfoCache.INSTANCE.getInfo(glId);
			return gtextureSizeValue.set(info.getWidth(), info.getHeight());

		}, StateUpdateNotifiers.bindTextureNotifier);

		uniforms.uniform4i("blendFunc", () -> {
			GlStateManager.BlendState blend = GlStateManagerAccessor.getBLEND();

			if (((BooleanStateAccessor) blend.mode).isEnabled()) {
				return blendFuncValue.set(blend.srcRgb, blend.dstRgb, blend.srcAlpha, blend.dstAlpha);
			} else {
				return ZERO_VECTOR_4i;
			}
		}, StateUpdateNotifiers.blendFuncNotifier);

		uniforms.uniform1i("renderStage", () -> GbufferPrograms.getCurrentPhase().ordinal(), StateUpdateNotifiers.phaseChangeNotifier);
	}

	public static void addCommonUniforms(DynamicUniformHolder uniforms, IdMap idMap, PackDirectives directives, FrameUpdateNotifier updateNotifier, FogMode fogMode) {
		CommonUniforms.addNonDynamicUniforms(uniforms, idMap, directives, updateNotifier);
		CommonUniforms.addDynamicUniforms(uniforms, fogMode);
	}

	public static void addNonDynamicUniforms(UniformHolder uniforms, IdMap idMap, PackDirectives directives, FrameUpdateNotifier updateNotifier) {
		// Visus (V-13): uniforms of mods registered through the Visus API (none without API users).
		dev.visus.api.impl.LodHooks.addContributorUniforms(uniforms);
		CameraUniforms.addCameraUniforms(uniforms, updateNotifier);
		ViewportUniforms.addViewportUniforms(uniforms);
		WorldTimeUniforms.addWorldTimeUniforms(uniforms);
		SystemTimeUniforms.addSystemTimeUniforms(uniforms);
		BiomeUniforms.addBiomeUniforms(uniforms);
		new CelestialUniforms(directives.getSunPathRotation()).addCelestialUniforms(uniforms);
		IrisExclusiveUniforms.addIrisExclusiveUniforms(uniforms);
		IrisTimeUniforms.addTimeUniforms(uniforms);
		MatrixUniforms.addMatrixUniforms(uniforms, directives, updateNotifier.visus$frameState());
		IdMapUniforms.addIdMapUniforms(updateNotifier, uniforms, idMap, directives.isOldHandLight());
		CommonUniforms.generalCommonUniforms(uniforms, updateNotifier, directives);
	}

	public static void generalCommonUniforms(UniformHolder uniforms, FrameUpdateNotifier updateNotifier, PackDirectives directives) {
		ExternallyManagedUniforms.addExternallyManagedUniforms117(uniforms);

		// Visus 0.14.0: one pair of smoothed values per pipeline (it was one per program).
		SmoothedVec2f eyeBrightnessSmooth = updateNotifier.visus$frameState().shared(
			new SmoothingKey("eyeBrightnessSmooth", directives.getEyeBrightnessHalfLife(), directives.getEyeBrightnessHalfLife()),
			() -> new SmoothedVec2f(directives.getEyeBrightnessHalfLife(), directives.getEyeBrightnessHalfLife(), CommonUniforms::getEyeBrightness, updateNotifier));
		SmoothedFloat wetness = updateNotifier.visus$frameState().shared(
			new SmoothingKey("wetness", directives.getWetnessHalfLife(), directives.getDrynessHalfLife()),
			() -> new SmoothedFloat(directives.getWetnessHalfLife(), directives.getDrynessHalfLife(), CommonUniforms::getRainStrength, updateNotifier));
		Vector2i eyeBrightnessSmoothValue = new Vector2i();

		uniforms
			.uniform1b(PER_FRAME, "hideGUI", () -> client.options.hideGui)
			.uniform1b(PER_FRAME, "isRightHanded", () -> client.options.mainHand().get() == HumanoidArm.RIGHT)
			.uniform1i(PER_FRAME, "isEyeInWater", CommonUniforms::isEyeInWater)
			.uniform1f(PER_FRAME, "blindness", CommonUniforms::getBlindness)
			.uniform1f(PER_FRAME, "darknessFactor", CommonUniforms::getDarknessFactor)
			.uniform1f(PER_FRAME, "darknessLightFactor", CapturedRenderingState.INSTANCE::getDarknessLightFactor)
			.uniform1f(PER_FRAME, "nightVision", CommonUniforms::getNightVision)
			.uniform1b(PER_FRAME, "is_sneaking", CommonUniforms::isSneaking)
			.uniform1b(PER_FRAME, "is_sprinting", CommonUniforms::isSprinting)
			.uniform1b(PER_FRAME, "is_hurt", CommonUniforms::isHurt)
			.uniform1b(PER_FRAME, "is_invisible", CommonUniforms::isInvisible)
			.uniform1b(PER_FRAME, "is_burning", CommonUniforms::isBurning)
			.uniform1b(PER_FRAME, "is_on_ground", CommonUniforms::isOnGround)
			// TODO: Do we need to clamp this to avoid fullbright breaking shaders? Or should shaders be able to detect
			//       that the player is trying to turn on fullbright?
			.uniform1f(PER_FRAME, "screenBrightness", () -> client.options.gamma().get())
			// just a dummy value for shaders where entityColor isn't supplied through a vertex attribute (and thus is
			// not available) - suppresses warnings. See AttributeShaderTransformer for the actual entityColor code.
			.uniform4f(ONCE, "entityColor", () -> new Vector4f(0, 0, 0, 0))
			.uniform1i(ONCE, "blockEntityId", () -> -1)
			.uniform1i(ONCE, "currentRenderedItemId", () -> -1)
			.uniform1f(ONCE, "pi", () -> Math.PI)
			.uniform1f(PER_TICK, "playerMood", CommonUniforms::getPlayerMood)
			.uniform2i(PER_FRAME, "eyeBrightness", CommonUniforms::getEyeBrightness)
			.uniform2i(PER_FRAME, "eyeBrightnessSmooth", () -> {
				Vector2f smoothed = eyeBrightnessSmooth.get();
				return eyeBrightnessSmoothValue.set((int) smoothed.x(), (int) smoothed.y());
			})
			.uniform1f(PER_TICK, "rainStrength", CommonUniforms::getRainStrength)
			.uniform1f(PER_TICK, "wetness", wetness)
			.uniform3d(PER_FRAME, "skyColor", CommonUniforms::getSkyColor);

		// Visus: the dh* defaults step aside for an API contributor that adds them (the Distant Horizons adapter while
		// DH is installed, otherwise a stand-in such as NeoVoxy), so a name has exactly one value.
		if (!dev.visus.api.impl.LodHooks.isClaimed("dhFarPlane")) uniforms.uniform1f(PER_FRAME, "dhFarPlane", DHCompat::getFarPlane);
		if (!dev.visus.api.impl.LodHooks.isClaimed("dhNearPlane")) uniforms.uniform1f(PER_FRAME, "dhNearPlane", DHCompat::getNearPlane);
		if (!dev.visus.api.impl.LodHooks.isClaimed("dhRenderDistance")) uniforms.uniform1i(PER_FRAME, "dhRenderDistance", DHCompat::getRenderDistance);
	}

	private record SmoothingKey(String name, float up, float down) {
	}

	private static boolean isOnGround() {
		return client.player != null && client.player.onGround();
	}

	private static boolean isHurt() {
		if (client.player != null) {
			return client.player.hurtTime > 0; // Do not use isHurt, that's not what we want!
		} else {
			return false;
		}
	}

	private static boolean isInvisible() {
		if (client.player != null) {
			return client.player.isInvisible();
		} else {
			return false;
		}
	}

	private static boolean isBurning() {
		if (client.player != null) {
			return client.player.isOnFire();
		} else {
			return false;
		}
	}

	private static boolean isSneaking() {
		if (client.player != null) {
			return client.player.isCrouching();
		} else {
			return false;
		}
	}

	private static boolean isSprinting() {
		if (client.player != null) {
			return client.player.isSprinting();
		} else {
			return false;
		}
	}

	// Visus 0.10.0: computed once per frame into a scratch vector. skyColor is PER_FRAME in every program that declares
	// it, and the vanilla call blends the biome colours around the camera. Vector3Uniform copies the value at once.
	private static final Vector3d SKY_COLOR = new Vector3d();
	private static int skyColorFrame = -1;
	private static boolean skyColorValid;

	private static Vector3d getSkyColor() {
		if (client.level == null || client.cameraEntity == null) {
			skyColorValid = false;
			return ZERO_VECTOR_3d;
		}

		int frame = SystemTimeUniforms.COUNTER.getAsInt();
		if (!skyColorValid || frame != skyColorFrame) {
			net.minecraft.world.phys.Vec3 sky = client.level.getSkyColor(client.cameraEntity.position(),
				CapturedRenderingState.INSTANCE.getTickDelta());
			SKY_COLOR.set(sky.x, sky.y, sky.z);
			skyColorFrame = frame;
			skyColorValid = true;
		}
		return SKY_COLOR;
	}

	static float getBlindness() {
		Entity cameraEntity = client.getCameraEntity();

		if (cameraEntity instanceof LivingEntity) {
			MobEffectInstance blindness = ((LivingEntity) cameraEntity).getEffect(MobEffects.BLINDNESS);

			if (blindness != null) {
				// Guessing that this is what OF uses, based on how vanilla calculates the fog value in FogRenderer
				// TODO: Add this to ShaderDoc
				if (blindness.isInfiniteDuration()) {
					return 1.0f;
				} else {
					return Math.clamp(0.0F, 1.0F, blindness.getDuration() / 20.0F);
				}
			}
		}

		return 0.0F;
	}

	static float getDarknessFactor() {
		Entity cameraEntity = client.getCameraEntity();

		if (cameraEntity instanceof LivingEntity) {
			MobEffectInstance darkness = ((LivingEntity) cameraEntity).getEffect(MobEffects.DARKNESS);

			if (darkness != null && darkness.getFactorData().isPresent()) {
				return darkness.getFactorData().get().getFactor((LivingEntity) cameraEntity, CapturedRenderingState.INSTANCE.getTickDelta());
			}
		}

		return 0.0F;
	}

	private static float getPlayerMood() {
		if (!(client.cameraEntity instanceof LocalPlayer)) {
			return 0.0F;
		}

		// This should always be 0 to 1 anyways but just making sure
		return Math.clamp(0.0F, 1.0F, ((LocalPlayer) client.cameraEntity).getCurrentMood());
	}

	static float getRainStrength() {
		if (client.level == null) {
			return 0f;
		}

		// Note: Ensure this is in the range of 0 to 1 - some custom servers send out of range values.
		return Math.clamp(0.0F, 1.0F,
			client.level.getRainLevel(CapturedRenderingState.INSTANCE.getTickDelta()));
	}

	private static final BlockPos.MutableBlockPos EYE_BLOCK = new BlockPos.MutableBlockPos();
	private static final Vector2i EYE_BRIGHTNESS = new Vector2i();

	private static Vector2i getEyeBrightness() {
		if (client.cameraEntity == null || client.level == null) {
			return ZERO_VECTOR_2i;
		}

		// Visus: the same block as BlockPos.containing(new Vec3(...)), without the Vec3, BlockPos and Vector2i
		Vec3 feet = client.cameraEntity.position();
		BlockPos eyeBlockPos = EYE_BLOCK.set(Mth.floor(feet.x), Mth.floor(client.cameraEntity.getEyeY()), Mth.floor(feet.z));

		int blockLight = client.level.getBrightness(LightLayer.BLOCK, eyeBlockPos);
		int skyLight = client.level.getBrightness(LightLayer.SKY, eyeBlockPos);

		return EYE_BRIGHTNESS.set(blockLight * 16, skyLight * 16);
	}

	private static float getNightVision() {
		Entity cameraEntity = client.getCameraEntity();

		if (cameraEntity instanceof LivingEntity livingEntity) {

			try {
				// See MixinGameRenderer#iris$safecheckNightvisionStrength.
				//
				// We modify the behavior of getNightVisionScale so that it's safe for us to call it even on entities
				// that don't have the effect, allowing us to pick up modified night vision strength values from mods
				// like Origins.
				//
				// See: https://github.com/apace100/apoli/blob/320b0ef547fbbf703de7154f60909d30366f6500/src/main/java/io/github/apace100/apoli/mixin/GameRendererMixin.java#L153
				float nightVisionStrength =
					GameRenderer.getNightVisionScale(livingEntity, CapturedRenderingState.INSTANCE.getTickDelta());

				if (nightVisionStrength > 0) {
					// Just protecting against potential weird mod behavior
					return Math.clamp(0.0F, 1.0F, nightVisionStrength);
				}
			} catch (NullPointerException e) {
				// If our injection didn't get applied, a NullPointerException will occur from calling that method if
				// the entity doesn't currently have night vision. This isn't pretty but it's functional.
				return 0.0F;
			}
		}

		// Conduit power gives the player a sort-of night vision effect when underwater.
		// This lets existing shaderpacks be compatible with conduit power automatically.
		//
		// Yes, this should be the player entity, to match LightTexture.
		if (client.player != null && client.player.hasEffect(MobEffects.CONDUIT_POWER)) {
			float underwaterVisibility = client.player.getWaterVision();

			if (underwaterVisibility > 0.0f) {
				// Just protecting against potential weird mod behavior
				return Math.clamp(0.0F, 1.0F, underwaterVisibility);
			}
		}

		return 0.0F;
	}

	static int isEyeInWater() {
		// Note: With certain utility / cheat mods, this method will return air even when the player is submerged when
		// the "No Overlay" feature is enabled.
		//
		// I'm not sure what the best way to deal with this is, but the current approach seems to be an acceptable one -
		// after all, disabling the overlay results in the intended effect of it not really looking like you're
		// underwater on most shaderpacks. For now, I will leave this as-is, but it is something to keep in mind.
		FogType submersionType = client.gameRenderer.getMainCamera().getFluidInCamera();

		if (submersionType == FogType.WATER) {
			return 1;
		} else if (submersionType == FogType.LAVA) {
			return 2;
		} else if (submersionType == FogType.POWDER_SNOW) {
			return 3;
		} else {
			return 0;
		}
	}
}
