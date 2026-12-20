package dev.visus.render;

import de.odysseus.ithaka.digraph.MapDigraph;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * V-43 (Visus 0.11.0): remembers the order the last translucency graph gave, and gives it again while the graph stays
 * the same. Ordering a graph with cycles runs a feedback arc set search that allocated ~25 MB/s in a busy view.
 *
 * <p>The search is deterministic, so an identical graph has an identical order. Identical means the same vertex
 * objects and the same edges, both in iteration order. Weights count only if the graph had cycles: without cycles
 * nothing reads them. Any other graph is a miss, and the caller runs the search as before.</p>
 *
 * <p>Use: {@link #matches}; on false, order the graph and call {@link #store}. Allocates only when its arrays grow.</p>
 */
public final class GraphOrderMemo<V> implements MapDigraph.Visitor<V> {
	/** Marks a vertex in the weight array; edge weights are never negative here. */
	private static final int VERTEX = -1;

	// The graph as one sequence: each vertex followed by the targets of its edges.
	private Object[] lastNodes = new Object[32];
	private int[] lastWeights = new int[32];
	private int lastLength = -1;
	private boolean lastHadCycles;
	private final ArrayList<V> lastOrder = new ArrayList<>();

	private Object[] nodes = new Object[32];
	private int[] weights = new int[32];
	private int length;

	/** Reads {@code graph} and returns true if {@link #order()} is its order. Does not change the graph. */
	public boolean matches(MapDigraph<V> graph) {
		int previousLength = length;
		length = 0;
		graph.visit(this);
		if (length < previousLength) {
			Arrays.fill(nodes, length, previousLength, null);
		}

		if (length != lastLength) {
			return false;
		}
		for (int i = 0; i < length; i++) {
			if (nodes[i] != lastNodes[i]) {
				return false;
			}
			int a = weights[i];
			int b = lastWeights[i];
			if (a != b && (lastHadCycles || a == VERTEX || b == VERTEX)) {
				return false;
			}
		}
		return true;
	}

	/** Keeps {@code order} for the graph last passed to {@link #matches}. */
	public void store(List<V> order, boolean hadCycles) {
		Object[] n = lastNodes;
		lastNodes = nodes;
		nodes = n;
		int[] w = lastWeights;
		lastWeights = weights;
		weights = w;
		int l = Math.max(lastLength, 0);
		lastLength = length;
		length = l;
		lastHadCycles = hadCycles;

		lastOrder.clear();
		for (int i = 0, size = order.size(); i < size; i++) {
			lastOrder.add(order.get(i));
		}
	}

	public List<V> order() {
		return lastOrder;
	}

	/** Drops every reference, so nothing from an unloaded pipeline is kept. The next graph is a miss. */
	public void forget() {
		Arrays.fill(lastNodes, null);
		Arrays.fill(nodes, null);
		lastLength = -1;
		length = 0;
		lastOrder.clear();
	}

	@Override
	public void vertex(V vertex) {
		add(vertex, VERTEX);
	}

	@Override
	public void edge(V target, int weight) {
		add(target, weight);
	}

	private void add(Object node, int weight) {
		if (length == nodes.length) {
			nodes = Arrays.copyOf(nodes, length * 2);
			weights = Arrays.copyOf(weights, length * 2);
		}
		nodes[length] = node;
		weights[length++] = weight;
	}
}
