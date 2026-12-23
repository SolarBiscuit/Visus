package net.irisshaders.batchedentityrendering.impl;

public interface MemoryTrackingBuffer {
	int getAllocatedSize();

	int getUsedSize();

	void freeAndDeleteBuffer();

	/** Visus 0.14.0: bytes written and not drawn yet. */
	default int visus$pendingBytes() {
		return 0;
	}

	/** Visus 0.14.0: makes the buffer smaller, if nothing in it is still needed. */
	default void visus$shrink(int capacity) {
	}
}
