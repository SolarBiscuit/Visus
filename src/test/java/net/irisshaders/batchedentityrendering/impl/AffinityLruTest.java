package net.irisshaders.batchedentityrendering.impl;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import org.junit.jupiter.api.Test;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * V-36 (Visus 0.10.0): FullyBufferedMultiBufferSource's buffer affinities moved from an access-order LinkedHashMap to
 * an Object2IntLinkedOpenHashMap. Both versions of the getBuffer lookup must hand out the same builder for every call.
 */
class AffinityLruTest {
	private static final int BUILDERS = 32;

	/** The pre-0.10.0 code. */
	private static int oldAffinity(LinkedHashMap<String, Integer> affinities, String type) {
		Integer affinity = affinities.get(type);
		if (affinity == null) {
			if (affinities.size() < BUILDERS) {
				affinity = affinities.size();
			} else {
				Iterator<Map.Entry<String, Integer>> iterator = affinities.entrySet().iterator();
				Map.Entry<String, Integer> evicted = iterator.next();
				iterator.remove();
				affinities.remove(evicted.getKey());
				affinity = evicted.getValue();
			}
			affinities.put(type, affinity);
		}
		return affinity;
	}

	/** The 0.10.0 code. */
	private static int newAffinity(Object2IntLinkedOpenHashMap<String> affinities, String type) {
		int affinity = affinities.getAndMoveToLast(type);
		if (affinity == -1) {
			if (affinities.size() < BUILDERS) {
				affinity = affinities.size();
			} else {
				affinity = affinities.removeFirstInt();
			}
			affinities.put(type, affinity);
		}
		return affinity;
	}

	@Test
	void sameBuilderForEveryCall() {
		Random random = new Random(7);
		LinkedHashMap<String, Integer> old = new LinkedHashMap<>(32, 0.75F, true);
		Object2IntLinkedOpenHashMap<String> now = new Object2IntLinkedOpenHashMap<>(32, 0.75F);
		now.defaultReturnValue(-1);

		for (int frame = 0; frame < 200; frame++) {
			int types = 1 + random.nextInt(frame % 4 == 0 ? 80 : 20); // some frames overflow the 32 builders
			int calls = random.nextInt(500);
			for (int c = 0; c < calls; c++) {
				String type = "type" + random.nextInt(types);
				assertEquals(oldAffinity(old, type), newAffinity(now, type), "frame " + frame + " call " + c);
			}
			old.clear(); // readyUp clears the affinities every frame
			now.clear();
		}
	}
}
