package de.odysseus.ithaka.digraph;

import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSet;
import de.odysseus.ithaka.digraph.util.fas.FeedbackArcSetPolicy;
import de.odysseus.ithaka.digraph.util.fas.SimpleFeedbackArcSetProvider;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * V-36 (Visus 0.10.0): the translucency ordering graph is cleared and reused each frame instead of rebuilt. A cleared
 * graph must order the next frame exactly like a new one: same vertices, same feedback arc set, same toposort.
 */
class MapDigraphReuseTest {
	/** The old per-frame path: a new graph, get/put with OptionalInt. */
	private static void beginOld(MapDigraph<String> graph, String previous, String type) {
		graph.add(type);
		if (previous != null) {
			int weight = graph.get(previous, type).orElse(0);
			graph.put(previous, type, weight + 1);
		}
	}

	private static void beginNew(MapDigraph<String> graph, String previous, String type) {
		graph.add(type);
		if (previous != null) {
			int weight = graph.getInt(previous, type, 0);
			graph.putInt(previous, type, weight + 1);
		}
	}

	private static List<String> order(MapDigraph<String> graph) {
		FeedbackArcSet<String> arcs = new SimpleFeedbackArcSetProvider().getFeedbackArcSet(graph, graph, FeedbackArcSetPolicy.MIN_WEIGHT);
		for (String source : arcs.vertices()) {
			for (String target : arcs.targets(source)) {
				graph.remove(source, target);
			}
		}
		return Digraphs.toposort(graph, false);
	}

	@Test
	void aClearedGraphOrdersLikeANewOne() {
		Random random = new Random(42);
		MapDigraph<String> reused = new MapDigraph<>();

		for (int frame = 0; frame < 400; frame++) {
			MapDigraph<String> fresh = new MapDigraph<>();
			reused.clear();
			int types = 1 + random.nextInt(frame % 3 == 0 ? 40 : 8);
			int groups = random.nextInt(30);
			for (int g = 0; g < groups; g++) {
				String previous = null;
				int length = 1 + random.nextInt(6);
				for (int i = 0; i < length; i++) {
					String type = "t" + random.nextInt(types);
					beginOld(fresh, previous, type);
					beginNew(reused, previous, type);
					previous = type;
				}
			}

			assertEquals(fresh.getVertexCount(), reused.getVertexCount());
			assertEquals(fresh.getEdgeCount(), reused.getEdgeCount());
			List<String> freshVertices = new ArrayList<>();
			fresh.vertices().forEach(freshVertices::add);
			List<String> reusedVertices = new ArrayList<>();
			reused.vertices().forEach(reusedVertices::add);
			assertEquals(freshVertices, reusedVertices, "vertex order, frame " + frame);
			for (String v : freshVertices) {
				for (String t : fresh.targets(v)) {
					assertEquals(fresh.get(v, t), reused.get(v, t));
				}
			}
			assertEquals(order(fresh), order(reused), "render order, frame " + frame);
		}
	}

	@Test
	void getIntAndPutIntMatchTheOptionalForms() {
		MapDigraph<String> graph = new MapDigraph<>();
		assertEquals(-7, graph.getInt("a", "b", -7));
		graph.putInt("a", "b", 3);
		assertEquals(3, graph.getInt("a", "b", 0));
		assertEquals(3, graph.get("a", "b").getAsInt());
		assertEquals(1, graph.getEdgeCount());
		graph.putInt("a", "b", 4);
		assertEquals(1, graph.getEdgeCount());
		assertEquals(2, graph.getVertexCount());
		graph.clear();
		assertEquals(0, graph.getVertexCount());
		assertEquals(0, graph.getEdgeCount());
		assertEquals(-1, graph.getInt("a", "b", -1));
	}
}
