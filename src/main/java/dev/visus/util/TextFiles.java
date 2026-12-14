package dev.visus.util;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** Reading text files written on any OS, in the encodings shader packs actually use. */
public final class TextFiles {
	private TextFiles() {
	}

	/**
	 * Strict UTF-8 (identical to {@code Files.readString}) when the bytes are valid UTF-8; otherwise ISO-8859-1, which
	 * maps every byte to one character, so a Latin-1 or Windows-1252 comment survives instead of failing the file.
	 */
	public static String decodeUtf8OrLatin1(byte[] bytes) {
		try {
			return StandardCharsets.UTF_8.newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT)
				.decode(ByteBuffer.wrap(bytes))
				.toString();
		} catch (CharacterCodingException e) {
			return new String(bytes, StandardCharsets.ISO_8859_1);
		}
	}
}
