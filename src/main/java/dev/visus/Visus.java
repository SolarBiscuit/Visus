package dev.visus;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entry point for the "visus" mod id.
 *
 * <p>Visus ships two mod entries in one jar (see {@code META-INF/mods.toml}):
 * <ul>
 *   <li>{@code visus}: this class; carries the real Visus version.</li>
 *   <li>{@code oculus}: {@link net.irisshaders.iris.Iris}, a compatibility alias on the 1.8.x line with
 *       {@code provides=["iris"]}, so mods that check for Oculus or depend on {@code oculus [1.8.0,)} keep working.</li>
 * </ul>
 * All rendering is still driven from the Iris/Oculus code base; this class only identifies Visus.
 */
@Mod(Visus.MODID)
public final class Visus {
	public static final String MODID = "visus";
	public static final Logger LOGGER = LoggerFactory.getLogger("Visus");

	public Visus() {
		// Client-only mod: never ask the server for it.
		ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
			() -> new IExtensionPoint.DisplayTest(() -> NetworkConstants.IGNORESERVERONLY, (remote, network) -> true));

		// M6: on a dedicated server there is nothing to do. The API and the Flywheel backend are client code.
		if (FMLEnvironment.dist != Dist.CLIENT) {
			LOGGER.warn("Visus is a client-only mod and does nothing on a dedicated server; it can be removed from the server.");
			return;
		}

		LOGGER.info("Visus {} loaded (Oculus-compatible alias {})", version(MODID), version("oculus"));

		// The public API (dev.visus:visus-api): installed now, so mods ordered after "visus" find it in their
		// constructors. Oculus's own code reaches it on first use either way.
		dev.visus.api.impl.VisusApiImpl.init();

		// /visus cache clear
		net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(VisusCommands::register);

		// The Flywheel backend (absorbed from irisflw) only exists when Flywheel is installed. FlywheelSetup is the
		// only class here that references Flywheel, so it is never loaded otherwise.
		if (net.minecraftforge.fml.ModList.get().isLoaded("flywheel")) {
			dev.visus.flywheel.FlywheelSetup.init();
		}
	}

	private static String version(String modId) {
		return net.minecraftforge.fml.ModList.get().getModContainerById(modId)
			.map(c -> c.getModInfo().getVersion().toString()).orElse("?");
	}
}
