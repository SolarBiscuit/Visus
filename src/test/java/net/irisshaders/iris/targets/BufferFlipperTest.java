package net.irisshaders.iris.targets;

import it.unimi.dsi.fastutil.ints.IntSet;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** V-80: which buffers get a second copy before the first frame. */
class BufferFlipperTest {
	@Test
	void aBufferFlippedBackStillCounts() {
		BufferFlipper flipper = new BufferFlipper();
		flipper.flip(3);
		flipper.flip(3);
		flipper.flip(5);
		assertFalse(flipper.isFlipped(3), "reads and writes are back where they were");
		assertEquals(IntSet.of(3, 5), flipper.visus$everFlipped(), "but a pass in between used the second copy");
	}

	@Test
	void aBufferNobodyFlipsNeedsNoSecondCopy() {
		assertEquals(IntSet.of(), new BufferFlipper().visus$everFlipped());
	}
}
