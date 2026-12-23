package net.irisshaders.batchedentityrendering.impl.ordering;

/** Visus 0.14.0: the default render order, see {@link SortKeyOrder}. */
public class SortKeyRenderOrderManager extends GroupedRenderOrderManager {
	public SortKeyRenderOrderManager() {
		super(SortKeyOrder::new);
	}
}
