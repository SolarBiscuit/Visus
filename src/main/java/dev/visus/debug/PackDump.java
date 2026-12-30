package dev.visus.debug;

import com.google.common.collect.ImmutableList;
import dev.visus.util.FileNames;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.features.FeatureFlags;
import net.irisshaders.iris.gl.shader.StandardMacros;
import net.irisshaders.iris.helpers.OptionalBoolean;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.transform.ShaderPrinter;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.option.OptionSet;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;
import net.minecraftforge.fml.ModList;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Writes all that a bug report about a shader pack needs into one folder (Visus 0.17.0, {@code /visus dump}): each program as
 * it is sent to the driver, and {@code info.txt}. To get the programs, the pack is loaded again. Nothing in it names the
 * player or a folder outside the game.
 */
public final class PackDump {
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss");
	/** Of the last pack that failed; cleared by a pack that loads. */
	private static List<PackErrors.Place> lastErrors = List.of();
	private static String lastFailure;

	/** @param folder below the game folder; @param programs the number of files */
	record Result(Path folder, int programs, boolean failed) {
	}

	private PackDump() {
	}

	/** A pack failed to load, or loaded: {@code (List.of(), null)}. */
	public static void remember(List<PackErrors.Place> places, Throwable failure) {
		lastErrors = places;
		lastFailure = failure == null ? null : failure.getMessage();
	}

	/** On the render thread, between frames. */
	static Result write(Path gameFolder) throws IOException {
		Path parent = gameFolder.resolve("visus-dump");
		Path folder = parent.resolve(FileNames.sanitize(Iris.getCurrentPackName()) + "-" + STAMP.format(LocalDateTime.now()));
		Files.createDirectories(folder);
		ShaderPrinter.visus$alsoTo(folder);
		int programs;
		try {
			Iris.reload();
		} finally {
			programs = ShaderPrinter.visus$alsoTo(null);
		}
		Files.write(folder.resolve("info.txt"), info());
		return new Result(gameFolder.relativize(folder), programs, Iris.isFallback());
	}

	private static List<String> info() {
		List<String> out = new ArrayList<>();
		out.add("Visus " + version("visus") + ", Minecraft " + version("minecraft") + ", Forge " + version("forge") + ", Embeddium " + version("embeddium"));
		out.add("Java " + System.getProperty("java.version") + ", " + System.getProperty("os.name") + " " + System.getProperty("os.version"));
		out.add("OpenGL " + GL11C.glGetString(GL11C.GL_VERSION) + ", GLSL " + GL11C.glGetString(GL20C.GL_SHADING_LANGUAGE_VERSION));
		out.add("GPU " + GL11C.glGetString(GL11C.GL_RENDERER) + ", " + GL11C.glGetString(GL11C.GL_VENDOR));
		out.add("");
		out.add("Shader pack: " + Iris.getCurrentPackName() + (Iris.isFallback() ? " (failed to load)" : ""));
		if (lastFailure != null) {
			section(out, "Errors");
			for (PackErrors.Place place : lastErrors) out.add(place.toString());
			out.add(lastFailure);
		}
		ShaderPack pack = Iris.getCurrentPack().orElse(null);
		if (pack != null) {
			section(out, "Changed options");
			out.addAll(changedOptions(pack.getShaderPackOptions().getOptionSet(), pack.getShaderPackOptions().getOptionValues()));
			section(out, "Feature flags the pack asks for");
			for (FeatureFlags flag : FeatureFlags.values()) if (pack.hasFeature(flag)) out.add(flag.name());
		}
		if (Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline) {
			section(out, "Buffers");
			for (String name : TargetView.names()) {
				TargetView.Buffer buffer = TargetView.find(pipeline, name);
				if (buffer != null) out.add(name + "  " + buffer.format() + "  " + buffer.width() + "x" + buffer.height());
			}
		}
		section(out, "Macros");
		out.addAll(macros(StandardMacros.createStandardEnvironmentDefines()));
		return out;
	}

	static List<String> macros(ImmutableList<StringPair> defines) {
		List<String> out = new ArrayList<>();
		for (StringPair define : defines) out.add((define.key() + " " + define.value()).strip());
		out.sort(null);
		return out;
	}

	static List<String> changedOptions(OptionSet options, OptionValues values) {
		Map<String, String> changed = new TreeMap<>();
		for (String name : options.getBooleanOptions().keySet()) {
			OptionalBoolean value = values.getBooleanValue(name);
			if (value != OptionalBoolean.DEFAULT) changed.put(name, Boolean.toString(value == OptionalBoolean.TRUE));
		}
		for (String name : options.getStringOptions().keySet()) values.getStringValue(name).ifPresent(value -> changed.put(name, value));
		List<String> out = new ArrayList<>();
		changed.forEach((name, value) -> out.add(name + "=" + value));
		return out;
	}

	private static void section(List<String> out, String title) {
		out.add("");
		out.add("[" + title + "]");
	}

	private static String version(String mod) {
		return ModList.get().getModContainerById(mod).map(c -> c.getModInfo().getVersion().toString()).orElse("not installed");
	}
}
