package net.irisshaders.iris.targets;

import org.joml.Vector4f;

public class ClearPassInformation {
	private final Vector4f color;
	private final int width;
	private final int height;

	public ClearPassInformation(Vector4f vector4f, int width, int height) {
		this.color = vector4f;
		this.width = width;
		this.height = height;
	}

	public Vector4f getColor() {
		return color;
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	@Override
	public boolean equals(Object obj) {
		if (!(obj instanceof ClearPassInformation information)) {
			return false;
		}

		// Visus 0.9.5: null-safe (colortex0 has a null colour: cleared to the fog colour).
		return java.util.Objects.equals(information.color, this.color) && information.height == this.height && information.width == this.width;
	}

	// Visus 0.9.5: equals had no matching hashCode, so as a HashMap key every instance was distinct and buffers with
	// the same clear colour and size were never cleared together.
	@Override
	public int hashCode() {
		return 31 * (31 * java.util.Objects.hashCode(color) + width) + height;
	}
}
