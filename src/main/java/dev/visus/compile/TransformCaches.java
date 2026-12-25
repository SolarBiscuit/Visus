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
	private static final AtomicInteger MEMORY_HITS = new AtomicInteger();
	private static final AtomicInteger SELF_CHECK_MS = new AtomicInteger();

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

	/**
	 * A hash of the Visus jar, so a rebuild without a version bump does not reuse old output. Visus 0.12.0: its content,
	 * not its size and time; a launcher that downloads or copies the same jar again no longer empties the cache.
	 */
	private static String jarStamp() {
		// Visus 0.9.4: the mod file's own path first. Under FML the code source is a union: URI whose path is the
		// jar's root folder, so its size and time did not change with a rebuild.
		try {
			Path file = net.minecraftforge.fml.ModList.get().getModFileById(Visus.MODID).getFile().getFilePath();
			if (Files.isRegularFile(file)) {
				return contentHash(file);
			}
		} catch (Exception | LinkageError ignored) {
			// not under FML (tests, tools): the code source below
		}
		try {
			Path jar = Path.of(TransformCaches.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			return Files.isRegularFile(jar) ? contentHash(jar)
				: Files.size(jar) + "@" + Files.getLastModifiedTime(jar).toMillis();
		} catch (Exception | LinkageError e) {
			return "no-jar-stamp";
		}
	}

	/** SHA-256 of a file; about 15 ms for the 3 MB jar, once per session. */
	static String contentHash(Path file) throws java.io.IOException {
		try (java.io.InputStream in = Files.newInputStream(file)) {
			java.security.MessageDigest sha = java.security.MessageDigest.getInstance("SHA-256");
			byte[] block = new byte[1 << 16];
			for (int n; (n = in.read(block)) > 0; ) sha.update(block, 0, n);
			return java.util.HexFormat.of().formatHex(sha.digest());
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required of every JDK", e);
		}
	}

	/** The once-per-session self-check; the first transform of a session also loads the transformer's classes. */
	public static void selfCheckTook(long nanos) {
		SELF_CHECK_MS.set((int) (nanos / 1_000_000));
	}

	/** A program found in TransformPatcher's in-memory cache. */
	public static void countMemoryHit() {
		MEMORY_HITS.incrementAndGet();
	}

	public static void countHit() {
		HITS.incrementAndGet();
	}

	public static void countTransform() {
		TRANSFORMS.incrementAndGet();
	}

	/** The counts of the last pipeline build; {@code builds} is how many there were this session. */
	public record Load(int builds, int fromDisk, int transformed, int inMemory) {
	}

	private static volatile Load lastLoad = new Load(0, 0, 0, 0);

	public static Load lastLoad() {
		return lastLoad;
	}

	/** Logs and resets this load's counts; called at the end of a shader reload. */
	public static void logLoad() {
		if (dev.visus.glsl.rewrite.RewriterShadow.ON) dev.visus.glsl.rewrite.RewriterShadow.logLoad();
		int hits = HITS.getAndSet(0);
		int transforms = TRANSFORMS.getAndSet(0);
		int memory = MEMORY_HITS.getAndSet(0);
		int selfCheck = SELF_CHECK_MS.getAndSet(0);
		lastLoad = new Load(lastLoad.builds + 1, hits, transforms, memory);
		if (hits + transforms + memory == 0) return;
		Visus.LOGGER.info("[cache] Shader load: {} programs from the disk cache, {} transformed, {} already in memory{}", hits, transforms, memory,
			selfCheck > 0 ? "; self-check " + selfCheck + " ms" : "");
	}
}
