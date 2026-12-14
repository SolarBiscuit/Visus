package net.irisshaders.iris.compat.sodium.impl.vertex_format;

import net.caffeinemc.mods.sodium.api.vertex.serializer.VertexSerializer;
import org.lwjgl.system.MemoryUtil;

/**
 * Iris entity format (56 bytes) to the Iris terrain format (52 bytes).
 * <p>
 * Visus 0.9.2: the Oculus 1.8.0 copy read midTexCoord and the tangent from the terrain offsets (36/40/44) instead of
 * the entity ones (42/46/50), so the terrain side got the entity id shorts as midU and a garbled tangent, and the
 * midBlock slot (48) was never written. Each field now comes from its own offset; midBlock is zero.
 */
public class IrisEntityToTerrainVertexSerializer implements VertexSerializer {
	// Entity layout (IrisVertexFormats.ENTITY): position 0, color 12, uv0 16, overlay 24, light 28, normal 32,
	// iris_Entity 36 (3 ushorts), mc_midTexCoord 42, at_tangent 50, padding 54.
	static final int SRC_LIGHT = 28, SRC_NORMAL = 32, SRC_MID_TEXTURE = 42, SRC_TANGENT = 50;
	// Terrain layout (IrisVertexFormats.TERRAIN): position 0, color 12, uv0 16, light 24, normal 28, mc_Entity 32,
	// mc_midTexCoord 36, at_tangent 44, at_midBlock 48 (3 bytes + padding).
	static final int DST_LIGHT = 24, DST_NORMAL = 28, DST_ENTITY = 32, DST_MID_TEXTURE = 36, DST_TANGENT = 44, DST_MID_BLOCK = 48;
	// Literal strides (checked against IrisVertexFormats where the serializer is registered), so T0 can run this
	// without the vertex-format mixins.
	public static final int SRC_STRIDE = 56, DST_STRIDE = 52;

	@Override
	public void serialize(long src, long dst, int vertexCount) {
		final int srcStride = SRC_STRIDE;
		final int dstStride = DST_STRIDE;
		for (int vertexIndex = 0; vertexIndex < vertexCount; ++vertexIndex) {
			// position, color and uv0 have the same offsets in both formats
			MemoryUtil.memCopy(src, dst, 24);
			MemoryUtil.memPutInt(dst + DST_LIGHT, MemoryUtil.memGetInt(src + SRC_LIGHT));
			MemoryUtil.memPutInt(dst + DST_NORMAL, MemoryUtil.memGetInt(src + SRC_NORMAL));
			MemoryUtil.memPutInt(dst + DST_ENTITY, 0);
			MemoryUtil.memPutLong(dst + DST_MID_TEXTURE, MemoryUtil.memGetLong(src + SRC_MID_TEXTURE));
			MemoryUtil.memPutInt(dst + DST_TANGENT, MemoryUtil.memGetInt(src + SRC_TANGENT));
			MemoryUtil.memPutInt(dst + DST_MID_BLOCK, 0);

			src += srcStride;
			dst += dstStride;
		}
	}
}
