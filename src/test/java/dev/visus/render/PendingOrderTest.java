package dev.visus.render;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** V-70: geometry added between the opaque and the translucent entity draws must not remove what still waits. */
class PendingOrderTest {
	private static final ToIntFunction<String> RANK = s -> s.charAt(0) - '0';

	private static List<String> merge(List<String> pending, List<String> fresh) {
		List<String> out = new ArrayList<>(pending);
		PendingOrder.merge(out, fresh, RANK);
		return out;
	}

	@Test
	void theUsualFrameHasNothingPending() {
		assertEquals(List.of("0a", "2b", "2a"), merge(List.of(), List.of("0a", "2b", "2a")));
	}

	@Test
	void waitingTypesStayAndNewOnesFollowInTheirRank() {
		assertEquals(List.of("2glass", "2slime", "2item", "3glint", "5lines"),
			merge(List.of("2glass", "2slime", "3glint"), List.of("2item", "5lines")));
	}

	@Test
	void aTypeInBothKeepsItsPlace() {
		assertEquals(List.of("2glass", "2slime", "2item"), merge(List.of("2glass", "2slime"), List.of("2slime", "2item", "2glass")));
	}

	@Test
	void newOpaqueGeometryGoesBeforeWaitingTranslucents() {
		assertEquals(List.of("0item", "1decal", "2glass"), merge(List.of("2glass"), List.of("0item", "1decal")));
	}
}
