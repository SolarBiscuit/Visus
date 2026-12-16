package dev.visus.api.impl;

import dev.visus.api.VisusApi;
import dev.visus.api.spi.ApiInstance;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * V-42 (0.9.9): the API is installed from Iris.onEarlyInitialize and again from the mod constructor, so init() must
 * be safe to call twice and must leave the API reachable through the public entry point. The start-up ordering itself
 * is checked in game: NeoVoxy no longer logs "Visus is installed but has not installed its API".
 */
class VisusApiImplInitTest {
	@Test
	void initInstallsOnceAndCanRunAgain() {
		VisusApiImpl.init();
		VisusApiImpl.init();

		assertSame(VisusApiImpl.INSTANCE, ApiInstance.get());
		assertTrue(VisusApi.get().isPresent());
	}
}
