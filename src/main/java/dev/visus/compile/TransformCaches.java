package dev.visus.compile;

import dev.visus.Visus;
import dev.visus.config.VisusConfig;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/** The transform disk cache of this session, created on first use when {@code cache.transformDisk} is on. */
public final class TransformCaches {
	/** 512 MB, as the Fast load capsule sets; the oldest files go first. */
	public static final long MAX_BYTES = 512L << 20;

	private static volatile boolean resolved;
	private static volatile TransformDiskCache disk;
	private static final AtomicInteger HITS = new AtomicInteger();
	private static final AtomicInteger TRANSFORMS = new AtomicInteger();

	private TransformCaches() {
	}

	/** The disk cache, or null when it is turned off or could not be set up. */
	public static TransformDiskCache disk() {
		if (!resolved) resolve();
		return disk;
	}

	private static synchronized void resolve() {
		if (resolved) return;
		try {
			if (VisusConfig.get().transformDiskCache) {
				disk = new TransformDiskCache(directory(), buildId(), MAX_BYTES);
			}
		} catch (RuntimeException e) {
			Visus.LOGGER.warn("[cache] The transform disk cache is off: {}", e.toString());
		}
		resolved = true;
	}

	public static Path directory() {
		return FMLPaths.GAMEDIR.get().resolve("cache").resolve("visus").resolve("t1");
	}

	/** What the cached output depends on besides its key: the Visus build and the transformer library. */
	static String buildId() {
		String visus = ModList.get().getModContainerById(Visus.MODID).map(c -> c.getModInfo().getVersion().toString()).orElse("?");
		return "visus " + visus + "; glsl-transformer 2.0.0-pre13; " + jarStamp();
	}

	/** The size and time of the Visus jar, so a rebuild without a version bump does not reuse old output. */
	private static String jarStamp() {
		// Visus 0.9.4: the mod file's own path first. Under FML the code source is a union: URI whose path is the
		// jar's root folder, so its size and time did not change with a rebuild.
		try {
			Path file = net.minecraftforge.fml.ModList.get().getModFileById(Visus.MODID).getFile().getFilePath();
			if (Files.isRegularFile(file)) {
				return Files.size(file) + "@" + Files.getLastModifiedTime(file).toMillis();
			}
		} catch (Exception | LinkageError ignored) {
			// not under FML (tests, tools): the code source below
		}
		try {
			Path jar = Path.of(TransformCaches.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			return Files.size(jar) + "@" + Files.getLastModifiedTime(jar).toMillis();
		} catch (Exception | LinkageError e) {
			return "no-jar-stamp";
		}
	}

	public static void countHit() {
		HITS.incrementAndGet();
	}

	public static void countTransform() {
		TRANSFORMS.incrementAndGet();
	}

	/** Logs and resets this load's counts; called at the end of a shader reload. */
	public static void logLoad() {
		int hits = HITS.getAndSet(0);
		int transforms = TRANSFORMS.getAndSet(0);
		if (hits + transforms == 0) return;
		Visus.LOGGER.info("[cache] Shader load: {} programs from the disk cache, {} transformed", hits, transforms);
	}
}
