package net.irisshaders.iris.compat.sodium.impl.vertex_format;

import dev.visus.render.SelectiveVertexSerializer;
import net.caffeinemc.mods.sodium.api.vertex.serializer.VertexSerializer;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.vertices.NormI8;
import net.irisshaders.iris.vertices.NormalHelper;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

public class GlyphExtVertexSerializer implements VertexSerializer, SelectiveVertexSerializer {
	private static final int OFFSET_POSITION = 0;
	private static final int OFFSET_COLOR = 12;
	private static final int OFFSET_TEXTURE = 16;
	private static final int OFFSET_MID_TEXTURE = 38;
	private static final int OFFSET_LIGHT = 24;
	private static final int OFFSET_NORMAL = 28;
	private static final int OFFSET_TANGENT = 46;
	private static final Vector3f saveNormal = new Vector3f();
	// Literal (checked against IrisVertexFormats.GLYPH where the serializer is registered), so T0 can run this.
	public static final int STRIDE = 52;
	public static final int SRC_STRIDE = 28;

	private static void endQuad(float uSum, float vSum, long dst, boolean readsMid, boolean readsTangent) {
		uSum = readsMid ? uSum * 0.25f : 0;
		vSum = readsMid ? vSum * 0.25f : 0;

		long first = dst - 3L * STRIDE;
		float normalX, normalY, normalZ;

		NormalHelper.computeFaceNormal(saveNormal, first, STRIDE);
		normalX = saveNormal.x;
		normalY = saveNormal.y;
		normalZ = saveNormal.z;
		int normal = NormI8.pack(saveNormal);

		int tangent = !readsTangent ? 0 : NormalHelper.computeTangent(normalX, normalY, normalZ, first, STRIDE);

		for (long vertex = 0; vertex < 4; vertex++) {
			MemoryUtil.memPutFloat(dst + OFFSET_MID_TEXTURE - STRIDE * vertex, uSum);
			MemoryUtil.memPutFloat(dst + (OFFSET_MID_TEXTURE + 4) - STRIDE * vertex, vSum);
			MemoryUtil.memPutInt(dst + OFFSET_NORMAL - STRIDE * vertex, normal);
			MemoryUtil.memPutInt(dst + OFFSET_TANGENT - STRIDE * vertex, tangent);
		}
	}

	/**
	 * Visus 0.9.2: any vertex count. Every full quad gets its mid-texture, normal and tangent as before; a trailing
	 * partial quad (Oculus 1.8.0 threw, which crashed the frame) is copied with its own UV as mid-texture and a zero
	 * normal and tangent.
	 */
	@Override
	public void serialize(long src, long dst, int vertexCount) {
		serialize(src, dst, vertexCount, true, true);
	}

	@Override
	public boolean isText() {
		return true;
	}

	/** Visus 0.15.4 (PM-17, PM-18). */
	@Override
	public void serialize(long src, long dst, int vertexCount, boolean readsMid, boolean readsTangent) {
		final int srcStride = SRC_STRIDE;
		final short entity = (short) CapturedRenderingState.INSTANCE.getCurrentRenderedEntity();
		final short blockEntity = (short) CapturedRenderingState.INSTANCE.getCurrentRenderedBlockEntity();
		final short item = (short) CapturedRenderingState.INSTANCE.getCurrentRenderedItem();

		float uSum = 0.0f, vSum = 0.0f;
		final int fullQuadVertices = vertexCount & ~3;

		for (int i = 0; i < vertexCount; i++) {
			float u = MemoryUtil.memGetFloat(src + OFFSET_TEXTURE);
			float v = MemoryUtil.memGetFloat(src + OFFSET_TEXTURE + 4);

			// Visus 0.15.6: 28 bytes; memCopy costs a call for each vertex.
			MemoryUtil.memPutLong(dst, MemoryUtil.memGetLong(src));
			MemoryUtil.memPutLong(dst + 8, MemoryUtil.memGetLong(src + 8));
			MemoryUtil.memPutLong(dst + 16, MemoryUtil.memGetLong(src + 16));
			MemoryUtil.memPutInt(dst + 24, MemoryUtil.memGetInt(src + 24));

			MemoryUtil.memPutShort(dst + 32, entity);
			MemoryUtil.memPutShort(dst + 34, blockEntity);
			MemoryUtil.memPutShort(dst + 36, item);

			if (i < fullQuadVertices) {
				uSum += u;
				vSum += v;
				if ((i & 3) == 3) {
					endQuad(uSum, vSum, dst, readsMid, readsTangent); // dst is the *start* of the quad's last vertex.
					uSum = 0.0f;
					vSum = 0.0f;
				}
			} else {
				MemoryUtil.memPutFloat(dst + OFFSET_MID_TEXTURE, u);
				MemoryUtil.memPutFloat(dst + OFFSET_MID_TEXTURE + 4, v);
				MemoryUtil.memPutInt(dst + OFFSET_NORMAL, 0);
				MemoryUtil.memPutInt(dst + OFFSET_TANGENT, 0);
			}

			src += srcStride;
			dst += STRIDE;
		}
	}
}
