package dev.visus.compile;

import dev.visus.Visus;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.config.IrisConfig;

/**
 * Visus 0.12.0: runs one small transform while the game starts. The first transform of a session loads and initializes the
 * GLSL parser, about 160 ms in a bare JVM and more in a modded game, and a warm load paid it too, for the disk cache's
 * self-check.
 * <p>
 * It runs in {@code FMLClientSetupEvent}, on one of FML's own workers beside the other mods' setup, and loading goes on only
 * after it. Not on a thread of its own from the mod constructor: that loads hundreds of classes while every mod is being
 * constructed.
 * <p>
 * glsl-transformer keeps static state, so only one thread may use it: every user calls {@link #await} first. If one comes
 * before the event, the warm-up is dropped.
 */
public final class TransformWarmup {
	private static final Object LOCK = new Object();
	private static volatile boolean over;
	private static Thread runner;

	private TransformWarmup() {
	}

	/** In client setup. Does nothing when no pack is going to be loaded. */
	public static void run() {
		IrisConfig config = Iris.getIrisConfig();
		if (config != null && config.areShadersEnabled() && config.getShaderPackName().isPresent()) {
			run(net.irisshaders.iris.pipeline.transform.TransformPatcher::visus$warmUp);
		}
	}

	static void run(Runnable work) {
		synchronized (LOCK) {
			if (over || runner != null) {
				return;
			}
			runner = Thread.currentThread();
		}
		try {
			work.run();
		} catch (Throwable t) {
			// The first real transform then does the loading, as before.
			Visus.LOGGER.warn("[compile] The transform warm-up failed: {}", t.toString());
		} finally {
			synchronized (LOCK) {
				runner = null;
				over = true;
				LOCK.notifyAll();
			}
		}
	}

	/** Returns once no warm-up is running and none can start. */
	public static void await() {
		if (over) {
			return;
		}
		boolean interrupted = false;
		synchronized (LOCK) {
			if (runner == Thread.currentThread()) {
				return;
			}
			while (runner != null) {
				try {
					LOCK.wait();
				} catch (InterruptedException e) {
					interrupted = true;
				}
			}
			over = true;
		}
		if (interrupted) {
			Thread.currentThread().interrupt();
		}
	}

	static void resetForTest() {
		over = false;
	}
}
