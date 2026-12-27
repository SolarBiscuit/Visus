package net.irisshaders.iris.compat.dh;

import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;
import dev.visus.render.FrameProbe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DhPassRulesTest {
	private final List<Object> writes = new ArrayList<>();
	private Object api;

	/** A setting that remembers every write. */
	@SuppressWarnings("unchecked")
	private <T> IDhApiConfigValue<T> setting() {
		return (IDhApiConfigValue<T>) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IDhApiConfigValue.class}, (self, method, args) -> {
			switch (method.getName()) {
				case "getApiValue":
					return api;
				case "setValue":
					writes.add(api = args[0]);
					return true;
				case "clearValue":
					writes.add("cleared");
					api = null;
					return true;
				default:
					throw new AssertionError(method);
			}
		});
	}

	@AfterEach
	void reset() {
		FrameProbe.Feature.DH_PASS.on = true;
	}

	@Test
	void aSettingIsWrittenOnlyWhenItChanges() {
		IDhApiConfigValue<Boolean> ao = setting();
		for (int frame = 0; frame < 5; frame++) DhPassRules.override(ao, null);
		assertEquals(List.of(), writes, "nothing to give back");
		for (int frame = 0; frame < 5; frame++) DhPassRules.override(ao, false);
		for (int frame = 0; frame < 5; frame++) DhPassRules.override(ao, null);
		assertEquals(List.of(false, "cleared"), writes);
	}

	@Test
	void anotherModsWriteIsOverriddenAgain() {
		IDhApiConfigValue<Boolean> ao = setting();
		DhPassRules.override(ao, false);
		api = true;
		DhPassRules.override(ao, false);
		assertEquals(List.of(false, false), writes);
	}

	@Test
	void theProbeCanMeasureTheOldWay() {
		FrameProbe.Feature.DH_PASS.on = false;
		IDhApiConfigValue<Boolean> ao = setting();
		DhPassRules.override(ao, false);
		DhPassRules.override(ao, false);
		assertEquals(2, writes.size());
	}

	@Test
	void boxesAreLeftOutOfTheShadowPassOnly() {
		assertTrue(DhPassRules.drawsGeneric(false, false, false));
		assertTrue(DhPassRules.drawsGeneric(false, false, true), "a pack that draws its own clouds keeps DH's beacons");
		assertTrue(DhPassRules.drawsGeneric(false, true, false));
		assertFalse(DhPassRules.drawsGeneric(false, true, true));
		for (boolean clouds : new boolean[]{false, true}) {
			for (boolean avoid : new boolean[]{false, true}) assertFalse(DhPassRules.drawsGeneric(true, clouds, avoid));
		}
	}
}
