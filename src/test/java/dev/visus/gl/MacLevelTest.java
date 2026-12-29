package dev.visus.gl;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * macOS stops at OpenGL 4.1. LWJGL has no address for a newer function there, and calling it ends the game. Every call of a
 * newer function therefore needs a check of the driver's abilities in the same method, or a line in
 * {@code buildtools/gl41-allowed.txt} ({@code Class#method} or {@code Class#*}) that says who checks. This sees calls, not shader code and not what Apple's driver does.
 */
class MacLevelTest {
	private static final String GL = "org/lwjgl/opengl/";
	/** Extensions beyond 4.1 core that Apple's driver has, or whose functions are in 4.1 core. */
	private static final Set<String> APPLE = Set.of("ARBTextureSwizzle", "ARBDrawBuffersBlend", "EXTTextureFilterAnisotropic", "GLCapabilities", "GL", "GLUtil");

	private record Call(String caller, String gl, boolean guarded) {
	}

	private final Map<String, ClassNode> lwjgl = new HashMap<>();

	private ClassNode lwjgl(String name) throws IOException {
		ClassNode known = lwjgl.get(name);
		if (known != null) return known;
		try (InputStream in = getClass().getResourceAsStream("/" + name + ".class")) {
			ClassNode node = new ClassNode();
			new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
			lwjgl.put(name, node);
			return node;
		}
	}

	/** The class that brought the function: javac names the class in the source, which may only inherit it. */
	private String origin(MethodInsnNode call) throws IOException {
		for (String owner = call.owner; owner != null && owner.startsWith(GL); ) {
			ClassNode node = lwjgl(owner);
			if (node.methods.stream().anyMatch(m -> m.name.equals(call.name) && m.desc.equals(call.desc))) {
				String name = owner.substring(GL.length());
				// GL43 is the compatibility twin of GL43C and only passes calls on.
				if (name.matches("GL\\d\\d")) {
					String core = GL + name + "C";
					for (String c = core; c != null && c.startsWith(GL); c = lwjgl(c).superName) {
						if (lwjgl(c).methods.stream().anyMatch(m -> m.name.equals(call.name) && m.desc.equals(call.desc))) return c.substring(GL.length());
					}
				}
				return name;
			}
			owner = node.superName;
		}
		return call.owner.substring(GL.length());
	}

	private static boolean beyondMac(String origin) {
		if (APPLE.contains(origin)) return false;
		if (origin.matches("GL\\d\\dC?")) return Integer.parseInt(origin.substring(2, 4)) > 41;
		return Character.isUpperCase(origin.charAt(0)) && origin.matches("(ARB|EXT|KHR|NV|AMD|INTEL|MESA|OVR|ATI).*");
	}

	private List<Call> calls(ClassNode node) throws IOException {
		List<Call> out = new ArrayList<>();
		for (MethodNode method : node.methods) {
			boolean guarded = false;
			List<String> found = new ArrayList<>();
			for (AbstractInsnNode insn : method.instructions) {
				if (insn instanceof FieldInsnNode f && (f.owner.equals(GL + "GLCapabilities") || f.desc.equals("Z") && f.name.matches("(supports|has)[A-Z].*"))) guarded = true;
				if (!(insn instanceof MethodInsnNode call)) continue;
				if (call.name.startsWith("supports") && call.desc.endsWith("Z")) guarded = true;
				if (call.owner.startsWith(GL) && call.getOpcode() == Opcodes.INVOKESTATIC && call.name.startsWith("gl")) {
					String origin = origin(call);
					if (beyondMac(origin)) found.add(origin + "." + call.name);
				}
			}
			for (String gl : found) out.add(new Call(node.name.substring(node.name.lastIndexOf('/') + 1) + "#" + method.name, gl, guarded));
		}
		return out;
	}

	private static ClassNode read(byte[] bytes) {
		ClassNode node = new ClassNode();
		new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		return node;
	}

	@Test
	void everyNewerCallIsGuarded() throws Exception {
		Map<String, String> allowed = new TreeMap<>();
		for (String line : Files.readAllLines(Path.of("buildtools/gl41-allowed.txt"))) {
			if (line.isBlank() || line.startsWith("#")) continue;
			String[] parts = line.trim().split("\\s+", 2);
			assertEquals(2, parts.length, "a line without a reason: " + line);
			allowed.put(parts[0], parts[1]);
		}
		Set<String> unguarded = new TreeSet<>();
		Set<String> unused = new TreeSet<>(allowed.keySet());
		int classes = 0;
		for (String set : new String[]{"main", "sodiumCompatibility", "vendored", "desktop"}) {
			Path root = Path.of("build/classes/java", set);
			if (!Files.isDirectory(root)) continue;
			try (Stream<Path> files = Files.walk(root)) {
				for (Path file : files.filter(f -> f.toString().endsWith(".class")).toList()) {
					classes++;
					for (Call call : calls(read(Files.readAllBytes(file)))) {
						String all = call.caller.substring(0, call.caller.indexOf('#') + 1) + "*";
						if (allowed.containsKey(call.caller)) unused.remove(call.caller);
						else if (allowed.containsKey(all)) unused.remove(all);
						else if (!call.guarded) unguarded.add(call.caller + " calls " + call.gl);
					}
				}
			}
		}
		assertTrue(classes > 500, "the compiled classes were found: " + classes);
		assertEquals("", String.join("\n", unguarded), "calls macOS does not have, without a check and not in buildtools/gl41-allowed.txt");
		assertEquals("", String.join("\n", unused), "lines of gl41-allowed.txt that nothing needs any more");
	}

	/** The test above is worth something only if it finds a call like this one. */
	static final class Faulty {
		static void unguarded() {
			org.lwjgl.opengl.GL43C.glDispatchCompute(1, 1, 1);
		}

		static void guarded() {
			if (org.lwjgl.opengl.GL.getCapabilities().OpenGL43) org.lwjgl.opengl.GL43C.glDispatchCompute(1, 1, 1);
		}

		static void old() {
			org.lwjgl.opengl.GL43C.glUseProgram(0); // named after GL43C, but from OpenGL 2.0
		}
	}

	@Test
	void anUnguardedCallIsFound() throws Exception {
		try (InputStream in = getClass().getResourceAsStream("MacLevelTest$Faulty.class")) {
			List<Call> calls = calls(read(in.readAllBytes()));
			assertEquals(List.of(new Call("MacLevelTest$Faulty#unguarded", "GL43C.glDispatchCompute", false),
				new Call("MacLevelTest$Faulty#guarded", "GL43C.glDispatchCompute", true)), calls);
		}
	}
}
