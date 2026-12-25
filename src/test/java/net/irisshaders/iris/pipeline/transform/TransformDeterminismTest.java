package net.irisshaders.iris.pipeline.transform;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.config.IrisConfig;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.blending.AlphaTestFunction;
import net.irisshaders.iris.gl.blending.AlphaTests;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.helpers.Tri;
import net.irisshaders.iris.shaderpack.texture.TextureStage;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Visus T0: the GLSL transform is a pure function of its input. Every patch family runs over a fixed corpus; each
 * output is transformed twice (memory cache cleared in between) and must not change, and its SHA-256 must match the
 * checked-in manifest {@code determinism/manifest.sha256}. docs/Testing/Scripts/jdk-matrix.sh runs this on JDK 17, 21 and 25, so the
 * manifest also proves the output is the same on every supported JDK.
 * <p>
 * An intended change to transformed GLSL is listed in golden/CHANGES.md, and the new manifest (written to
 * build/test-results/determinism/manifest-&lt;jdk&gt;.sha256 on every run) replaces the checked-in one.
 */
class TransformDeterminismTest {
	private static final String RESOURCE = "/determinism/";

	@BeforeAll
	static void setUp() throws Exception {
		// No game directory in T0: the disk cache stays off, and debug printing reads the default config.
		Field resolved = Class.forName("dev.visus.compile.TransformCaches").getDeclaredField("resolved");
		resolved.setAccessible(true);
		resolved.setBoolean(null, true);
		Field config = Iris.class.getDeclaredField("irisConfig");
		config.setAccessible(true);
		if (config.get(null) == null) {
			config.set(null, new IrisConfig(Files.createTempFile("visus-iris", ".properties")));
		}
	}

	private static String corpus(String name) {
		try (InputStream in = TransformDeterminismTest.class.getResourceAsStream(RESOURCE + name)) {
			assertNotNull(in, "missing corpus file " + name);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap() {
		Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> map = new Object2ObjectOpenHashMap<>();
		map.put(new Tri<>("noisetex", TextureType.TEXTURE_2D, TextureStage.GBUFFERS_AND_SHADOW), "noisetex");
		return map;
	}

	private record Case(String name, Supplier<Map<PatchShaderType, String>> run) {
	}

	private static List<Case> cases() {
		String gv = corpus("gbuffers.vsh"), gf = corpus("gbuffers.fsh");
		String tv = corpus("terrain.vsh"), tf = corpus("terrain.fsh");
		String cv = corpus("composite.vsh"), cf = corpus("composite.fsh");
		String cs = corpus("compute.csh");
		ShaderAttributeInputs entity = new ShaderAttributeInputs(true, true, true, true, true);
		ShaderAttributeInputs basic = new ShaderAttributeInputs(true, false, false, false, false);
		AlphaTest cutout = new AlphaTest(AlphaTestFunction.GREATER, 0.1f);
		List<Case> cases = new ArrayList<>();
		cases.add(new Case("vanilla_entity", () -> TransformPatcher.patchVanilla("e", gv, null, null, null, gf,
			cutout, false, false, entity, textureMap())));
		cases.add(new Case("vanilla_lines", () -> TransformPatcher.patchVanilla("l", gv, null, null, null, gf,
			AlphaTests.OFF, true, false, basic, textureMap())));
		cases.add(new Case("vanilla_chunk_offset", () -> TransformPatcher.patchVanilla("c", gv, null, null, null, gf,
			AlphaTests.OFF, false, true, entity, textureMap())));
		String ev = corpus("entity.vsh"), eg = corpus("entity.gsh"), ec = corpus("entity.tcs"), ee = corpus("entity.tes");
		String ef = corpus("entity.fsh");
		cases.add(new Case("vanilla_entity_geometry", () -> TransformPatcher.patchVanilla("eg", ev, eg, null, null, ef,
			AlphaTests.OFF, false, false, entity, textureMap())));
		cases.add(new Case("vanilla_entity_tessellation", () -> TransformPatcher.patchVanilla("et", ev, null, ec, ee, ef,
			AlphaTests.OFF, false, false, entity, textureMap())));
		cases.add(new Case("vanilla_entity_tess_geometry", () -> TransformPatcher.patchVanilla("etg", ev, eg, ec, ee, ef,
			AlphaTests.OFF, false, false, entity, textureMap())));
		cases.add(new Case("sodium_terrain", () -> TransformPatcher.patchSodium("t", tv, null, null, null, tf,
			cutout, entity, textureMap())));
		cases.add(new Case("composite", () -> TransformPatcher.patchComposite("p", cv, null, cf,
			TextureStage.COMPOSITE_AND_FINAL, textureMap())));
		cases.add(new Case("dh_terrain", () -> TransformPatcher.patchDHTerrain("d", tv, null, null, null, tf,
			textureMap())));
		cases.add(new Case("dh_generic", () -> TransformPatcher.patchDHGeneric("g", gv, null, null, null, gf,
			textureMap())));
		// Visus 0.9.7: a core-profile DH program (it failed with "Unknown patch type" before).
		String dv = corpus("dh_core.vsh"), df = corpus("dh_core.fsh");
		cases.add(new Case("dh_terrain_core", () -> TransformPatcher.patchDHTerrain("dc", dv, null, null, null, df,
			textureMap())));
		cases.add(new Case("dh_generic_core", () -> TransformPatcher.patchDHGeneric("gc", dv, null, null, null, df,
			textureMap())));
		cases.add(new Case("compute", () -> Map.of(PatchShaderType.COMPUTE,
			TransformPatcher.patchCompute("x", cs, TextureStage.COMPOSITE_AND_FINAL, textureMap()))));
		return cases;
	}

	private static String hash(Map<PatchShaderType, String> output) throws NoSuchAlgorithmException {
		MessageDigest sha = MessageDigest.getInstance("SHA-256");
		for (PatchShaderType type : PatchShaderType.values()) {
			String text = output.get(type);
			sha.update((type.name() + '\0').getBytes(StandardCharsets.UTF_8));
			sha.update((text == null ? "<null>" : text).getBytes(StandardCharsets.UTF_8));
			sha.update((byte) 0);
		}
		return HexFormat.of().formatHex(sha.digest());
	}

	@Test
	void transformIsRepeatableAndMatchesManifest() throws Exception {
		TransformPatcher.visus$warmUp(); // as in the game: it must leave nothing behind that changes an output
		StringBuilder manifest = new StringBuilder();
		Path out = Path.of("build", "test-results", "determinism");
		Files.createDirectories(out);
		for (Case c : cases()) {
			TransformPatcher.clearCache();
			Map<PatchShaderType, String> first = c.run.get();
			TransformPatcher.clearCache();
			Map<PatchShaderType, String> second = c.run.get();
			assertEquals(first, second, c.name + ": two transforms of the same input differ");
			manifest.append(hash(first)).append("  ").append(c.name).append('\n');
			// The outputs themselves, for glslangValidator and for reading a manifest difference.
			for (Map.Entry<PatchShaderType, String> e : first.entrySet()) {
				if (e.getValue() != null) {
					Files.writeString(out.resolve(c.name + "." + e.getKey().name().toLowerCase(java.util.Locale.ROOT) + ".glsl"),
						e.getValue(), StandardCharsets.UTF_8);
				}
			}
		}

		Files.writeString(out.resolve("manifest-" + System.getProperty("java.specification.version") + ".sha256"),
			manifest.toString(), StandardCharsets.UTF_8);

		String expected = corpus("manifest.sha256").replace("\r\n", "\n");
		assertEquals(expected, manifest.toString(),
			"transformed GLSL changed: list the change in golden/CHANGES.md and replace src/test/resources/determinism/manifest.sha256");
	}

	/** V-83: after a load the parser must not keep the programs, and the next load must give the same text. */
	@Test
	void releasingTheParsedProgramsEmptiesTheParserAndChangesNoOutput() throws Exception {
		Case some = cases().get(0);
		TransformPatcher.clearCache();
		Map<PatchShaderType, String> before = some.run().get();
		assertEquals(true, parseCache().size() >= 2, "a vertex and a fragment program were parsed");
		TransformPatcher.visus$releaseParsedPrograms();
		assertEquals(1, parseCache().size(), "only the tiny expression is left");
		TransformPatcher.clearCache();
		assertEquals(before, some.run().get());
	}

	private static Map<?, ?> parseCache() throws Exception {
		Field transformer = TransformPatcher.class.getDeclaredField("transformer");
		transformer.setAccessible(true);
		Field parser = io.github.douira.glsl_transformer.ast.transform.ASTParser.class.getDeclaredField("parser");
		parser.setAccessible(true);
		Object caching = parser.get(transformer.get(null));
		Field cache = caching.getClass().getDeclaredField("parseCache");
		cache.setAccessible(true);
		return (Map<?, ?>) cache.get(caching);
	}
}
