package dev.visus.shader;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.irisshaders.iris.gl.shader.ShaderCompileException;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** With OpenGL 4.1 every refused pack asked the player to report it to the developers of Oculus (0.16.3, 2026-12-29). */
class PackNeedsTest {
	private static TranslatableContents message(Exception e) {
		return (TranslatableContents) PackNeeds.message(e).getContents();
	}

	@Test
	void saysWhatTheDriverLacks() {
		PackNeeds needs = new PackNeeds("compute shaders", "4.3", "no compute");
		assertEquals("visus.load.failure.unsupported", message(needs).getKey());
		TranslatableContents wrapped = message(new RuntimeException("Shader compilation failed for compute a!", needs));
		assertEquals("visus.load.failure.unsupported", wrapped.getKey());
		assertArrayEquals(new Object[]{"compute shaders", "4.3"}, wrapped.getArgs());
	}

	@Test
	void otherFailuresKeepTheirMessage() {
		assertEquals("iris.load.failure.shader", message(new ShaderCompileException("a.fsh", "error")).getKey());
		assertEquals("iris.load.failure.generic", message(new RuntimeException("x", new IllegalStateException("y"))).getKey());
	}

	@Test
	void noTextSendsPlayersToOculus() throws IOException {
		for (String language : new String[]{"en_us", "et_ee", "nl_nl"}) {
			try (Reader in = new InputStreamReader(getClass().getResourceAsStream("/assets/iris/lang/" + language + ".json"), StandardCharsets.UTF_8)) {
				JsonObject texts = JsonParser.parseReader(in).getAsJsonObject();
				assertFalse(texts.get("iris.load.failure.generic").getAsString().contains("Oculus"), language);
				if (language.equals("en_us")) assertTrue(texts.get("visus.load.failure.unsupported").getAsString().contains("%s"));
			}
		}
	}
}
