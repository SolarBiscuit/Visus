package net.irisshaders.iris.compat.dh;

import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;
import dev.visus.render.FrameProbe;

import java.util.Objects;

/** Visus 0.15.7: decisions of the Distant Horizons events that need neither the game nor GL, so they are unit-tested. */
final class DhPassRules {
	private DhPassRules() {
	}

	/**
	 * Overrides a setting of Distant Horizons, or gives it back to the player ({@code wanted} null). Only when that
	 * changes something (PM-26): DH takes a lock and calls every listener on each write, even of the same value.
	 */
	static <T> void override(IDhApiConfigValue<T> setting, T wanted) {
		if (FrameProbe.Feature.DH_PASS.on && Objects.equals(setting.getApiValue(), wanted)) return;
		if (wanted == null) setting.clearValue();
		else setting.setValue(wanted);
	}

	/**
	 * V-90: Distant Horizons draws its clouds, beacons and other boxes in the shadow pass too. They have no shadow program,
	 * and went into the main picture's targets with the shadow map's viewport.
	 */
	static boolean drawsGeneric(boolean shadowPass, boolean clouds, boolean avoidClouds) {
		return !shadowPass && !(clouds && avoidClouds);
	}
}
