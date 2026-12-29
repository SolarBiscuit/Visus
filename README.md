<p align="center">
  <img src=".github/readme/visus-banner.png" alt="Visus: shader pack loader for Minecraft Forge 1.20.1" width="100%">
</p>

# Visus

**Fork of Oculus & Iris with major re-writes and performance fixes.**

Visus is a client-side shader pack loader for Minecraft 1.20.1 on Forge. It loads OptiFine, ShadersMod and Iris-format shader packs and takes the place of Oculus 1.8.0: your shader packs, pack options and `shaderpacks/` folder carry over, and mods that require Oculus keep working.

> **Unofficial fork.** Visus is an independent project. It is **not** affiliated with, endorsed by, or supported by the Iris Shaders team, the Oculus maintainers, OptiFine, Mojang Studios, Microsoft or Minecraft Forge. Please do not report Visus problems to the Iris or Oculus projects.

## Features

### Faster shader loading

* **Parallel shader compiling.** Programs are compiled and linked ahead of time on multiple threads where your graphics driver supports it.
* **Parallel preprocessing.** A shader pack's files are preprocessed on several threads.
* **Disk cache.** Transformed shaders are saved and reused, including alongside mods that add to shaders. Clear it with `/visus cache clear`.

### Smoother rendering

* **Almost no per-frame memory allocation** from Visus code on the render thread, which means less garbage collection.
* **Less wasted shadow work.** Sign text, enchantment glint, name tags and banner patterns are skipped in the shadow pass.

### Effects of other mods

* **Mods' own shaders are visible under a shader pack:** Botania's pools and pylons, the Ratlantis portal, Voidscape's sky and others. Oculus lets them draw nothing.
* The shader pack draws them with its own light and shadows. Where that looks wrong, the mod's shader draws over the finished picture instead, without the pack's glow and fog.
* If an effect looks wrong, change it in `config/visus.properties`: `modShaders.perShader` takes a list such as `botania:pylon=own, some_mod:*=off`, and `modShaders.mode` (`pack`, `own` or `off`) sets the rest. The log names each shader after `[mod shaders]`.

### Fixes

* Fixes for crashes, visual corruption and shader pack features such as custom uniforms, fog, hand rendering and shadows.
* Fewer OpenGL error floods. If a shader pack fails to load, the game falls back to vanilla rendering and tells you.

### Built in, no add-ons needed

* **Flywheel instancing under shader packs** (Create 6 and Vanillin), in place of Oculus Flywheel Compat.
* **Particle draw order fix,** in place of Oculus Particle Fix.
* **GeckoLib shadow animation fix,** in place of GeckoLibOculusCompat.

Remove those three add-ons when using Visus. Forge will stop at startup and name any that are still installed.

### For mod developers

* **`visus-api`,** an MIT-licensed API for LOD renderers and shader-aware mods.

## Performance

Visus targets loading times and smoothness. **Do not expect higher peak FPS:** when your graphics card is the limit, frame rate is about the same as Oculus 1.8.0.

| Measured | Oculus 1.8.0 | Visus |
| --- | --- | --- |
| Average wait for a terrain shader to link | 172.6 ms | 3.6 ms |
| Applying a shader pack on AMD | about 45 to 77 s | about 1 s |

Measured on a 499-mod test pack with an RX 7900 XTX at 2560x1440, using Visus 0.4.0. Results depend on your hardware, driver, mods and shader pack.

## Compatibility

* **Oculus:** Visus replaces it.
* **OptiFine:** not compatible.
* **Terrain renderer:** works with Embeddium and Xenon.
* **NeoVoxy:** LODs are drawn with the shader pack's LOD shading.
* **AtmospheraLib:** its terrain lighting features are supported.

## Requirements

* Minecraft **1.20.1** with Forge **47.x**
* Java **17** or newer
* **Embeddium** 0.3.1 or newer, or **Xenon**

Visus is client-side only and is not needed on servers.

## Credits

* **SolarBiscuit** (Visus)
* **coderbot16** (Iris)
* **IMS212** (Iris)
* **asek3** (Oculus)
* **douira** (Iris)
* **Justsnoopy30** (Iris)

Visus also builds on the work of FoundationGames, NanoLive, dima_dencep and the other Iris and Oculus contributors.

## License

* Visus as a whole is licensed under the **[GNU Affero General Public License v3.0 only](LICENSE)** (AGPL-3.0-only), because it bundles [glsl-transformer](https://github.com/IrisShaders/glsl-transformer), which is AGPL-3.0.
* Files that come from [Oculus](https://github.com/Asek3/Oculus) and [Iris](https://github.com/IrisShaders/Iris) remain available under the **GNU Lesser General Public License v3.0 only** ([`COPYING.LESSER`](COPYING.LESSER), [`COPYING.GPL-3.0`](COPYING.GPL-3.0)).
* The Flywheel integration is adapted from [Iris Flywheel Compat](https://github.com/leon-o/iris-flw-compat) (Copyright (c) 2022 Red Face, MIT), and the compile service comes from RatOptimization (Copyright (c) 2026 SolarBiscuit, MIT).
* `visus-api` is licensed under the **MIT License**. Mods that use only `visus-api` are not bound by the AGPL.
* Under AGPL-3.0 section 7(b), copies and modified versions must keep the [NOTICE](NOTICE) file, and modified versions must show **"Based on Visus by SolarBiscuit"** in their legal notices and project page.

Other bundled libraries and their licenses are listed in [`NOTICE`](NOTICE).

## Reporting Issues

Use the [issue tracker](https://github.com/SolarBiscuit/Visus/issues). Please include your Visus version, your shader pack and its options, and `latest.log`. Release notes are in the [changelog](CHANGELOG.md).
