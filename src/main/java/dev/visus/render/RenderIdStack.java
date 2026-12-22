package dev.visus.render;

/**
 * Visus 0.12.0 (V-68): the pack ids (entity, block entity, item) to put back when a render nested in another one ends: an
 * item inside a block entity, an entity drawn by another entity's renderer. Fixed size, no allocation. Renders nested
 * deeper than {@link #MAX_DEPTH} are counted but not stored. Render thread only.
 */
public final class RenderIdStack {
	static final int MAX_DEPTH = 32;
	/** Entity id and item id around an entity render. */
	public static final RenderIdStack ENTITY = new RenderIdStack();
	/** Block entity id and item id around an item render. */
	public static final RenderIdStack ITEM = new RenderIdStack();

	private final int[] ids = new int[MAX_DEPTH * 2];
	private int depth;

	public void push(int first, int second) {
		if (depth < MAX_DEPTH) {
			ids[depth * 2] = first;
			ids[depth * 2 + 1] = second;
		}
		depth++;
	}

	/** Leaves the innermost render; {@link #first()} and {@link #second()} are then the ids from before it. */
	public void pop() {
		if (depth == 0) {
			ids[0] = 0;
			ids[1] = 0;
			return;
		}
		depth--;
	}

	public int first() {
		return depth < MAX_DEPTH ? ids[depth * 2] : 0;
	}

	public int second() {
		return depth < MAX_DEPTH ? ids[depth * 2 + 1] : 0;
	}

	/** Between frames: entries a renderer that threw left behind. */
	public void clear() {
		depth = 0;
	}
}
