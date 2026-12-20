package dev.visus.render;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** V-36: reused per-type lists hold the same segments in the same order as new lists every frame. */
class PooledListsTest {
	@Test
	void behavesLikeNewListsEveryFrame() {
		Random random = new Random(36);
		PooledLists<Integer, Integer> pooled = new PooledLists<>();
		for (int frame = 0; frame < 200; frame++) {
			Map<Integer, List<Integer>> old = new HashMap<>();
			for (int i = random.nextInt(60); i > 0; i--) {
				int key = random.nextInt(9);
				old.computeIfAbsent(key, k -> new ArrayList<>()).add(i);
				pooled.add(key, i);
			}
			if (random.nextBoolean()) { // endBatchWithType takes some types out first
				old.remove(3);
				pooled.remove(3);
			}
			for (int key = 0; key < 9; key++) {
				assertEquals(old.get(key), pooled.get(key), "frame " + frame);
			}
			pooled.clear();
			assertNull(pooled.get(0));
		}
	}
}
