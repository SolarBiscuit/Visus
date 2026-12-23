package dev.visus.render;

import net.irisshaders.iris.Iris;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * V-37: whether the terrain list of an earlier shadow pass still covers this one, so the chunk graph is not searched
 * every frame.
 *
 * <p>The list depends on the player's view, not only on the light: the shadow frustum is the view frustum drawn out
 * towards the light. A list is therefore built with every section box grown by {@link #PADDING} blocks, and used while
 * nothing in that volume can have moved further than that. A point of the volume is a point of the view frustum plus a
 * stretch of light direction. The first moves at most as far as the frustum corner that moved furthest, the second at
 * most the change of direction times its length. Both only matter inside loaded terrain ({@code reach}).
 *
 * <p>When the view turns or moves fast, or chunks change every frame, no list would live long: then nothing is grown,
 * and the list is exactly the one built before 0.13.0. Render thread only; no allocation after construction.
 */
public final class ShadowListReuse {
	/** How far section boxes are grown when a list is meant to be kept. */
	static final float PADDING = 8.0f;
	/** Movement per frame, in blocks, above which a list would be replaced within a few frames. */
	static final float CALM_STEP = 1.0f;

	/** Set by the Sodium-family mixin: vanilla's renderer keeps its own list and must search every pass. */
	public static boolean supported;
	/** How far this pass's viewport grows its boxes; 0 outside a calm shadow pass. */
	public static float padding;
	/** The player's view differs from the last shadow pass, so the main list has to be rebuilt too. */
	public static boolean viewChanged = true;
	/** The list built last does not cover this pass. */
	public static boolean viewOutgrown = true;
	/** The instance of the pass being drawn, for {@link #listBuilt}. */
	private static ShadowListReuse current;
	private static long reused, built;

	private final float[] corners = new float[24], lastCorners = new float[24], listCorners = new float[24];
	private final double[] camera = new double[3], lastCamera = new double[3], listCamera = new double[3];
	private final Vector3f light = new Vector3f(), lastLight = new Vector3f(), listLight = new Vector3f();
	private final Matrix4f inverse = new Matrix4f();
	private final Vector3f near = new Vector3f(), middle = new Vector3f();
	private double key, listKey;
	private float reach;
	private float listPadding = -1.0f; // no list yet
	private boolean hasLast, terrainChanged;

	/**
	 * Call before the shadow viewport is created.
	 *
	 * @param light the unit vector towards the light
	 * @param reach how far from the camera loaded terrain can be, in blocks
	 * @param key   anything else the frustum depends on; a different value means a new list
	 */
	public void begin(Matrix4fc view, Matrix4fc projection, double x, double y, double z, Vector3f light, float reach, double key) {
		setCorners(view, projection, reach);
		camera[0] = x;
		camera[1] = y;
		camera[2] = z;
		this.light.set(light);
		this.key = key;
		this.reach = reach;

		float step = hasLast ? drift(lastCorners, lastCamera, lastLight) : Float.POSITIVE_INFINITY;
		viewChanged = !hasLast || !same();
		padding = step <= CALM_STEP && !terrainChanged ? PADDING : 0.0f;
		viewOutgrown = !(listPadding >= 0.0f && key == listKey && drift(listCorners, listCamera, listLight) <= listPadding);

		System.arraycopy(corners, 0, lastCorners, 0, 24);
		System.arraycopy(camera, 0, lastCamera, 0, 3);
		lastLight.set(this.light);
		hasLast = true;
		terrainChanged = false;
		current = this;
	}

	/**
	 * The pass searches the graph: the list belongs to this pass's view from now on.
	 *
	 * @param terrainChanged whether the terrain was a reason to search
	 */
	public static void listBuilt(boolean terrainChanged) {
		ShadowListReuse c = current;
		if (c == null) return;
		System.arraycopy(c.corners, 0, c.listCorners, 0, 24);
		System.arraycopy(c.camera, 0, c.listCamera, 0, 3);
		c.listLight.set(c.light);
		c.listKey = c.key;
		c.listPadding = padding;
		c.terrainChanged = terrainChanged;
		built++;
		log();
	}

	public static void listReused() {
		if (FrameProbe.ENABLED) FrameProbe.reused = true;
		reused++;
		log();
	}

	private static void log() {
		if (ExtendedVertexData.COUNT && (reused + built) % 1024 == 0) Iris.logger.info("Shadow terrain: {}", debugText());
	}

	/** For F3: how many shadow passes used the list of an earlier one. */
	public static String debugText() {
		long total = reused + built;
		return "list reused in " + (total == 0 ? 0 : reused * 100 / total) + " % of passes";
	}

	/** Also after a pass, or when it is abandoned: other viewports must not be grown. */
	public static void searchAlways() {
		padding = 0.0f;
		viewOutgrown = true;
		viewChanged = true;
		current = null;
	}

	private boolean same() {
		for (int i = 0; i < 24; i++) {
			if (corners[i] != lastCorners[i]) return false;
		}
		return camera[0] == lastCamera[0] && camera[1] == lastCamera[1] && camera[2] == lastCamera[2];
	}

	/** An upper bound on how far a point of the shadow volume moved since the given view. NaN never passes a comparison. */
	private float drift(float[] fromCorners, double[] fromCamera, Vector3f fromLight) {
		float dx = (float) (camera[0] - fromCamera[0]), dy = (float) (camera[1] - fromCamera[1]), dz = (float) (camera[2] - fromCamera[2]);
		float max = dx * dx + dy * dy + dz * dz; // the distance culling follows the camera itself
		for (int i = 0; i < 24; i += 3) {
			float cx = corners[i] - fromCorners[i] + dx, cy = corners[i + 1] - fromCorners[i + 1] + dy, cz = corners[i + 2] - fromCorners[i + 2] + dz;
			float d = cx * cx + cy * cy + cz * cz;
			if (!(d <= max)) max = d;
		}
		// Both ends of the stretch are within reach of the camera, so it is at most twice that long.
		return (float) Math.sqrt(max) + 2.0f * reach * light.distance(fromLight);
	}

	/** The view frustum's corners relative to the camera, with the far side moved in to {@code reach}. */
	private void setCorners(Matrix4fc view, Matrix4fc projection, float reach) {
		projection.mul(view, inverse).invert();
		for (int i = 0; i < 4; i++) {
			float ndcX = (i & 1) == 0 ? -1 : 1, ndcY = (i & 2) == 0 ? -1 : 1;
			inverse.transformProject(ndcX, ndcY, -1, near);
			inverse.transformProject(ndcX, ndcY, 0, middle); // not the far plane, which can be at infinity
			float nearDepth = depth(view, near), middleDepth = depth(view, middle);
			float t = (reach - nearDepth) / (middleDepth - nearDepth);
			put(i, near.x, near.y, near.z);
			put(i + 4, near.x + t * (middle.x - near.x), near.y + t * (middle.y - near.y), near.z + t * (middle.z - near.z));
		}
	}

	private static float depth(Matrix4fc view, Vector3f p) {
		return -(view.m02() * p.x + view.m12() * p.y + view.m22() * p.z + view.m32());
	}

	private void put(int corner, float x, float y, float z) {
		corners[corner * 3] = x;
		corners[corner * 3 + 1] = y;
		corners[corner * 3 + 2] = z;
	}
}
