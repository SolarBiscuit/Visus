package net.irisshaders.iris.mixin.texture;

import com.mojang.blaze3d.platform.NativeImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Visus 0.12.0: the address of the pixels, for {@code dev.visus.util.StbResize}. */
@Mixin(NativeImage.class)
public interface NativeImageAccessor {
	@Accessor("pixels")
	long visus$pixels();
}
