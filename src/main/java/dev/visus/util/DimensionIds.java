package dev.visus.util;

import net.irisshaders.iris.shaderpack.DimensionId;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * One {@link NamespacedId} per dimension (V-20, V-21).
 *
 * <p>{@code Iris.getCurrentDimension()} built a new id on every call, once per frame and more. Two callers compared
 * those ids by reference: the dimension-change check in {@code MixinMinecraft_PipelineManagement}, which was therefore
 * always true and rebuilt the pipeline on every world join, and the Nether/End check in {@code WorldTimeUniforms}, which
 * was always false. Ids handed out here are interned, seeded with the {@link DimensionId} constants; callers still
 * compare with {@code equals}.
 */
public final class DimensionIds {
	private static final ConcurrentMap<NamespacedId, NamespacedId> INTERNED = new ConcurrentHashMap<>();

	static {
		intern(DimensionId.OVERWORLD);
		intern(DimensionId.NETHER);
		intern(DimensionId.END);
	}

	private DimensionIds() {
	}

	/** The interned id for a dimension. Allocates only the first time a dimension is seen. */
	public static NamespacedId of(String namespace, String path) {
		return intern(new NamespacedId(namespace, path));
	}

	private static NamespacedId intern(NamespacedId id) {
		NamespacedId existing = INTERNED.putIfAbsent(id, id);
		return existing != null ? existing : id;
	}

	/**
	 * True for the Nether and the End, whose {@code worldTime} uniform reports the level's ticking day time instead of the
	 * dimension's fixed time (Iris 1.2.6; Complementary's ender beams depend on it).
	 */
	public static boolean keepsRawTime(NamespacedId dimension) {
		return DimensionId.NETHER.equals(dimension) || DimensionId.END.equals(dimension);
	}
}
