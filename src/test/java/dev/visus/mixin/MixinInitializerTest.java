package dev.visus.mixin;

import dev.visus.render.FrameProbe;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mixin 0.8.5 tells the initializers of a mixin's fields from its constructor by line numbers, and drops without a word what
 * it takes for the constructor. With an initializer on two lines at the end, that is every field before it (0.15.5: a null
 * field in the first shadow pass). The rule is that of MixinApplicatorStandard#getConstructorRange.
 */
class MixinInitializerTest {
	@Test
	void noFieldInitializerIsDropped() throws Exception {
		Path classes = Path.of(FrameProbe.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
		List<String> dropped = new ArrayList<>();
		int mixins = 0;
		try (Stream<Path> files = Files.walk(classes)) {
			for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
				ClassNode node = read(file);
				if (node.invisibleAnnotations == null || node.invisibleAnnotations.stream().noneMatch(a -> a.desc.endsWith("/Mixin;"))) continue;
				mixins++;
				for (MethodNode method : node.methods) {
					if (method.name.equals("<init>")) dropped(node, method, dropped);
				}
			}
		}
		assertTrue(mixins > 150, mixins + " mixins found in " + classes);
		assertEquals(List.of(), dropped, "give the class a last field initializer that fits on one line");
	}

	private static void dropped(ClassNode node, MethodNode constructor, List<String> out) {
		int line = 0, start = -1, end = -1;
		boolean lineAfterLastField = false;
		List<String> fields = new ArrayList<>();
		List<Integer> lines = new ArrayList<>();
		for (AbstractInsnNode insn : constructor.instructions) {
			if (insn instanceof LineNumberNode number) {
				line = number.line;
				lineAfterLastField = true;
			} else if (start < 0) {
				if (insn instanceof MethodInsnNode call && call.name.equals("<init>")) start = line;
			} else if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD) {
				fields.add(field.name);
				lines.add(line);
				lineAfterLastField = false;
			} else if (insn.getOpcode() == Opcodes.RETURN) {
				end = lineAfterLastField ? line : start;
			}
		}
		for (int i = 0; i < fields.size(); i++) {
			if (lines.get(i) > start && lines.get(i) < end) out.add(node.name + "#" + fields.get(i));
		}
	}

	private static ClassNode read(Path file) {
		try {
			ClassNode node = new ClassNode();
			new ClassReader(Files.readAllBytes(file)).accept(node, 0);
			return node;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
