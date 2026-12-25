package dev.visus.compat;

import com.google.gson.JsonObject;
import dev.visus.compile.TransformCaches;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.minecraftforge.fml.InterModComms;
import net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent;

import java.util.Map;
import java.util.function.Function;

/**
 * Op {@code visus:stats} of RatTest Driver, for automated tests: the pack in use, whether it fell back to vanilla, and
 * where the programs of the last load came from. Only a message to that mod; without it nobody reads it.
 */
public final class RatTestBridge {
	private RatTestBridge() {
	}

	public static void send(InterModEnqueueEvent event) {
		InterModComms.sendTo("rattest", "register_op", () -> Map.of("name", "stats",
			"help", "shader pack, fallback, pipelines built, and the last load's programs by source",
			"handler", (Function<JsonObject, JsonObject>) args -> stats()));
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
		return out;
	}
}
