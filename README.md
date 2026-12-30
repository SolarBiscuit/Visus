<p align="center">
  <img src=".github/readme/visus-banner.png" alt="Visus: Oculus 1.8.0, rebuilt for Minecraft Forge 1.20.1" width="100%">
</p>

<p align="center">
  <a href="#requirements"><img src=".github/readme/badge-requires.png" height="26" alt="Requires Embeddium or Xenon"></a>
  <a href="#compatibility"><img src=".github/readme/badge-replaces.png" height="26" alt="Replaces Oculus 1.8.0"></a>
  <a href=".github/packdev/README.md"><img src=".github/readme/badge-pack-docs.png" height="26" alt="For authors: shader pack docs"></a>
</p>

# Visus

**Oculus 1.8.0, with the slow and fragile parts rewritten.** Visus is a fork of Oculus for Minecraft Forge 1.20.1. It starts from the Oculus 1.8.0 source and changes what happens behind the picture: how shaders are read, converted and compiled, how values reach them each frame, how entities are drawn in groups, and when memory is given back.

It takes the place of the Oculus jar. Your OptiFine and Iris shader packs, their options and the `shaderpacks/` folder carry over, and mods that ask for Oculus keep working.

| What | Compared with Oculus 1.8.0 |
|---|---|
| **Frame rate** | Up to 22 % higher where the processor is the limit, the same where the graphics card is |
| **Loading a shader pack** | 25 to 55 % less time after starting the game |
| **Memory** | Up to 1 GB of graphics memory comes back when shaders go off, and up to 160 MB less is kept while they are on |
| **Effects of other mods** | Visible under a shader pack, with the pack's light. Oculus leaves out those with shaders of their own |
| **Create 6, particles, GeckoLib** | Work without extra compatibility mods |

<p align="center">
  <img src=".github/readme/packs.jpg" alt="Five shader packs in the same place, drawn by Visus: Complementary Unbound, Photon, Solas and Glimmer at sunset, MakeUp Ultra Fast at night" width="75%">
</p>

> **Unofficial fork.** Visus is an independent project. It is **not** affiliated with, endorsed by, or supported by the Iris Shaders team, the Oculus maintainers, OptiFine, Mojang Studios, Microsoft or Minecraft Forge. Please do not report Visus problems to the Iris or Oculus projects.

## Performance

Oculus 1.8.0 against Visus 0.17.3 in a modpack of about 500 mods, four runs each. **Bold** is a proven difference, "same" means there is none that matters.

### Average frame rate

<p align="center">
  <img src=".github/readme/visus-fps.png" alt="Average frame rate of Visus and Oculus 1.8.0 with five shader packs in three scenes. The numbers are in the table below." width="70%">
</p>

| Shader pack | On the ground | A torch moving nearby | From above |
|---|---|---|---|
| MakeUp Ultra Fast | 162 → 181 (**+11 %**) | 148 → 180 (**+22 %**) | 181 → 183 (same) |
| Photon | 171 → 183 (**+7 %**) | 157 → 181 (**+15 %**) | 181 → 182 (same) |
| Complementary Unbound | 156 → 158 (same) | 155 → 157 (same) | 124 → 124 (same) |
| Solas | 137 → 137 (same) | 136 → 136 (same) | 102 → 102 (same) |
| Glimmer | 136 → 137 (same) | 135 → 136 (same) | 95 → 95 (**+0.5 %**) |

### Slowest 1 % of frames

These decide how smooth the game feels. Two results are proven. In the other scenes the runs vary too much to call it, or there is no difference.

| Shader pack | Scene | Oculus 1.8.0 | Visus | Change |
|---|---|---|---|---|
| MakeUp Ultra Fast | A torch moving nearby | 67 FPS | 83 FPS | **+23 %** |
| Photon | A torch moving nearby | 74 FPS | 81 FPS | **+10 %** |

### Time to load a shader pack

| Shader pack | After starting the game | Switched off and on again |
|---|---|---|
| MakeUp Ultra Fast | 0.86 → 0.46 s (**−47 %**) | 0.48 → 0.27 s (**−44 %**) |
| Photon | 9.31 → 6.86 s (**−26 %**) | 2.93 → 1.12 s (**−62 %**) |
| Complementary Unbound | 4.24 → 2.53 s (**−40 %**) | 2.32 → 1.66 s (**−28 %**) |
| Solas | 2.16 → 1.61 s (**−25 %**) | 1.34 → 1.04 s (**−22 %**) |
| Glimmer | 1.90 → 0.86 s (**−55 %**) | 0.76 → 0.41 s (**−46 %**) |

The first load after an update of Visus or of a pack takes longer, because every shader is converted again.

### What to expect on your PC

| Your game | Frame rate |
|---|---|
| Light shader pack, many mods, many entities, chunks that keep changing | Higher: here the processor is the limit, and Visus saves work for it |
| Heavy shader pack, graphics card at 100 % | The same: both mods wait for the graphics card |

### Where Visus costs something

| What | Cost |
|---|---|
| **Effects of other mods**, which Oculus leaves out | About eight of them in view take 0.06 to 0.08 ms of GPU time per frame |
| **The first load after an update** of Visus or of a pack | Every shader is converted again. Still quicker than Oculus in our one run: 7.7 against 9.3 s with Photon |
| **`/visus timings`** | 0.2 to 0.3 ms per frame while it is on. The other tools for authors cost nothing until you use them |

<details>
<summary>How this was measured</summary>

- **PC:** Ryzen 7 5800X3D, Radeon RX 7900 XTX, 64 GB of memory, Windows 11, a 2560x1440 window, render distance 8, VSync off, frame limit at 520.
- **Game:** RatPack 2.9 with about 500 mods, Java 25, Xenon. The same mods, world, views and pack settings for both; only the shader mod changes. Oculus ran with its Flywheel add-on, which Visus has built in.
- **Packs:** MakeUp Ultra Fast 9.5e, Photon 1.3b, Complementary Unbound r5.9.3, Solas 3.7 and Glimmer 1.5.2, with RatPack's settings and not the packs' defaults. Photon and Solas are RatPack's patched editions.
- **Scenes:** "On the ground" is a still view in daylight without moving lights. "A torch moving nearby" is the same view with a torch going round at walking speed; a dynamic light mod in the pack keeps rebuilding the chunks around it. "From above" is the same place seen from high up.
- **Runs:** four starts of the game per side and pack, in turns, 30 seconds per scene after a warm-up, on 29 and 30 December 2026 with Visus 0.17.3.
- **A difference counts** when its 95 % interval excludes 0. The largest drop that does not count is the 1 % low with Solas from above, 63 against 66.

</details>

## The five biggest fixes

Oculus 1.8.0 has all five of these problems.

| | Problem in Oculus 1.8.0 | In Visus | What it brings |
|---|---|---|---|
| **1. Frame rate** | The same work was repeated for every shader in every frame: positions of sun and moon, shadow matrices, values that had not changed, and a wait before every full-screen pass | Worked out once per frame, sent only when it changes, and a wait only after something was written | Part of the frame rates above |
| **2. Graphics memory** | Copies of the block textures for normal and specular maps stayed on the graphics card after shaders were turned off | Freed after 30 seconds | **1 GB** back: 3,649 → 2,574 MB |
| **3. Memory** | Shader code the game had already read, and buffers nothing used, were kept until the game closed | Freed after loading | Photon **193 → 29 MB**, Complementary **191 → 31 MB**, and 36 to 76 MB less on the graphics card |
| **4. Memory leak** | Each reload of a pack, and each change of dimension, left a screen-sized texture and shaders behind | Everything is freed | About **15 MB per reload** at 1440p, 33 MB at 4K |
| **5. Crashes** | "Already in a group", when a mod draws an entity inside another one (Curios, armor layers), and "pipeline is null", when sky or clouds are drawn at an unusual moment | Drawing inside drawing is allowed, and the pipeline is never missing | The game keeps running |

<sub>Fix 1 was measured only together with the rest of Visus. The memory in 2 and 3 is Visus before and after the fix, on an RTX 2080 Ti in the RatPack modpack (2) and a small set of mods (3). The size in 4 is calculated.</sub>

**Also fixed:** black or blown-out screens from a single bad value, shadows that jittered far from the world's origin, the light of an item in the off hand, custom effects on armor trims, and single unreadable lines that stopped a whole pack from loading. If a pack still cannot be loaded, the game goes on without shaders and tells you why.

## What else is different

| | |
|---|---|
| **Converted shaders are saved** | Visus keeps them on disk and uses them the next time. `/visus cache clear` empties the cache |
| **Several cores work at once** | On reading, converting and compiling a pack, as far as the graphics driver allows |
| **Almost no garbage** | Visus's own code makes next to no temporary objects while drawing, so Java has less to clean up |
| **Cheaper shadows** | Sign text, enchantment glint, name tags and banner patterns are left out of the shadow map, where nobody sees them |
| **Less waiting on the driver** | Visus remembers the state of the graphics card instead of asking for it |

## Effects of other mods

<p align="center">
  <img src=".github/readme/mod-effects.jpg" alt="The same Botania terrace at sunset under Complementary Unbound. Oculus 1.8.0: empty mana pools, no crystals on the pylons, an empty portal frame. Visus: all of them are drawn" width="75%">
</p>

- **Visible under a shader pack:** Botania's pools and pylons, the Ratlantis portal, Voidscape's sky and others that bring their own shaders. Oculus does not draw these.
- **The pack lights them** like the rest of the world. Where that looks wrong, the mod's own shader draws over the finished picture, without the pack's glow and fog.
- **You can change it** in `config/visus.properties`: `modShaders.perShader` takes a list such as `botania:pylon=own, some_mod:*=off`, and `modShaders.mode` (`pack`, `own` or `off`) sets the rest.

## Built in, no add-ons needed

| Built in | Remove this mod |
|---|---|
| Flywheel instancing under shader packs (Create 6 and Vanillin) | Oculus Flywheel Compat |
| Particle order fix | Oculus Particle Fix |
| GeckoLib shadow animation fix | GeckoLibOculusCompat |
| Shaders of other mods | Oculus Unlocked |

Forge stops at startup and names any of the four that are still installed.

## For shader pack authors

<p align="center">
  <img src=".github/readme/tools.jpg" alt="Left: /visus timings lists the GPU time of each pass over the running game. Right: /visus view depthtex0 shows the depth buffer in place of the picture" width="75%">
</p>

| Tool | What it does |
|---|---|
| Errors | Name your own file and line, also through `#include` |
| `/visus timings` | GPU time of each pass while you play |
| `/visus view colortex2` | Any buffer, depth or shadow map on the screen |
| `/visus dump` | The final shaders, options, macros and buffers in one folder for a bug report |

**New to shaders?** [Your first shader pack](.github/packdev/first-pack.md) goes from an empty folder to a small working pack. The [author docs](.github/packdev/README.md) also have recipes and list every uniform, property, flag and macro.

**From newer Iris:** block tags (`%minecraft:leaves`) in `block.properties`, and `weather=false` to turn off vanilla's rain.

The lists are compared with the code in each build. For mods there is [`visus-api`](.github/packdev/mod-integration.md), under the MIT license.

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
* The icons of Embeddium and Xenon in the badge belong to those mods (LGPL-3.0-only).

Other bundled libraries and their licenses are listed in [`NOTICE`](NOTICE).

## Reporting Issues

Use the [issue tracker](https://github.com/SolarBiscuit/Visus/issues). Please include your Visus version, your shader pack and its options, and `latest.log`. Release notes are in the [changelog](CHANGELOG.md).
