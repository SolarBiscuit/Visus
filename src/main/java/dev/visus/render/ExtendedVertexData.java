package dev.visus.render;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.vertices.NormI8;
import net.irisshaders.iris.vertices.NormalHelper;
import net.irisshaders.iris.vertices.views.QuadView;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

/**
 * Writes what Visus adds to a vanilla vertex (entity ids, texture middle, tangent, block middle) straight to memory.
 * Offsets count back from the end of a vertex, where the extended entity, glyph and terrain formats agree. Per vertex
 * and per quad on the render thread: no allocation. No Minecraft types, so T0 can compare it with the element writer.
 */
public final class ExtendedVertexData implements QuadView {
	/** Bytes after the vanilla part: ids 6, texture middle 8, tangent 4, padding 2. */
	public static final int ENTITY_TAIL = 20;
	/** Bytes after the vanilla part: ids 4, texture middle 8, tangent 4, block middle 3, padding 1. */
	public static final int TERRAIN_TAIL = 20;

	private static final int NORMAL = 24;
	private static final int ENTITY_MID = 14, ENTITY_TANGENT = 6;
	private static final int TERRAIN_MID = 16, TERRAIN_TANGENT = 8;

	/** With -Dvisus.countVertices=true: logs how many vertices took the native path and how many went element by element. */
	public static final boolean COUNT = Boolean.getBoolean("visus.countVertices");
	private static final int COUNT_STEP = 1 << 22;
	private static long nativeVertices, elementVertices, unreadPrimitives;

	private final Vector3f normal = new Vector3f();
	private boolean mid = true, tangent = true, immediate;
	// PM-18: what the text programs of the loaded pack read. "true" while no pack has said so.
	private static boolean textKnown, textMid = true, textTangent = true;
	private long first;
	private int stride;

	/**
	 * V-75: what the programs that draw this buffer read. What none of them reads is not computed and stays zero. Only
	 * for a buffer that is drawn by those programs alone: a mesh that is kept would miss the data later. For text in it they
	 * decide as well, not the pack's other text programs.
	 */
	public void setRead(boolean mid, boolean tangent) {
		immediate = false;
		this.mid = mid;
		this.tangent = tangent;
	}

	/** PM-18: the buffer is drawn in the frame that fills it, outside the shadow pass, so what the pack's text programs read is enough. */
	public void setImmediate() {
		immediate = true;
	}

	/** PM-18: a pipeline was built. Each dimension has one, and a frame can use several, so what any of them reads counts. */
	public static void addTextReads(boolean mid, boolean tangent) {
		textMid = mid || textKnown && textMid;
		textTangent = tangent || textKnown && textTangent;
		textKnown = true;
	}

	/** PM-18: the pipelines are gone. */
	public static void forgetTextReads() {
		textKnown = false;
		textMid = textTangent = true;
	}

	/** Whether the texture middle is needed in this buffer. @param text the vertices have the text (glyph) format */
	public boolean readsMid(boolean text) {
		return mid && !(text && immediate && !textMid) || FrameProbe.SWITCH && !FrameProbe.Feature.LEAN.on;
	}

	/** Whether the tangent is needed in this buffer. @param text the vertices have the text (glyph) format */
	public boolean readsTangent(boolean text) {
		return tangent && !(text && immediate && !textTangent) || FrameProbe.SWITCH && !FrameProbe.Feature.LEAN.on;
	}

	/** Render thread and chunk builders both come here, so the numbers are approximate. */
	public static void count(boolean isNative) {
		if (isNative) nativeVertices++;
		else elementVertices++;
		long total = nativeVertices + elementVertices;
		if (total % COUNT_STEP == 0) {
			Iris.logger.info("Extended vertices: {} native, {} by element; {} primitives without a tangent", nativeVertices, elementVertices, unreadPrimitives);
		}
	}

	/** Primitives a serializer wrote without a tangent. */
	public static void countUnread(int primitives) {
		unreadPrimitives += primitives;
	}

	/** @param tail address right after the vertex's vanilla part */
	public static void entityTail(long tail, short entity, short blockEntity, short item) {
		MemoryUtil.memPutShort(tail, entity);
		MemoryUtil.memPutShort(tail + 2, blockEntity);
		MemoryUtil.memPutShort(tail + 4, item);
		MemoryUtil.memPutLong(tail + 6, 0L);
		MemoryUtil.memPutInt(tail + 14, 0);
	}

	/** @param tail address right after the vertex's vanilla part */
	public static void terrainTail(long tail, short block, short renderType, int midBlock) {
		MemoryUtil.memPutShort(tail, block);
		MemoryUtil.memPutShort(tail + 2, renderType);
		MemoryUtil.memPutLong(tail + 4, 0L);
		MemoryUtil.memPutInt(tail + 12, 0);
		MemoryUtil.memPutInt(tail + 16, midBlock);
	}

	/**
	 * Fills in what needs the whole primitive. What nobody reads is left as {@link #entityTail} wrote it: zero.
	 *
	 * @param end     address right after the last vertex of the primitive
	 * @param amount  3 or 4 vertices; triangles keep their own normals (smooth shading)
	 * @param text    the glyph format
	 */
	public void fill(long end, int stride, int amount, boolean terrain, boolean text) {
		boolean mid = readsMid(text), tangent = readsTangent(text);
		this.first = end - (long) stride * amount;
		this.stride = stride;
		if (COUNT && !tangent) unreadPrimitives++;
		int midOffset = terrain ? TERRAIN_MID : ENTITY_MID;
		int tangentOffset = terrain ? TERRAIN_TANGENT : ENTITY_TANGENT;

		if (mid) {
			float midU = 0;
			float midV = 0;
			for (int i = 0; i < amount; i++) {
				midU += u(i);
				midV += v(i);
			}
			midU /= amount;
			midV /= amount;
			for (long p = end; p > first; p -= stride) {
				MemoryUtil.memPutFloat(p - midOffset, midU);
				MemoryUtil.memPutFloat(p - midOffset + 4, midV);
			}
		}

		if (amount == 3) {
			if (tangent) {
				for (long p = end; p > first; p -= stride) {
					int n = MemoryUtil.memGetInt(p - NORMAL);
					MemoryUtil.memPutInt(p - tangentOffset,
						NormalHelper.computeTangentSmooth(NormI8.unpackX(n), NormI8.unpackY(n), NormI8.unpackZ(n), this));
				}
			}
			return;
		}

		NormalHelper.computeFaceNormal(normal, first, stride);
		int packedNormal = NormI8.pack(normal.x, normal.y, normal.z, 0.0f);
		int packedTangent = tangent ? NormalHelper.computeTangent(normal.x, normal.y, normal.z, first, stride) : 0;
		for (long p = end; p > first; p -= stride) {
			MemoryUtil.memPutInt(p - NORMAL, packedNormal);
			if (tangent) {
				MemoryUtil.memPutInt(p - tangentOffset, packedTangent);
			}
		}
	}

	@Override
	public float x(int index) {
		return MemoryUtil.memGetFloat(first + (long) stride * index);
	}

	@Override
	public float y(int index) {
		return MemoryUtil.memGetFloat(first + (long) stride * index + 4);
	}

	@Override
	public float z(int index) {
		return MemoryUtil.memGetFloat(first + (long) stride * index + 8);
	}

	@Override
	public float u(int index) {
		return MemoryUtil.memGetFloat(first + (long) stride * index + 16);
	}

	@Override
	public float v(int index) {
		return MemoryUtil.memGetFloat(first + (long) stride * index + 20);
	}
}
