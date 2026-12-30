<p align="center">
  <img src=".github/readme/visus-banner.png" alt="Visus: shader pack loader for Minecraft Forge 1.20.1" width="100%">
</p>

<p align="center">
  <a href="#requirements"><img src=".github/readme/badge-requires.png" height="40" alt="Requires Embeddium or Xenon"></a>
  <a href="#compatibility"><img src=".github/readme/badge-replaces.png" height="40" alt="Replaces Oculus 1.8.0"></a>
  <a href=".github/packdev/README.md"><img src=".github/readme/badge-pack-docs.png" height="40" alt="For authors: pack docs"></a>
</p>

# Visus

**Your shader packs, loaded faster and drawn with less work.** Visus is a client-side shader pack loader for Minecraft 1.20.1 on Forge, made from Oculus 1.8.0 and rebuilt where it was slow or broke.

It loads shader packs made for OptiFine and Iris. Packs, their options and the `shaderpacks/` folder carry over from Oculus, and mods that ask for Oculus keep working.

![Five shader packs in the same place, drawn by Visus: Complementary Unbound, Photon, Solas and Glimmer at sunset, MakeUp Ultra Fast at night](.github/readme/packs.jpg)

> **Unofficial fork.** Visus is an independent project. It is **not** affiliated with, endorsed by, or supported by the Iris Shaders team, the Oculus maintainers, OptiFine, Mojang Studios, Microsoft or Minecraft Forge. Please do not report Visus problems to the Iris or Oculus projects.

## Performance

![Average frame rate of Visus and Oculus 1.8.0 with five shader packs in three scenes. On the ground: MakeUp 181 against 162, Photon 183 against 171, Complementary Unbound, Solas and Glimmer the same. With a torch moving nearby: MakeUp 180 against 148, Photon 181 against 157, the others the same. From above all five are the same.](.github/readme/visus-fps.png)

Measured against Oculus 1.8.0 in a modpack of about 500 mods, four runs each, in turns:

- **Faster:** MakeUp Ultra Fast by **11 %** on the ground and **22 %** with a torch moving nearby. Photon by **7 %** and **15 %**.
- **The same:** Complementary Unbound, Solas and Glimmer, and the view from above with every pack (Glimmer gains 0.5 % there). In these cases the graphics card is the limit, and both mods wait for it.
- **Slower:** nothing we could measure.

**What to expect on your PC:** Visus saves work for the processor. The more your processor holds the game back (light shader packs, many mods, lots of entities, chunks that keep rebuilding), the more you gain. If your graphics card is already at its limit, your frame rate stays the same.

![1 % low frame rate of the same runs. MakeUp and Photon gain 23 % and 10 % with a torch moving nearby; everywhere else the difference is small or unclear.](.github/readme/visus-fps-low.png)

The slowest 1 % of frames, which decide how smooth the game feels, got better with a torch moving nearby: by **23 %** with MakeUp and **10 %** with Photon. In most other scenes the runs vary too much to call it either way.

![Time to apply a shader pack, Visus against Oculus. After starting the game: MakeUp 0.5 against 0.9 seconds, Photon 6.9 against 9.3, Complementary Unbound 2.5 against 4.2, Solas 1.6 against 2.2, Glimmer 0.9 against 1.9. Switched off and on again: 0.3 against 0.5, 1.1 against 2.9, 1.7 against 2.3, 1.0 against 1.3, 0.4 against 0.8.](.github/readme/visus-load.png)

Packs load faster with all five: after a start of the game in **25 to 55 % less time**, and when you switch a pack off and on again in 22 to 62 % less.

### Where Visus costs something

- **Effects of other mods** are drawn, which Oculus leaves out. About eight of them in view take 0.06 to 0.08 ms of GPU time per frame.
- **The first load after an update** of Visus or of a pack converts every shader again. It was still quicker than Oculus in our one run: 7.7 against 9.3 seconds with Photon.
- **`/visus timings`** takes 0.2 to 0.3 ms per frame while it is on. The other tools for authors cost nothing until you use them.

<details>
<summary>How this was measured</summary>

- **PC:** Ryzen 7 5800X3D, Radeon RX 7900 XTX, 64 GB of memory, Windows 11, a 2560x1440 window, render distance 8, VSync off, frame limit at 520.
- **Game:** RatPack 2.9 with about 500 mods, Java 25, Xenon. The same mods, world, views and pack settings for both; only the shader mod changes. Oculus ran with its Flywheel add-on, which Visus has built in.
- **Packs:** MakeUp Ultra Fast 9.5e, Photon 1.3b, Complementary Unbound r5.9.3, Solas 3.7 and Glimmer 1.5.2, with RatPack's settings and not the packs' defaults. Photon and Solas are RatPack's patched editions.
- **Scenes:** "On the ground" is a still view in daylight without moving lights. "A torch moving nearby" is the same view with a torch going round at walking speed; a dynamic light mod in the pack keeps rebuilding the chunks around it. "From above" is the same place seen from high up.
- **Runs:** four starts of the game per side and pack, in turns, 30 seconds per scene after a warm-up, on 29 and 30 December 2026 with Visus 0.17.3.
- **A difference counts** when its 95 % interval excludes 0. The largest drop that does not count is the 1 % low with Solas from above, 63 against 66.

</details>

## Features

### Faster loading

- **Shaders are saved after the first load.** Visus keeps the converted shaders on disk and uses them the next time. `/visus cache clear` empties the cache.
- **Several cores work at once** on reading, converting and compiling a pack, as far as the graphics driver allows.

### Less work per frame

- **Almost no garbage.** Visus's own code makes next to no temporary objects while drawing, so Java has less to clean up.
- **Cheaper shadows.** Sign text, enchantment glint, name tags and banner patterns are left out of the shadow map, where nobody sees them.
- **Less waiting on the driver.** Visus remembers the state of the graphics card instead of asking for it.

### Effects of other mods

![The same Botania terrace at sunset under Complementary Unbound. Oculus 1.8.0: empty mana pools, no crystals on the pylons, an empty portal frame. Visus: all of them are drawn](.github/readme/mod-effects.jpg)

- **Visible under a shader pack:** Botania's pools and pylons, the Ratlantis portal, Voidscape's sky and others that bring their own shaders. Oculus does not draw these.
- **The pack lights them** like the rest of the world. Where that looks wrong, the mod's own shader draws over the finished picture, without the pack's glow and fog.
- **You can change it** in `config/visus.properties`: `modShaders.perShader` takes a list such as `botania:pylon=own, some_mod:*=off`, and `modShaders.mode` (`pack`, `own` or `off`) sets the rest.

### Built in, no add-ons needed

- **Flywheel instancing under shader packs** (Create 6 and Vanillin), in place of Oculus Flywheel Compat.
- **Particle order fix,** in place of Oculus Particle Fix.
- **GeckoLib shadow animation fix,** in place of GeckoLibOculusCompat.
- **Shaders of other mods,** in place of Oculus Unlocked.

Remove those four when using Visus. Forge stops at startup and names any that are still installed.

### Fixes

- Fixes for crashes, wrong pictures and pack features such as custom uniforms, fog, hand rendering and shadows.
- If a pack cannot be loaded, the game goes on without shaders and tells you why.

## For shader pack authors

![Left: /visus timings lists the GPU time of each pass over the running game. Right: /visus view depthtex0 shows the depth buffer in place of the picture](.github/readme/tools.jpg)

- **Errors name your file and line,** also through `#include`.
- **`/visus timings`** shows the GPU time of each pass while you play.
- **`/visus view colortex2`** shows any buffer, depth or shadow map on the screen.
- **`/visus dump`** writes the final shaders, options, macros and buffers into one folder for a bug report.
- **From newer Iris:** block tags (`%minecraft:leaves`) in `block.properties`, and `weather=false` to turn off vanilla's rain.

**[Pack author docs](.github/packdev/README.md):** every uniform, property, flag and macro, compared with the code in each build. For mods there is [`visus-api`](.github/packdev/mod-integration.md), under the MIT licence.

## Compatibility

| | |
|---|---|
| Oculus | Visus replaces it. Remove the Oculus jar |
| OptiFine | Does not work together |
| Embeddium, Xenon | One of them is needed |
| Distant Horizons | Works, with the pack's own LOD shaders |
| NeoVoxy | Works, with the pack's own LOD shaders |
| Create 6, Vanillin | Work, instancing included |
| AtmospheraLib | Works, terrain lighting included |
| macOS | Packs that need compute shaders cannot run there, because Apple's OpenGL stops at 4.1. Visus says so |

## Requirements

- Minecraft **1.20.1** with Forge **47.x**
- Java **17** or newer
- **Embeddium** 0.3.1 or newer, or **Xenon**

Visus is for the client only. Servers do not need it.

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
