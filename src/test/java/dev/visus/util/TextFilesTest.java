package dev.visus.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Pack sources with a Latin-1 byte used to fail the whole pack (Files.readString is strict UTF-8). */
class TextFilesTest {
	@Test
	void utf8IsReadExactlyAsBefore() {
		String s = "// Licht und Schatten: äöü — 日本\n#version 120\r\n";
		assertEquals(s, TextFiles.decodeUtf8OrLatin1(s.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void latin1CommentNoLongerFailsTheFile(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
		byte[] latin1 = "// Grüße\nvoid main() {}\n".getBytes(StandardCharsets.ISO_8859_1);
		Path f = dir.resolve("final.fsh");
		Files.write(f, latin1);
		assertThrows(MalformedInputException.class, () -> Files.readString(f), "the old read path fails");
		assertEquals("// Grüße\nvoid main() {}\n", TextFiles.decodeUtf8OrLatin1(Files.readAllBytes(f)));
	}
}
