package net.irisshaders.batchedentityrendering.impl;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.visus.render.PendingOrder;
import dev.visus.render.PooledLists;
import net.irisshaders.batchedentityrendering.impl.ordering.GraphTranslucencyRenderOrderManager;
import net.irisshaders.batchedentityrendering.impl.ordering.RenderOrderManager;
import net.irisshaders.batchedentityrendering.impl.ordering.SortKeyRenderOrderManager;
import net.irisshaders.batchedentityrendering.impl.ordering.VerifyingRenderOrderManager;
import net.irisshaders.iris.layer.WrappingMultiBufferSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.profiling.ProfilerFiller;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

public class FullyBufferedMultiBufferSource extends MultiBufferSource.BufferSource implements MemoryTrackingBuffer, Groupable, WrappingMultiBufferSource {
	private static final int NUM_BUFFERS = 32;

	private final RenderOrderManager renderOrderManager;
	private final SegmentedBufferBuilder[] builders;
	/**
	 * An LRU cache mapping RenderType objects to a relevant buffer.
	 */
	// Visus 0.10.0 (V-36): an int-valued linked map used as the same access-order LRU, without a node per put.
	private final Object2IntLinkedOpenHashMap<RenderType> affinities;
	private final BufferSegmentRenderer segmentRenderer;
	private final UnflushableWrapper unflushableWrapper;
	private final List<Function<RenderType, RenderType>> wrappingFunctionStack;
	// Visus 0.10.0 (V-36), 0.11.0: each type's buffers, in lists reused from a pool.
	private final PooledLists<RenderType, BufferBuilder.RenderedBuffer> typeToSegment = new PooledLists<>();
	private final ArrayList<RenderType> typesScratch = new ArrayList<>();
	private static final String[] RESET_TYPE_SECTIONS;

	static {
		TransparencyType[] types = TransparencyType.values();
		RESET_TYPE_SECTIONS = new String[types.length];
		for (TransparencyType type : types) {
			RESET_TYPE_SECTIONS[type.ordinal()] = "reset type " + type;
		}
	}
	private static final java.util.function.ToIntFunction<RenderType> RANK = type -> transparencyOf(type).ordinal();
	private int drawCalls;
	private int renderTypes;
	private Function<RenderType, RenderType> wrappingFunction = null;
	private boolean isReady;
	private boolean ownPrograms, readsMidTexCoord, readsTangent; // the last two only count with the first
	private final List<RenderType> renderOrder = new ArrayList<>();
	private final List<RenderType> freshOrder = new ArrayList<>();

	public FullyBufferedMultiBufferSource() {
		super(new BufferBuilder(0), Collections.emptyMap());

		this.renderOrderManager = VerifyingRenderOrderManager.ENABLED ? new VerifyingRenderOrderManager()
			: dev.visus.config.VisusConfig.get().graphOrder ? new GraphTranslucencyRenderOrderManager()
			: new SortKeyRenderOrderManager();
		this.builders = new SegmentedBufferBuilder[NUM_BUFFERS];

		// Visus 0.9.3: builders are created on first use (affinities are handed out from 0 up). Each holds 512 KB of
		// native memory, and the hand renderer's source, which sees a few render types, held all 32 (16 MB).

		// Used as an LRU cache: a hit moves the type to the end (getAndMoveToLast), the first entry is evicted.
		this.affinities = new Object2IntLinkedOpenHashMap<>(32, 0.75F);
		this.affinities.defaultReturnValue(-1);

		this.drawCalls = 0;
		this.segmentRenderer = new BufferSegmentRenderer();
		this.unflushableWrapper = new UnflushableWrapper(this);
		this.wrappingFunctionStack = new ArrayList<>();
	}

	@Override
	public VertexConsumer getBuffer(RenderType renderType) {
		// Visus 0.12.0 (V-70): new geometry between endBatchWithType and endBatch. The types not drawn yet used to be thrown
		// away here (translucent entities vanished for that frame, and their buffers were never released); they stay, and
		// the next readyUp adds the new ones to them.
		isReady = false;

		if (wrappingFunction != null) {
			renderType = wrappingFunction.apply(renderType);
		}

		renderOrderManager.begin(renderType);
		int affinity = affinities.getAndMoveToLast(renderType);

		if (affinity == -1) {
			if (affinities.size() < builders.length) {
				affinity = affinities.size();
			} else {
				// We remove the element from the map that is used least-recently: the first one. The previous type is
				// no longer associated with its buffer, since our new type is now associated with it.
				affinity = affinities.removeFirstInt();
			}

			affinities.put(renderType, affinity);
		}

		SegmentedBufferBuilder builder = builders[affinity];
		if (builder == null) {
			builder = new SegmentedBufferBuilder();
			if (ownPrograms) builder.setRead(readsMidTexCoord, readsTangent);
			builders[affinity] = builder;
		}
		return builder.getBuffer(renderType);
	}

	/** Visus V-75: what the programs drawing these buffers read; for the shadow pass, whose buffers nothing else draws. */
	public void setRead(boolean midTexCoord, boolean tangent) {
		ownPrograms = true;
		readsMidTexCoord = midTexCoord;
		readsTangent = tangent;
		for (SegmentedBufferBuilder builder : builders) {
			if (builder != null) builder.setRead(midTexCoord, tangent);
		}
	}

	private void removeReady() {
		isReady = false;
		typeToSegment.clear();
		renderOrder.clear();
	}

	public void readyUp() {
		isReady = true;

		ProfilerFiller profiler = Minecraft.getInstance().getProfiler();

		profiler.push("collect");

		for (SegmentedBufferBuilder builder : builders) {
			if (builder == null) continue;
			builder.drainSegmentsInto(typeToSegment);
		}

		profiler.popPush("resolve ordering");

		renderOrderManager.getRenderOrderInto(freshOrder);
		PendingOrder.merge(renderOrder, freshOrder, RANK);
		freshOrder.clear();

		renderOrderManager.reset();
		affinities.clear();

		profiler.pop();
	}

	@Override
	public void endBatch() {
		ProfilerFiller profiler = Minecraft.getInstance().getProfiler();

		if (!isReady) readyUp();

		profiler.push("draw buffers");

		for (int t = 0, types = renderOrder.size(); t < types; t++) {
			RenderType type = renderOrder.get(t);
			type.setupRenderState();

			renderTypes += 1;

			List<BufferBuilder.RenderedBuffer> segments = typeToSegment.get(type);
			if (segments != null) {
				for (int i = 0, n = segments.size(); i < n; i++) {
					segmentRenderer.drawInner(segments.get(i));
					drawCalls += 1;
				}
			}

			type.clearRenderState();
		}

		profiler.popPush("reset");

		removeReady();

		profiler.pop();
	}

	/**
	 * Visus 0.12.0 (V-65b): the transparency of the type inside any wrappers. Every RenderType has a transparency field, and
	 * a wrapper that does not forward it reports GENERAL_TRANSPARENT, so its opaque geometry was drawn after the deferred passes.
	 */
	static TransparencyType transparencyOf(RenderType type) {
		while (type instanceof WrappableRenderType wrapper) {
			RenderType inner = wrapper.unwrap();
			if (inner == null || inner == type) break;
			type = inner;
		}
		return ((BlendingStateHolder) type).getTransparencyType();
	}

	public void endBatchWithType(TransparencyType transparencyType) {
		ProfilerFiller profiler = Minecraft.getInstance().getProfiler();

		if (!isReady) readyUp();

		profiler.push("draw buffers");

		List<RenderType> types = typesScratch;
		types.clear();

		for (int t = 0, count = renderOrder.size(); t < count; t++) {
			RenderType type = renderOrder.get(t);
			if (transparencyOf(type) != transparencyType) {
				continue;
			}

			types.add(type);

			type.setupRenderState();

			renderTypes += 1;

			List<BufferBuilder.RenderedBuffer> segments = typeToSegment.get(type);
			if (segments != null) {
				for (int i = 0, n = segments.size(); i < n; i++) {
					segmentRenderer.drawInner(segments.get(i));
					drawCalls += 1;
				}
				typeToSegment.remove(type);
			}

			type.clearRenderState();
		}

		profiler.popPush(RESET_TYPE_SECTIONS[transparencyType.ordinal()]);

		renderOrder.removeAll(types);
		types.clear();

		profiler.pop();
	}

	public int getDrawCalls() {
		return drawCalls;
	}

	public int getRenderTypes() {
		return renderTypes;
	}

	public void resetDrawCalls() {
		drawCalls = 0;
		renderTypes = 0;
	}

	@Override
	public void endBatch(RenderType type) {
		// Disable explicit flushing
	}

	public MultiBufferSource.BufferSource getUnflushableWrapper() {
		return unflushableWrapper;
	}

	@Override
	public int getAllocatedSize() {
		int size = 0;

		for (SegmentedBufferBuilder builder : builders) {
			if (builder == null) continue;
			size += builder.getAllocatedSize();
		}

		return size;
	}

	@Override
	public int getUsedSize() {
		int size = 0;

		for (SegmentedBufferBuilder builder : builders) {
			if (builder == null) continue;
			size += builder.getUsedSize();
		}

		return size;
	}

	/** Visus 0.12.0 (V-65): drops every batch without drawing it, and the wrapping functions, after a frame that threw. */
	public void discardAll() {
		wrappingFunction = null;
		wrappingFunctionStack.clear();
		removeReady();
		for (SegmentedBufferBuilder builder : builders) {
			if (builder != null) builder.discard();
		}
		renderOrderManager.resetGroupState();
		renderOrderManager.reset();
		affinities.clear();
	}

	/** Visus 0.11.0 (V-43): for pipeline reloads, so the render types of the old one are not kept. */
	public void forgetRenderOrder() {
		renderOrderManager.forgetRenderOrder();
	}

	@Override
	public void freeAndDeleteBuffer() {
		for (SegmentedBufferBuilder builder : builders) {
			if (builder == null) continue;
			builder.freeAndDeleteBuffer();
		}
	}

	@Override
	public void startGroup() {
		renderOrderManager.startGroup();
	}

	@Override
	public boolean maybeStartGroup() {
		return renderOrderManager.maybeStartGroup();
	}

	@Override
	public void endGroup() {
		renderOrderManager.endGroup();
	}

	@Override
	public void resetGroupState() {
		renderOrderManager.resetGroupState();
	}

	@Override
	public void pushWrappingFunction(Function<RenderType, RenderType> wrappingFunction) {
		if (this.wrappingFunction != null) {
			this.wrappingFunctionStack.add(this.wrappingFunction);
		}

		this.wrappingFunction = wrappingFunction;
	}

	@Override
	public void popWrappingFunction() {
		if (this.wrappingFunctionStack.isEmpty()) {
			this.wrappingFunction = null;
		} else {
			this.wrappingFunction = this.wrappingFunctionStack.remove(this.wrappingFunctionStack.size() - 1);
		}
	}

	@Override
	public void assertWrapStackEmpty() {
		if (!this.wrappingFunctionStack.isEmpty() || this.wrappingFunction != null) {
			throw new IllegalStateException("Wrapping function stack not empty!");
		}
	}

	/**
	 * A wrapper that prevents callers from explicitly flushing anything.
	 */
	private static class UnflushableWrapper extends MultiBufferSource.BufferSource implements Groupable {
		private final FullyBufferedMultiBufferSource wrapped;

		UnflushableWrapper(FullyBufferedMultiBufferSource wrapped) {
			super(new BufferBuilder(0), Collections.emptyMap());

			this.wrapped = wrapped;
		}

		@Override
		public VertexConsumer getBuffer(RenderType renderType) {
			return wrapped.getBuffer(renderType);
		}

		@Override
		public void endBatch() {
			// Disable explicit flushing
		}

		@Override
		public void endBatch(RenderType type) {
			// Disable explicit flushing
		}

		@Override
		public void startGroup() {
			wrapped.startGroup();
		}

		@Override
		public boolean maybeStartGroup() {
			return wrapped.maybeStartGroup();
		}

		@Override
		public void endGroup() {
			wrapped.endGroup();
		}

		@Override
		public void resetGroupState() {
			wrapped.resetGroupState();
		}
	}
}
