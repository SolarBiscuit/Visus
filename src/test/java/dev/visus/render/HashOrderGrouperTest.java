package dev.visus.render;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * V-36 (Visus 0.10.0): the reused grouper gives the entity list the order the old per-frame HashMap gave, over frames
 * whose entity-type count rises and falls (a cleared HashMap would keep its bigger table and reorder).
 */
class HashOrderGrouperTest {
	/** A key compared by identity with a chosen hash, like an EntityType with its identity hash. */
	private static final class Key {
		private final int hash;

		Key(int hash) {
			this.hash = hash;
		}

		@Override
		public int hashCode() {
			return hash;
		}
	}

	/** The pre-0.10.0 mixin body. */
	private static List<Integer> oldOrder(List<Key> keys, List<Integer> values) {
		Map<Key, List<Integer>> sorted = new HashMap<>();
		for (int i = 0; i < keys.size(); i++) {
			sorted.computeIfAbsent(keys.get(i), k -> new ArrayList<>(32)).add(values.get(i));
		}
		List<Integer> out = new ArrayList<>();
		sorted.values().forEach(out::addAll);
		return out;
	}

	@Test
	void sameOrderAsAFreshHashMapEveryFrame() {
		Random random = new Random(1234);
		Key[] pool = new Key[200];
		for (int i = 0; i < pool.length; i++) {
			pool[i] = new Key(random.nextInt());
		}
		HashOrderGrouper<Key, Integer> grouper = new HashOrderGrouper<>();
		int[] typeCounts = {1, 3, 12, 13, 40, 150, 5, 0, 24, 25, 97, 2, 190, 7};

		for (int frame = 0; frame < 300; frame++) {
			int types = typeCounts[frame % typeCounts.length];
			List<Key> keys = new ArrayList<>();
			List<Integer> values = new ArrayList<>();
			int entities = types == 0 ? 0 : types + random.nextInt(types * 4);
			int start = random.nextInt(pool.length - Math.max(types, 1) + 1);
			for (int e = 0; e < entities; e++) {
				keys.add(pool[start + random.nextInt(types)]);
				values.add(e);
			}
			// Make sure the frame really holds `types` distinct keys for the threshold cases.
			for (int t = 0; t < types; t++) {
				keys.add(pool[start + t]);
				values.add(entities + t);
			}

			for (int i = 0; i < keys.size(); i++) {
				grouper.add(keys.get(i), values.get(i));
			}
			assertEquals(keys.size(), grouper.size());
			List<Integer> got = new ArrayList<>();
			grouper.drainInto(got);
			assertEquals(oldOrder(keys, values), got, "frame " + frame + " with " + types + " types");
			assertEquals(0, grouper.size());
		}
	}

	@Test
	void forgetKeysThenReuse() {
		HashOrderGrouper<Key, Integer> grouper = new HashOrderGrouper<>();
		Key a = new Key(5);
		Key b = new Key(21); // same bucket as a in a 16-slot table
		grouper.add(b, 1);
		grouper.add(a, 2);
		grouper.forgetKeys();
		grouper.add(a, 3);
		grouper.add(b, 4);
		grouper.add(a, 5);
		List<Integer> got = new ArrayList<>();
		grouper.drainInto(got);
		assertEquals(oldOrder(List.of(a, b, a), List.of(3, 4, 5)), got);
	}
}
