package dev.visus.util;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ToLongFunction;

/**
 * A least-recently-used cache bounded by entry count and by total weight (M5).
 *
 * <p>The transform cache was an LRU of 400 entries. Each entry holds a program's full preprocessed sources and its
 * transformed output, so the bound by count alone let it keep tens of megabytes of strings for the whole session. This
 * one evicts the least recently used entries until both bounds hold. An entry heavier than the weight limit on its own
 * is not stored.
 *
 * <p>Methods are synchronized: transforms run on the render thread today, and the planned worker pool (roadmap 0.6,
 * "Fast load") must not be able to corrupt it.
 */
public final class WeightedLruCache<K, V> {
	private final LinkedHashMap<K, Entry<V>> map = new LinkedHashMap<>(64, 0.75f, true);
	private final int maxEntries;
	private final long maxWeight;
	private final ToLongFunction<? super K> keyWeight;
	private final ToLongFunction<? super V> valueWeight;
	private long weight;

	public WeightedLruCache(int maxEntries, long maxWeight, ToLongFunction<? super K> keyWeight, ToLongFunction<? super V> valueWeight) {
		if (maxEntries <= 0 || maxWeight <= 0) {
			throw new IllegalArgumentException("Bounds must be positive: " + maxEntries + ", " + maxWeight);
		}

		this.maxEntries = maxEntries;
		this.maxWeight = maxWeight;
		this.keyWeight = keyWeight;
		this.valueWeight = valueWeight;
	}

	/** The cached value, or null. A hit makes the entry the most recently used. */
	public synchronized V get(K key) {
		Entry<V> entry = map.get(key);
		return entry != null ? entry.value : null;
	}

	public synchronized void put(K key, V value) {
		long entryWeight = keyWeight.applyAsLong(key) + (value != null ? valueWeight.applyAsLong(value) : 0L);
		Entry<V> previous = map.remove(key);

		if (previous != null) {
			weight -= previous.weight;
		}

		if (entryWeight > maxWeight) {
			return;
		}

		map.put(key, new Entry<>(value, entryWeight));
		weight += entryWeight;
		evict();
	}

	public synchronized void clear() {
		map.clear();
		weight = 0;
	}

	public synchronized int size() {
		return map.size();
	}

	public synchronized long weight() {
		return weight;
	}

	/** Goes through the entries without using them: the first answer that is not null, or null. */
	public synchronized <R> R search(java.util.function.BiFunction<? super K, ? super V, R> question) {
		for (Map.Entry<K, Entry<V>> entry : map.entrySet()) {
			R answer = question.apply(entry.getKey(), entry.getValue().value);
			if (answer != null) return answer;
		}
		return null;
	}

	private void evict() {
		Iterator<Map.Entry<K, Entry<V>>> eldest = map.entrySet().iterator();

		while ((map.size() > maxEntries || weight > maxWeight) && eldest.hasNext()) {
			weight -= eldest.next().getValue().weight;
			eldest.remove();
		}
	}

	private record Entry<V>(V value, long weight) {
	}
}
