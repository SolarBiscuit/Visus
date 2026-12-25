package net.irisshaders.iris.mixin.vertices;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferVertexConsumer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.DefaultedVertexConsumer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.visus.render.ExtendedVertexData;
import dev.visus.render.FrameProbe;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder;
import net.irisshaders.iris.vertices.ExtendedDataHelper;
import net.irisshaders.iris.vertices.ExtendingBufferBuilder;
import net.irisshaders.iris.vertices.IrisExtendedBufferBuilder;
import net.irisshaders.iris.vertices.IrisVertexFormats;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * Dynamically and transparently extends the vanilla vertex formats with additional data
 */
@Mixin(BufferBuilder.class) // TODO OCULUS: ???
public abstract class MixinBufferBuilder extends DefaultedVertexConsumer implements BufferVertexConsumer, BlockSensitiveBufferBuilder, ExtendingBufferBuilder, IrisExtendedBufferBuilder {
	@Unique
	private final ExtendedVertexData visus$extendedData = new ExtendedVertexData();
	// Visus V-74: this vertex came through vanilla's fast path, so no vertex element has been written yet.
	@Unique
	private boolean visus$fastVertex;
	@Unique
	private boolean iris$shouldNotExtend;
	@Unique
	private boolean extending;
	@Unique
	private boolean iris$isTerrain;
	@Unique
	private boolean injectNormalAndUV1;
	@Unique
	private int vertexCount;
	@Unique
	private short currentBlock = -1;
	@Unique
	private short currentRenderType = -1;
	@Unique
	private int currentLocalPosX;
	@Unique
	private int currentLocalPosY;
	@Unique
	private int currentLocalPosZ;
	@Shadow
	private ByteBuffer buffer;

	@Shadow
	private VertexFormat.Mode mode;

	@Shadow
	private VertexFormat format;

	@Shadow
	private int nextElementByte;

	@Shadow
	private boolean fastFormat;

	@Shadow
	private boolean fullFormat;

	@Shadow
	private @Nullable VertexFormatElement currentElement;

	@Shadow
	public abstract void begin(VertexFormat.Mode drawMode, VertexFormat vertexFormat);

	@Shadow
	public abstract void putShort(int i, short s);

	@Shadow
	public abstract void nextElement();

	@Override
	public void iris$beginWithoutExtending(VertexFormat.Mode drawMode, VertexFormat vertexFormat) {
		iris$shouldNotExtend = true;
		// Visus 0.12.0 (V-65): begin() throws if the builder is already building.
		try {
			begin(drawMode, vertexFormat);
		} finally {
			iris$shouldNotExtend = false;
		}
	}

	@Override
	public @NotNull VertexConsumer uv2(int pBufferVertexConsumer0, int pInt1) {
		return BufferVertexConsumer.super.uv2(pBufferVertexConsumer0, pInt1);
	}

	@ModifyVariable(method = "begin", at = @At("HEAD"), argsOnly = true)
	private VertexFormat iris$extendFormat(VertexFormat format) {
		// A batch that ended mid-primitive must not shift the next batch's quad boundaries.
		vertexCount = 0;
		visus$fastVertex = false;
		extending = false;
		iris$isTerrain = false;
		injectNormalAndUV1 = false;

		if (iris$shouldNotExtend || !WorldRenderingSettings.INSTANCE.shouldUseExtendedVertexFormat()) {
			return format;
		}

		if (format == DefaultVertexFormat.BLOCK) {
			extending = true;
			iris$isTerrain = true;
			injectNormalAndUV1 = false;
			return IrisVertexFormats.TERRAIN;
		} else if (format == DefaultVertexFormat.NEW_ENTITY) {
			extending = true;
			iris$isTerrain = false;
			injectNormalAndUV1 = false;
			return IrisVertexFormats.ENTITY;
		} else if (format == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP) {
			extending = true;
			iris$isTerrain = false;
			injectNormalAndUV1 = true;
			return IrisVertexFormats.GLYPH;
		}

		return format;
	}

	@Inject(method = "reset()V", at = @At("HEAD"))
	private void iris$onReset(CallbackInfo ci) {
		vertexCount = 0;
	}

	/**
	 * Visus V-74: vanilla writes a whole vertex at once only for its own NEW_ENTITY and BLOCK formats, so every entity
	 * vertex under a shader pack went element by element. The extended formats start with the same bytes. The field
	 * itself stays false: Embeddium's putBulkData reads it, and its shortcut would skip the separate-AO alpha.
	 */
	@Redirect(method = "vertex(FFFFFFFFFIIFFF)V", at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;fastFormat:Z"))
	private boolean visus$fastFormat(BufferBuilder self) {
		return fastFormat || (visus$fastVertex = extending && !injectNormalAndUV1 && (!FrameProbe.SWITCH || FrameProbe.Feature.FAST.on));
	}

	@Redirect(method = "vertex(FFFFFFFFFIIFFF)V", at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;fullFormat:Z"))
	private boolean visus$fullFormat(BufferBuilder self) {
		return fullFormat || (visus$fastVertex && !iris$isTerrain); // only the entity format has an overlay (UV1)
	}

	@Inject(method = "endVertex", at = @At("HEAD"))
	private void iris$beforeNext(CallbackInfo ci) {
		if (!extending) {
			return;
		}

		if (ExtendedVertexData.COUNT) ExtendedVertexData.count(visus$fastVertex);
		if (visus$fastVertex) {
			visus$fastVertex = false;
			visus$writeTail();
		} else {
			visus$writeTailElements();
		}

		vertexCount++;

		if (mode == VertexFormat.Mode.QUADS && vertexCount == 4 || mode == VertexFormat.Mode.TRIANGLES && vertexCount == 3) {
			visus$extendedData.fill(MemoryUtil.memAddress(buffer, 0) + nextElementByte, format.getVertexSize(), vertexCount, iris$isTerrain, injectNormalAndUV1);
			vertexCount = 0;
		}
	}

	@Override
	public ExtendedVertexData visus$extendedData() {
		return visus$extendedData;
	}

	@Unique
	private void visus$writeTail() {
		long tail = MemoryUtil.memAddress(buffer, 0) + nextElementByte;
		if (iris$isTerrain) {
			long start = tail - 32;
			ExtendedVertexData.terrainTail(tail, currentBlock, currentRenderType, ExtendedDataHelper.computeMidBlock(MemoryUtil.memGetFloat(start),
				MemoryUtil.memGetFloat(start + 4), MemoryUtil.memGetFloat(start + 8), currentLocalPosX, currentLocalPosY, currentLocalPosZ));
			nextElementByte += ExtendedVertexData.TERRAIN_TAIL;
		} else {
			CapturedRenderingState state = CapturedRenderingState.INSTANCE;
			ExtendedVertexData.entityTail(tail, (short) state.getCurrentRenderedEntity(), (short) state.getCurrentRenderedBlockEntity(), (short) state.getCurrentRenderedItem());
			nextElementByte += ExtendedVertexData.ENTITY_TAIL;
		}
	}

	@Unique
	private void visus$writeTailElements() {
		if (injectNormalAndUV1 && currentElement == DefaultVertexFormat.ELEMENT_NORMAL) {
			this.putInt(0, 0);
			this.nextElement();
		}

		if (iris$isTerrain) {
			// ENTITY_ELEMENT
			this.putShort(0, currentBlock);
			this.putShort(2, currentRenderType);
		} else {
			// ENTITY_ID_ELEMENT
			this.putShort(0, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedEntity());
			this.putShort(2, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedBlockEntity());
			this.putShort(4, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedItem());
		}

		this.nextElement();

		// MID_TEXTURE_ELEMENT
		this.putFloat(0, 0);
		this.putFloat(4, 0);
		this.nextElement();
		// TANGENT_ELEMENT
		this.putInt(0, 0);
		this.nextElement();
		if (iris$isTerrain) {
			// MID_BLOCK_ELEMENT
			int posIndex = this.nextElementByte - 48;
			float x = buffer.getFloat(posIndex);
			float y = buffer.getFloat(posIndex + 4);
			float z = buffer.getFloat(posIndex + 8);
			this.putInt(0, ExtendedDataHelper.computeMidBlock(x, y, z, currentLocalPosX, currentLocalPosY, currentLocalPosZ));
			this.nextElement();
		}
	}

	@Unique
	private void putInt(int i, int value) {
		this.buffer.putInt(this.nextElementByte + i, value);
	}

	@Override
	public void beginBlock(short block, short renderType, int localPosX, int localPosY, int localPosZ) {
		this.currentBlock = block;
		this.currentRenderType = renderType;
		this.currentLocalPosX = localPosX;
		this.currentLocalPosY = localPosY;
		this.currentLocalPosZ = localPosZ;
	}

	@Override
	public void endBlock() {
		this.currentBlock = -1;
		this.currentRenderType = -1;
		this.currentLocalPosX = 0;
		this.currentLocalPosY = 0;
		this.currentLocalPosZ = 0;
	}

	@Override
	public VertexFormat iris$format() {
		return format;
	}

	@Override
	public VertexFormat.Mode iris$mode() {
		return mode;
	}

	@Override
	public boolean iris$extending() {
		return extending;
	}

	@Override
	public boolean iris$isTerrain() {
		return iris$isTerrain;
	}

	@Override
	public boolean iris$injectNormalAndUV1() {
		return injectNormalAndUV1;
	}

	@Override
	public int iris$vertexCount() {
		return vertexCount;
	}

	@Override
	public void iris$incrementVertexCount() {
		vertexCount++;
	}

	@Override
	public void iris$resetVertexCount() {
		vertexCount = 0;
	}

	@Override
	public short iris$currentBlock() {
		return currentBlock;
	}

	@Override
	public short iris$currentRenderType() {
		return currentRenderType;
	}

	@Override
	public int iris$currentLocalPosX() {
		return currentLocalPosX;
	}

	@Override
	public int iris$currentLocalPosY() {
		return currentLocalPosY;
	}

	@Override
	public int iris$currentLocalPosZ() {
		return currentLocalPosZ;
	}
}
