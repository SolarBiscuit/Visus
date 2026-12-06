package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MaterialAssistTest {
	/** Blocks as lists of state names; the first state is the default. */
	private static final Map<String, List<String>> BLOCKS = Map.of(
		"minecraft:oak_leaves", List.of("oak[persistent=false]", "oak[persistent=true]"),
		"mod:palm_leaves", List.of("palm[persistent=false]", "palm[persistent=true]"),
		"mod:unmapped_ref", List.of("ref"));

	private static final MaterialAssist.Resolver<String> RESOLVER = new MaterialAssist.Resolver<>() {
		@Override
		public List<String> states(String blockId) {
			return BLOCKS.getOrDefault(blockId, List.of());
		}

		@Override
		public String defaultState(String blockId) {
			List<String> states = BLOCKS.get(blockId);
			return states == null ? null : states.get(0);
		}
	};

	private static Object2IntMap<String> packIds() {
		Object2IntMap<String> ids = new Object2IntOpenHashMap<>();
		ids.put("oak[persistent=false]", 10018);
		ids.put("oak[persistent=true]", 10018);
		ids.put("palm[persistent=true]", 42);
		return ids;
	}

	private static BridgeRegistry.MaterialMapping[] map(String block, String ref, Policy policy) {
		return new BridgeRegistry.MaterialMapping[]{new BridgeRegistry.MaterialMapping("mod", block, ref, policy)};
	}

	@Test
	void assistFillsOnlyUnmappedStates() {
		Object2IntMap<String> ids = packIds();
		int changed = MaterialAssist.apply(ids, map("mod:palm_leaves", "minecraft:oak_leaves", Policy.ASSIST), RESOLVER);

		assertEquals(1, changed);
		assertEquals(10018, ids.getInt("palm[persistent=false]"));
		assertEquals(42, ids.getInt("palm[persistent=true]"));
	}

	@Test
	void overrideReplacesThePacksIds() {
		Object2IntMap<String> ids = packIds();
		MaterialAssist.apply(ids, map("mod:palm_leaves", "minecraft:oak_leaves", Policy.OVERRIDE), RESOLVER);

		assertEquals(10018, ids.getInt("palm[persistent=true]"));
	}

	@Test
	void nothingWhenThePackDoesNotMapTheReferenceOrTheBlockIsMissing() {
		Object2IntMap<String> ids = packIds();
		assertEquals(0, MaterialAssist.apply(ids, map("mod:palm_leaves", "mod:unmapped_ref", Policy.OVERRIDE), RESOLVER));
		assertEquals(0, MaterialAssist.apply(ids, map("mod:missing", "minecraft:oak_leaves", Policy.OVERRIDE), RESOLVER));
		assertEquals(0, MaterialAssist.apply(ids, map("mod:palm_leaves", "minecraft:oak_leaves", Policy.DEFER), RESOLVER));
		assertFalse(ids.containsKey("palm[persistent=false]"));
	}
}
