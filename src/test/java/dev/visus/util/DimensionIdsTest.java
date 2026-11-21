package dev.visus.util;

import net.irisshaders.iris.shaderpack.DimensionId;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * V-20 / V-21: Iris.getCurrentDimension() returned a new NamespacedId per call and two callers compared them by
 * reference: the world-join check (always "changed", so every join rebuilt the pipeline) and the Nether/End worldTime
 * check (never true).
 */
class DimensionIdsTest {
	/** Strings as a level's ResourceLocation would hand them over: equal, but not the constants' instances. */
	private static String runtime(String s) {
		return new String(s.toCharArray());
	}

	@Test
	void vanillaDimensionsAreTheDimensionIdConstants() {
		assertSame(DimensionId.OVERWORLD, DimensionIds.of(runtime("minecraft"), runtime("overworld")));
		assertSame(DimensionId.NETHER, DimensionIds.of(runtime("minecraft"), runtime("the_nether")));
		assertSame(DimensionId.END, DimensionIds.of(runtime("minecraft"), runtime("the_end")));
	}

	@Test
	void aModDimensionIsInternedOnce() {
		NamespacedId first = DimensionIds.of(runtime("twilightforest"), runtime("twilight_forest"));
		NamespacedId second = DimensionIds.of(runtime("twilightforest"), runtime("twilight_forest"));

		assertSame(first, second);
	}

	@Test
	void theOldPerCallIdNeverMatchedByReference() {
		// What getCurrentDimension() used to return: the reason the old == / != checks were always false / true.
		NamespacedId perCall = new NamespacedId(runtime("minecraft"), runtime("the_nether"));

		assertNotSame(DimensionId.NETHER, perCall);
		assertTrue(DimensionIds.keepsRawTime(perCall));
	}

	@Test
	void onlyTheNetherAndTheEndKeepRawTime() {
		assertTrue(DimensionIds.keepsRawTime(DimensionIds.of("minecraft", "the_nether")));
		assertTrue(DimensionIds.keepsRawTime(DimensionIds.of("minecraft", "the_end")));
		assertFalse(DimensionIds.keepsRawTime(DimensionIds.of("minecraft", "overworld")));
		assertFalse(DimensionIds.keepsRawTime(DimensionIds.of("somemod", "the_nether")));
		assertFalse(DimensionIds.keepsRawTime(null));
	}
}
