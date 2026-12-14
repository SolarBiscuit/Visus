package net.irisshaders.iris.compat.sodium.mixin.vertex_format;

import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.irisshaders.iris.compat.sodium.impl.vertex_format.IrisModelVertexFormats;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Visus (Emberbium 0.3.32+): region arenas take their stride from the vertex type {@code RenderSectionManager} hands to
 * {@code RenderRegionManager}, instead of reading {@code ChunkMeshFormats.COMPACT} (which
 * {@link MixinRenderRegionArenas} redirects on Embeddium and Xenon). Without this the arenas would hold 20-byte
 * vertices while the meshes are built in the 40-byte extended format.
 *
 * <p>Applied instead of {@link MixinRenderRegionArenas} when {@code dev.visus.compat.sodium.SodiumShape} finds the
 * typed arena constructor; see {@code IrisSodiumCompatMixinPlugin}.
 */
@Mixin(RenderSectionManager.class)
public class MixinRenderRegionManagerVertexType {
	@ModifyArg(method = "<init>", remap = false,
		at = @At(value = "INVOKE",
			target = "Lme/jellysquid/mods/sodium/client/render/chunk/region/RenderRegionManager;<init>(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;)V",
			remap = false))
	private ChunkVertexType visus$useExtendedRegionVertexType(ChunkVertexType vertexType) {
		return WorldRenderingSettings.INSTANCE.shouldUseExtendedVertexFormat() ? IrisModelVertexFormats.MODEL_VERTEX_XHFP : vertexType;
	}
}
