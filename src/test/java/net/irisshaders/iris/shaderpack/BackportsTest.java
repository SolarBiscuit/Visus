package net.irisshaders.iris.shaderpack;

import com.google.common.collect.ImmutableList;
import net.irisshaders.iris.features.FeatureFlags;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.include.IncludeGraph;
import net.irisshaders.iris.shaderpack.materialmap.BlockEntry;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.shaderpack.properties.ShadowCullState;
import net.irisshaders.iris.test.IrisTests;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Visus 0.17.0: what came from newer Iris versions, read from the pack weather_and_tags. */
class BackportsTest {
	private static final Path ROOT = IrisTests.getTestShaderPackPath("weather_and_tags");

	@BeforeAll
	static void config() throws Exception {
		IrisTests.ensureConfig();
	}

	private static ShaderPackOptions options() throws Exception {
		return new ShaderPackOptions(new IncludeGraph(ROOT, ImmutableList.<AbsolutePackPath>of()), Map.of());
	}

	private static ShaderProperties properties(String text) throws Exception {
		return new ShaderProperties(text, options(), IrisTests.TEST_ENVIRONMENT_DEFINES);
	}

	private static BlockEntry entry(String namespace, String name, Map<String, String> states) {
		return new BlockEntry(new NamespacedId(namespace, name), states);
	}

	@Test
	void tagsAreKeptApartFromBlocks() throws Exception {
		List<StringPair> defines = new ArrayList<>();
		IrisTests.TEST_ENVIRONMENT_DEFINES.forEach(defines::add);
		defines.add(new StringPair("IRIS_TAG_SUPPORT", "2"));
		IdMap ids = new IdMap(ROOT, options(), defines);
		assertEquals(Map.of(
			20, List.of(entry("minecraft", "leaves", Map.of()), entry("forge", "ores", Map.of())),
			10, List.of(entry("minecraft", "logs", Map.of("axis", "y")))), ids.visus$getBlockTags());
		assertEquals(Map.of(
			20, List.of(entry("minecraft", "stone", Map.of())),
			10, List.of(entry("minecraft", "oak_leaves", Map.of()))), ids.getBlockProperties());
		assertEquals(List.of(20, 10), List.copyOf(ids.visus$getBlockTags().keySet()), "the first tag of the file wins, so its order counts");
	}

	@Test
	void weather() throws Exception {
		ShaderProperties fromPack = properties(Files.readString(ROOT.resolve("shaders.properties")));
		assertFalse(fromPack.visus$getWeather());
		assertTrue(fromPack.visus$getWeatherParticles());
		assertEquals(List.of("CAN_DISABLE_WEATHER"), fromPack.getOptionalFeatureFlags());

		assertTrue(properties("weather=true false").visus$getWeather());
		assertFalse(properties("weather=true false").visus$getWeatherParticles());
		assertFalse(properties("weather=false").visus$getWeather());
		assertTrue(properties("weather=false").visus$getWeatherParticles());
		assertTrue(properties("sun=true").visus$getWeather());
		assertTrue(properties("weather=perhaps").visus$getWeather(), "a mistake leaves the weather on");
	}

	@Test
	void oldSpellingOfTessellation() {
		assertEquals(FeatureFlags.TESSELLATION_SHADERS, FeatureFlags.getValue("tesselation_shaders"));
		assertEquals(FeatureFlags.TESSELLATION_SHADERS, FeatureFlags.getValue("TESSELLATION_SHADERS"));
		assertEquals(FeatureFlags.UNKNOWN, FeatureFlags.getValue("FADE_VARIABLE"));
	}

	/** V-51a: only a pack without a shadow.culling line is affected by what its shadow program does. */
	@Test
	void voxelizingPacksKeepTheirShadowTerrain() {
		assertTrue(ShadowCullState.DEFAULT.visus$keepsWholeDistance(true));
		assertFalse(ShadowCullState.DEFAULT.visus$keepsWholeDistance(false));
		assertTrue(ShadowCullState.DISTANCE.visus$keepsWholeDistance(false));
		assertFalse(ShadowCullState.ADVANCED.visus$keepsWholeDistance(true));
		assertFalse(ShadowCullState.REVERSED.visus$keepsWholeDistance(true));
	}
}
