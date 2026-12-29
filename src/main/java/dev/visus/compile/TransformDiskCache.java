package dev.visus.compile;

import dev.visus.Visus;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.parameter.GeometryInfoParameters;
import net.irisshaders.iris.pipeline.transform.parameter.Parameters;
import net.irisshaders.iris.pipeline.transform.parameter.SodiumParameters;
import net.irisshaders.iris.pipeline.transform.parameter.VanillaParameters;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Tier 1 of the Fast load capsule: transformed GLSL kept on disk between game sessions, so the first shader apply after
 * a launch skips glsl-transformer for every program it has seen before.
 *
 * <p><b>Key.</b> SHA-256 over the cache format, the build ({@code buildId}: Visus and glsl-transformer versions), the
 * parameters in canonical form ({@link #parametersKey}) and every stage's source, each length-prefixed. The in-memory
 * cache in {@code TransformPatcher} still answers first. What the bridge API adds to terrain programs is part of their
 * parameters, as a hash that does not depend on the order mods registered in.
 *
 * <p><b>Files.</b> {@code <dir>/<2 hex>/<64 hex>.t1}: magic, format, CRC32 of the payload, then the payload Deflate
 * compressed (JDK only). Writes go to a temporary file in the same folder and are moved into place atomically, or
 * with a plain replace where the file system cannot (some SMB and Windows setups); a reader never sees half a file.
 * A file that fails any check is deleted and treated as a miss. Reads refresh the file time once a day, which drives
 * the LRU pruning to {@code maxBytes}. Writes and pruning run on one daemon thread, off the render thread.
 *
 * <p><b>Self-check.</b> The first hit of a session is also transformed and compared; on a difference the cache is
 * cleared and turned off for the session, so a key that misses an input cannot keep serving wrong shaders.
 */
public final class TransformDiskCache {
	private static final int MAGIC = 0x56543101; // "VT1\1"
	private static final int FORMAT = 1;
	/** No real entry comes near this (the largest is under 1 MB); a bigger file is damaged and is not read. */
	static final long MAX_FILE_BYTES = 16L << 20;
	/** The file time only orders the pruning, so a day is exact enough. */
	static final long TOUCH_AFTER_MS = 24 * 3_600_000L;

	private final Path dir;
	private final String buildId;
	private final long maxBytes;
	private final ExecutorService io;
	private volatile boolean enabled = true;
	private final java.util.concurrent.atomic.AtomicBoolean selfCheckPending = new java.util.concurrent.atomic.AtomicBoolean(true);
	// Cache thread only: bytes written since the last prune, starting high so the first write of a session prunes.
	private long unpruned = Long.MAX_VALUE;

	public TransformDiskCache(Path dir, String buildId, long maxBytes) {
		this.dir = dir;
		this.buildId = buildId;
		this.maxBytes = maxBytes;
		this.io = Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, "Visus transform cache");
			t.setDaemon(true);
			t.setPriority(Thread.MIN_PRIORITY);
			return t;
		});
	}

	public boolean enabled() {
		return enabled;
	}

	/** True once per session: the caller transforms the hit too and reports the comparison to {@link #selfChecked}. */
	public boolean takeSelfCheck() {
		// Visus 0.9.4: one atomic step, so exactly one caller gets it whatever thread asks.
		return selfCheckPending.get() && selfCheckPending.compareAndSet(true, false);
	}

	/** Reports the self-check; a difference clears the cache and turns it off for the session. */
	public void selfChecked(String program, boolean identical) {
		if (identical) return;
		enabled = false;
		Visus.LOGGER.error("[cache] A disk-cached transform of {} differs from a fresh one; the transform disk cache is "
			+ "cleared and off until the next launch", program);
		io.execute(this::clearNow);
	}

	// ---- keys -------------------------------------------------------------------------------------------------------

	/**
	 * The parameters in a canonical form: every field the transform reads, in a fixed order, with no identity hashes.
	 * {@code ParametersKeyTest} fails when a parameters class gains a field this method does not write.
	 */
	public static String parametersKey(Parameters p) {
		StringBuilder sb = new StringBuilder(256);
		sb.append(p.getClass().getSimpleName()).append('|').append(p.patch)
			.append("|debug=").append(p.visus$debugOptions())
			.append("|stage=").append(p.getTextureStage()).append("|alpha=").append(p.getAlphaTest())
			.append(p.getAlphaTest() == net.irisshaders.iris.gl.blending.AlphaTests.VERTEX_ALPHA ? "|vertexAlpha" : "");
		if (p instanceof GeometryInfoParameters g) {
			sb.append("|geom=").append(g.hasGeometry).append("|tess=").append(g.hasTesselation);
		}
		if (p instanceof VanillaParameters v) {
			sb.append("|inputs=").append(inputs(v.inputs)).append("|chunkOffset=").append(v.hasChunkOffset)
				.append("|lines=").append(v.isLines());
		}
		if (p instanceof SodiumParameters s) {
			sb.append("|inputs=").append(inputs(s.inputs)).append("|salpha=").append(s.alpha)
				.append("|ao=").append(s.visus$separateAo()).append("|bridge=").append(s.visus$bridgeGlsl());
		}
		List<String> textures = new ArrayList<>();
		p.getTextureMap().forEach((k, v) -> textures.add(k.first() + "/" + k.second() + "/" + k.third() + "=" + v));
		textures.sort(Comparator.naturalOrder());
		sb.append("|textures=").append(textures);
		return sb.toString();
	}

	private static String inputs(ShaderAttributeInputs i) {
		if (i == null) return "null";
		return "" + bit(i.hasColor()) + bit(i.hasTex()) + bit(i.hasOverlay()) + bit(i.hasLight()) + bit(i.hasNormal())
			+ bit(i.isNewLines()) + bit(i.isGlint()) + bit(i.isText());
	}

	private static char bit(boolean b) {
		return b ? '1' : '0';
	}

	/** The file key: hex SHA-256 over the format, build, parameters and sources. */
	public String key(String parametersKey, Map<PatchShaderType, String> inputs) {
		MessageDigest sha;
		try {
			sha = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required of every JDK", e);
		}
		update(sha, "visus-t1/" + FORMAT);
		update(sha, buildId);
		update(sha, parametersKey);
		for (PatchShaderType type : PatchShaderType.values()) {
			String source = inputs.get(type);
			update(sha, type.name());
			update(sha, source == null ? "\0null" : source);
		}
		return HexFormat.of().formatHex(sha.digest());
	}

	private static void update(MessageDigest sha, String s) {
		byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
		sha.update((byte) (bytes.length >>> 24));
		sha.update((byte) (bytes.length >>> 16));
		sha.update((byte) (bytes.length >>> 8));
		sha.update((byte) bytes.length);
		sha.update(bytes);
	}

	Path file(String key) {
		// Hex names only, so the key can never leave the cache folder.
		if (!isKey(key)) throw new IllegalArgumentException("Not a cache key: " + key);
		return dir.resolve(key.substring(0, 2)).resolve(key + ".t1");
	}

	/** 64 lower-case hex digits. A plain loop: String.matches compiled the regex on every lookup. */
	static boolean isKey(String key) {
		if (key.length() != 64) return false;
		for (int i = 0; i < 64; i++) {
			char c = key.charAt(i);
			if ((c < '0' || c > '9') && (c < 'a' || c > 'f')) return false;
		}
		return true;
	}

	// ---- read / write -----------------------------------------------------------------------------------------------

	/** The cached result, or null on a miss or a damaged file (which is deleted). */
	public Map<PatchShaderType, String> get(String key) {
		if (!enabled) return null;
		Path file = file(key);
		byte[] raw;
		long touched;
		try {
			// Visus 0.12.0: a damaged entry could be any size, and it was read whole on the render thread.
			BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
			long size = attributes.size();
			touched = attributes.lastModifiedTime().toMillis();
			if (size > MAX_FILE_BYTES) {
				Visus.LOGGER.warn("[cache] Dropping an oversized transform cache file {} ({} bytes)", file.getFileName(), size);
				Files.deleteIfExists(file);
				return null;
			}
			raw = Files.readAllBytes(file);
		} catch (IOException e) {
			return null; // no entry (NoSuchFileException), or one that cannot be read
		}
		try {
			Map<PatchShaderType, String> result = decode(raw);
			// Visus 0.9.4: the LRU touch is a file-system write; do it on the cache thread, not the render thread.
			// V-91: and only once a day per file. A warm pack load made one such write for every program.
			long now = System.currentTimeMillis();
			if (Math.abs(now - touched) > TOUCH_AFTER_MS) {
				io.execute(() -> {
					try {
						Files.setLastModifiedTime(file, FileTime.fromMillis(now));
					} catch (IOException | UnsupportedOperationException ignored) {
						// LRU order is best effort (the file may also be gone by now).
					}
				});
			}
			return result;
		} catch (IOException | RuntimeException e) {
			Visus.LOGGER.warn("[cache] Dropping a damaged transform cache file {}: {}", file.getFileName(), e.toString());
			try {
				Files.deleteIfExists(file);
			} catch (IOException ignored) {
			}
			return null;
		}
	}

	/** Stores a result in the background. */
	public void put(String key, Map<PatchShaderType, String> result) {
		if (!enabled || result == null) return;
		Map<PatchShaderType, String> copy = new EnumMap<>(PatchShaderType.class);
		copy.putAll(result);
		io.execute(() -> {
			try {
				unpruned = Math.min(unpruned, Long.MAX_VALUE - MAX_FILE_BYTES) + writeNow(key, copy);
			} catch (IOException | RuntimeException e) {
				Visus.LOGGER.warn("[cache] Could not write a transform cache file: {}", e.toString());
			}
			// Visus 0.12.0: again after every sixteenth of the limit. Once per session let a long one grow without end.
			if (unpruned > maxBytes / 16) {
				unpruned = 0;
				pruneNow();
			}
		});
	}

	/** Returns the bytes written. */
	long writeNow(String key, Map<PatchShaderType, String> result) throws IOException {
		Path file = file(key);
		byte[] encoded = encode(result);
		if (encoded.length > MAX_FILE_BYTES) return 0; // get() would drop it
		Files.createDirectories(file.getParent());
		Path tmp = Files.createTempFile(file.getParent(), key.substring(0, 8), ".tmp");
		try {
			Files.write(tmp, encoded);
			try {
				Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(tmp);
		}
		return encoded.length;
	}

	static byte[] encode(Map<PatchShaderType, String> result) throws IOException {
		ByteArrayOutputStream payload = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(payload)) {
			out.writeByte(result.size());
			for (Map.Entry<PatchShaderType, String> e : result.entrySet()) {
				out.writeByte(e.getKey().ordinal());
				byte[] text = e.getValue() == null ? null : e.getValue().getBytes(StandardCharsets.UTF_8);
				out.writeInt(text == null ? -1 : text.length);
				if (text != null) out.write(text);
			}
		}
		byte[] plain = payload.toByteArray();
		CRC32 crc = new CRC32();
		crc.update(plain);

		ByteArrayOutputStream file = new ByteArrayOutputStream(plain.length / 3 + 32);
		DataOutputStream header = new DataOutputStream(file);
		header.writeInt(MAGIC);
		header.writeInt(FORMAT);
		header.writeLong(crc.getValue());
		header.writeInt(plain.length);
		Deflater deflater = new Deflater(Deflater.BEST_SPEED);
		try (OutputStream z = new DeflaterOutputStream(file, deflater)) {
			z.write(plain);
		} finally {
			deflater.end();
		}
		return file.toByteArray();
	}

	static Map<PatchShaderType, String> decode(byte[] raw) throws IOException {
		DataInputStream header = new DataInputStream(new java.io.ByteArrayInputStream(raw));
		if (header.readInt() != MAGIC) throw new IOException("bad magic");
		if (header.readInt() != FORMAT) throw new IOException("other format");
		long expectedCrc = header.readLong();
		int length = header.readInt();
		if (length < 0 || length > (64 << 20)) throw new IOException("bad length " + length);
		byte[] plain = new byte[length];
		java.util.zip.Inflater inflater = new java.util.zip.Inflater();
		try (InputStream z = new InflaterInputStream(header, inflater)) {
			int read = z.readNBytes(plain, 0, length);
			if (read != length) throw new IOException("truncated");
		} finally {
			inflater.end();
		}
		CRC32 crc = new CRC32();
		crc.update(plain);
		if (crc.getValue() != expectedCrc) throw new IOException("checksum mismatch");

		DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(plain));
		int count = in.readUnsignedByte();
		PatchShaderType[] types = PatchShaderType.values();
		Map<PatchShaderType, String> result = new EnumMap<>(PatchShaderType.class);
		for (int i = 0; i < count; i++) {
			int ordinal = in.readUnsignedByte();
			if (ordinal >= types.length) throw new IOException("bad stage " + ordinal);
			int size = in.readInt();
			if (size == -1) {
				result.put(types[ordinal], null);
				continue;
			}
			if (size < 0 || size > in.available()) throw new IOException("bad size " + size);
			byte[] text = in.readNBytes(size);
			result.put(types[ordinal], new String(text, StandardCharsets.UTF_8));
		}
		return result;
	}

	// ---- housekeeping -----------------------------------------------------------------------------------------------

	/** Deletes the oldest files (by modification time) until the cache is under its size cap. */
	void pruneNow() {
		record Entry(Path path, long size, long time) {
		}
		List<Entry> entries = new ArrayList<>();
		long total = 0;
		// Visus 0.9.4: a .tmp younger than an hour may be another game instance's write in progress (two instances can
		// share the cache folder); only older ones are leftovers of a crash.
		final long staleTmp = System.currentTimeMillis() - java.util.concurrent.TimeUnit.HOURS.toMillis(1);
		// Visus 0.12.0: a file or folder that cannot be read (deleted by another instance, no permission) is skipped; it
		// used to end the whole prune, so the cache stopped shrinking.
		for (Path bucket : list(dir)) {
			for (Path f : list(bucket)) {
				String name = f.getFileName().toString();
				if (!name.endsWith(".t1") && !name.endsWith(".tmp")) continue;
				try {
					long size = Files.size(f);
					long time = Files.getLastModifiedTime(f).toMillis();
					if (name.endsWith(".tmp") && time > staleTmp) continue;
					entries.add(new Entry(f, size, time));
					total += size;
				} catch (IOException ignored) {
				}
			}
		}
		if (total <= maxBytes) return;
		entries.sort(Comparator.comparingLong(Entry::time));
		for (Entry e : entries) {
			if (total <= maxBytes) break;
			try {
				Files.deleteIfExists(e.path());
				total -= e.size();
			} catch (IOException ignored) {
			}
		}
	}

	/** Deletes every cache file; for {@code /visus cache clear} and a failed self-check. */
	public void clear() {
		io.execute(this::clearNow);
	}

	void clearNow() {
		int kept = 0;
		for (Path bucket : list(dir)) {
			for (Path f : list(bucket)) {
				if (!delete(f)) kept++;
			}
			delete(bucket);
		}
		if (kept > 0) {
			Visus.LOGGER.warn("[cache] Could not delete {} transform cache files", kept);
		}
	}

	private static boolean delete(Path path) {
		try {
			Files.deleteIfExists(path);
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	/** What is in a folder; empty if it is not one, is gone, or cannot be read. */
	private static List<Path> list(Path folder) {
		List<Path> out = new ArrayList<>();
		if (Files.isDirectory(folder)) {
			try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
				entries.forEach(out::add);
			} catch (IOException | java.nio.file.DirectoryIteratorException ignored) {
				// keep what was listed so far
			}
		}
		return out;
	}

	/** Waits for queued writes; for tests and shutdown. */
	public void flush(long timeoutMs) {
		try {
			io.submit(() -> {
			}).get(timeoutMs, TimeUnit.MILLISECONDS);
		} catch (Exception ignored) {
		}
	}
}
