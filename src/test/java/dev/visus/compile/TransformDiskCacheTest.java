package dev.visus.compile;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.parameter.ComputeParameters;
import net.irisshaders.iris.pipeline.transform.parameter.DHParameters;
import net.irisshaders.iris.pipeline.transform.parameter.GeometryInfoParameters;
import net.irisshaders.iris.pipeline.transform.parameter.Parameters;
import net.irisshaders.iris.pipeline.transform.parameter.SodiumParameters;
import net.irisshaders.iris.pipeline.transform.parameter.TextureStageParameters;
import net.irisshaders.iris.pipeline.transform.parameter.VanillaParameters;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransformDiskCacheTest {
	@TempDir
	Path dir;

	private static Map<PatchShaderType, String> program(String fragment) {
		Map<PatchShaderType, String> m = new EnumMap<>(PatchShaderType.class);
		m.put(PatchShaderType.VERTEX, "#version 330\nvoid main() { gl_Position = vec4(0.0); }\n");
		m.put(PatchShaderType.GEOMETRY, null);
		m.put(PatchShaderType.FRAGMENT, fragment);
		return m;
	}

	@Test
	void encodeDecodeRoundTripKeepsNullsAndUnicode() throws Exception {
		Map<PatchShaderType, String> in = program("// été — 🌅\nvoid main() {}\n");
		assertEquals(in, TransformDiskCache.decode(TransformDiskCache.encode(in)));
	}

	@Test
	void writtenEntriesAreReadBackAndDamagedOnesDeleted() throws Exception {
		TransformDiskCache cache = new TransformDiskCache(dir, "test-build", 1 << 20);
		Map<PatchShaderType, String> out = program("void main() {}\n");
		String key = cache.key("params", program("in"));
		assertNull(cache.get(key));
		cache.put(key, out);
		cache.flush(5000);
		assertEquals(out, cache.get(key));

		Path file = cache.file(key);
		byte[] bytes = Files.readAllBytes(file);
		bytes[bytes.length - 3] ^= 0x5A;
		Files.write(file, bytes);
		assertNull(cache.get(key), "a damaged file is a miss");
		assertFalse(Files.exists(file), "and it is deleted");
	}

	@Test
	void theKeyCoversBuildParametersAndEverySource() {
		TransformDiskCache a = new TransformDiskCache(dir, "build-1", 1 << 20);
		TransformDiskCache b = new TransformDiskCache(dir, "build-2", 1 << 20);
		String base = a.key("p", program("x"));
		assertEquals(base, a.key("p", program("x")));
		assertNotEquals(base, b.key("p", program("x")));
		assertNotEquals(base, a.key("q", program("x")));
		assertNotEquals(base, a.key("p", program("y")));
		// A stage moved between types is a different program, though the text is the same.
		Map<PatchShaderType, String> moved = program(null);
		moved.put(PatchShaderType.GEOMETRY, "x");
		assertNotEquals(base, a.key("p", moved));
		assertTrue(base.matches("[0-9a-f]{64}"));
		assertThrows(IllegalArgumentException.class, () -> a.file("../../evil"));
	}

	@Test
	void pruningDropsTheOldestFirst() throws Exception {
		TransformDiskCache cache = new TransformDiskCache(dir, "b", 1);
		String[] keys = new String[3];
		for (int i = 0; i < 3; i++) {
			keys[i] = cache.key("p", program("void main() {} // " + i));
			cache.writeNow(keys[i], program("void main() {} // " + "x".repeat(200) + i));
			Files.setLastModifiedTime(cache.file(keys[i]), FileTime.fromMillis(1_000_000L * (i + 1)));
		}
		long newest = Files.size(cache.file(keys[2]));
		new TransformDiskCache(dir, "b", newest).pruneNow();
		assertFalse(Files.exists(cache.file(keys[0])));
		assertFalse(Files.exists(cache.file(keys[1])));
		assertTrue(Files.exists(cache.file(keys[2])));
	}

	/** V-91: a hit is a read. Only an entry not used for a day gets a new date. */
	@Test
	void aHitWritesTheDateOnceADay() throws Exception {
		TransformDiskCache cache = new TransformDiskCache(dir, "b", 1 << 20);
		String key = cache.key("p", program("x"));
		cache.writeNow(key, program("x"));
		Path file = cache.file(key);
		long now = System.currentTimeMillis();

		FileTime anHourAgo = FileTime.fromMillis(now - 3_600_000L);
		Files.setLastModifiedTime(file, anHourAgo);
		FileTime stored = Files.getLastModifiedTime(file);
		assertTrue(cache.get(key) != null && cache.get(key) != null);
		cache.flush(5000);
		assertEquals(stored, Files.getLastModifiedTime(file), "two hits on a fresh entry write nothing");

		Files.setLastModifiedTime(file, FileTime.fromMillis(now - 2 * 86_400_000L));
		assertTrue(cache.get(key) != null);
		cache.flush(5000);
		assertTrue(Files.getLastModifiedTime(file).toMillis() >= now - 2000, "an entry two days old is dated today");
	}

	@Test
	void aFailedSelfCheckTurnsTheCacheOffAndClearsIt() throws Exception {
		TransformDiskCache cache = new TransformDiskCache(dir, "b", 1 << 20);
		String key = cache.key("p", program("x"));
		cache.writeNow(key, program("x"));
		assertTrue(cache.takeSelfCheck());
		assertFalse(cache.takeSelfCheck(), "once per session");
		cache.selfChecked("gbuffers_terrain", false);
		cache.flush(5000);
		assertFalse(cache.enabled());
		assertNull(cache.get(key));
		assertFalse(Files.exists(cache.file(key)));
	}

	/**
	 * {@link TransformDiskCache#parametersKey} writes fields by name. A new field in a parameters class changes the
	 * transform without changing the key, so this list must be updated together with that method.
	 */
	@Test
	void parametersKeyCoversEveryField() {
		Map<Class<?>, Set<String>> covered = Map.of(
			Parameters.class, Set.of("patch", "textureMap", "debugOptions", "type"),
			GeometryInfoParameters.class, Set.of("hasGeometry", "hasTesselation"),
			VanillaParameters.class, Set.of("alpha", "inputs", "hasChunkOffset", "isLines"),
			SodiumParameters.class, Set.of("inputs", "alpha", "bridgeGlsl", "separateAo"),
			TextureStageParameters.class, Set.of("stage"),
			ComputeParameters.class, Set.of(),
			DHParameters.class, Set.of());
		for (Map.Entry<Class<?>, Set<String>> e : covered.entrySet()) {
			Set<String> fields = Arrays.stream(e.getKey().getDeclaredFields())
				.filter(f -> !Modifier.isStatic(f.getModifiers()) && !f.isSynthetic())
				.map(Field::getName)
				.collect(Collectors.toCollection(TreeSet::new));
			assertEquals(new TreeSet<>(e.getValue()), fields, e.getKey().getSimpleName()
				+ " changed: update TransformDiskCache.parametersKey (type is set by the transform)");
		}
	}

	/** 0.12.0: the flag is set halfway through a pack load, so in any other key it is the previous pack's value. */
	@Test
	void onlyTerrainKeysHoldTheSeparateAoFlag() {
		var textures = new it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<net.irisshaders.iris.helpers.Tri<String,
			net.irisshaders.iris.gl.texture.TextureType, net.irisshaders.iris.shaderpack.texture.TextureStage>, String>();
		var settings = net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings.INSTANCE;
		boolean before = settings.shouldUseSeparateAo();
		try {
			java.util.List<Parameters> composite = new java.util.ArrayList<>(), terrain = new java.util.ArrayList<>();
			for (boolean ao : new boolean[] {false, true}) {
				settings.setUseSeparateAo(ao);
				composite.add(new TextureStageParameters(net.irisshaders.iris.pipeline.transform.Patch.COMPOSITE,
					net.irisshaders.iris.shaderpack.texture.TextureStage.COMPOSITE_AND_FINAL, textures));
				terrain.add(new SodiumParameters(net.irisshaders.iris.pipeline.transform.Patch.SODIUM, textures,
					net.irisshaders.iris.gl.blending.AlphaTest.ALWAYS, null));
			}
			assertEquals(composite.get(0), composite.get(1));
			assertEquals(TransformDiskCache.parametersKey(composite.get(0)), TransformDiskCache.parametersKey(composite.get(1)));
			assertNotEquals(terrain.get(0), terrain.get(1));
			assertNotEquals(TransformDiskCache.parametersKey(terrain.get(0)), TransformDiskCache.parametersKey(terrain.get(1)));
		} finally {
			settings.setUseSeparateAo(before);
		}
	}

	@Test
	void onlyTerrainKeysHoldWhatModsAddToTheGlsl() { // V-29: a registration used to turn the whole disk cache off
		var textures = new it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<net.irisshaders.iris.helpers.Tri<String,
			net.irisshaders.iris.gl.texture.TextureType, net.irisshaders.iris.shaderpack.texture.TextureStage>, String>();
		String bridge = "|bridge=" + dev.visus.api.impl.bridge.BridgeHooks.glslFingerprint();
		assertTrue(TransformDiskCache.parametersKey(new SodiumParameters(net.irisshaders.iris.pipeline.transform.Patch.SODIUM,
			textures, net.irisshaders.iris.gl.blending.AlphaTest.ALWAYS, null)).contains(bridge));
		assertFalse(TransformDiskCache.parametersKey(new DHParameters(net.irisshaders.iris.pipeline.transform.Patch.DH_TERRAIN,
			textures)).contains("bridge"));
	}

	@Test
	void anOversizedFileIsDroppedWithoutReadingIt() throws Exception {
		TransformDiskCache cache = new TransformDiskCache(dir, "b", 1L << 30);
		String key = cache.key("p", program("x"));
		cache.writeNow(key, program("x"));
		try (var file = new java.io.RandomAccessFile(cache.file(key).toFile(), "rw")) {
			file.setLength(TransformDiskCache.MAX_FILE_BYTES + 1); // valid content, then padding: only the size tells
		}
		assertNull(cache.get(key));
		assertFalse(Files.exists(cache.file(key)));
	}

	@Test
	void aLongSessionPrunesMoreThanOnce() throws Exception {
		TransformDiskCache cache = new TransformDiskCache(dir, "b", 4096);
		java.util.Random random = new java.util.Random(12);
		for (int i = 0; i < 60; i++) {
			StringBuilder noise = new StringBuilder("//");
			for (int c = 0; c < 400; c++) noise.append((char) ('!' + random.nextInt(90)));
			cache.put(cache.key("p", program("" + i)), program(noise.toString()));
		}
		cache.flush(10_000);
		long total = 0;
		try (var files = Files.walk(dir)) {
			for (Path f : files.filter(Files::isRegularFile).toList()) total += Files.size(f);
		}
		assertTrue(total <= 4096 + 4096 / 16 + 1024, "60 entries left " + total + " bytes");
	}

	@Test
	void oneEntryThatCannotBeDeletedDoesNotStopAPruneOrAClear() throws Exception {
		TransformDiskCache cache = new TransformDiskCache(dir, "b", 1);
		// A folder with something in it, named like an entry: no platform deletes it as a file. Oldest, so it is tried first.
		Path stuck = Files.createDirectories(dir.resolve("00").resolve("0".repeat(64) + ".t1"));
		Files.writeString(stuck.resolve("inside"), "x");
		Files.setLastModifiedTime(stuck, FileTime.fromMillis(1000));
		String key = cache.key("p", program("x"));
		cache.writeNow(key, program("x"));
		cache.pruneNow();
		assertFalse(Files.exists(cache.file(key)), "prune went on after the stuck entry");
		cache.writeNow(key, program("x"));
		cache.clearNow();
		assertFalse(Files.exists(cache.file(key)), "clear went on after the stuck entry");
		assertTrue(Files.exists(stuck.resolve("inside")));
	}

	@Test
	void twoGamesCanShareTheFolder() throws Exception {
		TransformDiskCache a = new TransformDiskCache(dir, "b", 6000), b = new TransformDiskCache(dir, "b", 6000);
		java.util.concurrent.atomic.AtomicReference<String> wrong = new java.util.concurrent.atomic.AtomicReference<>();
		Thread[] games = new Thread[2];
		for (int g = 0; g < 2; g++) {
			TransformDiskCache cache = g == 0 ? a : b;
			games[g] = new Thread(() -> {
				for (int i = 0; i < 400; i++) {
					String text = "program " + i % 25;
					String key = cache.key("p", program(text));
					Map<PatchShaderType, String> hit = cache.get(key);
					if (hit == null) cache.put(key, program(text));
					else if (!hit.equals(program(text))) wrong.set(text);
					if (i % 100 == 99) cache.clear();
				}
				cache.flush(10_000);
			});
			games[g].start();
		}
		for (Thread game : games) game.join(30_000);
		assertNull(wrong.get(), "a game read another program's text");
		assertTrue(a.enabled() && b.enabled());
	}

	@Test
	void theBuildIdFollowsTheJarsContentNotItsTime() throws Exception {
		Path jar = Files.writeString(dir.resolve("visus.jar"), "one");
		String first = TransformCaches.contentHash(jar);
		Files.setLastModifiedTime(jar, FileTime.fromMillis(1_000_000L));
		assertEquals(first, TransformCaches.contentHash(jar), "the same jar, copied again");
		Files.writeString(jar, "two");
		assertNotEquals(first, TransformCaches.contentHash(jar), "same size, other content");
	}

	@Test
	void pruningLeavesAnotherInstancesWriteInProgress() throws Exception {
		TransformDiskCache cache = new TransformDiskCache(dir, "b", 1);
		String key = cache.key("p", program("void main() {}"));
		cache.writeNow(key, program("void main() {} // " + "x".repeat(200)));
		Path bucket = cache.file(key).getParent();
		Path young = Files.write(bucket.resolve("deadbeef-young.tmp"), new byte[4096]);
		Path old = Files.write(bucket.resolve("deadbeef-old.tmp"), new byte[4096]);
		Files.setLastModifiedTime(old, FileTime.fromMillis(System.currentTimeMillis() - 2 * 3_600_000L));
		new TransformDiskCache(dir, "b", 1).pruneNow();
		assertTrue(Files.exists(young), "a .tmp under an hour old may be another instance's write");
		assertFalse(Files.exists(old), "an old .tmp is a crash leftover");
	}

	@Test
	void keysAreSixtyFourLowerCaseHexDigits() {
		assertTrue(TransformDiskCache.isKey("0123456789abcdef".repeat(4)));
		assertFalse(TransformDiskCache.isKey("0123456789ABCDEF".repeat(4)));
		assertFalse(TransformDiskCache.isKey("0123456789abcdef".repeat(4) + "0"));
		assertFalse(TransformDiskCache.isKey("../" + "a".repeat(61)));
		assertThrows(IllegalArgumentException.class, () -> new TransformDiskCache(dir, "b", 1).file("../escape"));
	}
}
