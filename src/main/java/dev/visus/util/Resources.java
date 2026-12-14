package dev.visus.util;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Reads text resources from the Visus jar. */
public final class Resources {
	private Resources() {
	}

	/** Reads a classpath resource as UTF-8 and closes the stream (an open jar entry holds an inflater). */
	public static String readUtf8(String name) throws IOException {
		try (InputStream stream = Resources.class.getResourceAsStream(name)) {
			if (stream == null) {
				throw new FileNotFoundException("Missing resource in the Visus jar: " + name);
			}
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
