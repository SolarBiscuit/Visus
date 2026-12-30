package dev.visus.shader;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.materialmap.BlockMaterialMapping;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.minecraft.client.Minecraft;
import net.minecraftforge.event.TagsUpdatedEvent;

/**
 * Block ids for packs that name block tags ({@code block.10005=%leaves}, Visus 0.17.0). Tags belong to the server: they
 * arrive when joining, and again after {@code /reload}. The pack may be loaded before that, so its ids are built again
 * then. Chunks are rebuilt only when an id changed. Packs without tags do nothing here.
 */
public final class BlockTagIds {
	/** How often the ids were built again because of new tags (op {@code visus:stats}). */
	public static int refreshed;

	private BlockTagIds() {
	}

	public static void onTagsUpdated(TagsUpdatedEvent event) {
		// In singleplayer the event also comes from the server's thread; the client's own one follows.
		if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
			Minecraft.getInstance().execute(BlockTagIds::refresh);
		}
	}

	private static void refresh() {
		ShaderPack pack = Iris.getCurrentPack().orElse(null);
		if (pack == null || pack.getIdMap().visus$getBlockTags().isEmpty()
			|| !(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline)) {
			return;
		}
		refreshed++;
		// Sets the chunk rebuild flag only when the map differs.
		WorldRenderingSettings.INSTANCE.setBlockStateIds(BlockMaterialMapping.createBlockStateIdMap(pack.getIdMap()));
	}
}
