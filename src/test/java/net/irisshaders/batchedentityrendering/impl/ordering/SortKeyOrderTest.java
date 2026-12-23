package net.irisshaders.batchedentityrendering.impl.ordering;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Visus 0.14.0: the sort-key order is the graph's order, for every sequence of draws. Types are strings here. */
class SortKeyOrderTest {
	private final GraphOrder<String> graph = new GraphOrder<>();
	private final SortKeyOrder<String> keys = new SortKeyOrder<>();

	private void add(String type, String previous) {
		graph.add(type, previous);
		keys.add(type, previous);
	}

	/** One entity group, as the manager reports it: each type with the one before. */
	private void entity(String... types) {
		String previous = null;
		for (String type : types) {
			add(type, previous);
			previous = type;
		}
	}

	private void clear() {
		graph.clear();
		keys.clear();
	}

	private List<String> assertSameOrder(String when) {
		List<String> expected = new ArrayList<>();
		List<String> order = new ArrayList<>();
		graph.appendOrder(expected);
		keys.appendOrder(order);
		assertEquals(expected, order, when);
		return order;
	}

	@Test
	void typesOfOneGroupKeepTheirSequence() {
		add("c", null);
		entity("a", "b", "c");
		assertEquals(List.of("a", "b", "c"), assertSameOrder("one group"));
	}

	@Test
	void aCycleIsBrokenAsTheGraphBreaksIt() {
		for (int frame = 0; frame < 3; frame++) {
			entity("a", "b", "c");
			entity("c", "a");
			for (int i = 0; i < frame; i++) entity("c", "a"); // other weights: the memo must not answer
			entity("a", "b");
			entity("b", "a", "a");
			assertEquals(3, assertSameOrder("cycle, frame " + frame).size());
			clear();
		}
	}

	@Test
	void aTypeBeforeTheClearComesBackAsPrevious() {
		// A batch drawn in the middle of a group clears the types but not the group.
		entity("a", "b");
		clear();
		add("c", "b");
		assertEquals(List.of("b", "c"), assertSameOrder("after a clear"));
	}

	@Test
	void randomFramesGiveTheGraphsOrder() {
		Random random = new Random(14);
		int cyclic = 0;
		int repeated = 0;
		for (int scene = 0; scene < 4000; scene++) {
			String[] types = new String[1 + random.nextInt(24)];
			for (int i = 0; i < types.length; i++) types[i] = "t" + i;
			boolean anySequence = random.nextInt(3) == 0; // else entities agree on one, so there is no cycle
			for (int frame = 0; frame < 6; frame++) {
				boolean again = random.nextInt(3) == 0;
				frame(new Random(again ? scene : random.nextLong()), types, anySequence);
				assertSameOrder("scene " + scene + ", frame " + frame);
				clear();
				if (anySequence && types.length > 2) cyclic++;
				if (again) repeated++;
				if (random.nextInt(10) == 0) {
					graph.forget();
					keys.forget();
				}
			}
		}
		assertTrue(cyclic > 1000 && repeated > 1000, cyclic + ", " + repeated);
	}

	private void frame(Random r, String[] types, boolean anySequence) {
		for (int entity = 0, n = r.nextInt(14); entity < n; entity++) {
			boolean grouped = r.nextInt(5) != 0;
			String previous = null;
			int at = 0;
			for (int part = 0, parts = 1 + r.nextInt(6); part < parts; part++) {
				at = anySequence ? r.nextInt(types.length) : Math.min(types.length - 1, at + r.nextInt(3));
				add(types[at], previous);
				if (grouped) previous = types[at];
				if (r.nextInt(60) == 0) clear(); // drawn in the middle of a group
			}
		}
	}
}
