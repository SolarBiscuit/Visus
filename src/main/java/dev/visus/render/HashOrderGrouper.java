package dev.visus.render;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Groups values by key and drains them in the order a new {@link java.util.HashMap} filled with {@code computeIfAbsent}
 * would iterate its keys, without allocating once warm (V-36, Visus 0.10.0).
 *
 * <p>The entity-list sort built {@code new HashMap<EntityType, List<Entity>>()} with {@code computeIfAbsent} every
 * frame and then concatenated {@code values()}. Reusing one cleared HashMap would not keep that order: its table keeps
 * the capacity of the busiest frame, and the bucket of a key depends on the capacity. This class reproduces the order
 * of a fresh map instead, following what {@code HashMap.computeIfAbsent} does:
 * <ul>
 * <li>the table starts at 16 slots on the first call, and every call (for a new key or not) first doubles it if the map
 * already holds more than 3/4 of it, so the final size depends on the calls after the last new key too;</li>
 * <li>a new key goes to the head of its bucket, and resizes keep the order within a bucket, so a bucket iterates its
 * keys newest first;</li>
 * <li>iteration goes bucket by bucket.</li>
 * </ul>
 * So the keys are drained sorted by (bucket index at the final capacity, first insertion, newest first).
 *
 * <p>One case differs: when 8 or more keys share one bucket, HashMap doubles a table below 64 slots, or turns the
 * bucket into a tree (whose iteration order is not insertion order). With identity hash codes and the few dozen entity
 * types of a frame that does not happen in practice; if it did, the frame would only see its entity types in another
 * (still grouped) order. {@code HashOrderGrouperTest} compares with a real HashMap.
 *
 * <p>Not thread-safe; one instance per caller.
 */
public final class HashOrderGrouper<K, V> {
	private final Reference2ObjectOpenHashMap<K, ArrayList<V>> groups = new Reference2ObjectOpenHashMap<>();
	private final ArrayList<K> keys = new ArrayList<>();
	private long[] order = new long[16];
	private int capacity; // the table size the fresh HashMap would have now; 0 before the round's first call

	/** Adds {@code value} to the group of {@code key}. Keys are compared by identity, like EntityType in a HashMap. */
	public void add(K key, V value) {
		// HashMap.computeIfAbsent: create the 16-slot table, or double it if size > 0.75 * capacity, on every call.
		if (capacity == 0) {
			capacity = 16;
		} else if (keys.size() > capacity - (capacity >>> 2)) {
			capacity <<= 1;
		}
		ArrayList<V> group = groups.get(key);
		if (group == null) {
			group = new ArrayList<>();
			groups.put(key, group);
		}
		if (group.isEmpty()) {
			keys.add(key); // first value of this key in this round
		}
		group.add(value);
	}

	/** True when nothing was added since the last drain. */
	public boolean isEmpty() {
		return keys.isEmpty();
	}

	/** The number of values added since the last drain. */
	public int size() {
		int n = 0;
		for (int i = 0, k = keys.size(); i < k; i++) {
			n += groups.get(keys.get(i)).size();
		}
		return n;
	}

	/** Appends every value to {@code out}, grouped by key in fresh-HashMap order, and empties the groups. */
	public void drainInto(List<V> out) {
		int n = keys.size();
		int capacity = this.capacity;
		this.capacity = 0;
		if (n == 0) {
			return;
		}
		if (order.length < n) {
			order = new long[Math.max(n, order.length * 2)];
		}
		for (int i = 0; i < n; i++) {
			int h = keys.get(i).hashCode();
			int bucket = (h ^ (h >>> 16)) & (capacity - 1);
			order[i] = ((long) bucket << 32) | (n - 1 - i); // bucket first, then the newest key first
		}
		Arrays.sort(order, 0, n);
		for (int j = 0; j < n; j++) {
			ArrayList<V> group = groups.get(keys.get(n - 1 - (int) order[j]));
			for (int i = 0, m = group.size(); i < m; i++) {
				out.add(group.get(i));
			}
			group.clear(); // drop the references until the next round
		}
		keys.clear();
	}

	/** Forgets every key (for example when the world changes), so the map does not keep old keys alive. */
	public void forgetKeys() {
		groups.clear();
		keys.clear();
		capacity = 0;
	}
}
