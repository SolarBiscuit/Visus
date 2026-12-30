package dev.visus;

import com.mojang.brigadier.CommandDispatcher;
import dev.visus.compile.TransformCaches;
import dev.visus.compile.TransformDiskCache;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;

/** Client commands: {@code /visus cache clear}, and those of {@link dev.visus.debug.DebugCommands}. */
public final class VisusCommands {
	private VisusCommands() {
	}

	public static void register(RegisterClientCommandsEvent event) {
		registerTo(event.getDispatcher());
	}

	static void registerTo(CommandDispatcher<CommandSourceStack> dispatcher) {
		var visus = Commands.literal("visus")
			.then(Commands.literal("cache")
				.then(Commands.literal("clear").executes(ctx -> {
					TransformDiskCache disk = TransformCaches.disk();
					if (disk == null) {
						ctx.getSource().sendFailure(Component.literal("The Visus transform disk cache is off (cache.transformDisk)."));
						return 0;
					}
					disk.clear();
					ctx.getSource().sendSuccess(() -> Component.literal("Visus: the transform disk cache is being cleared ("
						+ TransformCaches.directory() + ")."), false);
					return 1;
				})));
		dev.visus.debug.DebugCommands.addTo(visus);
		dispatcher.register(visus);
	}
}
