package dev.visus.compat.sodium;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;

/**
 * Which shape of Embeddium-family internals is loaded: Embeddium 0.3.x, Xenon, or Emberbium 0.3.32+. All three keep mod
 * id {@code embeddium} and the same packages, so this probes for the features Visus depends on instead of names.
 *
 * <p>Read from the class files in the mod's jar before any of these classes load (the Sodium-compat mixin plugin). Mixin's
 * own bytecode provider cannot do it: on ModLauncher it refuses classes without their transformers (0.17.4).
 * A class that cannot be read counts as the Embeddium 0.3.31 shape, which is what the mixins were written against.
 */
public final class SodiumShape {
	/** {@code RenderRegion$DeviceResources}: its constructor takes the vertex type from Emberbium 0.3.32. */
	public static final String DEVICE_RESOURCES = "me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion$DeviceResources";
	static final String DEVICE_RESOURCES_TYPED_INIT = "(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;"
		+ "Lme/jellysquid/mods/sodium/client/gl/arena/staging/StagingBuffer;"
		+ "Lme/jellysquid/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;)V";
	/** {@code SodiumWorldRenderer}: Emberbium draws terrain in distance bands under shader packs. */
	public static final String WORLD_RENDERER = "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer";
	static final String DISTANCE_BANDS_FIELD = "SECTION_DISTANCE_BANDS";

	/** The Embeddium 0.3.31 shape, used when nothing could be probed. */
	public static final SodiumShape EMBEDDIUM_031 = new SodiumShape(false, false);

	/**
	 * Region arenas take their vertex type (and so their stride) from {@code RenderRegionManager}, not from
	 * {@code ChunkMeshFormats.COMPACT}. Visus then routes the extended (XHFP) format through the region manager.
	 */
	public final boolean regionVertexType;
	/** {@code SodiumWorldRenderer.drawChunkLayer} splits shader-pack terrain draws into distance bands. */
	public final boolean distanceBands;

	SodiumShape(boolean regionVertexType, boolean distanceBands) {
		this.regionVertexType = regionVertexType;
		this.distanceBands = distanceBands;
	}

	/**
	 * Probes the loaded classes.
	 *
	 * @param classes returns the untransformed class node for a binary name, or null if it cannot be read
	 */
	public static SodiumShape probe(Function<String, ClassNode> classes) {
		ClassNode resources = classes.apply(DEVICE_RESOURCES);
		ClassNode worldRenderer = classes.apply(WORLD_RENDERER);
		return new SodiumShape(
			resources != null && hasMethod(resources, "<init>", DEVICE_RESOURCES_TYPED_INIT),
			worldRenderer != null && hasField(worldRenderer, DISTANCE_BANDS_FIELD));
	}

	/** A class from its file, without method bodies. {@code files} gives the path of a file in the mod's jar. */
	public static ClassNode read(String name, Function<String, Path> files) throws IOException {
		ClassNode node = new ClassNode();
		new ClassReader(Files.readAllBytes(files.apply(name.replace('.', '/') + ".class"))).accept(node, ClassReader.SKIP_CODE);
		return node;
	}

	static boolean hasMethod(ClassNode node, String name, String desc) {
		for (MethodNode m : node.methods) {
			if (m.name.equals(name) && m.desc.equals(desc)) {
				return true;
			}
		}
		return false;
	}

	static boolean hasField(ClassNode node, String name) {
		for (FieldNode f : node.fields) {
			if (f.name.equals(name)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public String toString() {
		return "regionVertexType=" + regionVertexType + ", distanceBands=" + distanceBands;
	}
}
