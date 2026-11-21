package dev.visus.mixin.compile;

import com.mojang.blaze3d.platform.Window;
import dev.visus.compile.ShaderBuild;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Visus (V-22): {@code Window.close()} destroys the game window and calls {@code glfwTerminate}. The parallel_contexts
 * workers must have released their hidden contexts before that, so they are stopped here first.
 */
@Mixin(Window.class)
public abstract class WindowCloseMixin {

	// close() implements AutoCloseable, so it keeps its name in every mapping namespace.
	@Inject(method = "close", at = @At("HEAD"), remap = false)
	private void visus$releaseCompileContexts(CallbackInfo ci) {
		ShaderBuild.shutdownCompileContexts();
	}
}
