package dev.visus.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Visus 0.14.0 (V-76). */
class SettingsFilesTest {
	@TempDir
	Path dir;

	private static Properties one(String key, Object value) {
		Properties p = new Properties();
		p.setProperty(key, value.toString());
		return p;
	}

	@Test
	void whatIsWrittenIsReadAndNothingElseIsLeft() throws IOException {
		Path file = dir.resolve("Pack [v1].zip.txt");
		assertTrue(SettingsFiles.read(file).isEmpty());
		SettingsFiles.write(file, one("SHADOWS", "true"), null);
		SettingsFiles.write(file, one("SHADOWS", "false"), "comment");
		assertEquals(one("SHADOWS", "false"), SettingsFiles.read(file));
		try (Stream<Path> files = Files.list(dir)) {
			assertEquals(List.of(file), files.toList());
		}
	}

	@Test
	void aBrokenFileIsKeptBesideAndDoesNotThrow() throws IOException {
		Path file = dir.resolve("pack.txt");
		Files.writeString(file, "A=1\nB=\\u12G4\n");
		assertTrue(SettingsFiles.read(file).isEmpty());
		assertFalse(Files.exists(file));
		assertEquals("A=1\nB=\\u12G4\n", Files.readString(dir.resolve("pack.txt.broken")));
	}

	@Test
	void anUnreadableFileIsAnErrorNotAnEmptyOne() throws IOException {
		// A folder of that name cannot be read as a file on any OS.
		Path file = Files.createDirectory(dir.resolve("pack.txt"));
		assertThrows(IOException.class, () -> SettingsFiles.read(file));
		assertTrue(Files.exists(file));
	}

	@Test
	void aFailedWriteLeavesTheOldFile() throws IOException {
		Path file = dir.resolve("pack.txt");
		SettingsFiles.write(file, one("A", "1"), null);
		Properties bad = new Properties();
		bad.put("A", 5); // store() throws ClassCastException after the file was opened
		assertThrows(ClassCastException.class, () -> SettingsFiles.write(file, bad, null));
		assertEquals(one("A", "1"), SettingsFiles.read(file));
		assertFalse(Files.exists(dir.resolve("pack.txt.new")));
	}
}
