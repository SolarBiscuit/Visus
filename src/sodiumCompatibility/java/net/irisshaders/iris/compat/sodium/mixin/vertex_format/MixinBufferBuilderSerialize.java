package net.irisshaders.iris.compat.sodium.mixin.vertex_format;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.visus.render.ExtendedVertexData;
import dev.visus.render.SelectiveVertexSerializer;
import net.caffeinemc.mods.sodium.api.vertex.serializer.VertexSerializer;
import net.irisshaders.iris.vertices.IrisExtendedBufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Visus 0.15.4 (PM-17): Embeddium adds {@code copySlow} to the builder to change the vertex format; this tells the
 * serializer what the builder's programs read. The higher priority lets it reach a method another mixin added. Without
 * the hook everything is computed, as before, so it is not required.
 */
@Mixin(value = BufferBuilder.class, priority = 1010)
public abstract class MixinBufferBuilderSerialize {
	@Redirect(method = "copySlow", remap = false, require = 0,
		at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/api/vertex/serializer/VertexSerializer;serialize(JJI)V", remap = false))
	private void visus$serializeWhatIsRead(VertexSerializer serializer, long src, long dst, int vertexCount) {
		if (serializer instanceof SelectiveVertexSerializer selective) {
			ExtendedVertexData data = ((IrisExtendedBufferBuilder) this).visus$extendedData();
			boolean text = selective.isText();
			boolean tangent = data.readsTangent(text);
			if (ExtendedVertexData.COUNT && !tangent) ExtendedVertexData.countUnread(vertexCount >> 2);
			selective.serialize(src, dst, vertexCount, data.readsMid(text), tangent);
		} else {
			serializer.serialize(src, dst, vertexCount);
		}
	}
}
