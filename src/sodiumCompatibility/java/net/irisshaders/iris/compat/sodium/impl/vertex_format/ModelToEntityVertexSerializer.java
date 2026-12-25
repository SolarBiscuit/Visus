package net.irisshaders.iris.compat.sodium.impl.vertex_format;

import dev.visus.render.SelectiveVertexSerializer;
import net.caffeinemc.mods.sodium.api.util.NormI8;
import net.caffeinemc.mods.sodium.api.vertex.format.common.ModelVertex;
import net.caffeinemc.mods.sodium.api.vertex.serializer.VertexSerializer;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.vertices.NormalHelper;
import org.lwjgl.system.MemoryUtil;

public class ModelToEntityVertexSerializer implements VertexSerializer, SelectiveVertexSerializer {
	@Override
	public void serialize(long src, long dst, int vertexCount) {
		serialize(src, dst, vertexCount, true, true);
	}

	@Override
	public boolean isText() {
		return false;
	}

	/** Visus 0.15.4 (PM-17): without the tangent and the texture middle when no program that draws the buffer reads them. */
	@Override
	public void serialize(long src, long dst, int vertexCount, boolean readsMid, boolean readsTangent) {
		// Only accept quads, to be safe
		int quadCount = vertexCount / 4;
		// Visus 0.15.2: the same for the whole call; they were read again for every vertex.
		short entity = (short) CapturedRenderingState.INSTANCE.getCurrentRenderedEntity();
		short blockEntity = (short) CapturedRenderingState.INSTANCE.getCurrentRenderedBlockEntity();
		short item = (short) CapturedRenderingState.INSTANCE.getCurrentRenderedItem();
		int stride = IrisEntityToTerrainVertexSerializer.SRC_STRIDE; // the ENTITY format; checked where the serializers are registered
		for (int i = 0; i < quadCount; i++) {
			int tangent = 0;
			if (readsTangent) {
				int normal = MemoryUtil.memGetInt(src + 32);
				tangent = NormalHelper.computeTangent(NormI8.unpackX(normal), NormI8.unpackY(normal), NormI8.unpackZ(normal), MemoryUtil.memGetFloat(src), MemoryUtil.memGetFloat(src + 4), MemoryUtil.memGetFloat(src + 8), MemoryUtil.memGetFloat(src + 16), MemoryUtil.memGetFloat(src + 20),
				MemoryUtil.memGetFloat(src + ModelVertex.STRIDE), MemoryUtil.memGetFloat(src + 4 + ModelVertex.STRIDE), MemoryUtil.memGetFloat(src + 8 + ModelVertex.STRIDE), MemoryUtil.memGetFloat(src + 16 + ModelVertex.STRIDE), MemoryUtil.memGetFloat(src + 20 + ModelVertex.STRIDE),
				MemoryUtil.memGetFloat(src + ModelVertex.STRIDE + ModelVertex.STRIDE), MemoryUtil.memGetFloat(src + 4 + ModelVertex.STRIDE + ModelVertex.STRIDE), MemoryUtil.memGetFloat(src + 8 + ModelVertex.STRIDE + ModelVertex.STRIDE), MemoryUtil.memGetFloat(src + 16 + ModelVertex.STRIDE + ModelVertex.STRIDE), MemoryUtil.memGetFloat(src + 20 + ModelVertex.STRIDE + ModelVertex.STRIDE));
			}
			float midU = 0, midV = 0;
			if (readsMid) {
				for (int vertex = 0; vertex < 4; vertex++) {
					midU += MemoryUtil.memGetFloat(src + 16 + (ModelVertex.STRIDE * vertex));
					midV += MemoryUtil.memGetFloat(src + 20 + (ModelVertex.STRIDE * vertex));
				}

				midU /= 4;
				midV /= 4;
			}

			for (int j = 0; j < 4; j++) {
				// Visus 0.15.6: 36 bytes. memCopy costs a call for each vertex.
				MemoryUtil.memPutLong(dst, MemoryUtil.memGetLong(src));
				MemoryUtil.memPutLong(dst + 8, MemoryUtil.memGetLong(src + 8));
				MemoryUtil.memPutLong(dst + 16, MemoryUtil.memGetLong(src + 16));
				MemoryUtil.memPutLong(dst + 24, MemoryUtil.memGetLong(src + 24));
				MemoryUtil.memPutInt(dst + 32, MemoryUtil.memGetInt(src + 32));
				MemoryUtil.memPutShort(dst + 36, entity);
				MemoryUtil.memPutShort(dst + 38, blockEntity);
				MemoryUtil.memPutShort(dst + 40, item);
				MemoryUtil.memPutFloat(dst + 42, midU);
				MemoryUtil.memPutFloat(dst + 46, midV);
				MemoryUtil.memPutInt(dst + 50, tangent);

				src += ModelVertex.STRIDE;
				dst += stride;
			}
		}
	}
}
