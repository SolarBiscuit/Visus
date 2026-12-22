package net.irisshaders.iris.uniforms;

import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.gui.option.IrisVideoSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.joml.Math;
import org.joml.Vector3d;
import org.joml.Vector4f;

import java.util.Objects;
import java.lang.ref.WeakReference;

public class IrisExclusiveUniforms {
	private static final Vector3d ZERO = new Vector3d(0);

	public static void addIrisExclusiveUniforms(UniformHolder uniforms) {
		WorldInfoUniforms.addWorldInfoUniforms(uniforms);

		uniforms.uniform1i(UniformUpdateFrequency.PER_TICK, "currentColorSpace", () -> IrisVideoSettings.colorSpace.ordinal());

		//All Iris-exclusive uniforms (uniforms which do not exist in either OptiFine or ShadersMod) should be registered here.
		uniforms.uniform1f(UniformUpdateFrequency.PER_FRAME, "thunderStrength", IrisExclusiveUniforms::getThunderStrength);
		uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "currentPlayerHealth", IrisExclusiveUniforms::getCurrentHealth);
		uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "maxPlayerHealth", IrisExclusiveUniforms::getMaxHealth);
		uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "currentPlayerHunger", IrisExclusiveUniforms::getCurrentHunger);
		uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "maxPlayerHunger", () -> 20);
		uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "currentPlayerArmor", IrisExclusiveUniforms::getCurrentArmor);
		uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "maxPlayerArmor", () -> 50);
		uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "currentPlayerAir", IrisExclusiveUniforms::getCurrentAir);
		uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "maxPlayerAir", IrisExclusiveUniforms::getMaxAir);
		uniforms.uniform1b(UniformUpdateFrequency.PER_FRAME, "firstPersonCamera", IrisExclusiveUniforms::isFirstPersonCamera);
		uniforms.uniform1b(UniformUpdateFrequency.PER_TICK, "isSpectator", IrisExclusiveUniforms::isSpectator);
		// Visus: the vector suppliers write into one vector each (the uniform copies it) instead of new ones per call.
		Vector3d eyePositionValue = new Vector3d();
		Vector3d relativeEyeValue = new Vector3d();
		Vector3d relativeEyeScratch = new Vector3d();
		Vector3d lookValue = new Vector3d();
		Vector3d bodyValue = new Vector3d();
		uniforms.uniform3d(UniformUpdateFrequency.PER_FRAME, "eyePosition", () -> eyePosition(eyePositionValue));
		uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "cloudTime", CapturedRenderingState.INSTANCE::getCloudTime);
		uniforms.uniform3d(UniformUpdateFrequency.PER_FRAME, "relativeEyePosition", () -> CameraUniforms.unshiftedCameraPosition(relativeEyeValue).sub(eyePosition(relativeEyeScratch)));
		uniforms.uniform3d(UniformUpdateFrequency.PER_FRAME, "playerLookVector", () -> {
			if (Minecraft.getInstance().cameraEntity instanceof LivingEntity livingEntity) {
				Vec3 view = livingEntity.getViewVector(CapturedRenderingState.INSTANCE.getTickDelta());
				return lookValue.set(view.x(), view.y(), view.z());
			} else {
				return ZERO;
			}
		});
		uniforms.uniform3d(UniformUpdateFrequency.PER_FRAME, "playerBodyVector", () -> {
			Vec3 forward = Minecraft.getInstance().getCameraEntity().getForward();
			return bodyValue.set(forward.x(), forward.y(), forward.z());
		});
		uniforms.uniform4f(UniformUpdateFrequency.PER_TICK, "lightningBoltPosition", IrisExclusiveUniforms::lightningBoltPosition);
	}

	/*
	 * Visus: the bolt is looked up once per game tick for all programs, with a plain loop. Before, each program
	 * streamed over every rendered entity at its first bind of the tick. Programs of one tick now share the position
	 * at the first lookup's partial tick; before, each had the partial tick of its own first bind.
	 */
	private static final Vector4f LIGHTNING = new Vector4f();
	private static final Vector3d LIGHTNING_CAMERA = new Vector3d();
	private static WeakReference<ClientLevel> lightningLevel = new WeakReference<>(null);
	private static long lightningTick = Long.MIN_VALUE;

	private static Vector4f lightningBoltPosition() {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return LIGHTNING.set(0, 0, 0, 0);
		}
		long tick = level.getGameTime();
		if (level == lightningLevel.get() && tick == lightningTick) {
			return LIGHTNING;
		}
		if (level != lightningLevel.get()) lightningLevel = new WeakReference<>(level);
		lightningTick = tick;
		LIGHTNING.set(0, 0, 0, 0);
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof LightningBolt bolt) {
				Vector3d camera = CameraUniforms.unshiftedCameraPosition(LIGHTNING_CAMERA);
				Vec3 vec3 = bolt.getPosition(CapturedRenderingState.INSTANCE.getTickDelta());
				LIGHTNING.set((float) (vec3.x - camera.x), (float) (vec3.y - camera.y), (float) (vec3.z - camera.z), 1);
				break;
			}
		}
		return LIGHTNING;
	}

	private static float getThunderStrength() {
		// Note: Ensure this is in the range of 0 to 1 - some custom servers send out of range values.
		return Math.clamp(0.0F, 1.0F,
			Minecraft.getInstance().level.getThunderLevel(CapturedRenderingState.INSTANCE.getTickDelta()));
	}

	private static float getCurrentHealth() {
		if (Minecraft.getInstance().player == null || !Minecraft.getInstance().gameMode.getPlayerMode().isSurvival()) {
			return -1;
		}

		return Minecraft.getInstance().player.getHealth() / Minecraft.getInstance().player.getMaxHealth();
	}

	private static float getCurrentHunger() {
		if (Minecraft.getInstance().player == null || !Minecraft.getInstance().gameMode.getPlayerMode().isSurvival()) {
			return -1;
		}

		return Minecraft.getInstance().player.getFoodData().getFoodLevel() / 20f;
	}

	private static float getCurrentAir() {
		if (Minecraft.getInstance().player == null || !Minecraft.getInstance().gameMode.getPlayerMode().isSurvival()) {
			return -1;
		}

		return (float) Minecraft.getInstance().player.getAirSupply() / (float) Minecraft.getInstance().player.getMaxAirSupply();
	}

	private static float getCurrentArmor() {
		if (Minecraft.getInstance().player == null || !Minecraft.getInstance().gameMode.getPlayerMode().isSurvival()) {
			return -1;
		}

		return Minecraft.getInstance().player.getArmorValue() / 50.0f;
	}

	private static float getMaxAir() {
		if (Minecraft.getInstance().player == null || !Minecraft.getInstance().gameMode.getPlayerMode().isSurvival()) {
			return -1;
		}

		return Minecraft.getInstance().player.getMaxAirSupply();
	}

	private static float getMaxHealth() {
		if (Minecraft.getInstance().player == null || !Minecraft.getInstance().gameMode.getPlayerMode().isSurvival()) {
			return -1;
		}

		return Minecraft.getInstance().player.getMaxHealth();
	}


	private static boolean isFirstPersonCamera() {
		// If camera type is not explicitly third-person, assume it's first-person.
		return switch (Minecraft.getInstance().options.getCameraType()) {
			case THIRD_PERSON_BACK, THIRD_PERSON_FRONT -> false;
			default -> true;
		};
	}

	private static boolean isSpectator() {
		return Minecraft.getInstance().gameMode.getPlayerMode() == GameType.SPECTATOR;
	}

	/** The camera entity's eye position at the frame's tick delta, into {@code dst} (Visus: was getEyePosition(), allocating). */
	private static Vector3d eyePosition(Vector3d dst) {
		Objects.requireNonNull(Minecraft.getInstance().getCameraEntity());
		Vec3 pos = Minecraft.getInstance().getCameraEntity().getEyePosition(CapturedRenderingState.INSTANCE.getTickDelta());
		return dst.set(pos.x, pos.y, pos.z);
	}

	public static class WorldInfoUniforms {
		public static void addWorldInfoUniforms(UniformHolder uniforms) {
			// Visus 0.9.4: each supplier reads the current level. The level was captured when the pipeline was built, which
			// pinned it in memory and, for the overworld pipeline prepared at the title screen (no level yet), kept the
			// defaults after joining a world.
			uniforms.uniform1i(UniformUpdateFrequency.PER_FRAME, "bedrockLevel", () -> {
				ClientLevel level = Minecraft.getInstance().level;
				if (level != null) {
					return level.dimensionType().minY();
				} else {
					return 0;
				}
			});
			uniforms.uniform1f(UniformUpdateFrequency.PER_FRAME, "cloudHeight", () -> {
				ClientLevel level = Minecraft.getInstance().level;
				if (level != null) {
					return level.effects().getCloudHeight();
				} else {
					return 192.0;
				}
			});

			uniforms.uniform1i(UniformUpdateFrequency.PER_FRAME, "heightLimit", () -> {
				ClientLevel level = Minecraft.getInstance().level;
				if (level != null) {
					return level.dimensionType().height();
				} else {
					return 256;
				}
			});
			uniforms.uniform1i(UniformUpdateFrequency.PER_FRAME, "logicalHeightLimit", () -> {
				ClientLevel level = Minecraft.getInstance().level;
				if (level != null) {
					return level.dimensionType().logicalHeight();
				} else {
					return 256;
				}
			});
			uniforms.uniform1b(UniformUpdateFrequency.PER_FRAME, "hasCeiling", () -> {
				ClientLevel level = Minecraft.getInstance().level;
				if (level != null) {
					return level.dimensionType().hasCeiling();
				} else {
					return false;
				}
			});
			uniforms.uniform1b(UniformUpdateFrequency.PER_FRAME, "hasSkylight", () -> {
				ClientLevel level = Minecraft.getInstance().level;
				if (level != null) {
					return level.dimensionType().hasSkyLight();
				} else {
					return true;
				}
			});
			uniforms.uniform1f(UniformUpdateFrequency.PER_FRAME, "ambientLight", () -> {
				ClientLevel level = Minecraft.getInstance().level;
				if (level != null) {
					return level.dimensionType().ambientLight();
				} else {
					return 0f;
				}
			});

		}
	}
}
