package net.irisshaders.iris.uniforms;

import com.mojang.blaze3d.vertex.PoseStack;
import net.irisshaders.iris.compat.dh.DHCompat;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.shadows.ShadowMatrices;
import net.irisshaders.iris.shadows.ShadowRenderer;
import org.joml.Matrix4f;

import java.util.function.Supplier;

import static net.irisshaders.iris.gl.uniform.UniformUpdateFrequency.PER_FRAME;

public final class MatrixUniforms {
	private MatrixUniforms() {
	}

	public static void addMatrixUniforms(UniformHolder uniforms, PackDirectives directives) {
		addMatrix(uniforms, "ModelView", CapturedRenderingState.INSTANCE::getGbufferModelView);
		addMatrix(uniforms, "Projection", CapturedRenderingState.INSTANCE::getGbufferProjection);
		Matrix4f dhProjection = new Matrix4f();
		addDHMatrix(uniforms, "Projection", () -> DHCompat.getProjection(dhProjection));
		addShadowMatrix(uniforms, "ModelView", new ShadowModelView(directives));
		Matrix4f shadowProjection = new Matrix4f();
		addShadowMatrix(uniforms, "Projection", () -> ShadowMatrices.createOrthoMatrix(directives.getShadowDirectives().getDistance(),
			directives.getShadowDirectives().getNearPlane() < 0 ? -DHCompat.getRenderDistance() : directives.getShadowDirectives().getNearPlane(),
			directives.getShadowDirectives().getFarPlane() < 0 ? DHCompat.getRenderDistance() : directives.getShadowDirectives().getFarPlane(),
			shadowProjection));
	}

	/*
	 * Visus: the suppliers below return a matrix they own and overwrite on the next call. Every consumer copies the
	 * value at once (MatrixUniform, Float4MatrixCachedUniform), so nothing here allocates per frame. Before, each
	 * program's per-frame update allocated about 10 matrices and 2 pose stacks.
	 */

	/**
	 * The shadow model-view, computed once per frame and shared by every program. It was computed twice per program
	 * per frame (once more for the inverse). Its inputs (camera position, tick delta, time of day) are captured when
	 * the frame begins, which is also when the frame epoch changes, so every program of a frame saw the same value.
	 * Render thread only.
	 */
	static final class ShadowModelView implements Supplier<Matrix4f> {
		private static final PoseStack STACK = new PoseStack();
		private static final Matrix4f VALUE = new Matrix4f();
		private static long epoch = Long.MIN_VALUE;
		private static float rotation;
		private static float interval;

		private final PackDirectives directives;

		ShadowModelView(PackDirectives directives) {
			this.directives = directives;
		}

		@Override
		public Matrix4f get() {
			float rotation = directives.getSunPathRotation();
			float interval = directives.getShadowDirectives().getIntervalSize();
			long epoch = SystemTimeUniforms.COUNTER.epoch();
			if (epoch != ShadowModelView.epoch || Float.compare(rotation, ShadowModelView.rotation) != 0
				|| Float.compare(interval, ShadowModelView.interval) != 0) {
				VALUE.set(ShadowRenderer.createShadowModelView(rotation, interval, STACK).last().pose());
				ShadowModelView.epoch = epoch;
				ShadowModelView.rotation = rotation;
				ShadowModelView.interval = interval;
			}
			return VALUE;
		}
	}

	private static void addMatrix(UniformHolder uniforms, String name, Supplier<Matrix4f> supplier) {
		uniforms
			.uniformMatrix(PER_FRAME, "gbuffer" + name, supplier)
			.uniformMatrix(PER_FRAME, "gbuffer" + name + "Inverse", new Inverted(supplier))
			.uniformMatrix(PER_FRAME, "gbufferPrevious" + name, new Previous(supplier));
	}

	private static void addDHMatrix(UniformHolder uniforms, String name, Supplier<Matrix4f> supplier) {
		// Visus: each default steps aside for an API contributor that adds it (see CommonUniforms' dh* uniforms).
		if (!dev.visus.api.impl.LodHooks.isClaimed("dh" + name)) uniforms.uniformMatrix(PER_FRAME, "dh" + name, supplier);
		if (!dev.visus.api.impl.LodHooks.isClaimed("dh" + name + "Inverse")) uniforms.uniformMatrix(PER_FRAME, "dh" + name + "Inverse", new Inverted(supplier));
		if (!dev.visus.api.impl.LodHooks.isClaimed("dhPrevious" + name)) uniforms.uniformMatrix(PER_FRAME, "dhPrevious" + name, new Previous(supplier));
	}

	private static void addShadowMatrix(UniformHolder uniforms, String name, Supplier<Matrix4f> supplier) {
		uniforms
			.uniformMatrix(PER_FRAME, "shadow" + name, supplier)
			.uniformMatrix(PER_FRAME, "shadow" + name + "Inverse", new Inverted(supplier));
	}

	static final class Inverted implements Supplier<Matrix4f> {
		private final Supplier<Matrix4f> parent;
		private final Matrix4f value = new Matrix4f();

		Inverted(Supplier<Matrix4f> parent) {
			this.parent = parent;
		}

		@Override
		public Matrix4f get() {
			return value.set(parent.get()).invert();
		}
	}

	/** Returns the value its parent had at the previous call (identity at the first), as Iris does, per instance. */
	static final class Previous implements Supplier<Matrix4f> {
		private final Supplier<Matrix4f> parent;
		private final Matrix4f previous = new Matrix4f();
		private final Matrix4f out = new Matrix4f();

		Previous(Supplier<Matrix4f> parent) {
			this.parent = parent;
		}

		@Override
		public Matrix4f get() {
			out.set(previous);
			previous.set(parent.get());
			return out;
		}
	}
}
