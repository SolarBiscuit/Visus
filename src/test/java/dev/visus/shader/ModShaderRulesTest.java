package dev.visus.shader;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * V-15: which program of a shader pack draws what a mod's shader would have drawn. {@code IrisVertexFormats} loads only with
 * {@code MixinVertexFormatElement} applied, so the checks run in a class loader that makes the same change.
 */
class ModShaderRulesTest {
	private static final class Loader extends ClassLoader {
		Loader() {
			super(ModShaderRulesTest.class.getClassLoader());
		}

		@Override
		protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
			if (!name.startsWith("com.mojang.blaze3d.vertex.") && !name.startsWith("net.irisshaders.iris.") && !name.startsWith("dev.visus.shader.")) {
				return super.loadClass(name, resolve);
			}
			synchronized (getClassLoadingLock(name)) {
				Class<?> loaded = findLoadedClass(name);
				if (loaded != null) return loaded;
				try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
					if (in == null) throw new ClassNotFoundException(name);
					byte[] bytes = in.readAllBytes();
					if (name.endsWith(".VertexFormatElement")) bytes = genericAttributes(bytes);
					return defineClass(name, bytes, 0, bytes.length);
				} catch (IOException e) {
					throw new ClassNotFoundException(name, e);
				}
			}
		}
	}

	private static byte[] genericAttributes(byte[] bytes) {
		ClassNode node = new ClassNode();
		new ClassReader(bytes).accept(node, 0);
		MethodNode method = node.methods.stream().filter(m -> m.name.equals("supportsUsage")).findFirst().orElseThrow();
		method.instructions.clear();
		method.tryCatchBlocks.clear();
		if (method.localVariables != null) method.localVariables.clear();
		method.instructions.add(new InsnNode(Opcodes.ICONST_1));
		method.instructions.add(new InsnNode(Opcodes.IRETURN));
		ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}

	@TestFactory
	Stream<DynamicTest> rules() throws Exception {
		Class<?> checks = new Loader().loadClass("dev.visus.shader.ModShaderRulesChecks");
		Method[] methods = Arrays.stream(checks.getDeclaredMethods())
			.filter(m -> Modifier.isPublic(m.getModifiers()) && !m.isSynthetic() && m.getParameterCount() == 0).toArray(Method[]::new);
		assertTrue(methods.length >= 7, "the checks were found");
		return Arrays.stream(methods).map(m -> DynamicTest.dynamicTest(m.getName(), () -> {
			try {
				m.invoke(null);
			} catch (InvocationTargetException e) {
				throw e.getCause();
			}
		}));
	}
}
