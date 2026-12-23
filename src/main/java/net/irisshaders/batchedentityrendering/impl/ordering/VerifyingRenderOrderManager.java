package net.irisshaders.batchedentityrendering.impl.ordering;

import dev.visus.uniforms.VerifyLog;

import java.util.ArrayList;
import java.util.List;

/** For tests ({@code -Dvisus.order.verify=true}): the sort-key order, compared with the graph's every time. */
public class VerifyingRenderOrderManager extends GroupedRenderOrderManager {
	public static final boolean ENABLED = Boolean.getBoolean("visus.order.verify");
	public static final VerifyLog VERIFIED = new VerifyLog("entity render order");

	public VerifyingRenderOrderManager() {
		super(Both::new);
	}

	private static final class Both<T> implements TypeOrder<T> {
		private final TypeOrder<T> actual = new SortKeyOrder<>();
		private final TypeOrder<T> expected = new GraphOrder<>();

		@Override
		public void add(T type, T previous) {
			actual.add(type, previous);
			expected.add(type, previous);
		}

		@Override
		public void appendOrder(List<T> out) {
			List<T> a = new ArrayList<>();
			List<T> e = new ArrayList<>();
			actual.appendOrder(a);
			expected.appendOrder(e);
			if (!e.isEmpty() || !a.isEmpty()) {
				VERIFIED.check(a.equals(e), () -> a + "\ninstead of " + e);
			}
			out.addAll(a);
		}

		@Override
		public void clear() {
			actual.clear();
			expected.clear();
		}

		@Override
		public void forget() {
			actual.forget();
			expected.forget();
		}
	}
}
