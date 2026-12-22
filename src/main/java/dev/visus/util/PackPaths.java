package dev.visus.util;

import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** Visus 0.12.0 (V-68): file names written in a shader pack, resolved without leaving the pack. */
public final class PackPaths {
	private PackPaths() {
	}

	/**
	 * @param shaders the pack's {@code shaders} directory
	 * @param name    a path relative to it; leading slashes are ignored, and {@code ..} may reach the folder that holds
	 *                {@code shaders} (the pack itself) but nothing above it
	 * @throws IOException if the name is not a valid path or points outside the pack
	 */
	public static Path resolve(Path shaders, String name) throws IOException {
		int start = 0;
		while (start < name.length() && (name.charAt(start) == '/' || name.charAt(start) == '\\')) start++;
		Path base = shaders.toAbsolutePath().normalize();
		Path pack = base.getParent() == null ? base : base.getParent();
		Path resolved;
		try {
			resolved = base.resolve(name.substring(start)).normalize();
		} catch (InvalidPathException e) {
			throw new IOException("\"" + name + "\" is not a valid path", e);
		}
		if (!resolved.startsWith(pack)) {
			throw new IOException("\"" + name + "\" is outside the shader pack");
		}
		return resolved;
	}
}
