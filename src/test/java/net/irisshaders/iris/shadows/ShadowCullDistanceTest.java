package net.irisshaders.iris.shadows;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** V-51 (Visus 0.12.0): shadow-pass block entities are culled at the entity frustum's distance. */
class ShadowCullDistanceTest {
	private static final int USER_BLOCKS = 8 * 16;

	@Test
	void theUsersDistanceIsUsedWhenThePackSetsNone() {
		// shadowDistanceRenderMul = -1 with entityShadowDistanceMul = 0.5: this was 128 * -0.5, so nothing was drawn.
		assertEquals(128.0, ShadowCullDistance.blockEntities(160, -0.5f, false, false, USER_BLOCKS));
	}

	@Test
	void aPackDistanceIsTheHalfPlaneTimesTheMultiplier() {
		assertEquals(80.0, ShadowCullDistance.blockEntities(160, 0.5f, false, false, USER_BLOCKS));
		assertEquals(80.0, ShadowCullDistance.blockEntities(160, 0.5f, true, false, USER_BLOCKS));
		assertEquals(80.0, ShadowCullDistance.blockEntities(160, 0.5f, false, true, USER_BLOCKS));
	}

	@Test
	void distanceOnlyCullingWithoutADistanceCullsNothing() {
		assertEquals(Double.POSITIVE_INFINITY, ShadowCullDistance.blockEntities(160, -0.5f, true, false, USER_BLOCKS));
		assertEquals(Double.POSITIVE_INFINITY, ShadowCullDistance.blockEntities(160, 0f, true, false, USER_BLOCKS));
	}

	@Test
	void reversedCullingReadsANegativeMultiplierAsOne() {
		assertEquals(160.0, ShadowCullDistance.blockEntities(160, -0.5f, false, true, USER_BLOCKS));
	}
}
