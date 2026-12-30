# Integrating a mod with Visus (`visus-api`)

This page is for **mod** authors. For shader packs, start with [Your first shader pack](first-pack.md).

`visus-api` is a public API under the MIT license. With it a mod can work with shader packs without mixins into Oculus
internals. This page is the short guide. The Javadoc in `visus-api` is the full contract.

## Getting the API
- **Artifact:** `dev.visus:visus-api:0.3.0`. It is plain Java with no Minecraft types.
- **Compile against it, but don't bundle it:** use `compileOnly`. Visus ships the API inside its own jar (jar-in-jar).
- **Declare the dependency.** In `mods.toml`, add an optional dependency on `visus` with `ordering = "AFTER"`, so that
  Visus has installed the API before your mod is constructed.
- **At run time:**
  - `VisusApi.get()` is empty when Visus isn't installed, for example on plain Oculus. Keep your existing path for that
    case.
  - Load classes that use the API only when the `visus` mod is present.
  - `VisusApi.get().map(VisusApi::revision)` tells you what the installed Visus supports.

## Examples

**Ask about the pack, and hear about reloads.** Put everything that touches the API in a class of its own:

```java
package com.example.mymod;

import dev.visus.api.VisusApi;

/** Loaded only when Visus is installed. */
final class VisusSupport {
	private static boolean packInUse;

	static void init() {
		VisusApi.get().ifPresent(visus -> {
			packInUse = visus.isShaderPackInUse();
			visus.addReloadListener(inUse -> packInUse = inUse);
		});
	}

	static boolean packInUse() {
		return packInUse;
	}
}
```

Call it only when the mod is there, so that Java never loads the class without Visus:

```java
if (ModList.get().isLoaded("visus")) VisusSupport.init();
```

**Give every pack a uniform of your mod.** A pack can then test `#ifdef MYMOD_HEAT` and read `uniform float mymodHeat;`:

```java
package com.example.mymod;

import dev.visus.api.VisusApi;
import dev.visus.api.lod.DefineSink;
import dev.visus.api.lod.UniformContributor;
import dev.visus.api.lod.UniformSink;
import dev.visus.api.lod.UpdateFrequency;

final class HeatUniforms implements UniformContributor {
	static float heat;

	static void register() {
		VisusApi.get().ifPresent(visus -> visus.lod().register(new HeatUniforms()));
	}

	@Override
	public void defines(DefineSink sink) {
		sink.define("MYMOD_HEAT", "1");
	}

	@Override
	public void uniforms(UniformSink sink) {
		sink.float1("mymodHeat", UpdateFrequency.PER_FRAME, () -> heat);
	}
}
```

**Draw with raw OpenGL.** Closing the scope puts back the state that Minecraft and Visus track:

```java
package com.example.mymod;

import dev.visus.api.VisusApi;
import dev.visus.api.gl.GlScope;

final class HeatRenderer {
	static void draw(VisusApi visus) {
		try (GlScope scope = visus.gl().openScope("mymod")) {
			scope.disableBlendi(1);
			// your own OpenGL calls
		}
	}
}
```

## What is in it
| Package | For |
|---|---|
| `dev.visus.api` | State and reloads: `isShaderPackInUse()`, `isRenderingShadowPass()`, `currentPackName()`, `shaderpacksDirectory()`, `requestReload(reason)`, and `addReloadListener(...)`. |
| `dev.visus.api.lod` | Level-of-detail renderers: extra pack sources, pipeline events, pack uniforms, samplers and storage buffers, extra defines and uniforms, and the texture-unit allocator. |
| `dev.visus.api.gl` | `openScope(owner)`: run raw GL, and on close Visus restores the state Minecraft and Visus track. |

## Rules that matter
- **Reloads are never immediate.** `requestReload` runs once, at the next frame boundary, however many times it is
  called, including from inside a pipeline callback. Never call `IrisApi...setShadersEnabledAndApply(false)` to
  "recover" from a failure inside a pipeline callback. That re-entered the pipeline constructor (NeoVoxy #30).
- **Reload order:** the API state updates first, then the world renderer is rebuilt if the new pack needs it, then
  reload listeners run.
- **`onPipelineCreated` runs after the pipeline is built and installed.** Build your per-pipeline data there, keyed by
  the `PipelineView`. Visus keeps one pipeline per dimension, so several can be alive at once.
  `PipelineView.directory()` tells you which program set (pack root or dimension folder) a pipeline came from.
- **Pack files you read must be declared** in `LodProgramProvider.extraSourceNames()`, so Visus loads them with the
  pack. Read them in `onProgramSetBuilt` through `PackSources.read`.
- **Custom uniforms you need must be declared** with `PackSources.retainUniforms`. Otherwise the optimizer drops
  those that no pack program uses.
- **Raw GL goes inside a scope.**
  - `GlScope.close()` restores blend, depth, color mask, cull, the active texture, tracked texture units, sampler
    objects, the program, the viewport, the framebuffers, and the pack's storage-buffer bindings.
  - Per-buffer blend changes (`blendFuncSeparatei` and the like) must go through the scope's methods.
- **Texture units outside a scope:** if your mod binds textures that must stay bound outside its own pass, reserve
  units with `SamplerUnits.allocateTextureUnits(owner, n)` during setup. Pack programs never use those units.
  Inside a scope you can use any unit, because the scope puts the tracked state back.
- **No allocation** in value sources you hand to the API (`FloatArraySource`, suppliers). They run every frame.

## Distant Horizons
Visus's own Distant Horizons support registers its defines through the same contributor path. Its programs and
lifecycle are unchanged from Oculus 1.8.0.

## Differences from Oculus
On plain Oculus none of this exists, and the mixin-based integrations keep working as before. Visus keeps the
Oculus internals that existing mods hook into (see `abi/abi-freeze.txt`), so an older NeoVoxy that uses mixins still
loads on Visus.
