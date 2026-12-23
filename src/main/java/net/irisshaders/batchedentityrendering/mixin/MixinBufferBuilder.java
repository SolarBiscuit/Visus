package net.irisshaders.batchedentityrendering.mixin;

import com.mojang.blaze3d.platform.MemoryTracker;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.irisshaders.batchedentityrendering.impl.MemoryTrackingBuffer;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.nio.ByteBuffer;

@Mixin(BufferBuilder.class)
public class MixinBufferBuilder implements MemoryTrackingBuffer {
	@Shadow
	private ByteBuffer buffer;

	@Shadow
	private int renderedBufferCount;

	@Shadow
	private int nextElementByte;

	@Shadow
	private boolean building;

	@Override
	public int visus$pendingBytes() {
		return nextElementByte;
	}

	@Override
	public void visus$shrink(int capacity) {
		if (buffer == null || building || renderedBufferCount != 0 || capacity <= 0 || capacity >= buffer.capacity()) return;
		buffer = MemoryTracker.resize(buffer, capacity).rewind();
	}

	@Override
	public int getAllocatedSize() {
		return buffer.capacity();
	}

	@Override
	public int getUsedSize() {
		return buffer.position();
	}

	@Override
	public void freeAndDeleteBuffer() {
		if (buffer == null) return;
		MemoryUtil.getAllocator(false).free(MemoryUtil.memAddress(buffer));
		buffer = null;
	}
}
