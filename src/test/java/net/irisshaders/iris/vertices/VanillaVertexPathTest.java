package net.irisshaders.iris.vertices;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/**
 * V-74 uses vanilla's one-call vertex code for the extended formats, which start with the vanilla elements (checked when
 * IrisVertexFormats loads; its elements need a mixin, so not here). That is only right while both vanilla paths agree.
 */
class VanillaVertexPathTest {
	private static byte[] write(VertexFormat format) {
		Random random = new Random(3);
		BufferBuilder builder = new BufferBuilder(4096);
		builder.begin(VertexFormat.Mode.QUADS, format);
		for (int i = 0; i < 64; i++) {
			builder.vertex(random.nextFloat() * 9, random.nextFloat(), -random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat(),
				random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextInt(), random.nextInt(), random.nextFloat() * 2 - 1, random.nextFloat() * 3 - 1.5f, 1);
		}
		BufferBuilder.RenderedBuffer rendered = builder.end();
		ByteBuffer data = rendered.vertexBuffer();
		byte[] out = new byte[data.remaining()];
		data.get(out);
		// Byte 3 of the normal is padding, which neither path writes.
		int size = format.getVertexSize();
		for (int at = size - 1; at < out.length; at += size) out[at] = 0;
		rendered.release();
		return out;
	}

	@Test
	void bothVanillaPathsWriteTheSameBytes() {
		for (VertexFormat format : List.of(DefaultVertexFormat.NEW_ENTITY, DefaultVertexFormat.BLOCK)) {
			// Vanilla compares by identity, so an equal copy goes element by element.
			VertexFormat copy = new VertexFormat(ImmutableMap.copyOf(format.getElementMapping()));
			assertArrayEquals(write(copy), write(format), format.toString());
		}
	}
}
