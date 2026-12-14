package dev.visus.api.impl;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.compat.dh.DHCompat;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.minecraftforge.fml.loading.LoadingModList;
import org.joml.Matrix4f;

/** {@link DhLodAdapter.Source} over Oculus's {@code DHCompat}: the same getters the built-in registrations use. */
final class DhSource implements DhLodAdapter.Source {
	private Boolean installed;

	@Override
	public boolean installed() {
		Boolean value = installed;
		if (value == null) {
			LoadingModList mods = LoadingModList.get();
			value = mods != null && mods.getModFileById("distanthorizons") != null;
			installed = value;
		}
		return value;
	}

	@Override
	public boolean rendering() {
		return installed() && DHCompat.hasRenderingEnabled();
	}

	@Override
	public float nearPlane() {
		return DHCompat.getNearPlane();
	}

	@Override
	public float farPlane() {
		return DHCompat.getFarPlane();
	}

	@Override
	public int renderDistance() {
		return DHCompat.getRenderDistance();
	}

	@Override
	public void projection(Matrix4f dst) {
		DHCompat.getProjection(dst);
	}

	private static DHCompat compat() {
		return Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline ? pipeline.getDHCompat() : null;
	}

	@Override
	public int depthTexture() {
		DHCompat compat = compat();
		return compat == null ? 0 : compat.getDepthTex();
	}

	@Override
	public int depthTextureNoTranslucent() {
		DHCompat compat = compat();
		return compat == null ? 0 : compat.getDepthTexNoTranslucent();
	}
}
