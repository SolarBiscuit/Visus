package dev.visus.render;

import com.sun.management.ThreadMXBean;
import dev.visus.api.impl.DhLodAdapter;
import dev.visus.api.lod.FloatArraySource;
import dev.visus.api.lod.UniformSink;
import dev.visus.gl.BindTracker;
import net.irisshaders.iris.shadows.ShadowMatrices;
import net.irisshaders.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL30C;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Counts the bytes the per-frame code allocates, exactly and without a game. A recording in the game samples: one sample is
 * about 0.07 MB/s, so it cannot hold the limit of 0.10 MB/s (A§5 L9).
 *
 * <p>A site belongs under {@link #reusedObjectsAllocateNothing()}. What has to allocate gets a limit, which is the most any of
 * JDK 17, 21 and 25 gives (ZGC has wider references). All of it
 * also holds with {@code -Xint}, so nothing here depends on what the compiler removes.</p>
 */
class HotPathAllocationTest {
	private static final int CALLS = 1_000;
	private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
	/** Results go here, so that the compiler cannot drop the work. */
	private static Object sink;

	/** Bytes per call: the lowest of many rounds, since class loading and the profiler only ever add. */
	private static long bytesPerCall(Runnable site) {
		long thread = Thread.currentThread().getId();
		long best = Long.MAX_VALUE;
		for (int round = 0; round < 30; round++) {
			long before = THREADS.getThreadAllocatedBytes(thread);
			for (int i = 0; i < CALLS; i++) {
				site.run();
			}
			best = Math.min(best, THREADS.getThreadAllocatedBytes(thread) - before);
		}
		return best / CALLS;
	}

	@Test
	void theCounterSeesAnAllocation() {
		assertTrue(THREADS.isThreadAllocatedMemoryEnabled());
		assertTrue(bytesPerCall(() -> sink = new long[8]) >= 64);
	}

	@Test
	void reusedObjectsAllocateNothing() {
		String[] keys = {"a", "b", "c", "d", "e"};

		HashOrderGrouper<String, String> grouper = new HashOrderGrouper<>();
		List<String> out = new ArrayList<>(64);
		assertEquals(0, bytesPerCall(() -> {
			for (int i = 0; i < 40; i++) {
				grouper.add(keys[i % 5], keys[i % 3]);
			}
			out.clear();
			grouper.drainInto(out);
		}), "HashOrderGrouper");

		ToIntFunction<String> rank = s -> s.charAt(0);
		List<String> pending = new ArrayList<>(64);
		List<String> fresh = List.of("b", "a", "e");
		assertEquals(0, bytesPerCall(() -> {
			pending.clear();
			pending.add("c");
			PendingOrder.merge(pending, fresh, rank);
		}), "PendingOrder.merge with waiting geometry");
		List<String> manyFresh = new ArrayList<>(List.of("a", "b", "c", "d", "e", "f", "g", "h"));
		assertEquals(0, bytesPerCall(() -> {
			pending.clear();
			PendingOrder.merge(pending, manyFresh, rank);
		}), "PendingOrder.merge with nothing waiting");

		PooledLists<String, String> lists = new PooledLists<>();
		assertEquals(0, bytesPerCall(() -> {
			for (int i = 0; i < 40; i++) {
				lists.add(keys[i % 5], keys[i % 3]);
			}
			lists.clear();
		}), "PooledLists");

		Matrix4f matrix = new Matrix4f();
		assertEquals(0, bytesPerCall(() -> sink = ShadowMatrices.createOrthoMatrix(110, 0.05f, 256, matrix)), "createOrthoMatrix into a target");

		assertEquals(0, bytesPerCall(() -> {
			RenderIdStack.ENTITY.push(3, 4);
			RenderIdStack.ENTITY.pop();
			BindTracker.onBindFramebuffer(GL30C.GL_FRAMEBUFFER, 0);
			BindTracker.onUseProgram(0);
		}), "RenderIdStack, BindTracker");

		Map<String, FloatArraySource> dh = new HashMap<>();
		new DhLodAdapter(new DhSource()).uniforms((UniformSink) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{UniformSink.class}, (self, method, args) -> {
			if (method.getName().equals("mat4")) dh.put((String) args[0], (FloatArraySource) args[2]);
			return null;
		}));
		assertEquals(3, dh.size());
		float[] dhOut = new float[16];
		for (Map.Entry<String, FloatArraySource> matrix4 : dh.entrySet()) {
			FloatArraySource value = matrix4.getValue();
			assertEquals(0, bytesPerCall(() -> value.write(dhOut)), matrix4.getKey());
		}
	}

	/** Distant Horizons whose near plane moves, so that every call computes the matrix and its inverse. */
	private static final class DhSource implements DhLodAdapter.Source {
		private float near = 1;

		@Override
		public boolean installed() {
			return true;
		}

		@Override
		public boolean rendering() {
			return true;
		}

		@Override
		public float nearPlane() {
			return near;
		}

		@Override
		public float farPlane() {
			return 4096;
		}

		@Override
		public int renderDistance() {
			return 256;
		}

		@Override
		public void projection(Matrix4f dst) {
			near = near == 1 ? 2 : 1;
			dst.setPerspective(1.2f, 1.78f, near, 4096);
		}

		@Override
		public int depthTexture() {
			return 0;
		}

		@Override
		public int depthTextureNoTranslucent() {
			return 0;
		}
	}

	/** The frustum is a new object each frame, because Sodium may keep it: only itself, its planes and their array. */
	@Test
	void theShadowFrustumAllocatesOnlyWhatItKeeps() {
		Matrix4f view = new Matrix4f().rotateX(0.4f).rotateY(0.7f);
		Matrix4f projection = new Matrix4f().perspective(1.2f, 1.78f, 0.05f, 512);
		Vector3f light = new Vector3f(0.3f, 0.9f, 0.1f).normalize();
		limit("AdvancedShadowCullingFrustum", 1000, () -> sink = new AdvancedShadowCullingFrustum(view, projection, light, null));
	}

	private static void limit(String site, long limit, Runnable code) {
		long bytes = bytesPerCall(code);
		System.out.println("[alloc] " + site + ": " + bytes + " bytes per call, limit " + limit);
		assertTrue(bytes <= limit, site + ": " + bytes + " bytes per call, limit " + limit);
	}
}
