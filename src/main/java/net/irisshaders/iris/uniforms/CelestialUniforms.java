package net.irisshaders.iris.uniforms;

import com.mojang.math.Axis;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector4f;

import java.util.Objects;

import static net.irisshaders.iris.gl.uniform.UniformUpdateFrequency.PER_FRAME;

/**
 * @see <a href="https://github.com/IrisShaders/ShaderDoc/blob/master/uniforms.md#celestial-bodies">Uniforms: Celestial bodies</a>
 */
public final class CelestialUniforms {
	private final float sunPathRotation;

	public CelestialUniforms(float sunPathRotation) {
		this.sunPathRotation = sunPathRotation;
	}

	public static float getSunAngle() {
		float skyAngle = getSkyAngle();

		if (skyAngle < 0.75F) {
			return skyAngle + 0.25F;
		} else {
			return skyAngle - 0.75F;
		}
	}

	private static float getShadowAngle() {
		float shadowAngle = getSunAngle();

		if (!isDay()) {
			shadowAngle -= 0.5F;
		}

		return shadowAngle;
	}

	private static Vector4f getUpPosition() {
		Vector4f upVector = new Vector4f(0.0F, 100.0F, 0.0F, 0.0F);

		// Get the current GBuffer model view matrix, since that is the basis of the celestial model view matrix
		Matrix4f preCelestial = new Matrix4f(CapturedRenderingState.INSTANCE.getGbufferModelView());

		// Apply the fixed -90.0F degrees rotation to mirror the same transformation in renderSky.
		// But, notably, skip the rotation by the skyAngle.
		preCelestial.rotate(Axis.YP.rotationDegrees(-90.0F));

		// Use this matrix to transform the vector.
		upVector = preCelestial.transform(upVector);

		return upVector;
	}

	public static boolean isDay() {
		// Determine whether it is day or night based on the sky angle.
		//
		// World#isDay appears to do some nontrivial calculations that appear to not entirely work for us here.
		return getSunAngle() <= 0.5;
	}

	private static ClientLevel getWorld() {
		return Objects.requireNonNull(Minecraft.getInstance().level);
	}

	private static float getSkyAngle() {
		return getWorld().getTimeOfDay(CapturedRenderingState.INSTANCE.getTickDelta());
	}

	public void addCelestialUniforms(UniformHolder uniforms) {
		uniforms
			.uniform1f(PER_FRAME, "sunAngle", CelestialUniforms::getSunAngle)
			.uniformTruncated3f(PER_FRAME, "sunPosition", () -> frame().sun)
			.uniformTruncated3f(PER_FRAME, "moonPosition", () -> frame().moon)
			.uniform1f(PER_FRAME, "shadowAngle", CelestialUniforms::getShadowAngle)
			.uniformTruncated3f(PER_FRAME, "shadowLightPosition", () -> isDay() ? frame().sun : frame().moon)
			.uniformTruncated3f(PER_FRAME, "upPosition", () -> frame().up);
	}

	/*
	 * Visus: the uniform values are computed once per frame and shared by every program. Each program has its own
	 * instance of this class, and computed the sun and moon twice (again for shadowLightPosition) with about 15 new
	 * objects. The inputs (gbuffer model-view, tick delta, time of day) are captured when the frame begins, when the
	 * frame epoch also changes. The math is the same, operation for operation: Axis.rotationDegrees(d) is
	 * rotationX/Y/Z(d * 0.017453292f) on a new quaternion (CelestialMathTest). Render thread only.
	 */
	private static final Quaternionfc Y_MINUS_90 = Axis.YP.rotationDegrees(-90.0F);
	private static final Frame FRAME = new Frame();
	private static final Matrix4fc IDENTITY = new Matrix4f();
	private final Frame worldSpaceScratch = new Frame();

	static final class Frame {
		final Vector4f sun = new Vector4f();
		final Vector4f moon = new Vector4f();
		final Vector4f up = new Vector4f();
		final Matrix4f matrix = new Matrix4f();
		final Quaternionf rotation = new Quaternionf();
		long epoch = Long.MIN_VALUE;
		float sunPathRotation;
	}

	private Frame frame() {
		Frame f = FRAME;
		long epoch = SystemTimeUniforms.COUNTER.epoch();
		if (epoch != f.epoch || Float.compare(sunPathRotation, f.sunPathRotation) != 0) {
			Matrix4f modelView = CapturedRenderingState.INSTANCE.getGbufferModelView();
			float skyAngle = getSkyAngle();
			celestialPosition(modelView, sunPathRotation, skyAngle, 100.0F, f, f.sun);
			celestialPosition(modelView, sunPathRotation, skyAngle, -100.0F, f, f.moon);
			upPosition(modelView, f, f.up);
			f.epoch = epoch;
			f.sunPathRotation = sunPathRotation;
		}
		return f;
	}

	/** {@link #getCelestialPosition(float)} with its inputs passed in, written into {@code dst}. */
	static Vector4f celestialPosition(Matrix4fc modelView, float sunPathRotation, float skyAngle, float y, Frame scratch, Vector4f dst) {
		Matrix4f celestial = scratch.matrix.set(modelView);
		celestial.rotate(Y_MINUS_90);
		celestial.rotate(scratch.rotation.rotationZ(sunPathRotation * 0.017453292F));
		celestial.rotate(scratch.rotation.rotationX(skyAngle * 360.0F * 0.017453292F));
		return celestial.transform(dst.set(0.0F, y, 0.0F, 0.0F));
	}

	/** {@link #getUpPosition()} with its input passed in, written into {@code dst}. */
	static Vector4f upPosition(Matrix4fc modelView, Frame scratch, Vector4f dst) {
		Matrix4f preCelestial = scratch.matrix.set(modelView);
		preCelestial.rotate(Y_MINUS_90);
		return preCelestial.transform(dst.set(0.0F, 100.0F, 0.0F, 0.0F));
	}

	private Vector4f getSunPosition() {
		return getCelestialPosition(100.0F);
	}

	private Vector4f getMoonPosition() {
		return getCelestialPosition(-100.0F);
	}

	public Vector4f getShadowLightPosition() {
		return isDay() ? getSunPosition() : getMoonPosition();
	}

	public Vector4f getShadowLightPositionInWorldSpace() {
		return isDay() ? getCelestialPositionInWorldSpace(100.0F) : getCelestialPositionInWorldSpace(-100.0F);
	}

	/**
	 * Visus 0.10.0: {@link #getShadowLightPositionInWorldSpace()} written into {@code dst}, for the shadow frustum
	 * built every frame. The same rotations from the identity, so the result is bit-identical. Render thread only.
	 */
	public Vector4f getShadowLightPositionInWorldSpace(Vector4f dst) {
		return celestialPosition(IDENTITY, sunPathRotation, getSkyAngle(), isDay() ? 100.0F : -100.0F, worldSpaceScratch, dst);
	}

	private Vector4f getCelestialPositionInWorldSpace(float y) {
		Vector4f position = new Vector4f(0.0F, y, 0.0F, 0.0F);

		// TODO: Deduplicate / remove this function.
		Matrix4f celestial = new Matrix4f();
		celestial.identity();

		// This is the same transformation applied by renderSky, however, it's been moved to here.
		// This is because we need the result of it before it's actually performed in vanilla.
		celestial.rotate(Axis.YP.rotationDegrees(-90.0F));
		celestial.rotate(Axis.ZP.rotationDegrees(sunPathRotation));
		celestial.rotate(Axis.XP.rotationDegrees(getSkyAngle() * 360.0F));

		celestial.transform(position);

		return position;
	}

	private Vector4f getCelestialPosition(float y) {
		Vector4f position = new Vector4f(0.0F, y, 0.0F, 0.0F);

		Matrix4f celestial = new Matrix4f(CapturedRenderingState.INSTANCE.getGbufferModelView());

		// This is the same transformation applied by renderSky, however, it's been moved to here.
		// This is because we need the result of it before it's actually performed in vanilla.
		celestial.rotate(Axis.YP.rotationDegrees(-90.0F));
		celestial.rotate(Axis.ZP.rotationDegrees(sunPathRotation));
		celestial.rotate(Axis.XP.rotationDegrees(getSkyAngle() * 360.0F));

		position = celestial.transform(position);

		return position;
	}
}
