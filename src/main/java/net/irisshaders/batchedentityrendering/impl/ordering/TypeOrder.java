package net.irisshaders.batchedentityrendering.impl.ordering;

import java.util.List;

/**
 * Visus 0.14.0: finds an order for the types of one transparency, so that types used one after the other inside an
 * entity group are drawn in that sequence. Generic so that unit tests can compare the two ways without a game.
 */
interface TypeOrder<T> {
	/** {@code type} was used; {@code previous} came before it in the same group, or null. */
	void add(T type, T previous);

	/** Adds the types to {@code out}, in order. Call {@link #clear} before adding more. */
	void appendOrder(List<T> out);

	/** Drops the types, for the next batch. */
	void clear();

	/** Drops what is remembered between batches too, so nothing from an unloaded pipeline is kept. */
	void forget();
}
