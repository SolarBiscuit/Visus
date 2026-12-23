package dev.visus.render;

/**
 * Visus 0.14.0: when an entity vertex buffer may give memory back. Vanilla's builders only grow, so one crowded view
 * kept its peak size until the game closed, in each of up to 32 builders.
 *
 * <p>Looks at the most used over {@link #WINDOW} uses. Below a quarter of the capacity, the buffer shrinks to twice that
 * most, so a normal scene does not grow it again at once.
 */
public final class BufferShrink {
	/** Uses between decisions. A builder is asked for its geometry a few times per frame. */
	static final int WINDOW = 2400;
	private final int minimum;
	private int uses;
	private int most;

	/** @param minimum never shrink below this many bytes: the size the builder starts with */
	public BufferShrink(int minimum) {
		this.minimum = minimum;
	}

	/** One use of the buffer. Returns the capacity it should shrink to, or 0 to leave it. */
	public int use(int capacity, int used) {
		most = Math.max(most, used);
		if (++uses < WINDOW) {
			return 0;
		}
		int peak = most;
		uses = 0;
		most = 0;
		return capacity > minimum && peak < capacity / 4 ? Math.max(minimum, peak * 2) : 0;
	}
}
