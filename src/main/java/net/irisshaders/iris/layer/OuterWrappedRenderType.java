package net.irisshaders.iris.layer;

import net.irisshaders.batchedentityrendering.impl.BlendingStateHolder;
import net.irisshaders.batchedentityrendering.impl.TransparencyType;
import net.irisshaders.batchedentityrendering.impl.WrappableRenderType;
import net.irisshaders.iris.mixin.rendertype.RenderTypeAccessor;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

public class OuterWrappedRenderType extends RenderType implements WrappableRenderType, BlendingStateHolder {
	private final RenderStateShard extra;
	private final RenderType wrapped;
	private final String wrapperName; // Visus 0.10.0: part of the cache key

	public OuterWrappedRenderType(String name, RenderType wrapped, RenderStateShard extra) {
		super(name, wrapped.format(), wrapped.mode(), wrapped.bufferSize(),
			wrapped.affectsCrumbling(), shouldSortOnUpload(wrapped), wrapped::setupRenderState, wrapped::clearRenderState);

		this.extra = extra;
		this.wrapped = wrapped;
		this.wrapperName = name;
	}

	public static OuterWrappedRenderType wrapExactlyOnce(String name, RenderType wrapped, RenderStateShard extra) {
		if (wrapped instanceof OuterWrappedRenderType) {
			wrapped = ((OuterWrappedRenderType) wrapped).unwrap();
		}

		// Visus 0.10.0 (V-35): one wrapper per (name, wrapped type, extra shard) instead of a new one on every
		// getBuffer of every entity and block entity. equals/hashCode already treat such wrappers as the same type, and
		// nothing keys them by identity. ETF's mixin on this class only reads unwrap(), so a shared wrapper is safe.
		if (!RenderSystem.isOnRenderThread()) {
			return new OuterWrappedRenderType(name, wrapped, extra);
		}
		return WRAPPERS.get(name, wrapped, extra);
	}

	/**
	 * Visus 0.10.0: {@code new OuterWrappedRenderType(name, wrapped, extra)} from the wrapper cache, without the unwrap
	 * that {@link #wrapExactlyOnce} does first. For callers that wrapped with {@code new} (the block outline).
	 */
	public static OuterWrappedRenderType wrapCached(String name, RenderType wrapped, RenderStateShard extra) {
		if (!RenderSystem.isOnRenderThread()) {
			return new OuterWrappedRenderType(name, wrapped, extra);
		}
		return WRAPPERS.get(name, wrapped, extra);
	}

	/** Visus 0.10.0: the wrapper cache, bounded in case a mod builds a new RenderType every frame. */
	static final class Cache {
		static final int MAX_ENTRIES = 4096;
		private final Reference2ObjectOpenHashMap<RenderType, OuterWrappedRenderType[]> byWrapped = new Reference2ObjectOpenHashMap<>();
		private int entries;

		OuterWrappedRenderType get(String name, RenderType wrapped, RenderStateShard extra) {
			OuterWrappedRenderType[] list = byWrapped.get(wrapped);
			if (list != null) {
				for (OuterWrappedRenderType w : list) {
					if (w.extra == extra && w.wrapperName.equals(name)) {
						return w;
					}
				}
			}
			if (entries >= MAX_ENTRIES) {
				byWrapped.clear();
				entries = 0;
				list = null;
			}
			OuterWrappedRenderType created = new OuterWrappedRenderType(name, wrapped, extra);
			OuterWrappedRenderType[] grown = list == null ? new OuterWrappedRenderType[1] : java.util.Arrays.copyOf(list, list.length + 1);
			grown[grown.length - 1] = created;
			byWrapped.put(wrapped, grown);
			entries++;
			return created;
		}

		int size() {
			return entries;
		}
	}

	private static final Cache WRAPPERS = new Cache();

	private static boolean shouldSortOnUpload(RenderType type) {
		return ((RenderTypeAccessor) type).shouldSortOnUpload();
	}

	@Override
	public void setupRenderState() {
		extra.setupRenderState();

		super.setupRenderState();
	}

	@Override
	public void clearRenderState() {
		super.clearRenderState();

		extra.clearRenderState();
	}

	@Override
	public RenderType unwrap() {
		return this.wrapped;
	}

	@Override
	public Optional<RenderType> outline() {
		return this.wrapped.outline();
	}

	@Override
	public boolean isOutline() {
		return this.wrapped.isOutline();
	}

	@Override
	public boolean equals(@Nullable Object object) {
		if (object == null) {
			return false;
		}

		if (object.getClass() != this.getClass()) {
			return false;
		}

		OuterWrappedRenderType other = (OuterWrappedRenderType) object;

		return Objects.equals(this.wrapped, other.wrapped) && Objects.equals(this.extra, other.extra);
	}

	@Override
	public int hashCode() {
		// Add one so that we don't have the exact same hash as the wrapped object.
		// This means that we won't have a guaranteed collision if we're inserted to a map alongside the unwrapped object.
		return this.wrapped.hashCode() + 1;
	}

	@Override
	public String toString() {
		return "iris_wrapped:" + this.wrapped.toString();
	}

	@Override
	public TransparencyType getTransparencyType() {
		return ((BlendingStateHolder) wrapped).getTransparencyType();
	}

	@Override
	public void setTransparencyType(TransparencyType transparencyType) {
		((BlendingStateHolder) wrapped).setTransparencyType(transparencyType);
	}
}
