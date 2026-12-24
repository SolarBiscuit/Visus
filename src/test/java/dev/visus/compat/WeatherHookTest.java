package dev.visus.compat;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * V-77: vanilla's rain method has two exits. A hook on both needs a local variable that Gale's argument hooks overwrite when
 * Gale is applied after Visus, and the game does not start. So each exit has a hook of its own.
 */
class WeatherHookTest {
	private static Map<String, Object> values(AnnotationNode node) {
		Map<String, Object> values = new HashMap<>();
		for (int i = 0; node.values != null && i < node.values.size(); i += 2) values.put((String) node.values.get(i), node.values.get(i + 1));
		return values;
	}

	@Test
	void everyExitOfTheRainMethodHasItsOwnHook() throws IOException {
		ClassNode mixin = new ClassNode();
		try (InputStream in = getClass().getResourceAsStream("/net/irisshaders/iris/mixin/MixinLevelRenderer.class")) {
			new ClassReader(in).accept(mixin, ClassReader.SKIP_CODE);
		}
		List<String> exits = new ArrayList<>();
		for (MethodNode method : mixin.methods) {
			if (method.visibleAnnotations == null) continue;
			for (AnnotationNode annotation : method.visibleAnnotations) {
				if (!annotation.desc.endsWith("/injection/Inject;")) continue;
				Map<String, Object> inject = values(annotation);
				if (!inject.get("method").toString().contains("renderSnowAndRain")) continue;
				assertEquals(Type.VOID_TYPE, Type.getReturnType(method.desc));
				for (Object at : (List<?>) inject.get("at")) {
					Map<String, Object> point = values((AnnotationNode) at);
					if ("RETURN".equals(point.get("value")) || "TAIL".equals(point.get("value"))) exits.add(point.get("value") + " " + point.get("ordinal"));
				}
			}
		}
		exits.sort(null);
		assertEquals(List.of("RETURN 0", "TAIL null"), exits);
	}
}
