package dev.visus.render;

import com.sun.management.ThreadMXBean;
import dev.visus.gl.BindTracker;
import net.irisshaders.iris.shadows.ShadowMatrices;
import net.irisshaders.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL30C;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Counts the bytes the per-frame code allocates, exactly and without a game. A recording in the game samples: one sample is
 * about 0.07 MB/s, so it cannot hold the limit of 0.10 MB/s (A§5 L9).
 *
 * <p>A site belongs under {@link #reusedObjectsAllocateNothing()}. The sites of PM-19 are listed with a limit until 0.15.4
 * removes them; then they move up. Their limits are the most any of JDK 17, 21 and 25 gives (ZGC has wider references). All of it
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

		Matrix4f matrix = new Matrix4f();
		assertEquals(0, bytesPerCall(() -> sink = ShadowMatrices.createOrthoMatrix(110, 0.05f, 256, matrix)), "createOrthoMatrix into a target");

		assertEquals(0, bytesPerCall(() -> {
			RenderIdStack.ENTITY.push(3, 4);
			RenderIdStack.ENTITY.pop();
			BindTracker.onBindFramebuffer(GL30C.GL_FRAMEBUFFER, 0);
			BindTracker.onUseProgram(0);
		}), "RenderIdStack, BindTracker");
	}

	/** PM-19: these allocate today. A higher number is a regression, a lower one a reason to lower the limit. */
	@Test
	void knownSitesDoNotGrow() {
		List<String> pending = new ArrayList<>(64);
		List<String> fresh = new ArrayList<>(List.of("a", "b", "c", "d", "e", "f", "g", "h"));
		limit("PendingOrder.merge with nothing waiting (addAll copies the list)", 80, () -> {
			pending.clear();
			PendingOrder.merge(pending, fresh, String::length);
		});

		PooledLists<String, String> lists = new PooledLists<>();
		limit("PooledLists.clear (one iterator, until the code is compiled)", 56, () -> {
			for (int i = 0; i < 40; i++) {
				lists.add(fresh.get(i % 5), fresh.get(i % 3));
			}
			lists.clear();
		});

		limit("ShadowMatrices.createOrthoMatrix", 80, () -> sink = ShadowMatrices.createOrthoMatrix(110, 0.05f, 256));

		Matrix4f view = new Matrix4f().rotateX(0.4f).rotateY(0.7f);
		Matrix4f projection = new Matrix4f().perspective(1.2f, 1.78f, 0.05f, 512);
		Vector3f light = new Vector3f(0.3f, 0.9f, 0.1f).normalize();
		limit("AdvancedShadowCullingFrustum", 2000, () -> sink = new AdvancedShadowCullingFrustum(view, projection, light, null));
	}

	private static void limit(String site, long limit, Runnable code) {
		long bytes = bytesPerCall(code);
		System.out.println("[alloc] " + site + ": " + bytes + " bytes per call, limit " + limit);
		assertTrue(bytes <= limit, site + ": " + bytes + " bytes per call, limit " + limit);
	}
}
