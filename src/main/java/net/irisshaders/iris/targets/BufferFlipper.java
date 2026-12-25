package net.irisshaders.iris.targets;

import com.google.common.collect.ImmutableSet;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

public class BufferFlipper {
	private final IntSet flippedBuffers;
	private final IntSet everFlipped = new IntOpenHashSet();

	public BufferFlipper() {
		this.flippedBuffers = new IntOpenHashSet();
	}

	public void flip(int target) {
		everFlipped.add(target);
		if (!flippedBuffers.remove(target)) {
			// If the target wasn't in the set, add it to the set.
			flippedBuffers.add(target);
		}
	}

	/**
	 * Returns true if this buffer is flipped.
	 * <p>
	 * If this buffer is not flipped, then users should write to the alternate variant and read from the main variant.
	 * <p>
	 * If this buffer is flipped, then users should write to the main variant and read from the alternate variant.
	 */
	public boolean isFlipped(int target) {
		return flippedBuffers.contains(target);
	}

	/** Visus 0.15.2: every buffer that was flipped at some point, so whose second copy is read or written. */
	public IntSet visus$everFlipped() {
		return everFlipped;
	}

	public IntIterator getFlippedBuffers() {
		return flippedBuffers.iterator();
	}

	public ImmutableSet<Integer> snapshot() {
		return ImmutableSet.copyOf(flippedBuffers);
	}
}
