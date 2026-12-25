package net.irisshaders.batchedentityrendering.impl;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.visus.render.BufferShrink;
import dev.visus.render.PooledLists;
import net.irisshaders.batchedentityrendering.mixin.RenderTypeAccessor;
import net.irisshaders.iris.vertices.IrisExtendedBufferBuilder;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class SegmentedBufferBuilder implements MultiBufferSource, MemoryTrackingBuffer {
	private final BufferBuilder buffer;
	// Visus 0.11.0: the finished segments as two parallel lists.
	private final List<BufferBuilder.RenderedBuffer> segmentBuffers = new ArrayList<>();
	private final List<RenderType> segmentTypes = new ArrayList<>();
	private RenderType currentType;
	private static final int INITIAL_SIZE = 512 * 1024;
	// Visus 0.14.0: gives memory back after a peak. The new size waits for a moment when nothing in the buffer is needed.
	private final BufferShrink shrink = new BufferShrink(INITIAL_SIZE);
	private int shrinkTo;

	public SegmentedBufferBuilder() {
		// Visus 0.15.4 (PM-23): vanilla makes the buffer six times as large as it is told to, so each builder began with 3 MB.
		this.buffer = new BufferBuilder(INITIAL_SIZE / 6);
		// Visus 0.15.4 (PM-18): what is built here is drawn in the same frame.
		((IrisExtendedBufferBuilder) buffer).visus$extendedData().setImmediate();
		this.currentType = null;
	}

	/** Visus V-75: see {@link dev.visus.render.ExtendedVertexData#setRead}. */
	void setRead(boolean midTexCoord, boolean tangent) {
		((IrisExtendedBufferBuilder) buffer).visus$extendedData().setRead(midTexCoord, tangent);
	}

	private static boolean shouldSortOnUpload(RenderType type) {
		return ((RenderTypeAccessor) type).shouldSortOnUpload();
	}

	@Override
	public VertexConsumer getBuffer(RenderType renderType) {
		if (!Objects.equals(currentType, renderType)) {
			if (currentType != null) {
				finishCurrent();
			} else if (shrinkTo != 0) {
				applyShrink();
			}

			buffer.begin(renderType.mode(), renderType.format());

			currentType = renderType;
		}

		// Use duplicate vertices to break up triangle strips
		// https://developer.apple.com/library/archive/documentation/3DDrawing/Conceptual/OpenGLES_ProgrammingGuide/Art/degenerate_triangle_strip_2x.png
		// This works by generating zero-area triangles that don't end up getting rendered.
		// TODO: How do we handle DEBUG_LINE_STRIP?
		if (RenderTypeUtil.isTriangleStripDrawMode(currentType)) {
			((BufferBuilderExt) buffer).splitStrip();
		}

		return buffer;
	}

	/** Ends the current type's buffer and adds it to the finished segments. */
	private void finishCurrent() {
		if (shouldSortOnUpload(currentType)) {
			buffer.setQuadSorting(RenderSystem.getVertexSorting());
		}

		segmentBuffers.add(Objects.requireNonNull(buffer.end()));
		segmentTypes.add(currentType);
		currentType = null;
	}

	public List<BufferSegment> getSegments() {
		if (currentType == null) {
			return Collections.emptyList();
		}

		finishCurrent();

		List<BufferSegment> finalSegments = new ArrayList<>(segmentTypes.size());

		for (int i = 0; i < segmentTypes.size(); i++) {
			finalSegments.add(new BufferSegment(segmentBuffers.get(i), segmentTypes.get(i)));
		}

		segmentBuffers.clear();
		segmentTypes.clear();

		return finalSegments;
	}

	/**
	 * Visus 0.11.0 (V-36): {@link #getSegments()} into one list per type, without a {@link BufferSegment} each. Same
	 * segments, same order, and the same "nothing if no type was started" rule.
	 */
	public void drainSegmentsInto(PooledLists<RenderType, BufferBuilder.RenderedBuffer> out) {
		MemoryTrackingBuffer memory = (MemoryTrackingBuffer) buffer;

		if (currentType == null) {
			// Not used since the last time. Nothing will come through getBuffer to shrink it, so it happens here.
			int size = shrink.use(memory.getAllocatedSize(), 0);
			if (size != 0) {
				shrinkTo = size;
				applyShrink();
			}
			return;
		}

		finishCurrent();

		int size = shrink.use(memory.getAllocatedSize(), memory.visus$pendingBytes());
		if (size != 0) {
			shrinkTo = size;
		}

		for (int i = 0, n = segmentTypes.size(); i < n; i++) {
			out.add(segmentTypes.get(i), segmentBuffers.get(i));
		}

		segmentBuffers.clear();
		segmentTypes.clear();
	}

	/** Does nothing while the buffer is in use; the next decision comes after another window. */
	private void applyShrink() {
		((MemoryTrackingBuffer) buffer).visus$shrink(shrinkTo);
		shrinkTo = 0;
	}

	/** Visus 0.12.0 (V-65): drops the segments and whatever is being built, without drawing. */
	public void discard() {
		currentType = null;
		segmentBuffers.clear();
		segmentTypes.clear();
		if (buffer.building()) {
			buffer.endOrDiscardIfEmpty();
		}
		buffer.discard();
	}

	@Override
	public int getAllocatedSize() {
		return ((MemoryTrackingBuffer) buffer).getAllocatedSize();
	}

	@Override
	public int getUsedSize() {
		return ((MemoryTrackingBuffer) buffer).getUsedSize();
	}

	@Override
	public void freeAndDeleteBuffer() {
		((MemoryTrackingBuffer) buffer).freeAndDeleteBuffer();
	}
}
