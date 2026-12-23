package net.irisshaders.batchedentityrendering.impl.ordering;

import de.odysseus.ithaka.digraph.MapDigraph;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Visus 0.14.0: the order {@link GraphOrder} gives, without a graph library.
 *
 * <p>Each type gets a number when it is first used, and each step from one type to the next inside an entity group a
 * link, all in flat arrays. A depth-first walk over the links, from the same types in the same sequence as the graph's
 * topological sort, gives the same order, which {@code SortKeyOrderTest} checks.
 *
 * <p>If the links form a cycle (two entities use two types in opposite order), some links must be ignored, and which
 * ones is the graph library's choice. That batch is handed to it. The result is remembered (V-43), so a cycle that
 * stays costs one search.
 */
final class SortKeyOrder<T> implements TypeOrder<T> {
	private GraphOrder<T> graph;

	private final Object2IntOpenHashMap<T> ids = new Object2IntOpenHashMap<>();
	private Links<T> now = new Links<>();
	// The links of the last frame, and the order they gave.
	private Links<T> last = new Links<>();
	private boolean remembered;
	private boolean lastHadCycle;
	private final ArrayList<T> order = new ArrayList<>();

	// The type used last: entity after entity asks for the same one.
	private T recent;
	private int recentId;

	private byte[] visited = new byte[16];
	private int[] finished = new int[16];
	private int finishedCount;

	SortKeyOrder() {
		ids.defaultReturnValue(-1);
	}

	@Override
	public void add(T type, T previous) {
		int id = type == recent ? recentId : idOf(type);
		if (previous != null) {
			// The previous type can be missing: a batch drawn in the middle of a group clears the types, not the group.
			now.link(previous == recent ? recentId : idOf(previous), id);
		}
		recent = type;
		recentId = id;
	}

	private int idOf(T type) {
		int id = ids.getInt(type);
		if (id < 0) {
			id = now.addType(type);
			ids.put(type, id);
		}
		return id;
	}

	@Override
	public void clear() {
		if (now.count != 0) {
			ids.clear();
			now.clear();
		}
		recent = null;
	}

	@Override
	public void forget() {
		last.clear();
		order.clear();
		remembered = false;
	}

	@Override
	public void appendOrder(List<T> out) {
		if (now.count == 0) {
			return;
		}
		if (!remembered || !now.sameAs(last, lastHadCycle)) {
			order.clear();
			lastHadCycle = !walk();
			if (lastHadCycle) {
				if (graph == null) {
					graph = new GraphOrder<>();
				}
				graph.order(now.toGraph(), order);
			}
			last.copyFrom(now);
			remembered = true;
		}
		for (int i = 0, n = order.size(); i < n; i++) {
			out.add(order.get(i));
		}
	}

	/** Fills {@link #order} and returns true, or returns false if the links have a cycle. */
	private boolean walk() {
		if (visited.length < now.count) {
			visited = new byte[now.types.length];
			finished = new int[now.types.length];
		}
		Arrays.fill(visited, 0, now.count, (byte) 0);
		finishedCount = 0;
		for (int i = 0; i < now.count; i++) {
			if (visited[i] == 0 && !walk(i)) {
				return false;
			}
		}
		for (int i = finishedCount - 1; i >= 0; i--) {
			order.add(now.types[finished[i]]);
		}
		return true;
	}

	private boolean walk(int id) {
		visited[id] = 1; // on the path from the start
		int[] targets = now.targets[id];
		for (int i = 0, n = now.degree[id]; i < n; i++) {
			int target = targets[i];
			if (target == id) {
				continue; // a type after itself orders nothing
			}
			if (visited[target] == 1 || visited[target] == 0 && !walk(target)) {
				return false;
			}
		}
		visited[id] = 2;
		finished[finishedCount++] = id;
		return true;
	}

	/** Types by number, and the links from each: target and how often, in the sequence they first appeared. */
	private static final class Links<T> {
		@SuppressWarnings("unchecked")
		T[] types = (T[]) new Object[16];
		int[][] targets = new int[16][];
		int[][] weights = new int[16][];
		int[] degree = new int[16];
		int count;

		int addType(T type) {
			grow(count + 1);
			types[count] = type;
			return count++;
		}

		private void grow(int size) {
			if (size > types.length) {
				int length = Math.max(size, types.length * 2);
				types = Arrays.copyOf(types, length);
				targets = Arrays.copyOf(targets, length);
				weights = Arrays.copyOf(weights, length);
				degree = Arrays.copyOf(degree, length);
			}
		}

		void link(int source, int target) {
			int[] t = targets[source];
			int n = degree[source];
			for (int i = 0; i < n; i++) {
				if (t[i] == target) {
					weights[source][i]++;
					return;
				}
			}
			ensureDegree(source, n + 1);
			targets[source][n] = target;
			weights[source][n] = 1;
			degree[source] = n + 1;
		}

		private void ensureDegree(int source, int size) {
			if (targets[source] == null) {
				targets[source] = new int[Math.max(4, size)];
				weights[source] = new int[Math.max(4, size)];
			} else if (targets[source].length < size) {
				int length = Math.max(size, targets[source].length * 2);
				targets[source] = Arrays.copyOf(targets[source], length);
				weights[source] = Arrays.copyOf(weights[source], length);
			}
		}

		void clear() {
			Arrays.fill(types, 0, count, null);
			Arrays.fill(degree, 0, count, 0);
			count = 0;
		}

		/** Same types and links in the same sequence. How often a link was used matters only for breaking cycles. */
		boolean sameAs(Links<T> other, boolean withWeights) {
			if (count != other.count) {
				return false;
			}
			for (int i = 0; i < count; i++) {
				int n = degree[i];
				if (types[i] != other.types[i] || n != other.degree[i]) {
					return false;
				}
				for (int j = 0; j < n; j++) {
					if (targets[i][j] != other.targets[i][j] || withWeights && weights[i][j] != other.weights[i][j]) {
						return false;
					}
				}
			}
			return true;
		}

		void copyFrom(Links<T> other) {
			clear();
			grow(other.count);
			count = other.count;
			System.arraycopy(other.types, 0, types, 0, count);
			for (int i = 0; i < count; i++) {
				int n = other.degree[i];
				degree[i] = n;
				if (n > 0) {
					ensureDegree(i, n);
					System.arraycopy(other.targets[i], 0, targets[i], 0, n);
					System.arraycopy(other.weights[i], 0, weights[i], 0, n);
				}
			}
		}

		MapDigraph<T> toGraph() {
			MapDigraph<T> graph = new MapDigraph<>();
			for (int i = 0; i < count; i++) {
				graph.add(types[i]);
			}
			for (int i = 0; i < count; i++) {
				for (int j = 0; j < degree[i]; j++) {
					graph.putInt(types[i], types[targets[i][j]], weights[i][j]);
				}
			}
			return graph;
		}
	}
}
