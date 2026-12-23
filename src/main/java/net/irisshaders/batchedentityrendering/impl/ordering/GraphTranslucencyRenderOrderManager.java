package net.irisshaders.batchedentityrendering.impl.ordering;

/**
 * Oculus's render order, see {@link GraphOrder}. Since Visus 0.14.0 only with {@code batching.order=graph}, and the
 * reference for {@link SortKeyRenderOrderManager}.
 */
public class GraphTranslucencyRenderOrderManager extends GroupedRenderOrderManager {
	public GraphTranslucencyRenderOrderManager() {
		super(GraphOrder::new);
	}
}
