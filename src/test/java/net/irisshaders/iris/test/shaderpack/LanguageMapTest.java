package net.irisshaders.iris.test.shaderpack;

import net.irisshaders.iris.shaderpack.LanguageMap;
import net.irisshaders.iris.test.IrisTests;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

public class LanguageMapTest {
	@Test
	void testLoadLanguages() throws IOException {
		// ensure that we only loaded two language files
		LanguageMap languageMap = new LanguageMap(IrisTests.getTestShaderPackPath("language_maps").resolve("lang"));
		Assertions.assertEquals(2, languageMap.getLanguages().size(), "number of languages loaded");

		// test that en_US.lang was loaded properly
		{
			Map<String, String> english = languageMap.getTranslations("en_us");
			Assertions.assertNotNull(english, "en_us translations");

			Assertions.assertEquals(2, english.size(), "number of translations in en_US.lang");
			Assertions.assertEquals("Test screen", english.get("screen.TEST"));
			Assertions.assertEquals("Test option", english.get("option.TEST_OPTION"));
		}

		// test that fr_FR.lang was loaded properly
		{
			Map<String, String> french = languageMap.getTranslations("fr_fr");
			Assertions.assertNotNull(french, "fr_fr translations");

			Assertions.assertEquals(1, french.size(), "number of translations in fr_FR.lang");
			Assertions.assertEquals("Écran de test", french.get("screen.TEST"));
		}
	}
}
