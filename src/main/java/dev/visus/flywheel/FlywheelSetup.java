package dev.visus.flywheel;

import dev.visus.flywheel.backend.IrisFlwBackends;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;

/**
 * Starts Visus's Flywheel backend (absorbed from irisflw's Forge entry point). Called from {@code dev.visus.Visus}
 * only when Flywheel is installed; nothing else outside this package references Flywheel.
 */
public final class FlywheelSetup {
	private FlywheelSetup() {
	}

	public static void init() {
		IrisFlw.init();

		// irisflw's check: ScalableLux replaces the light engine in a way this backend does not support. Visus (M6):
		// checked on the client, where both mods run. irisflw used the server's login event and mod list, so the
		// warning never reached a player on a remote server, and a server with the mods sent it to every player.
		if (ModList.get().isLoaded("scalablelux")) {
			MinecraftForge.EVENT_BUS.addListener(FlywheelSetup::warnScalableLux);
		}
	}

	private static void warnScalableLux(ClientPlayerNetworkEvent.LoggingIn event) {
		event.getPlayer().displayClientMessage(
			Component.literal("Visus's Flywheel backend is not compatible with ScalableLux!").withStyle(ChatFormatting.DARK_RED), false);
	}
}
