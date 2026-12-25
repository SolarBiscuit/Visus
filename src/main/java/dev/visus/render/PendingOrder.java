package dev.visus.render;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Visus 0.12.0 (V-70): joins the draw order of geometry that is still waiting with the order of geometry added after it.
 * No Minecraft types, so it is unit-tested directly.
 */
public final class PendingOrder {
	private PendingOrder() {
	}

	/**
	 * Adds every element of {@code fresh} that {@code pending} does not hold yet. Each goes behind the last pending element
	 * of the same or a lower rank, so ranks stay ascending and neither list's own order within a rank changes.
	 */
	public static <T> void merge(List<T> pending, List<T> fresh, ToIntFunction<T> rank) {
		if (pending.isEmpty()) {
			for (int i = 0, n = fresh.size(); i < n; i++) {
				pending.add(fresh.get(i)); // addAll copies the list into an array first
			}
			return;
		}
		for (int i = 0, n = fresh.size(); i < n; i++) {
			T element = fresh.get(i);
			if (pending.contains(element)) {
				continue;
			}
			int own = rank.applyAsInt(element);
			int at = pending.size();
			while (at > 0 && rank.applyAsInt(pending.get(at - 1)) > own) {
				at--;
			}
			pending.add(at, element);
		}
	}
}
