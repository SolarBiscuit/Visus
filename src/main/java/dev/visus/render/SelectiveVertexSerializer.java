package dev.visus.render;

/**
 * Visus 0.15.4 (PM-17): a vertex serializer that can leave out what the target buffer's programs do not read. The plain
 * {@code serialize} knows two addresses only, so it always has to write everything.
 */
public interface SelectiveVertexSerializer {
	/** What is not read is written as zero. */
	void serialize(long src, long dst, int vertexCount, boolean mid, boolean tangent);

	/** The target has the text (glyph) format. */
	boolean isText();
}
