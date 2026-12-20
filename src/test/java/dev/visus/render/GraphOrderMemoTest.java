package dev.visus.render;

import de.odysseus.ithaka.digraph.Digraphs;
import de.odysseus.ithaka.digraph.MapDigraph;
import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSet;
import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSetPolicy;
import de.odysseus.ithaka.digraph.util.fas.SimpleFeedbackArcSetProvider;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** V-43 (Visus 0.11.0): a remembered render order must be the one the search would give for the same graph. */
class GraphOrderMemoTest {
	private boolean hadCycles;

	/** The 0.10.0 path. Breaks the graph's cycles. */
	private List<String> search(MapDigraph<String> graph) {
		FeedbackArcSet<String> arcs = new SimpleFeedbackArcSetProvider().getFeedbackArcSet(graph, graph, FeedbackArcSetPolicy.MIN_WEIGHT);
		hadCycles = arcs.getEdgeCount() > 0;
		for (String source : arcs.vertices()) {
			for (String target : arcs.targets(source)) {
				graph.remove(source, target);
			}
		}
		return Digraphs.toposort(graph, false);
	}

	private static MapDigraph<String> graph(Object... sourceTargetWeight) {
		MapDigraph<String> g = new MapDigraph<>();
		for (int i = 0; i < sourceTargetWeight.length; i += 3) {
			String source = (String) sourceTargetWeight[i];
			g.add(source);
			if (sourceTargetWeight[i + 1] != null) {
				g.putInt(source, (String) sourceTargetWeight[i + 1], (int) sourceTargetWeight[i + 2]);
			}
		}
		return g;
	}

	private static void fill(MapDigraph<String> g, String[] names, long seed, int extraWeight) {
		Random r = new Random(seed);
		g.clear();
		int types = 1 + r.nextInt(12);
		for (int group = r.nextInt(14); group >= 0; group--) {
			String previous = null;
			for (int i = r.nextInt(6); i >= 0; i--) {
				String type = names[r.nextInt(types)];
				g.add(type);
				if (previous != null) {
					g.putInt(previous, type, g.getInt(previous, type, 0) + 1 + (extraWeight > 0 ? r.nextInt(extraWeight) : 0));
				}
				previous = type;
			}
		}
	}

	@Test
	void everyFrameOrdersLikeAFreshSearch() {
		String[] names = new String[12];
		for (int i = 0; i < names.length; i++) {
			names[i] = "t" + i;
		}
		Random random = new Random(43);
		GraphOrderMemo<String> memo = new GraphOrderMemo<>();
		MapDigraph<String> reused = new MapDigraph<>();
		int hits = 0;
		int cyclicHits = 0;
		int weightOnlyHits = 0;
		long seed = 0;

		for (int frame = 0; frame < 1500; frame++) {
			// A steady view repeats a graph; a moving one changes it, sometimes only in its weights.
			int kind = random.nextInt(4);
			if (kind == 0) {
				seed = frame;
			}
			fill(reused, names, seed, kind == 1 ? 5 : 0);
			MapDigraph<String> fresh = new MapDigraph<>(); // not Digraphs.copy, which reorders the vertices
			fill(fresh, names, seed, kind == 1 ? 5 : 0);
			List<String> expected = search(fresh);

			boolean hit = memo.matches(reused);
			if (hit) {
				hits++;
				cyclicHits += hadCycles ? 1 : 0;
				weightOnlyHits += kind == 1 ? 1 : 0;
			} else {
				List<String> order = search(reused);
				memo.store(order, hadCycles);
			}
			assertEquals(expected, memo.order(), "frame " + frame + (hit ? " (reused)" : ""));
		}
		assertTrue(hits > 300 && cyclicHits > 50 && weightOnlyHits > 20, hits + "/" + cyclicHits + "/" + weightOnlyHits);
	}

	@Test
	void weightsCountOnlyWhenTheGraphHadCycles() {
		GraphOrderMemo<String> memo = new GraphOrderMemo<>();
		assertFalse(memo.matches(graph("a", "b", 1)));
		memo.store(List.of("a", "b"), false);
		assertTrue(memo.matches(graph("a", "b", 9)));

		assertFalse(memo.matches(graph("a", "b", 3, "b", "a", 1)));
		memo.store(search(graph("a", "b", 3, "b", "a", 1)), true);
		assertEquals(List.of("a", "b"), memo.order());
		// The weights decide which edge goes, so the order turns around.
		assertFalse(memo.matches(graph("a", "b", 1, "b", "a", 3)));
		assertEquals(List.of("b", "a"), search(graph("a", "b", 1, "b", "a", 3)));
	}

	@Test
	void anyOtherDifferenceIsAMiss() {
		GraphOrderMemo<String> memo = new GraphOrderMemo<>();
		assertFalse(memo.matches(new MapDigraph<>()), "nothing stored yet");
		memo.matches(graph("a", "b", 1, "c", null, 0));
		memo.store(List.of("a", "b", "c"), false);
		assertTrue(memo.matches(graph("a", "b", 1, "c", null, 0)));
		assertFalse(memo.matches(graph("a", "b", 1)), "a type is gone");
		assertFalse(memo.matches(graph("a", "c", 1, "b", null, 0)), "another target");
		assertFalse(memo.matches(graph("a", null, 0, "b", null, 0, "c", null, 0)), "no edge");
		assertFalse(memo.matches(graph("c", null, 0, "a", "b", 1)), "another vertex order");
		// Equal but not the same object: the old order would hand out last frame's object.
		assertFalse(memo.matches(graph(new String("a"), "b", 1, "c", null, 0)));
		assertTrue(memo.matches(graph("a", "b", 1, "c", null, 0)), "misses do not disturb the stored graph");
		memo.forget();
		assertFalse(memo.matches(graph("a", "b", 1, "c", null, 0)));
		assertEquals(new ArrayList<>(), memo.order());
	}
}
