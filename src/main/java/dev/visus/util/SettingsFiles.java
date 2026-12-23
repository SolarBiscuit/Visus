package dev.visus.util;

import dev.visus.Visus;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/** Visus 0.14.0 (V-76): the player's {@code .properties} files, read and written so that a failure never loses them. */
public final class SettingsFiles {
	private SettingsFiles() {
	}

	/**
	 * Empty properties if there is no file. A file that is not valid (a broken unicode escape makes
	 * {@code Properties.load} throw {@code IllegalArgumentException}) is renamed to {@code <name>.broken} and counts as
	 * none.
	 *
	 * @throws IOException if the file exists but cannot be read: the caller must not write it then
	 */
	public static Properties read(Path file) throws IOException {
		Properties properties = new Properties();
		if (!Files.exists(file)) {
			return properties;
		}
		// ISO-8859-1, as OptiFine and Iris define it.
		try (InputStream in = Files.newInputStream(file)) {
			properties.load(in);
			return properties;
		} catch (IllegalArgumentException e) {
			Visus.LOGGER.error("The settings file {} is not valid ({}); it is kept as {}.broken and defaults are used",
				file, e.getMessage(), file.getFileName());
		}
		Files.move(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
		return new Properties();
	}

	/** Writes a new file next to the old one, then swaps them: a crash or a full disk leaves the old file whole. */
	public static void write(Path file, Properties properties, String comment) throws IOException {
		Path target = Files.exists(file) ? file.toRealPath() : file; // a linked file stays a link
		Path fresh = target.resolveSibling(target.getFileName() + ".new");
		try {
			try (OutputStream out = Files.newOutputStream(fresh)) {
				properties.store(out, comment);
			}
			try {
				Files.move(fresh, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(fresh, target, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(fresh);
		}
	}
}
