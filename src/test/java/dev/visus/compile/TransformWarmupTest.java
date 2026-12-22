package dev.visus.compile;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.12.0: glsl-transformer keeps static state, so nothing may transform while the warm-up runs. */
class TransformWarmupTest {
	@BeforeEach
	void fresh() {
		TransformWarmup.resetForTest();
	}

	@AfterEach
	void over() {
		TransformWarmup.await();
	}

	@Test
	void awaitReturnsOnlyWhenTheWarmUpIsDone() throws Exception {
		CountDownLatch running = new CountDownLatch(1), go = new CountDownLatch(1);
		AtomicBoolean done = new AtomicBoolean();
		Thread worker = new Thread(() -> TransformWarmup.run(() -> {
			running.countDown();
			try {
				go.await();
				Thread.sleep(30);
			} catch (InterruptedException e) {
				return;
			}
			TransformWarmup.await(); // its own transform must not wait for itself
			done.set(true);
		}));
		worker.start();
		running.await();
		AtomicBoolean seen = new AtomicBoolean(), interrupted = new AtomicBoolean();
		Thread render = new Thread(() -> {
			TransformWarmup.await();
			seen.set(done.get());
			interrupted.set(Thread.currentThread().isInterrupted());
		});
		render.start();
		render.interrupt();
		render.join(50);
		assertTrue(render.isAlive(), "still waiting");
		go.countDown();
		render.join(TimeUnit.SECONDS.toMillis(10));
		assertTrue(seen.get());
		assertTrue(interrupted.get(), "an interrupt is kept for the caller");
		worker.join(TimeUnit.SECONDS.toMillis(10));
	}

	@Test
	void aTransformBeforeClientSetupDropsTheWarmUp() {
		TransformWarmup.await(); // must not wait for an event that has not come
		AtomicBoolean ran = new AtomicBoolean();
		TransformWarmup.run(() -> ran.set(true));
		assertFalse(ran.get());
	}

	@Test
	void aFailedWarmUpBlocksNothing() {
		TransformWarmup.run(() -> {
			throw new IllegalStateException("expected by this test");
		});
		TransformWarmup.await();
	}
}
