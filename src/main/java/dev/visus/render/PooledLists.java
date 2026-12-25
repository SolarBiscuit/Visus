package dev.visus.render;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.function.Consumer;

/** Visus (V-36): a list of values per key, in the order they were added, with the lists reused from frame to frame. */
public final class PooledLists<K, V> {
	// Only looked up, never iterated for order.
	private final Object2ObjectOpenHashMap<K, ArrayList<V>> lists = new Object2ObjectOpenHashMap<>();
	private final ArrayDeque<ArrayList<V>> pool = new ArrayDeque<>();
	private final Consumer<ArrayList<V>> recycler = this::recycle; // one for all calls: a loop makes an iterator each time

	public void add(K key, V value) {
		ArrayList<V> list = lists.get(key);
		if (list == null) {
			list = pool.isEmpty() ? new ArrayList<>() : pool.pop();
			lists.put(key, list);
		}
		list.add(value);
	}

	/** The key's values, or null. Valid until {@link #remove} or {@link #clear}. */
	public ArrayList<V> get(K key) {
		return lists.get(key);
	}

	public void remove(K key) {
		recycle(lists.remove(key));
	}

	public void clear() {
		if (lists.isEmpty()) {
			return;
		}
		lists.values().forEach(recycler);
		lists.clear();
	}

	private void recycle(ArrayList<V> list) {
		if (list != null) {
			list.clear();
			pool.push(list);
		}
	}
}
