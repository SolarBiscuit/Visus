package dev.visus.debug;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.visus.Visus;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;

/** {@code /visus timings}, {@code /visus view} and {@code /visus dump}, for authors of shader packs. */
public final class DebugCommands {
	private static final String NO_PACK = "Visus: no shader pack is on.";

	private DebugCommands() {
	}

	public static void addTo(LiteralArgumentBuilder<CommandSourceStack> visus) {
		visus.then(Commands.literal("timings")
			.executes(ctx -> timings(ctx, !Passes.timings()))
			.then(Commands.literal("on").executes(ctx -> timings(ctx, true)))
			.then(Commands.literal("off").executes(ctx -> timings(ctx, false))));

		ArgumentBuilder<CommandSourceStack, ?> range = Commands.argument("min", FloatArgumentType.floatArg())
			.then(Commands.argument("max", FloatArgumentType.floatArg()).executes(ctx -> view(ctx, StringArgumentType.getString(ctx, "channels"),
				true, FloatArgumentType.getFloat(ctx, "min"), FloatArgumentType.getFloat(ctx, "max"))));
		visus.then(Commands.literal("view")
			.then(Commands.literal("off").executes(ctx -> {
				TargetView.show(null);
				return 1;
			}))
			.then(Commands.argument("target", StringArgumentType.word())
				.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(TargetView.names(), builder))
				.executes(ctx -> view(ctx, "rgb", false, 0, 1))
				.then(Commands.argument("channels", StringArgumentType.word())
					.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(TargetView.CHANNELS, builder))
					.executes(ctx -> view(ctx, StringArgumentType.getString(ctx, "channels"), false, 0, 1))
					.then(range))));

		visus.then(Commands.literal("dump").executes(ctx -> {
			if (Iris.getCurrentPack().isEmpty()) return fail(ctx, NO_PACK);
			try {
				PackDump.Result result = PackDump.write(FMLPaths.GAMEDIR.get());
				String folder = result.folder().toString().replace('\\', '/');
				ctx.getSource().sendSuccess(() -> Component.literal("Visus: " + result.programs() + " shader files and info.txt written to ")
					.append(Component.literal(folder).withStyle(style -> style.withUnderlined(true).withColor(ChatFormatting.BLUE)
						.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, FMLPaths.GAMEDIR.get().resolve(result.folder()).toAbsolutePath().toString())))), false);
				return 1;
			} catch (IOException e) {
				Visus.LOGGER.error("Could not write the shader pack's files", e);
				return fail(ctx, "Visus: could not write the files; the reason is in the log.");
			}
		}));
	}

	private static int fail(CommandContext<CommandSourceStack> ctx, String text) {
		ctx.getSource().sendFailure(Component.literal(text));
		return 0;
	}

	private static int timings(CommandContext<CommandSourceStack> ctx, boolean on) {
		if (on && Iris.getCurrentPack().isEmpty()) return fail(ctx, NO_PACK);
		Passes.timings(on);
		return 1;
	}

	private static int view(CommandContext<CommandSourceStack> ctx, String channels, boolean range, float min, float max) {
		String target = StringArgumentType.getString(ctx, "target");
		String wrong = wrong(target, channels, range, min, max);
		if (wrong != null) return fail(ctx, "Visus: " + wrong);
		TargetView.show(new TargetView.Choice(target, channels, range, min, max));
		return 1;
	}

	private static String wrong(String target, String channels, boolean range, float min, float max) {
		if (!TargetView.CHANNELS.contains(channels)) return "the channels are " + String.join(", ", TargetView.CHANNELS) + ".";
		if (range && min == max) return "the lowest and highest value must differ.";
		if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)) return "no shader pack is on.";
		return TargetView.find(pipeline, target) == null ? "the shader pack has no " + target + "." : null;
	}

	/** Op {@code visus:debug} of RatTest Driver: timings, view, dump; answers with what they show. */
	public static JsonObject op(JsonObject args) {
		JsonObject out = new JsonObject();
		if (args.has("timings")) Passes.timings(args.get("timings").getAsBoolean());
		if (args.has("view")) {
			String target = args.get("view").getAsString();
			String channels = args.has("channels") ? args.get("channels").getAsString() : "rgb";
			String wrong = target.equals("off") ? null : wrong(target, channels, false, 0, 1);
			if (wrong != null) out.addProperty("error", wrong);
			else TargetView.show(target.equals("off") ? null : new TargetView.Choice(target, channels, false, 0, 1));
		}
		if (args.has("dump")) {
			try {
				PackDump.Result result = PackDump.write(FMLPaths.GAMEDIR.get());
				out.addProperty("dump", result.folder().toString().replace('\\', '/'));
				out.addProperty("dump_files", result.programs());
				out.addProperty("dump_failed", result.failed());
			} catch (IOException e) {
				out.addProperty("error", e.toString());
			}
		}
		out.addProperty("timing", Passes.timings());
		out.addProperty("group_depth", Passes.depth());
		out.addProperty("timed_frames", Passes.TIMES.frames());
		out.addProperty("total_ms", Passes.TIMES.total().average());
		JsonArray rows = new JsonArray();
		double sum = 0;
		for (PassTimes.Row row : Passes.TIMES.rows()) {
			rows.add(row.name() + " " + String.format(java.util.Locale.ROOT, "%.3f", row.average()));
			sum += row.average();
		}
		out.addProperty("sum_ms", sum);
		out.addProperty("parts", rows.size());
		out.add("passes", rows);
		JsonArray targets = new JsonArray();
		TargetView.names().forEach(targets::add);
		out.add("targets", targets);
		out.addProperty("shown", TargetView.describe());
		return out;
	}
}
