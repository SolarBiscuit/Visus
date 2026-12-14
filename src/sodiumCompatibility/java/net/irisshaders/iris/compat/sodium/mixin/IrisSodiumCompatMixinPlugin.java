package net.irisshaders.iris.compat.sodium.mixin;

import dev.visus.compat.sodium.SodiumShape;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
import org.objectweb.asm.tree.ClassNode;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.util.List;
import java.util.Set;

/**
 * Semi-critical mixin config plugin, disables mixins if Sodium isn't present,
 * since on 1.18+ we have mixins into Iris classes that crash the game instead of just
 * spamming the log if Sodium isn't present.
 */
public class IrisSodiumCompatMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LogManager.getLogger("Visus");

	public static boolean isBendyLibLoaded;
	public static boolean isRubidiumLoaded;
	/** Embeddium, Xenon or Emberbium: the display name and version of the {@code embeddium} mod, for the log. */
	public static String sodiumFork = "none";
	private static SodiumShape shape;

	@Override
	public void onLoad(String mixinPackage) {
		isBendyLibLoaded = LoadingModList.get().getModFileById("bendylib") != null;
		isRubidiumLoaded = LoadingModList.get().getModFileById("rubidium") != null;
		ModFileInfo embeddium = LoadingModList.get().getModFileById("embeddium");
		if (embeddium != null && !embeddium.getMods().isEmpty()) {
			var mod = embeddium.getMods().get(0);
			sodiumFork = mod.getDisplayName() + " " + mod.getVersion();
		}
	}

	/** The probed shape of the loaded Sodium fork, read once from class bytes (transformers off). */
	public static SodiumShape shape() {
		if (shape == null) {
			shape = SodiumShape.probe(name -> {
				try {
					return MixinService.getService().getBytecodeProvider().getClassNode(name, false);
				} catch (Throwable t) {
					LOGGER.warn("[compat] Could not read {} to probe the Sodium fork ({}); assuming Embeddium 0.3.31", name, t.toString());
					return null;
				}
			});
			LOGGER.info("[compat] Sodium fork: {} ({})", sodiumFork, shape);
		}
		return shape;
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (!isRubidiumLoaded) {
			return false;
		}

		if (mixinClassName.endsWith(".copyEntity.ModelPartMixin") || mixinClassName.endsWith(".copyEntity.CuboidMixin")) {
			return !isBendyLibLoaded;
		}

		// Region arenas: Embeddium/Xenon read ChunkMeshFormats.COMPACT in the arena constructor; Emberbium 0.3.32 passes
		// the vertex type in from RenderRegionManager. Exactly one of the two routes applies, each with require = 1.
		if (mixinClassName.endsWith(".vertex_format.MixinRenderRegionArenas")) {
			return !shape().regionVertexType;
		}
		if (mixinClassName.endsWith(".vertex_format.MixinRenderRegionManagerVertexType")) {
			return shape().regionVertexType;
		}
		if (mixinClassName.endsWith(".shader_overrides.MixinSodiumWorldRendererDistanceBands")) {
			return shape().distanceBands;
		}

		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {

	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {

	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {

	}
}
