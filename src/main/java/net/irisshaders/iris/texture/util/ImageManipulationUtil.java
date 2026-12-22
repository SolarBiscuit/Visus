package net.irisshaders.iris.texture.util;

import com.mojang.blaze3d.platform.NativeImage;
import dev.visus.util.StbResize;
import net.irisshaders.iris.mixin.texture.NativeImageAccessor;

public class ImageManipulationUtil {
	public static NativeImage scaleNearestNeighbor(NativeImage image, int newWidth, int newHeight) {
		NativeImage scaled = new NativeImage(image.format(), newWidth, newHeight, false);
		float xScale = (float) newWidth / image.getWidth();
		float yScale = (float) newHeight / image.getHeight();
		for (int y = 0; y < newHeight; ++y) {
			for (int x = 0; x < newWidth; ++x) {
				float unscaledX = (x + 0.5f) / xScale;
				float unscaledY = (y + 0.5f) / yScale;
				scaled.setPixelRGBA(x, y, image.getPixelRGBA((int) unscaledX, (int) unscaledY));
			}
		}
		return scaled;
	}

	/** Visus 0.12.0: STB in place of a Java loop per pixel; a visual change when the image gets smaller (see {@link StbResize}). */
	public static NativeImage scaleBilinear(NativeImage image, int newWidth, int newHeight) {
		NativeImage scaled = new NativeImage(image.format(), newWidth, newHeight, false);
		if (!StbResize.bilinear(((NativeImageAccessor) (Object) image).visus$pixels(), image.getWidth(), image.getHeight(),
			((NativeImageAccessor) (Object) scaled).visus$pixels(), newWidth, newHeight, image.format().components())) {
			scaled.close();
			return scaleNearestNeighbor(image, newWidth, newHeight);
		}
		return scaled;
	}
}
