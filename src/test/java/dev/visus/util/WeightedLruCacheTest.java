package dev.visus.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** M5: the transform cache was bounded by entry count only, while its entries are whole shader programs. */
class WeightedLruCacheTest {
	private static WeightedLruCache<String, String> cache(int maxEntries, long maxWeight) {
		return new WeightedLruCache<>(maxEntries, maxWeight, String::length, String::length);
	}

	@Test
	void evictsLeastRecentlyUsedUntilUnderTheWeightLimit() {
		WeightedLruCache<String, String> cache = cache(100, 20);
		cache.put("a", "123456789");  // 10
		cache.put("b", "123456789");  // 10 -> 20, at the limit
		cache.get("a");                // a is now the most recent
		cache.put("c", "1234");        // 5 -> 25, so b goes

		assertNull(cache.get("b"));
		assertEquals("123456789", cache.get("a"));
		assertEquals("1234", cache.get("c"));
		assertEquals(15, cache.weight());
	}

	@Test
	void evictsByEntryCountToo() {
		WeightedLruCache<String, String> cache = cache(2, 1_000);
		cache.put("a", "x");
		cache.put("b", "x");
		cache.put("c", "x");

		assertNull(cache.get("a"));
		assertEquals(2, cache.size());
	}

	@Test
	void anEntryHeavierThanTheLimitIsNotStoredAndRemovesTheOldValue() {
		WeightedLruCache<String, String> cache = cache(10, 10);
		cache.put("k", "ok");
		cache.put("k", "far too long for this cache");

		assertNull(cache.get("k"));
		assertEquals(0, cache.weight());
	}

	@Test
	void replacingAKeyReplacesItsWeight() {
		WeightedLruCache<String, String> cache = cache(10, 100);
		cache.put("k", "12345");
		cache.put("k", "12");

		assertEquals(3, cache.weight());
		assertEquals("12", cache.get("k"));
	}

	@Test
	void clearEmptiesTheCache() {
		WeightedLruCache<String, String> cache = cache(10, 100);
		cache.put("k", "v");
		cache.clear();

		assertEquals(0, cache.size());
		assertEquals(0, cache.weight());
	}

	@Test
	void rejectsNonPositiveBounds() {
		assertThrows(IllegalArgumentException.class, () -> cache(0, 10));
		assertThrows(IllegalArgumentException.class, () -> cache(10, 0));
	}
}
