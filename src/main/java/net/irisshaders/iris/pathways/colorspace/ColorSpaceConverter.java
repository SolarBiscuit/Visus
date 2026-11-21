package net.irisshaders.iris.pathways.colorspace;

public interface ColorSpaceConverter {
	void rebuildProgram(int width, int height, ColorSpace colorSpace);

	void process(int target);

	/**
	 * Visus (V-19): releases the converter's GL objects. The pipeline calls it from {@code destroy()}; before, the
	 * fragment converter's program, framebuffer and screen-size texture leaked on every pipeline rebuild.
	 */
	default void destroy() {
	}
}
