package dev.visus.render;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** V-35 (Visus 0.10.0): the render id cache gives the id-map's answer, and forgets it when the map changes. */
class RenderIdsCacheTest {
	private static Object2IntOpenHashMap<NamespacedId> map(String name, int id) {
		Object2IntOpenHashMap<NamespacedId> m = new Object2IntOpenHashMap<>();
		m.defaultReturnValue(-1);
		m.put(new NamespacedId("minecraft", name), id);
		return m;
	}

	@Test
	void sameIdAsTheMapAndLooksUpOnce() {
		AtomicInteger lookups = new AtomicInteger();
		RenderIds.Cache<String> cache = new RenderIds.Cache<>(k -> {
			lookups.incrementAndGet();
			return new NamespacedId("minecraft", k);
		});
		Object2IntOpenHashMap<NamespacedId> ids = map("zombie", 7);
		String zombie = "zombie";
		String pig = "pig";

		assertEquals(7, cache.get(ids, zombie));
		assertEquals(7, cache.get(ids, zombie));
		assertEquals(-1, cache.get(ids, pig)); // missing from the pack's map: its default, cached too
		assertEquals(-1, cache.get(ids, pig));
		assertEquals(2, lookups.get());
	}

	@Test
	void aNewMapClearsTheCache() {
		RenderIds.Cache<String> cache = new RenderIds.Cache<>(k -> new NamespacedId("minecraft", k));
		String zombie = "zombie";
		assertEquals(7, cache.get(map("zombie", 7), zombie));
		assertEquals(9, cache.get(map("zombie", 9), zombie)); // a pack reload builds a new id map
		assertEquals(1, cache.size());
	}

	@Test
	void anIdEqualToTheMissingMarkerIsStillCached() {
		AtomicInteger lookups = new AtomicInteger();
		RenderIds.Cache<String> cache = new RenderIds.Cache<>(k -> {
			lookups.incrementAndGet();
			return new NamespacedId("minecraft", k);
		});
		Object2IntOpenHashMap<NamespacedId> ids = map("odd", Integer.MIN_VALUE);
		String odd = "odd";
		assertEquals(Integer.MIN_VALUE, cache.get(ids, odd));
		assertEquals(Integer.MIN_VALUE, cache.get(ids, odd));
		assertEquals(1, lookups.get());
	}

	@Test
	void sizeIsBounded() {
		RenderIds.Cache<String> cache = new RenderIds.Cache<>(k -> new NamespacedId("minecraft", k));
		Object2IntOpenHashMap<NamespacedId> ids = map("x", 1);
		for (int i = 0; i < RenderIds.Cache.MAX_ENTRIES * 2 + 5; i++) {
			cache.get(ids, new String("x")); // a new key object each time
		}
		assertEquals(true, cache.size() <= RenderIds.Cache.MAX_ENTRIES);
	}

	@Test
	void theLimitIsPerCache() {
		RenderIds.Cache<String> cache = new RenderIds.Cache<>(k -> new NamespacedId("minecraft", "x"), RenderIds.Cache.MAX_ENTRIES * 2);
		Object2IntOpenHashMap<NamespacedId> ids = map("x", 1);
		for (int i = 0; i < RenderIds.Cache.MAX_ENTRIES + 10; i++) cache.get(ids, new String("x"));
		assertEquals(RenderIds.Cache.MAX_ENTRIES + 10, cache.size());
	}
}
