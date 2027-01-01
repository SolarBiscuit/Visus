package dev.visus.compat.sodium;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Sodium-fork probe picks the region-arena route. Before 0.6.1 the arena redirect was applied unconditionally, so
 * Emberbium's typed constructor (no {@code COMPACT} read left) failed the require = 1 injection at startup.
 */
class SodiumShapeTest {
	private static final String OLD_INIT = "(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;"
		+ "Lme/jellysquid/mods/sodium/client/gl/arena/staging/StagingBuffer;)V";

	private static ClassNode withInit(String desc) {
		ClassNode n = new ClassNode();
		n.name = SodiumShape.DEVICE_RESOURCES.replace('.', '/');
		n.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "<init>", desc, null, null));
		return n;
	}

	private static ClassNode worldRenderer(boolean bands) {
		ClassNode n = new ClassNode();
		n.name = SodiumShape.WORLD_RENDERER.replace('.', '/');
		n.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "renderSectionManager", "Ljava/lang/Object;", null, null));
		if (bands) {
			n.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL,
				SodiumShape.DISTANCE_BANDS_FIELD, "[I", null, null));
		}
		return n;
	}

	@Test
	void embeddium031UsesTheCompactRedirect() {
		SodiumShape s = SodiumShape.probe(Map.of(
			SodiumShape.DEVICE_RESOURCES, withInit(OLD_INIT),
			SodiumShape.WORLD_RENDERER, worldRenderer(false))::get);
		assertFalse(s.regionVertexType);
		assertFalse(s.distanceBands);
	}

	@Test
	void emberbiumRoutesTheVertexTypeThroughTheRegionManager() {
		SodiumShape s = SodiumShape.probe(Map.of(
			SodiumShape.DEVICE_RESOURCES, withInit(SodiumShape.DEVICE_RESOURCES_TYPED_INIT),
			SodiumShape.WORLD_RENDERER, worldRenderer(true))::get);
		assertTrue(s.regionVertexType);
		assertTrue(s.distanceBands);
	}

	/** The Embeddium build Visus compiles against (on the test classpath) must probe as the old shape. */
	@Test
	void realEmbeddiumDevJarProbesAsTheOldShape() throws Exception {
		SodiumShape s = SodiumShape.probe(name -> {
			try (var in = SodiumShapeTest.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
				if (in == null) {
					return null;
				}
				ClassNode n = new ClassNode();
				new org.objectweb.asm.ClassReader(in).accept(n, org.objectweb.asm.ClassReader.SKIP_CODE);
				return n;
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		});
		org.junit.jupiter.api.Assumptions.assumeTrue(
			SodiumShapeTest.class.getClassLoader().getResource(SodiumShape.DEVICE_RESOURCES.replace('.', '/') + ".class") != null,
			"Embeddium is not on the test classpath");
		assertFalse(s.regionVertexType, "Embeddium 0.3.31 reads ChunkMeshFormats.COMPACT in the arena constructor");
		assertFalse(s.distanceBands);
	}

	/** 0.17.4: read from the jar's files as the mixin plugin does. The jars are local only, so without them this is skipped. */
	@Test
	void realForkJarsProbeFromTheirFiles() throws Exception {
		assertTrue(probeJar("emberbium-").regionVertexType, "Emberbium passes the vertex type to the arena constructor");
		assertTrue(probeJar("emberbium-").distanceBands);
		assertFalse(probeJar("xenon-").regionVertexType, "Xenon reads ChunkMeshFormats.COMPACT");
		assertFalse(probeJar("xenon-").distanceBands);
	}

	private static SodiumShape probeJar(String prefix) throws Exception {
		Path dir = Path.of("referencemods/sodium-forks");
		org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(dir), "no fork jars here");
		try (Stream<Path> jars = Files.list(dir)) {
			Path jar = jars.filter(f -> f.getFileName().toString().startsWith(prefix)).findFirst().orElse(null);
			org.junit.jupiter.api.Assumptions.assumeTrue(jar != null, "no " + prefix + " jar here");
			try (FileSystem files = FileSystems.newFileSystem(jar)) {
				return SodiumShape.probe(name -> {
					try {
						return SodiumShape.read(name, files::getPath);
					} catch (java.io.IOException e) {
						throw new java.io.UncheckedIOException(e);
					}
				});
			}
		}
	}

	@Test
	void unreadableClassesCountAsEmbeddium031() {
		SodiumShape s = SodiumShape.probe(name -> null);
		assertFalse(s.regionVertexType);
		assertFalse(s.distanceBands);
		assertSame(SodiumShape.EMBEDDIUM_031.regionVertexType, s.regionVertexType);
	}
}
