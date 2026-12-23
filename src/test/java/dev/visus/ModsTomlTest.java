package dev.visus;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModsTomlTest {
	/** Launchers and FML take the jar's name and version from the first [[mods]] entry. */
	@Test
	void visusEntryIsFirst() throws IOException {
		String toml = Files.readString(Path.of("src/main/resources/META-INF/mods.toml"));
		Matcher modId = Pattern.compile("(?m)^modId\\s*=\\s*\"([^\"]+)\"").matcher(toml.substring(toml.indexOf("[[mods]]")));
		assertTrue(modId.find());
		assertEquals("visus", modId.group(1));
	}
}
