package net.irisshaders.iris.shaderpack;

import com.google.common.collect.ImmutableList;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.include.IncludeGraph;
import net.irisshaders.iris.shaderpack.materialmap.BlockEntry;
import net.irisshaders.iris.shaderpack.materialmap.BlockRenderType;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.test.IrisTests;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Upstream Iris test; it builds the IdMap directly, because ShaderPack asks the GL driver for its defines. */
class IdMapTest {
	@Test
	void testLoadIdMaps() throws Exception {
		IrisTests.ensureConfig();
		Path root = IrisTests.getTestShaderPackPath("id_maps");
		ShaderPackOptions options = new ShaderPackOptions(new IncludeGraph(root, ImmutableList.<AbsolutePackPath>of()), Map.of());
		IdMap idMap = new IdMap(root, options, IrisTests.TEST_ENVIRONMENT_DEFINES);

		assertEquals(Map.of(
			new NamespacedId("minecraft", "glass_pane"), BlockRenderType.TRANSLUCENT,
			new NamespacedId("minecraft", "fence"), BlockRenderType.TRANSLUCENT,
			new NamespacedId("minecraft", "wooden_door"), BlockRenderType.TRANSLUCENT,
			new NamespacedId("minecraft", "oak_leaves"), BlockRenderType.SOLID,
			new NamespacedId("terrestria", "hemlock_leaves"), BlockRenderType.CUTOUT,
			new NamespacedId("minecraft", "grass"), BlockRenderType.CUTOUT_MIPPED), idMap.getBlockRenderTypeMap());
		assertEquals(Map.of(37, List.of(
			new BlockEntry(new NamespacedId("minecraft", "red_stained_glass"), Map.of()),
			new BlockEntry(new NamespacedId("minecraft", "blue_stained_glass"), Map.of()),
			new BlockEntry(new NamespacedId("minecraft", "white_stained_glass"), Map.of()))), idMap.getBlockProperties());
	}
}
