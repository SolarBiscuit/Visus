package dev.visus.compat;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * V-79: Forge keeps vanilla's {@code renderTrim(..., HumanoidModel, ...)} but calls its own overload with {@code Model}. A hook on
 * vanilla's one applies without an error and never runs. So each method the armor layer mixin hooks must be one that another method
 * of the game's class calls, and a bare name is allowed only while the class has a single method of that name.
 */
class ArmorLayerHookTest {
	private static final String MIXIN = "net/irisshaders/iris/mixin/entity_render_context/MixinHumanoidArmorLayer";
	private static final String TARGET = "net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer";

	private static ClassNode read(String name) throws IOException {
		ClassNode node = new ClassNode();
		try (InputStream in = ArmorLayerHookTest.class.getResourceAsStream("/" + name + ".class")) {
			new ClassReader(in).accept(node, 0);
		}
		return node;
	}

	private static Object value(AnnotationNode node, String key) {
		Map<Object, Object> values = new HashMap<>();
		for (int i = 0; i < node.values.size(); i += 2) values.put(node.values.get(i), node.values.get(i + 1));
		return values.get(key);
	}

	@Test
	void everyHookedMethodIsOneTheGameCalls() throws IOException {
		ClassNode target = read(TARGET);
		TreeSet<String> called = new TreeSet<>();
		for (MethodNode method : target.methods) {
			for (AbstractInsnNode insn : method.instructions) {
				if (insn instanceof MethodInsnNode call && call.owner.equals(TARGET) && !(call.name + call.desc).equals(method.name + method.desc)) {
					called.add(call.name + call.desc);
				}
			}
		}
		List<String> problems = new ArrayList<>();
		int trimHooks = 0;
		for (MethodNode method : read(MIXIN).methods) {
			if (method.visibleAnnotations == null) continue;
			for (AnnotationNode annotation : method.visibleAnnotations) {
				if (!annotation.desc.endsWith("/injection/Inject;")) continue;
				for (Object hooked : (List<?>) value(annotation, "method")) {
					String name = hooked.toString();
					if (name.startsWith("renderTrim")) trimHooks++;
					List<String> matches = target.methods.stream().map(m -> m.name + m.desc)
							.filter(m -> name.contains("(") ? m.equals(name) : m.startsWith(name + "(")).toList();
					if (matches.size() != 1) {
						problems.add(method.name + ": " + matches.size() + " methods match " + name);
					} else if (!called.contains(matches.get(0))) {
						problems.add(method.name + ": nothing calls " + name);
					}
				}
			}
		}
		assertEquals(List.of(), problems);
		assertEquals(2, trimHooks);
	}
}
