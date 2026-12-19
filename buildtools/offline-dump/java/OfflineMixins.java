import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The Visus mixins the offline dump's code path needs, applied as plain bytecode edits to copies of the target
 * classes (Mixin itself only runs inside FML's launcher). Writes the edited classes under {@code <out dir>}, which the
 * {@code offlineShaderDump} task puts ahead of Minecraft on the dump's classpath.
 * <p>
 * Each stand-in names its mixin; when that mixin changes, change the stand-in (the T1 Glimmer launch per release
 * catches a stand-in that drifted).
 * <ul>
 *   <li>{@code MixinVertexFormatElement}: {@code supportsUsage} returns true for {@code GENERIC} and {@code PADDING}.
 *   Without it {@code IrisVertexFormats} (and so {@code ShaderKey}) cannot be initialised.</li>
 * </ul>
 * Usage: {@code java -cp <offlineDump runtime classpath> OfflineMixins <out dir>}
 */
public final class OfflineMixins {
	private static final String ELEMENT = "com/mojang/blaze3d/vertex/VertexFormatElement";
	private static final String USAGE = ELEMENT + "$Usage";

	public static void main(String[] args) throws IOException {
		Path out = Path.of(args[0]);
		write(out, ELEMENT, vertexFormatElement(read(ELEMENT)));
	}

	private static byte[] read(String internalName) throws IOException {
		try (InputStream in = OfflineMixins.class.getClassLoader().getResourceAsStream(internalName + ".class")) {
			if (in == null) {
				throw new IOException(internalName + " is not on the classpath");
			}
			return in.readAllBytes();
		}
	}

	private static void write(Path out, String internalName, byte[] bytes) throws IOException {
		Path file = out.resolve(internalName + ".class");
		Files.createDirectories(file.getParent());
		Files.write(file, bytes);
	}

	/** {@code if (usage == GENERIC || usage == PADDING) return true;} at the head of {@code supportsUsage(int, Usage)}. */
	static byte[] vertexFormatElement(byte[] original) {
		ClassReader reader = new ClassReader(original);
		ClassWriter writer = new ClassWriter(reader, 0);
		boolean[] patched = {false};
		reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
				MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
				if (!name.equals("supportsUsage") || !descriptor.equals("(IL" + USAGE + ";)Z")) {
					return mv;
				}
				patched[0] = true;
				return new MethodVisitor(Opcodes.ASM9, mv) {
					@Override
					public void visitCode() {
						super.visitCode();
						Label yes = new Label();
						Label no = new Label();
						super.visitVarInsn(Opcodes.ALOAD, 2);
						super.visitFieldInsn(Opcodes.GETSTATIC, USAGE, "GENERIC", "L" + USAGE + ";");
						super.visitJumpInsn(Opcodes.IF_ACMPEQ, yes);
						super.visitVarInsn(Opcodes.ALOAD, 2);
						super.visitFieldInsn(Opcodes.GETSTATIC, USAGE, "PADDING", "L" + USAGE + ";");
						super.visitJumpInsn(Opcodes.IF_ACMPNE, no);
						super.visitLabel(yes);
						super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
						super.visitInsn(Opcodes.ICONST_1);
						super.visitInsn(Opcodes.IRETURN);
						super.visitLabel(no);
						super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
					}

					@Override
					public void visitMaxs(int maxStack, int maxLocals) {
						super.visitMaxs(Math.max(maxStack, 2), maxLocals);
					}
				};
			}
		}, 0);
		if (!patched[0]) {
			throw new IllegalStateException("VertexFormatElement.supportsUsage(int, Usage) not found: update the stand-in for MixinVertexFormatElement");
		}
		return writer.toByteArray();
	}
}
