package dev.visus.compat;

import com.google.gson.JsonObject;
import dev.visus.api.impl.VisusApiImpl;
import dev.visus.compile.TransformCaches;
import dev.visus.render.FrameProbe;
import dev.visus.render.ShadowOverlayParts;
import dev.visus.render.ShadowRegionWalk;
import dev.visus.shader.BlockTagIds;
import dev.visus.shader.ModShaders;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.minecraftforge.fml.InterModComms;
import net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent;

import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Op {@code visus:stats} of RatTest Driver, for automated tests: the pack in use, whether it fell back to vanilla, and
 * where the programs of the last load came from. Op {@code visus:feature} turns one {@link FrameProbe.Feature} on or off and
 * checks the shadow pass's chunk search. Only messages to that mod; without it nobody reads them.
 */
public final class RatTestBridge {
	private RatTestBridge() {
	}

	public static void send(InterModEnqueueEvent event) {
		InterModComms.sendTo("rattest", "register_op", () -> Map.of("name", "stats",
			"help", "shader pack, fallback, pipelines built, and the last load's programs by source",
			"handler", (Function<JsonObject, JsonObject>) args -> stats()));
		InterModComms.sendTo("rattest", "register_op", () -> Map.of("name", "feature",
			"help", "name + on: switch a feature of the frame probe; verify: compare the shadow chunk search with Embeddium's",
			"handler", (Function<JsonObject, JsonObject>) RatTestBridge::feature));
		InterModComms.sendTo("rattest", "register_op", () -> Map.of("name", "mod_shaders",
			"help", "mode: off, pack or own; list: mod:shader=way,...; reset: draw counters to 0; returns the shaders of mods drawn so far",
			"handler", (Function<JsonObject, JsonObject>) RatTestBridge::modShaders));
		InterModComms.sendTo("rattest", "register_op", () -> Map.of("name", "debug",
			"help", "timings: GPU time per pass on or off; view: a buffer's name or off, with channels; dump: write the pack's shaders",
			"handler", (Function<JsonObject, JsonObject>) dev.visus.debug.DebugCommands::op));
	}

	private static JsonObject feature(JsonObject args) {
		if (args.has("name")) {
			FrameProbe.Feature f = FrameProbe.Feature.valueOf(args.get("name").getAsString().toUpperCase(Locale.ROOT));
			f.on = args.get("on").getAsBoolean();
			f.asked = true;
		}
		if (args.has("verify")) ShadowRegionWalk.verify = args.get("verify").getAsBoolean();
		if (args.has("verify_scopes")) VisusApiImpl.verifyScopes(args.get("verify_scopes").getAsBoolean());
		JsonObject out = new JsonObject();
		for (FrameProbe.Feature f : FrameProbe.Feature.values()) out.addProperty(f.name().toLowerCase(Locale.ROOT), f.on);
		out.addProperty("verified_passes", ShadowRegionWalk.verifiedPasses);
		out.addProperty("missing_sections", ShadowRegionWalk.missingSections);
		out.addProperty("additional_sections", ShadowRegionWalk.additionalSections);
		out.addProperty("overlay_layers", ShadowOverlayParts.layers);
		out.addProperty("overlay_layers_left_out", ShadowOverlayParts.layersLeftOut);
		out.addProperty("overlay_layers_trimmed", ShadowOverlayParts.layersTrimmed);
		return out;
	}

	private static JsonObject modShaders(JsonObject args) {
		return ModShaders.op(args.has("mode") ? args.get("mode").getAsString() : null, args.has("list") ? args.get("list").getAsString() : null,
			args.has("reset") && args.get("reset").getAsBoolean());
	}

	private static JsonObject stats() {
		JsonObject out = new JsonObject();
		WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
		out.addProperty("shaders", Iris.getCurrentPack().isPresent());
		out.addProperty("pack", Iris.getCurrentPackName());
		out.addProperty("fallback", Iris.isFallback());
		out.addProperty("pipeline", pipeline == null ? null : pipeline.getClass().getSimpleName());
		TransformCaches.Load load = TransformCaches.lastLoad();
		out.addProperty("pipelines_built", load.builds());
		JsonObject last = new JsonObject();
		last.addProperty("from_disk", load.fromDisk());
		last.addProperty("transformed", load.transformed());
		last.addProperty("in_memory", load.inMemory());
		out.add("last_load", last);
		out.addProperty("disk_cache", TransformCaches.disk() != null);
		out.addProperty("tag_refreshes", BlockTagIds.refreshed);
		VisusApiImpl.scopeStats(out);
		return out;
	}
}
