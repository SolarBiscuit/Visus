package net.irisshaders.iris.vertices;

import net.irisshaders.iris.vertices.views.QuadView;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The versions for quads in native memory give the same bits as those for a {@link QuadView}. */
class NormalHelperMemoryTest {
	private static final int[] STRIDES = {36, 52, 54}, OFFSETS = {0, 4, 8, 16, 20};

	private record View(long first, int stride) implements QuadView {
		private float at(int vertex, int offset) {
			return MemoryUtil.memGetFloat(first + (long) stride * vertex + offset);
		}

		@Override
		public float x(int index) {
			return at(index, 0);
		}

		@Override
		public float y(int index) {
			return at(index, 4);
		}

		@Override
		public float z(int index) {
			return at(index, 8);
		}

		@Override
		public float u(int index) {
			return at(index, 16);
		}

		@Override
		public float v(int index) {
			return at(index, 20);
		}
	}

	@Test
	void sameBitsAsThroughAView() {
		Random random = new Random(156);
		Vector3f a = new Vector3f(), b = new Vector3f();
		long quad = MemoryUtil.nmemAlloc(4 * 54);
		try {
			for (int run = 0; run < 20_000; run++) {
				int stride = STRIDES[run % 3];
				for (int v = 0; v < 4; v++) {
					for (int offset : OFFSETS) {
						// Every fourth quad is likely to have no area, in space or on the texture.
						float value = run % 4 == 0 ? random.nextInt(2) : (float) random.nextGaussian();
						MemoryUtil.memPutFloat(quad + (long) stride * v + offset, value);
					}
				}
				View view = new View(quad, stride);
				NormalHelper.computeFaceNormal(a, view);
				NormalHelper.computeFaceNormal(b, quad, stride);
				assertEquals(a, b);
				assertEquals(NormalHelper.computeTangent(a.x, a.y, a.z, view), NormalHelper.computeTangent(a.x, a.y, a.z, quad, stride));
			}
		} finally {
			MemoryUtil.nmemFree(quad);
		}
	}
}
