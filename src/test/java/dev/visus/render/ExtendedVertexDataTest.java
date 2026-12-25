package dev.visus.render;

import net.irisshaders.iris.vertices.BufferBuilderPolygonView;
import net.irisshaders.iris.vertices.NormI8;
import net.irisshaders.iris.vertices.NormalHelper;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** V-74: the native writer gives the same bytes as the element writer it replaces (kept below as the reference). */
class ExtendedVertexDataTest {
	private enum Layout {
		ENTITY(56, 36, false), GLYPH(52, 32, false), TERRAIN(52, 32, true);

		final int stride, tail;
		final boolean terrain;

		Layout(int stride, int tail, boolean terrain) {
			this.stride = stride;
			this.tail = tail;
			this.terrain = terrain;
		}
	}

	private static ByteBuffer buffer(int size) {
		return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
	}

	/** Random vanilla parts; every fourth primitive has equal UVs and every fifth is a single point. */
	private static ByteBuffer primitives(Layout layout, int amount, int count, long seed) {
		Random random = new Random(seed);
		ByteBuffer out = buffer(layout.stride * amount * count);
		for (int p = 0; p < count; p++) {
			for (int v = 0; v < amount; v++) {
				int at = layout.stride * (p * amount + v);
				for (int i = 0; i < layout.stride; i++) out.put(at + i, (byte) random.nextInt());
				for (int i = 0; i < 12; i += 4) out.putFloat(at + i, p % 5 == 0 ? 1.5f : random.nextFloat() * 40 - 20);
				out.putFloat(at + 16, p % 4 == 0 ? 0.25f : random.nextFloat());
				out.putFloat(at + 20, p % 4 == 0 ? 0.25f : random.nextFloat());
			}
		}
		return out;
	}

	/** MixinBufferBuilder.fillExtendedData before V-74. */
	private static void reference(ByteBuffer buffer, int end, int stride, int amount, boolean terrain) {
		BufferBuilderPolygonView polygon = new BufferBuilderPolygonView();
		Vector3f normal = new Vector3f();
		polygon.setup(buffer, end, stride, amount);
		float midU = 0;
		float midV = 0;
		for (int vertex = 0; vertex < amount; vertex++) {
			midU += polygon.u(vertex);
			midV += polygon.v(vertex);
		}
		midU /= amount;
		midV /= amount;
		int midUOffset = terrain ? 16 : 14;
		int midVOffset = terrain ? 12 : 10;
		int tangentOffset = terrain ? 8 : 6;
		if (amount != 3) NormalHelper.computeFaceNormal(normal, polygon);
		int packedNormal = NormI8.pack(normal.x, normal.y, normal.z, 0.0f);
		int tangent = amount == 3 ? 0 : NormalHelper.computeTangent(normal.x, normal.y, normal.z, polygon);
		for (int vertex = 0; vertex < amount; vertex++) {
			int at = end - stride * vertex;
			if (amount == 3) {
				int n = buffer.getInt(at - 24);
				tangent = NormalHelper.computeTangentSmooth(NormI8.unpackX(n), NormI8.unpackY(n), NormI8.unpackZ(n), polygon);
			} else {
				buffer.putInt(at - 24, packedNormal);
			}
			buffer.putFloat(at - midUOffset, midU);
			buffer.putFloat(at - midVOffset, midV);
			buffer.putInt(at - tangentOffset, tangent);
		}
	}

	private static byte[] bytes(ByteBuffer b) {
		byte[] out = new byte[b.capacity()];
		for (int i = 0; i < out.length; i++) out[i] = b.get(i);
		return out;
	}

	@Test
	void fillMatchesTheElementWriter() {
		for (Layout layout : Layout.values()) {
			for (int amount = 3; amount <= 4; amount++) {
				ByteBuffer expected = primitives(layout, amount, 400, 7);
				ByteBuffer actual = primitives(layout, amount, 400, 7);
				ExtendedVertexData data = new ExtendedVertexData();
				for (int end = layout.stride * amount; end <= expected.capacity(); end += layout.stride * amount) {
					reference(expected, end, layout.stride, amount, layout.terrain);
					data.fill(MemoryUtil.memAddress(actual, 0) + end, layout.stride, amount, layout.terrain, false);
				}
				assertArrayEquals(bytes(expected), bytes(actual), layout + " x" + amount);
			}
		}
	}

	@Test
	void unreadDataIsLeftAloneAndNormalsStay() {
		ByteBuffer full = primitives(Layout.ENTITY, 4, 1, 9);
		ByteBuffer lean = primitives(Layout.ENTITY, 4, 1, 9);
		ByteBuffer before = primitives(Layout.ENTITY, 4, 1, 9);
		int end = full.capacity();
		new ExtendedVertexData().fill(MemoryUtil.memAddress(full, 0) + end, 56, 4, false, false);
		ExtendedVertexData shadow = new ExtendedVertexData();
		shadow.setRead(false, false);
		shadow.fill(MemoryUtil.memAddress(lean, 0) + end, 56, 4, false, false);
		for (int v = 0; v < 4; v++) {
			assertEquals(full.getInt(v * 56 + 32), lean.getInt(v * 56 + 32), "normal");
			assertEquals(before.getLong(v * 56 + 42), lean.getLong(v * 56 + 42), "texture middle");
			assertEquals(before.getInt(v * 56 + 50), lean.getInt(v * 56 + 50), "tangent");
		}
	}

	/** PM-18: text follows the pack's text programs, but only in a buffer that is drawn in the same frame. */
	@Test
	void textFollowsThePackInImmediateBuffersOnly() {
		ExtendedVertexData kept = new ExtendedVertexData(), immediate = new ExtendedVertexData();
		immediate.setImmediate();
		try {
			assertTrue(immediate.readsTangent(true) && immediate.readsMid(true), "no pack has said anything");
			ExtendedVertexData.addTextReads(false, false);
			assertFalse(immediate.readsTangent(true) || immediate.readsMid(true));
			assertTrue(immediate.readsTangent(false) && immediate.readsMid(false), "entities are not text");
			assertTrue(kept.readsTangent(true) && kept.readsMid(true), "a kept mesh may meet another pack");
			ExtendedVertexData.addTextReads(false, true);
			ExtendedVertexData.addTextReads(false, false);
			assertTrue(immediate.readsTangent(true), "one dimension's pipeline reads it");
			assertFalse(immediate.readsMid(true));
			immediate.setRead(true, false);
			assertFalse(immediate.readsTangent(true), "the shadow pass has its own programs");
			assertTrue(immediate.readsMid(true), "and they decide alone, also when the other text programs read nothing");
			ExtendedVertexData.forgetTextReads();
			ExtendedVertexData.addTextReads(false, false);
			assertFalse(ExtendedVertexDataTest.fresh().readsTangent(true), "the next pack starts over");
		} finally {
			ExtendedVertexData.forgetTextReads();
		}
	}

	private static ExtendedVertexData fresh() {
		ExtendedVertexData data = new ExtendedVertexData();
		data.setImmediate();
		return data;
	}

	@Test
	void eachAttributeIsSkippedOnItsOwn() {
		ByteBuffer full = primitives(Layout.ENTITY, 4, 1, 9);
		ByteBuffer before = primitives(Layout.ENTITY, 4, 1, 9);
		int end = full.capacity();
		new ExtendedVertexData().fill(MemoryUtil.memAddress(full, 0) + end, 56, 4, false, false);
		for (int skip = 0; skip < 2; skip++) {
			ByteBuffer one = primitives(Layout.ENTITY, 4, 1, 9);
			ExtendedVertexData data = new ExtendedVertexData();
			data.setRead(skip != 0, skip != 1);
			data.fill(MemoryUtil.memAddress(one, 0) + end, 56, 4, false, false);
			assertEquals((skip == 0 ? before : full).getLong(42), one.getLong(42), "texture middle");
			assertEquals((skip == 1 ? before : full).getInt(50), one.getInt(50), "tangent");
		}
	}

	@Test
	void tailsUseTheElementOffsets() {
		ByteBuffer b = buffer(64);
		for (int i = 0; i < 64; i++) b.put(i, (byte) 0x55);
		ExtendedVertexData.entityTail(MemoryUtil.memAddress(b, 36), (short) 1, (short) -2, (short) 3);
		assertEquals(1, b.getShort(36));
		assertEquals(-2, b.getShort(38));
		assertEquals(3, b.getShort(40));
		assertEquals(0L, b.getLong(42));
		assertEquals(0, b.getInt(50));
		assertEquals(0x5555, b.getShort(54), "padding");
		assertEquals(56, 36 + ExtendedVertexData.ENTITY_TAIL);

		ExtendedVertexData.terrainTail(MemoryUtil.memAddress(b, 32), (short) -1, (short) 4, 0x00030201);
		assertEquals(-1, b.getShort(32));
		assertEquals(4, b.getShort(34));
		assertEquals(0L, b.getLong(36));
		assertEquals(0, b.getInt(44));
		assertEquals(0x00030201, b.getInt(48));
		assertEquals(52, 32 + ExtendedVertexData.TERRAIN_TAIL);
	}
}
