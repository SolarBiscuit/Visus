package dev.visus.api.impl.bridge;

import dev.visus.Visus;
import dev.visus.api.impl.VisusApiImpl;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.opengl.GL31C;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Where Oculus code reaches the bridge API (architecture §4.8). Every hook is a no-op without registrations, and a
 * failing registration is logged and skipped, never passed into pack loading or rendering.
 */
public final class BridgeHooks {
	private static volatile Map<String, String> lockedOptions = Map.of();
	private static volatile int maxUniformBufferBindings;

	private static final MaterialAssist.Resolver<BlockState> BLOCKS = new MaterialAssist.Resolver<>() {
		@Override
		public List<BlockState> states(String blockId) {
			Block block = block(blockId);
			return block == null ? List.of() : block.getStateDefinition().getPossibleStates();
		}

		@Override
		public BlockState defaultState(String blockId) {
			Block block = block(blockId);
			return block == null ? null : block.defaultBlockState();
		}

		private Block block(String blockId) {
			ResourceLocation id = ResourceLocation.tryParse(blockId);
			// getValue falls back to air for an unknown id, so check first.
			return id != null && ForgeRegistries.BLOCKS.containsKey(id) ? ForgeRegistries.BLOCKS.getValue(id) : null;
		}
	};

	private BridgeHooks() {
	}

	static BridgeRegistry registry() {
		return VisusApiImpl.INSTANCE.bridgeRegistry();
	}

	/** Part of the terrain programs' transform cache keys: a new snippet or uniform block must not reuse cached output. */
	public static String glslFingerprint() {
		return registry().glslFingerprint();
	}

	/** At pack load, after the player's file values and queued changes are merged. */
	public static OptionOverrides.Result applyOptionOverrides(Map<String, String> playerValues) {
		OptionOverrides.Result result = OptionOverrides.apply(playerValues, registry().options());
		lockedOptions = result.lockedBy();
		if (!result.applied().isEmpty()) {
			Visus.LOGGER.info("[api] Pack options set by mods: {}", result.applied());
		}
		return result;
	}

	/** The display name of the mod that locked {@code option} for the current pack, or null. */
	public static String lockedBy(String option) {
		String owner = lockedOptions.get(option);
		if (owner == null) {
			return null;
		}
		return ModList.get().getModContainerById(owner).map(c -> c.getModInfo().getDisplayName()).orElse(owner);
	}

	/** At the end of {@code BlockMaterialMapping.createBlockStateIdMap}. */
	public static void assistMaterialIds(Object2IntMap<BlockState> ids) {
		BridgeRegistry.MaterialMapping[] mappings = registry().materials();
		if (mappings.length == 0) {
			return;
		}
		try {
			int changed = MaterialAssist.apply(ids, mappings, BLOCKS);
			Visus.LOGGER.info("[api] Material id assist gave {} block states a pack id", changed);
		} catch (RuntimeException e) {
			Visus.LOGGER.error("[api] Material id assist failed; the pack's own ids are used", e);
		}
	}

	/** For each Sodium terrain vertex program, in {@code SodiumTransformer.injectVertInit}. */
	public static SnippetGlsl.Result vertexSnippets(Predicate<String> sourceHas) {
		BridgeRegistry registry = registry();
		return SnippetGlsl.build(registry.snippets(), registry.ubos(), sourceHas);
	}

	public static BridgeRegistry.Ubo[] uniformBlocks() {
		return registry().ubos();
	}

	/** From {@code Iris.onRenderSystemInit}: the limit FrameUbo counts down from. */
	public static void onRenderSystemInit() {
		maxUniformBufferBindings = GL31C.glGetInteger(GL31C.GL_MAX_UNIFORM_BUFFER_BINDINGS);
	}

	static int maxUniformBufferBindings() {
		return maxUniformBufferBindings;
	}
}
