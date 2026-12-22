package net.irisshaders.iris.shadows;

/**
 * Visus 0.12.0 (V-51): how far from the player a block entity may be and still be drawn in the shadow pass, when the
 * pack sets an entity shadow distance. It is the distance of the entity frustum from
 * {@code ShadowRenderer.createShadowFrustum}; it was {@code halfPlaneLength * multiplier} in every case, which is
 * negative (so everything was culled) for packs that leave the render distance multiplier at -1.
 */
final class ShadowCullDistance {
	private ShadowCullDistance() {
	}

	/**
	 * @param distanceOnly       the pack culls by distance only (it asked for it, or it voxelizes)
	 * @param userDistanceBlocks the shadow distance from the video settings, in blocks
	 * @return the distance in blocks; infinite when nothing is culled by distance
	 */
	static double blockEntities(double halfPlaneLength, float renderMultiplier, boolean distanceOnly, boolean reversed, int userDistanceBlocks) {
		if (distanceOnly) {
			double distance = halfPlaneLength * renderMultiplier;
			return distance <= 0 ? Double.POSITIVE_INFINITY : distance;
		}
		if (renderMultiplier < 0) {
			return reversed ? halfPlaneLength : userDistanceBlocks;
		}
		return halfPlaneLength * renderMultiplier;
	}
}
