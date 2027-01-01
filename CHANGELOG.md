# Visus changelog

Versioning:
- +0.0.1 for every rebuilt change.
- +0.1.0 when a change adds or removes 500+ lines (patch resets to 0).
- 1.0.0 only when requested.

## 0.17.5 (2027-01-01)
- **Fixed: on Linux with the Mesa driver (most AMD and Intel cards), shader packs got an old depth picture.** Photon could draw the land as sky, and the driver reported an error in every frame. Visus copies the
  depth buffer for the pack; since 0.2.0 the copy had another format than Minecraft asked for, and Mesa refuses that. Visus now asks the driver once and uses another copy where it refuses. Nothing changes on a
  driver that accepted it.

## 0.17.4 (2026-12-31)
- **Fixed: a crash with Emberbium** when a world or a shader pack loads. Visus has supported Emberbium since 0.6.1, but its check for it never worked in the game: Forge's loader does not hand out the
  classes it asked for, so Visus took Emberbium for Embeddium. It now reads them from Emberbium's jar.
- **Fixed: a crash with Brute Force Culling Revived** when a world loads. Both hook the same call of Embeddium, and Visus (V-87, `shadow.regionSearch`) took it away first, also with the option off. Visus now comes last.

## 0.17.3 (2026-12-29) "Pack SDK"
Documentation and tools for authors of shader packs, and features of newer Iris that fit Minecraft 1.20.1.
- **Pack author docs** in `.github/packdev/`: every uniform, property, constant, flag, macro and render stage, how to find errors, and the differences from Oculus. Each build compares the lists with the
  code and fails when something is missing.
- **Errors name the pack's own file and line**, also through `#include`: in chat, in the log (`[pack error]`) and on the error screen. For an error in the grammar it is exact; for one from the graphics driver it is
  the most likely line, marked "probably".
- **`/visus timings`**: GPU time of each pass and each part of the world, on the screen. **`/visus view <buffer>`**: any color, depth or shadow buffer in place of the picture. **`/visus dump`**: the final shaders, options,
  macros and buffers in one folder, without names or paths of the computer. RenderDoc shows the names of passes when debug mode is on. All are off until used.
- **Block tags** in `block.properties` (`%minecraft:leaves`, `%forge:ores/iron`), `IRIS_TAG_SUPPORT` is 2. **Photon looks different on tagged blocks of other mods**: its tag lines work now, so their leaves, crops and
  saplings are treated like vanilla's.
- **`weather=false`** turns off vanilla's rain, snow and splashes for packs that draw their own (`CAN_DISABLE_WEATHER`).
- **Macros** `IS_OCULUS`, `MAX_COLOR_BUFFERS` and `MC_MIPMAP_LEVEL`; the flag is also understood as `TESSELATION_SHADERS`.
- **Fixed:** a pack that writes images in its shadow pass and says nothing about `shadow.culling` lost the terrain behind the player in its shadow map (V-51a). None of our 5 test packs is one.
- **Less asked of the driver:** a GL scope of a mod such as NeoVoxy used to ask the driver for its state each time; now it comes from what Visus tracks (PM-21). A stage of a pack ran through up to 100 empty places for
  passes every frame; they are gone.
- The first load of each pack after this update is a slow one, because the new macros change the key of the cache.
- Not taken over, with reasons in the pack docs: `FADE_VARIABLE`, `TEXTURE_FILTERING`, `IRIS_VERSION`, `IRIS_HAS_CONNECTED_TEXTURES`, `IRIS_HAS_TRANSLUCENCY_SORTING`, `IRIS_REQUIRES_SEPARATE_ENTITY_DRAWS`,
  `ALLOWS_UNKNOWN_SHADERS`.
- Tested: 563 tests on Java 17, 21 and 25; the shaders of the 5 packs are identical to 0.16.4; in the game 135 of 135 checks of the new features without an OpenGL error, 16,899 GL scopes compared with the driver without a
  difference, and the usual suite as before (run with 0.17.2).
- 0.17.0 to 0.17.2 were not released. The first game run showed that the timer ran out of marks in those empty places and called most of the frame "compute", and that the view of a depth buffer was white.
- Measured: 0.17.3 against Oculus 1.8.0 on 2026-12-30 (RX 7900 XTX, 2560x1440, about 500 mods, 4 runs each per pack), average FPS: MakeUp +11 % on the ground and +22 % with a torch moving nearby, Photon +7 % and +15 %. Complementary
  Unbound, Solas and Glimmer, and every pack from above: no difference that matters, the graphics card is the limit. Nothing measurably slower. Packs load in 25 to 55 % less time after a start of the game.
- Measured: `/visus timings` costs 0.2 to 0.3 ms per frame while it is on.

## 0.16.4 (2026-12-29) "Mod shaders"
What other mods draw with shaders of their own is now visible under a shader pack: Botania's pools and pylons, the Ratlantis portal, Voidscape's black sky, charged creepers of Creeper Overhaul and
others (V-15). Oculus lets them draw nothing.
- **The shader pack draws them** with its own light, fog and shadows (`modShaders.mode=pack`, the default).
- **Seven draw with the mod's own shader** instead, laid over the finished picture, because the pack's version looked wrong or has no picture to show: Botania's guardian and starfield, Creeper
  Overhaul's charge, the Ratlantis portal, and Voidscape's sky, creatures and wings. The same happens for any effect the pack has no fitting program for. These get no glow or fog from the pack,
  and glass and water in front do not tint them.
- **Settings** in `config/visus.properties`: `modShaders.mode` = `pack`, `own` or `off` (as before), and `modShaders.perShader` for exceptions, for example `botania:pylon=own, some_mod:*=off`.
  The log names each shader when it is first drawn (`[mod shaders]`), and F3 shows how many there are.
- **Less writing to the disk:** loading a pack from the cache wrote a new date into every file it read, one write per program. Now at most once a day per file (V-91).
- **Fixed:** the color and texture position of Mekanism's flame were swapped under a pack (V-92; same in Oculus). Found by reading the code, not checked in the game.
- **Oculus Unlocked** ("Oculus Shader Bypass") is blocked at start: Visus does its job now, and both would change the same draw.
- **macOS level:** a new test fails when Visus calls an OpenGL function newer than 4.1 without asking the driver first. It found none.
- **A pack the graphics driver cannot run** (old drivers, macOS): the message now says what is missing, for example compute shaders. Until now it asked for a report to the developers of Oculus,
  and so did the message for every other failure to load; that one names Visus now.
- **Removed:** the Indigo and Indium parts of Oculus, which only work on Fabric. They never ran on Forge.
- Tried and dropped: Iris' way, drawing into the pack's first buffer. On MakeUp nothing was visible, on Glimmer the effects were white.
- Measured (Photon, about eight mod shaders in view, RX 7900 XTX, 1920x1080, three blocks each, one start): 3.22 ms of GPU time per frame with `off`, 3.30 with `pack`, 3.28 with `own`, so about
  2 to 3 % more. An indication, not a full speed test. Without mod shaders in view, on against off in one start (2560x1440): no measurable
  difference, mean -0.08 ms [-0.26, +0.11] standing and -0.04 ms [-0.34, +0.27] moving.

## 0.15.7 (2026-12-25) "LOD passes"
Less repeated work with Distant Horizons, and the first timing of LODs on the graphics card. NeoVoxy's path is unchanged, and so is every shader.
- **Distant Horizons: state is set once per pass, not once per LOD section.** Blending and the lookup of the pipeline moved to the start of the pass. The pack's program is still bound for
  each section, because Distant Horizons binds its own right before.
- **Its fog and ambient occlusion settings are written only when they change**, not every frame.
- **Clouds and beacons** set up their program once per pass instead of once per group of boxes, without temporary objects.
- **One projection per frame** for all Distant Horizons programs, and one inverse.
- **Fixed:** clouds and beacons of Distant Horizons were also drawn during the shadow pass, with packs that have a `dh_shadow` program (V-90; same in Oculus). No pack we tested has one.
- Testing: the frame probe times the shadow pass, LODs, LOD water and the full-screen passes on the graphics card. New switch `dh_pass`.
- Measured (Linux host, RTX 2080 Ti, 2560x1440, Distant Horizons 3.4.0, on against off within a launch, 95 % interval): **no proven gain and no proven loss.** Frame time unchanged on
  Photon (1 launch) and Solas (2). The render thread's LOD time fell by 0.03 to 0.04 of 1.04 ms on Photon (one launch, so not proven), and not measurably on Solas.
- Measured, NeoVoxy's LODs on the graphics card: 0.6 ms (6 %) at ground level; seen from high up 3.25 ms (23 %) with Photon and 4.54 ms (34 %) with MakeUp.

## 0.15.6 (2026-12-24) "Hot paths"
Two small savings from an audit of the 10 biggest hot paths. Nothing visible changes.
- **Entity and text vertices are copied without a call into Java's general copy routine.** For 36 and 28 bytes the call cost more than the copy.
- **Normals and tangents read their quad straight from memory.** They went through an interface with so many implementations that Java could not inline it.
- `QuadViewEntity` is gone; nothing used it any more.
- Measured (Java 17, a small benchmark outside the game, best of 12 rounds, results bit-identical): copy 3.0 -> 1.8 ns per vertex, tangent 51 -> 21 ns per quad. **Not measured in the game**: by the
  profile the two together save at most about 1.6 % of the render thread, less than a game test can show.

## 0.15.5 (2026-12-24) "Shadow cost"
Two ways to make the shadow pass cheaper, **both off by default**: they work, but the slowest frames got longer on MakeUp. Nothing changes unless you turn one on.
- **Chunks for the shadow map are found region by region** (V-87). Embeddium's search spreads from section to section and looks at every one, empty or not. Now a whole region
  outside the light's view is skipped with one test, and only sections with something to draw or to build are looked at. `shadow.regionSearch=true` in `visus.properties` turns it on.
- **Villager clothing leaves out what cannot change the shadow** (V-88). Each layer drew the whole villager again; only hats, brims and jackets reach further than the villager
  itself. Decided from the textures of your resource packs; whatever is unclear is drawn in full. `shadow.skipHiddenOverlays=true` turns it on.
- **New setting `shadow.entityDistance`** (blocks, 0 = off): entities further away cast no shadow.
- **Fixed:** three fields of the chunk mixin lost their start value without a word (V-89). A new check looks for this in every mixin.
- Testing: `visus:feature` for RatTest Driver, switches `regions` and `overlays` for `-Dvisus.probeSwitch`, and
  `-Dvisus.probeOrder=2` for the second launch of a test with two switches.
- Measured (Linux host, RTX 2080 Ti, frame probe, on against off within a launch; 2 launches on Photon, 3 on MakeUp; 95 % interval):
  - Shadow pass, region search: Photon -0.36 ms standing and -0.31 moving (of 3.5), MakeUp -0.36 and -0.29 (of 4.6 and 3.9). All four intervals exclude 0.
  - Shadow pass, villager clothing: Photon -0.24 and -0.16 ms; MakeUp not proven (-0.09, -0.23 to +0.04). The scene has many villagers, so this is a best case.
  - Mean frame time: no proven change on either pack.
  - **p95 on MakeUp, standing: +0.51 ms (+0.18 to +0.84) with the region search, +0.56 ms (+0.22 to +0.89) with the clothing.** The cause is not known. That is why both are off.
  - Same picture: 9,251 shadow passes compared, no section missing; pictures on against off differ like two equal ones.

## 0.15.4 (2026-12-24)
Safe trims: work whose result nobody reads. Nothing visible changes.
- **1 GB of graphics memory comes back when shaders go off** (PM-24), or when the new pack uses no normal or specular maps. The PBR copies of
  the texture atlases used to stay until the next resource reload (same in Oculus). They go after 30 seconds without use, so turning shaders off
  and on to compare stays quick, and are made again when a pack asks for them.
- **No tangents and texture middles that no program reads** (PM-17, PM-18): in the shadow pass for all entity geometry, not only for the part
  vanilla writes, and for text when the pack's text programs do not read them. Meshes that a mod keeps still get everything.
- **No garbage per frame** from the render order lists, the shadow projection, the entity sort and the arithmetic of the shadow frustum (PM-19).
- Entity buffers start at 512 KB. They started at 3 MB, because vanilla multiplies the size by six (PM-23).
- Testing: `-Dvisus.probeSwitch=<name>[,<name>]` turns `reuse`, `fast` or `lean` on and off inside one launch.
- **Measured** (Linux host, RTX 2080 Ti, 2560x1296, RatPack 2.9):
  - Textures on the graphics card with shaders off again: 2,574 MB, against 3,649 MB in 0.15.3 (2,567 MB before the first pack).
  - Tangents on against off inside one launch: the shadow pass of MakeUp takes 0.26 ms less of 4.9 ms (-0.45 to -0.07, two launches, standing still). The
    frame time shows no change on MakeUp or Photon, and no gain on Photon's shadow pass (-0.09 ms, -0.30 to +0.11, one launch).
  - Bytes per call: shadow frustum 880 instead of up to 1,992; the other sites 0.
  - No new errors, no OpenGL errors; pictures within the limit. Offline dumps of 5 packs identical.

## 0.15.3 (2026-12-24)
- For automated tests: with RatTest Driver installed, the shader pack in use, a fallback to vanilla and the last load's programs (from the disk cache,
  transformed, in memory) can be asked for as data (`visus:stats`). Without it nothing changes; no shader code changed.

## 0.15.2 (2026-12-23) "Performance and memory audit"
Shader packs take less memory, in RAM and on the graphics card. The image does not change.
- **Parsed shader programs are released** after a pack has loaded (V-83). They stayed until the game closed, also after shaders were turned off.
- **Second copies of colour buffers** are only made when the pack uses them (V-80), and `depthtex2` only when the pack reads it (V-81).
- **28.5 MB of unused buffers** in the shadow renderer are given back (V-82), and joined include files after a load (V-84).
- **Measured** (0.15.2 against 0.15.0; Linux host, RTX 2080 Ti, 2560x1296):
  - Memory of Visus objects with the pack on, one launch per pack and version: Photon 29 MB instead of 193, Complementary 31 instead of 191, Glimmer 28 instead of 131,
    Solas 17 instead of 65, MakeUp 14 instead of 16.
  - Textures on the graphics card: 36 to 76 MB less per pack.
  - Frame time on MakeUp: undecided. Five clean pairs on a busy machine: typical frame -3.1 % (-5.6 to -0.6) and -2.1 % (-6.8 to +2.8) in the two scenes, but a slower
    95th percentile could not be ruled out (-1.3 %, -9.3 to +7.3). Photon was not measured: the machine was too busy.
  - Allocation while playing: no answer, the recording held 2 to 4 samples per scene.
  - Images: no new errors, still scenes within the limit. 51 offline dumps of 17 packs identical to 0.15.0.

## 0.15.1 (2026-12-23)
- **Fix: shader packs get the item id of armor trims again** (V-79). Packs that give trims an effect of their own (`trim_gold`, `trim_redstone` and so on in
  `item.properties`), such as Complementary and Solas, saw the armor's id instead. Forge draws trims with a method of its own, and Visus was hooked to the
  unused one from Minecraft. Oculus 1.8.0 has the same hook.
- Trims can look different under such packs now. Untrimmed armor and the enchantment glint keep their ids. No shader code changed.

## 0.15.0 (2026-12-23) "Preprocessor"
Shader packs are read faster and with much less memory churn. The image does not change.
- **Own preprocessor** for shader packs (`#if`, `#define` and so on) instead of the jcpp library, with exactly the same output. A few rare files still go to
  jcpp; the log says how many. `loading.preprocessor=jcpp` turns it off.
- **Fixes:**
  - The game starts again with Gale and few other mods (V-77). Since 0.13.1 it could stop at start with a `VerifyError`, depending on the order of the mods.
  - A mistake in one line of a shader pack no longer stops the whole pack from loading; the line is logged and ignored (V-78). This covers empty
    `#include` lines, wrong `const vec2`/`ivec3`/`vec4` values and incomplete lines in `shaders.properties`.
- **Started:** an own GLSL rewriter that will replace glsl-transformer in 1.x. It only runs with a test flag and changes nothing.
- **For testing:** `-Dvisus.preproc.verify=true` and `-Dvisus.rewriter.shadow=true` compare the new code with the old.
- **Measured** (0.15.0 against 0.13.3; Linux host, RTX 2080 Ti):
  - Reading a pack, relaunch, median of 3: Photon 519 ms instead of 880 ms (−41 %), MakeUp 229 ms instead of 365 ms (−37 %). The rest of the load is unchanged: Photon
    611 ms (was 599 ms), MakeUp 325 ms (was 374 ms).
  - Allocated by preprocessing during a Photon load: about 21 MB instead of 660 MB; the whole load, all threads and mods: 1.9 GB instead of 2.7 GB (one run each).
  - Frame rate unchanged, Photon, 4 pairs: mean frame time +0.2 % (−0.5 to +0.9) and −0.4 % (−1.1 to +0.4) in the two scenes. This includes 0.14.0.
  - Images against 0.13.3, Photon and Complementary: still scenes differ by 0.15 to 0.51 % of the pixels (limit 1 %).
  - Same output: 51 offline dumps of 17 packs identical to 0.14.0; 3,751 preprocessed files compared with jcpp, 0 different.

## 0.14.0 (2026-12-23) "Uniforms & batching"
Less CPU work for custom uniforms and for sorting entity draws. The image should not change, except where a fix below says so.
- **Custom uniforms are compiled** (`uniforms.compiled`, on by default). If that fails, they are evaluated as before.
- **Programs share camera, held-item, smoothing and inverse-matrix state** instead of each keeping its own.
- **New entity draw sorter** (`batching.order=sortkey|graph`): same order as the old graph, which still handles cycles.
- **Entity buffers shrink again** after a peak.
- **Fixes:**
  - Shader pack settings are no longer lost when their file cannot be read or a save is interrupted (V-76).
  - Custom uniforms nothing uses are no longer evaluated; one that only a late program reads (Distant Horizons, Flywheel) is no longer 0 (V-56).
  - Division by zero and an empty `randomInt` range in a pack's expressions no longer stop the frame. `random` and `randomInt` are marked as never constant.
  - A `#` inside quotes in the Visus config is kept. The last biome is forgotten on a world change.
- **For testing:** `-Dvisus.uniforms.verify=true` and `-Dvisus.order.verify=true` compare the new code with the old in game.
- **Not measured.** The areas changed are about 2 % of render-thread time. T1, T3, T4 and T5 are left for Concordance.

## 0.13.3 (2026-12-22)
- **Shadow chunk list reuse is off by default** (V-37, `shadow.reuseTerrainList=false`). It saves nothing while the camera moves.
- **Measured** (0.13.2 jar, Photon, 3 launches, each feature switched on and off every 15 s, no profiler; Linux host, RTX 2080 Ti, 2560×1296):
  - List reuse, moving camera: chunk search 0.00 ms per frame (−0.04 to +0.05), typical frame +0.26 ms (+0.05 to +0.48, slower). The list was reused in 9 % of
    the frames. Still camera: reused in 61 %, chunk search −0.27 ms (−0.33 to −0.22), no change in frame time.
  - Fast entity vertices (V-74): shadow pass −0.26 ms (−0.49 to −0.03) still, −0.24 ms (−0.41 to −0.06) moving. Frame time unchanged: the
    graphics card sets the pace there.
  - Neither one changes the game tick (within ±0.5 ms per tick, no trend), so neither is shown to cause the T4 FAIL of 0.13.1.

## 0.13.2 (2026-12-22)
For testing only; nothing changes in normal play.
- **Frame probe** (`-Dvisus.frameProbe=true`): writes frame, game tick, shadow, swap and GPU time of every frame to `visus-frames.csv`.
  `-Dvisus.probeSwitch=true` switches list reuse and fast vertices on and off every 15 s.
- The log names the value of every Visus setting at start.

## 0.13.1 (2026-12-22)
Mod identity fix; no code or shader changes.
- **The jar shows as "Visus" with the Visus version again.** The `visus` entry is now first in `mods.toml`. With `oculus`
  first, launchers showed "Oculus 1.8.100".
- The `oculus` 1.8.100 entry is still there, so mods that require Oculus still load. The in-game mod list shows both.
- Forge takes the jar's module name from the first entry too, so it is now `visus` (was `oculus`).
- **Tests:** `ModsTomlTest` fails if `visus` is not first.

## 0.13.0 (2026-12-22) "Shadow cost"
Less CPU work in the shadow pass and for every entity vertex. No shadow or image should look different.
- **Entity vertices are written the fast way again** (V-74). Vanilla has a fast path for them, but only for its own vertex format, so
  with a shader pack on every vertex of most mods went value by value. The extra data packs need is now written in one go.
- **The shadow pass skips tangents and mid-texture coordinates that no shadow program of the pack reads** (V-75).
- **The list of chunks in the shadow pass is reused** (V-37). It was rebuilt every frame, and the main view's list with it. It is now made
  a little larger than needed and kept until the camera, the view, the sun or the terrain has changed enough to matter.
  - New option `shadow.reuseTerrainList` in the Visus config (off by default since 0.13.3).
  - The shadow pass and the main view each have their own list (V-66b).
- **Flywheel:** a matrix inverse computed for every vertex is now computed once (V-38). Listed in `golden/CHANGES.md`.
- **Fixes:**
  - Shadows no longer jitter far from the world's origin: the camera position was rounded before it was snapped to the shadow grid.
  - Settings in `gbuffers_line` and `gbuffers_particles*` programs (`const` directives) are read; they were ignored.
  - A mod that registers the same option, material or snippet twice through the Visus API no longer reloads the pack.
  - Shader stages are freed when a later stage does not compile or the program does not link.
  - A pipeline is not destroyed twice when destroying another one failed.
- **For testing:** `-Dvisus.countVertices=true` logs how many vertices took the fast path and how often the list was reused.
- **Measured** (0.13.1 jar, same code; Linux host, RTX 2080 Ti, driver 595.80, 2560×1296):
  - **T4 on Photon against 0.11.0, 6 pairs: FAIL.** `base` p95 +3.4 % and p99 +3.0 % (about 0.8 ms). `base` p50 −3.7 % and fps +2.0 %, not proven (the
    interval includes 0). `overview` unchanged. The slow frames are the game-tick frames: a game tick takes 0.86 ms longer than on 0.11.0. The cause
    is not proven.
  - Same runs: shadow-pass CPU −15.0 % (`base`) and −25.0 % (`overview`), entity vertices in the shadow pass −85 %.
  - T1 (Glimmer): only the V-38 change. T3 PASS on a repeat run. T5: no crash or GL error, one new unrelated sound message.
  - MakeUp: quick check only (on/off, pack switch, reloads: no errors). Its speed was not measured.

## 0.12.1 (2026-12-22)
Mod list details only; no code or shader changes.
- The `oculus` entry is named "Oculus" (was "Visus (Oculus compatibility)").
- Both entries have the description "Fork of Oculus & Iris with major re-writes and performance fixes."
- Authors: SolarBiscuit (Visus), coderbot16 (Iris), IMS212 (Iris), asek3 (Oculus), douira (Iris), Justsnoopy30 (Iris).
- The mod icon is the duotone eye used by the README banner.

## 0.12.0 (2026-12-21) "Fast load 2"
Two parts: faster pack loading, and the small fixes from the audit of 0.11.0.

### Part 2: faster loading
- **The disk cache works next to mods that add to shaders** (V-29). Gale, Lumis, Torrente and AtmospheraLib each turned it off
  by registering with the Visus API, so every launch transformed the whole pack again. What such mods add to the shaders is
  now part of the cache key, whatever order they load in.
- **Less work per load:**
  - A pack's files are preprocessed on several threads.
  - The overworld's programs are no longer read and preprocessed twice.
  - The shader parser is loaded in the background while the game starts, not during the first load.
  - The first reload after joining a world finds its programs in the cache; one setting of the pack loaded before was in
    every key.
- **Disk cache:** oversized or unreadable files are skipped, and old entries are removed more than once a session.
- **New log line `[load]`:** how long each phase of a pack load took.
- **Fixes:**
  - Translucent entities no longer vanish for a frame when something else draws entities at the wrong moment, and their
    buffers no longer grow (V-70).
  - Compute passes with indirect dispatch wait for the arguments an earlier pass wrote (V-71).
  - A window or shadow size change no longer builds the shadow clear passes twice without freeing the first (V-66).
  - The screen-sized colour-space texture exists only when a colour space other than sRGB is chosen (V-72).
  - PBR: normal and specular textures are resized by STB instead of in Java (edges may differ by a shade); textures are
    freed when loading one fails.
  - Shader stages are freed when a later stage of the same terrain program does not compile.
  - A custom texture path without a file extension, or with characters that are not allowed, no longer stops the pack.
- **Removed:** a Flywheel mixin that did nothing (V-73).
- **Measured** (Linux host, RTX 2080 Ti, driver 595.80, 2560×1296):
  - Joining a world with a pack seen before, against part 1: Photon 2.42 → 0.61 s (−75 %), MakeUp 1.02 → 0.38 s (−62 %).
  - T1 (Glimmer): GLSL as in Oculus 1.8.0 apart from listed changes. T3, T5 and the reload storm: PASS.
  - T4 against 0.11.0, MakeUp (2026-12-22, 5 clean pairs): **undecided.** Base p50 +1.3 % (95 % interval -2.6 to +5.3 %), overview p50
    -0.3 % (-4.0 to +3.5 %). A regression of 3 % is neither shown nor ruled out. The +8.4 % first measured on 2026-12-21 did not
    repeat; other programs' CPU load had differed between those runs.
  - T4, Photon: no valid result yet; only one pair was clean.

### Part 1: audit fixes
The fixes for V-44…V-69. Tested in game on the Linux host on 2026-12-20; see "Measured".
- **Flywheel with a shader pack:**
  - Tangents are right again: since 0.9.2 every positive component was read as +1, which broke normal maps (V-44).
  - Translucent (order-independent) models are drawn once instead of three times, with translucent blending (V-46).
  - A program that failed to build no longer crashes the breaking overlay, and the fallback stops the right backend (V-46).
  - The extended vertex attribute is bound as the integer the shader reads (V-69).
- **Shader pack features:**
  - Custom uniforms: `==` and `!=` work on vectors, `if` with several conditions takes vectors (V-47), and `smooth()`
    recovers from NaN (V-54). Setup computes receive them (V-67).
  - Programs a pack does not provide get the right text, lightmap and intensity flags (V-48) and fog (V-49).
  - The translucent hand uses its own projection (V-50); the off-hand light comes from the off-hand item (V-57).
  - shadowcomp computes cover the whole shadow map (V-52).
  - Block entities cast shadows in packs that limit entity shadows but not the shadow distance (V-51).
  - An item or entity drawn inside another one no longer clears the outer one's id (V-68).
  - `#version` in a comment is ignored (V-55); profiles may share a base, and packs whose files share many includes no
    longer take exponential time to check (V-59).
  - Custom textures must be inside the pack, and a bad `.mcmeta` no longer stops the pack (V-68).
- **GL state:** blend functions after per-buffer overrides (V-61), 2D bindings after 3D binds (V-63), units reserved through
  the API (V-64), depth writes after the final pass (V-67), screen-sized buffers at 0×0 or above 2 GB (V-53). Three matrices
  are uploaded once per draw instead of twice (V-62).
- **Recovery:** a frame or shadow pass ended by an exception no longer breaks every later frame (V-51, V-65).
- **Distant Horizons** (V-60): guards for packs without a terrain or generic program, culling turned back on, depth
  re-attached after a resize. DH is not in the test instances, so this was never run.
- **Smaller fixes:** settings import and export run on the render thread, and a failed read no longer exports an empty file;
  the shader pack screen closes its file watcher (V-66); the API's texture units respect the driver's limit, and two mods
  with similar ids no longer break the snippet program; the item id cache holds 65,536 items.
- **Tests:** the upstream Iris tests for the parser, options, languages, id maps and preprocessor run again. CI tests on
  JDK 17, 21 and 25. The test harness now fails a release run on GL debug messages, leaked locks, a null pipeline or API
  errors; it only counted them before.
- **Measured** (Linux host, RTX 2080 Ti, driver 595.80, 2560×1296):
  - T0: 327 tests pass on JDK 17, 21 and 25; determinism manifests identical. abiCheck and mixinTargetCheck pass.
  - With 21 of the fixes reverted, 24 tests fail, and the include-graph test fails against the 0.11.0 file. Fixes that need
    the game to load have no unit test: V-45, V-48, V-50, V-52, V-56 to V-58, V-60 to V-62 and V-64 to V-67.
  - T1 offline against 0.11.0 on 5 packs: only the fallback fog line differs (4 Glimmer programs). glslang: 430 programs,
    0 failed.
  - T1 in game, Glimmer against Oculus: identical, 476 files, Sodium terrain programs present.
  - T5 `release` (new Oculus reference) and `storm`: PASS, 0 GL debug messages, 0 leaked locks; storm 48 pipelines for 48
    reload keys, native memory outside the heap -5.9 MB, NMT Other -0.8 MB. T3: 30 pairs PASS; 5 shots marked "check" were
    reviewed: far-terrain load timing (both directions, nest4#0 at 11.2 % as in 0.11.0), a waving banner, particles.
  - T4 against 0.11.0, 3 pairs each: Photon PASS (p50 -0.6 %, p99 -6.1 % base; -0.5 % / -0.9 % overview). MakeUp: the
    gate printed FAIL for overview p99 +3.9 %, but its 95 % interval is -5.4 to +13.9 %, the pairs point both ways and the
    figure is under the ±5–6 % noise floor: no result. Base p50 -7.3 % (one outlier pair). These runs also had the T5 script playing (see the
    correction below); the T4 results under part 2 replace them.

- **Correction to the T4 figures of 0.9.9, 0.10.0 and 0.11.0:** the scripted timeline of the T5 test was still in the test world
  and played during these runs. Both sides had it, so the comparisons are like for like, but the camera was not on the scenes
  they name for all of the time. The harness now removes the script and rejects a timed run in which it played.

## 0.11.0 (2026-12-19) "Zero-alloc frame, rest"
Planned as 0.10.1; over 500 lines with its tests, so it is 0.11.0 and the later planned releases move up by one.
- **The last six allocation sites on the render thread are gone.** Same order, blend state, culling and programs:
  - The entity render order is written into one reused list.
  - Finished entity buffers are kept per render type without a `BufferSegment` wrapper.
  - `BlendModeStorage` saves the blend function as four ints instead of a `BlendMode` per override.
  - Flywheel program lookups use one reusable probe; a `PipelineProgramKey` is built only to compile.
  - The advanced shadow frustum computes its clipping planes in scratch objects and copies the ones it keeps, because
    Sodium may hold on to the frustum.
  - The Flywheel shadow hook reuses its own `PoseStack`.
- **The entity render order is reused while nothing changed (V-43).** Ordering the translucent render types runs a graph
  search every frame. `GraphOrderMemo` keeps the last graph and its order, and reuses the order only when the new graph
  is identical: the same types and edges in the same sequence, and the same weights if it had cycles. It is dropped with
  the pipeline. It helps a steady view; a graph that changes every frame still runs the search, until the batcher
  planned for 0.14.0 replaces it.
- **Build:** `offlineShaderDump` builds the `visus-api` jar it needs (it failed on a clean checkout), finds the packs of
  Linux Prism instances, and has driver strings for the Linux test host (`caps-nv.properties`).
- **Correction to 0.10.0:** its "Measured" lines call the enchantment glint fainter than under Oculus. It is not a Visus
  difference: the glint scrolls with time, and single screenshots caught different phases.
- **Tests:** `GraphOrderMemoTest` (1500 random frames give the order of a fresh search), `PooledListsTest`,
  `BlendModeStorageTest`, `KeyProbeTest` (every key combination, hits and misses), and a frustum test in
  `BaseClippingPlanesTest`. Each was shown to fail with its change broken.
- **Measured** (Linux host, RTX 2080 Ti, driver 595.80, JDK 25, 2560×1296):
  - T0: 191 tests pass on JDK 17, 21 and 25; determinism manifests identical. abiCheck: 252 entries, 0 missing.
  - T1: PASS. Offline on 5 packs, byte-identical to 0.10.0; in game, Glimmer against Oculus 1.8.0: only allowed differences.
  - **Allocation gate met:** own render-thread allocation against 0.9.9 is down 99.6 % on MakeUp and 98.2 % on Photon,
    at least 93.5 % in every window (0.10.0: 82 and 84 % on Windows). The overview scene holds few entities on this host.
  - The graph library (not part of that figure, and not reported before): MakeUp 4.1 → 1.7 MB/s in base and 2.3 → 0.6 in
    overview; Photon 5.1 → 2.4 and 2.7 → 0.2.
  - T3: PASS, 30 screenshot pairs, every strict shot under 0.7 % changed. T5: PASS, no Visus error.
  - T4: **PASS**, 0.11.0 against 0.10.0, 3 alternating pairs per pack, pooled; "pairs" as in 0.10.0:
    - MakeUp: base fps +1.8 %, p50 −2.3 %, p99 −2.0 % (−++); overview fps +1.0 %, p50 −1.2 %, p99 0.0 % (+++).
    - Photon: base fps −2.0 %, p50 +2.0 %, p99 +2.3 % (−−−); overview fps −0.6 %, p50 +0.5 %, p99 +1.5 % (+−−).
    - No regression ≥ 3 %, and no gain either: every difference is inside the ±5–6 % noise. In base, the side that ran
      second in each pair was ahead on both packs (0.11.0 on MakeUp, 0.10.0 on Photon), which points to run order.

## 0.10.0 (2026-12-17) "Zero-alloc frame"
- **Steady-state frames allocate far less on the render thread.** Every change keeps the old output: the same ids,
  render order, matrices and uniform values. Pending the allocation gate in game (below).
  - **Ids and wrappers (V-35):** entity, item, armor, elytra, horse-armor and held-item ids come from an identity
    cache (`dev.visus.render.RenderIds`) instead of a `ResourceLocation` + `NamespacedId` (and a string concat for
    trims) per render. The cache is emptied when the pack's id map changes, and capped at 4096 keys.
    `OuterWrappedRenderType.wrapExactlyOnce` returns one shared wrapper per (name, type, shard) on the render thread
    (capped at 4096). The class, `unwrap` and the constructor are unchanged for ETF, whose mixin keeps no per-wrapper
    state. The block outline wrapper uses the same cache (`wrapCached`, without the unwrap).
  - **Entity batching (V-36):** the entity-type grouping reuses one `HashOrderGrouper`, which drains in the exact
    order the old per-frame `HashMap.computeIfAbsent` gave. A cleared HashMap would keep its biggest table and reorder
    the types. The translucency graphs are cleared, not rebuilt (`MapDigraph.clear`, which keeps the edge maps for
    reuse), and their weights are read and written as ints instead of through `OptionalInt`. Segment lists come from a
    pool. The buffer affinity LRU is an `Object2IntLinkedOpenHashMap`, without a node and an `Integer` per type.
    ETF's `getBuffer` injections (HEAD and RETURN) are unaffected.
  - **Terrain and Flywheel:** `IrisChunkShaderInterface` inverts into scratch matrices (V-39). `IrisVertexReader`
    reads `mc_Entity` as two shorts instead of a `Vector2i` per vertex (V-40).
  - **Uniforms:**
    - `SmoothedVec2f` returns one vector.
    - `SystemTimeUniforms` keeps a `long` and a flag instead of an `OptionalLong`.
    - stareval `vec2/3/4` and matrix column access write into one result per call site. Two call sites in one
      expression still get two results.
    - The fog colour, the clear colours and the eye-brightness position are reused.
  - **Shadow pass:** `ShadowRenderer` keeps its celestial uniforms, model-view `PoseStack`, block-entity culler and
    visible-entity lists. The culling-info text is built only when F3 shows it (`FrustumHolder`), and the light
    position is computed into a scratch vector, bit-identical to before.
  - `CompositeRenderer.renderAll` and the clear passes loop by index. PBR animation ticks loop by index.
- **Kept, with the reason** (the 0.10.0 audit of every `new` left on a per-frame path):
  - The shadow frustums (`BoxCuller`, `*CullingFrustum`, the light `Vector3f`): one set per frame. Sodium's culling
    may keep a reference to the frustum. Left for the JFR ranking.
  - `ShadowRenderer.MODELVIEW` and the `CapturedRenderingState` model-view and projection copies: one per frame each.
    The hand renderer passes the projection to `RenderSystem`, which keeps it, and Flywheel, DH and the LOD API read
    them. Updating them in place could alias them across frames.
  - The entity list returned by the sort (one `ArrayList` per frame): a nested `renderLevel` from a portal mod can
    run while it is iterated.
  - The capturing lambda per entity render in `MixinEntityRenderDispatcher`: a shared wrapper could be overwritten
    by a nested entity render.
  - `NonCullingFrustum` per frame for packs that turn off frustum culling (vanilla builds its own frustum per frame
    anyway).
  - **No early return in `CompositeRenderer.renderAll` for an empty stage.** Even with no passes it leaves blend off,
    depth test on, `BufferUploader` reset, the main target bound and every texture unit cleared, and the prepare stage
    right after the shadow pass relies on that. RatOpt's frame timing wraps the call sites, not the body, so it would
    have been safe for RatOpt, but it would have saved only two VAO binds.
  - The `GlScopeImpl` `glGet`s (decided in 0.8.0; the scope itself allocates nothing) and the PBR sprite upload count (vanilla bottleneck #12) are not
    allocation; the upload count is left to 0.13.0.
- **Tests:** 6 new T0 test groups:
  - `RenderIdsCacheTest`: same id, one lookup, emptied on a new map, the missing marker, the bound.
  - `HashOrderGrouperTest`: against a real `HashMap` over 300 frames whose type count rises and falls.
  - `MapDigraphReuseTest`: a cleared graph orders 400 random frames like a new one, including the feedback arc set
    and the toposort.
  - `AffinityLruTest`: the old `LinkedHashMap` LRU and the new map hand out the same builder for every call.
  - `IrisFunctionsTest`: one vector per call site, reused across evaluations.
- **Measured** (Windows host, RX 7900 XTX, Temurin 25, 2560×1440):
  - T0: 184 tests pass. `abiCheck`: 252 entries, 0 missing. `mixinTargetCheck`: 0 missing on Embeddium, Emberbium
    and Xenon.
  - T4 **PASS**, 0.10.0 against 0.9.9, 3 alternating pairs per pack (2026-12-17/18), pooled; "pairs" gives the
    direction of each pair's p50 (`+` = 0.10.0 faster):
    - MakeUp: base fps +0.3 %, p50 −3.8 %, p99 +0.4 % (pairs −++); overview fps +2.8 %, p50 −3.0 %, p99 −2.1 % (+++).
    - Photon: base fps +4.4 %, p50 −3.1 %, p99 −4.5 % (−+−); overview fps +8.4 %, p50 −7.7 %, p99 −8.6 % (+++).
    - No regression ≥ 3 %. Photon overview is the only change at the 8 % confidence level, and its pairs all agree.
      Two 0.9.9 runs over the L-10 outside-CPU limit were rerun automatically. The first 0.10.0 MakeUp run crossed
      midnight and was repaired from the rotated log (`docs/Testing/LESSONS.md` L-24).
  - Allocation gate **not met** (2026-12-18; `docs/Research/profiles/0.10.0-amd.md`). Render-thread allocation by
    Visus code, against 0.9.9, needs to fall ≥ 90 % in every window. It fell 82 % on MakeUp (base −68 %, overview −90 %)
    and 84 % on Photon (base −79 %, overview −87 %). Left:
    - `GraphTranslucencyRenderOrderManager.getRenderOrder`;
    - `BlendModeStorage.overrideBlend`;
    - `SegmentedBufferBuilder.drainSegmentsInto` (`BufferSegment`);
    - `IrisPipelineCompiler.get` (the lookup key);
    - `BaseClippingPlanes.init`;
    - `ShadowRenderer`'s `PoseStack`.
    ETF's `getBuffer` handler, which Mixin merges into `FullyBufferedMultiBufferSource`, counts as ETF's code on both sides.
  - T1 **PASS** on all 5 packs against fresh Oculus 1.8.0 dumps: the only differences are the already-allowed Flywheel
    programs. The old references were stale after the 2026-12-17 Atmosphera/Lumis/Solix update.
  - T5 `release`: one new error kind compared with the fresh Oculus reference. It is ModernFix failing to bake a
    Deep Aether wall model on demand, which is not Visus code. Wait caps 0, keys lost 0, the Void pipeline was built.
  - T3: strict shot `s3#1` over the limit (1.83 %). The enchantment glint on the diamond sword is weaker than
    Oculus's in both 0.9.9 and 0.10.0 (ISSUES 2026-12-18). The other front-view "check" shots differ in the same spot.

## 0.9.9 (2026-12-15) "Proof"
- **NeoVoxy reaches shader packs under Visus again (V-42).** The Visus API was installed in the Visus mod constructor.
  NeoVoxy looks for it earlier, on the render thread during client start-up, found nothing, logged "Visus is installed
  but has not installed its API; NeoVoxy cannot reach shader packs" and left its LOD defines, uniforms and samplers
  out of every pack. `Iris.onEarlyInitialize` now installs the API first; the mod constructor call stays as a fallback
  and logs nothing the second time. The API itself is unchanged, so NeoVoxy needs no matching release.
- **Testing time:** T1 runs are dump-only (clientbench `bench.py run --dump-only`: the game closes once the dump
  settles, 3.3–4.4 min instead of ~6.5, and at once on a pipeline failure). References are reused while the new
  `Scripts/golden/ref_check.py` finds the mod list unchanged. `docs/Testing/TESTING.md` gains a time budget per tier.
  Measured: a 5-pack T1 costs ~36 min instead of ~50 (~72 instead of ~100 with fresh references); 3 of every ~7 min
  per run is the GPU cooldown.
- **Tests:** 1 new T0 test (`VisusApiImplInitTest`: `init()` twice, API reachable). The start-up order is checked in
  game: NeoVoxy's error line is gone.
- **Measured** (Windows host, RX 7900 XTX):
  - 0.9.9, T1 against fresh Oculus 1.8.0 + irisflw 2.0.3 dumps on today's mod list (`oculus-<pack>-amd-dump-2`):
    **PASS on all 5 packs** (Photon 458 files, CU 434, Glimmer 473, MakeUp 387, Solas 457). Only allowed
    `*_sodium*` and `*_flw_pipeline_*` differences. NeoVoxy's "has not installed its API" line is gone in every run.
  - 0.9.8, T1 against the 2026-11-06 Oculus dumps: every pack builds its pipeline (V-41 fixed). The remaining
    differences on all 5 packs are LOD code (`vx*`, `combined*` projection and far plane, `renderDistance`, LOD fog),
    which the packs only compile with NeoVoxy's defines, so V-42, not the transform.
  - 0.9.9, T4 against Oculus 1.8.0 + irisflw 2.0.3, 3 alternating pairs per pack, Visus first, 2560x1440, render
    thread busy 92–96 % in every run (CPU-bound). Visus is ahead in every pair. Runs with more than 30 % outside CPU are
    left out (Oculus MakeUp pair 1 both times; its rerun's base scene was clean).
    - MakeUp base: 106.5 vs 90.0 fps (**+18 %**), p50 8.40 vs 10.08 ms (−17 %), p99 17.97 vs 20.54 ms (−13 %).
    - MakeUp overview: 95.9 vs 88.0 fps (**+9 %**, Oculus n=2), p50 9.39 vs 10.22 ms (−8 %), p99 17.72 vs 20.57 ms (−14 %).
    - Photon base: 113.0 vs 104.0 fps (+9 %), p50 7.91 vs 8.73 ms, p99 17.37 vs 18.89 ms. Oculus pair 3 (89 fps) sets
      most of this; without it, +2.5 %, inside the noise.
    - Photon overview: 99.4 vs 90.4 fps (+10 %; +6 % without pair 3), p50 9.11 vs 9.99 ms, p99 16.96 vs 19.13 ms.
    - This meets the T4 half of the 0.9.6 gate (MakeUp p50 ≥ 8 % or p99 ≥ 10 %); the T3 half is still open.
  - 0.9.9, T3 + T5 (`t5.py --plan release`, one launch per side) against a fresh Oculus 1.8.0 + irisflw 2.0.3
    reference on today's mod list (`oculus-t5-release-amd-1`):
    - **T5 PASS** (s1, s3, s4, s5, s6, s9): 45 error kinds on both sides, none new.
    - **T3 PASS** on 30 shot pairs: the static subjects (s3; sign text, banner, chest and bell in sun shadow under
      Photon and under CU) differ by 0.16–0.97 % of the subject cells, against a 1 % limit. Rain, clouds, the nest
      phases and s6 differ only by particles, enchantment glint and armor-swap timing (checked by eye).
    - With T4 above, this meets the 0.9.6 gate for Photon and CU, so the barrier stays. Shadow colour filtering and
      shadowcomp packs are still owed.
  - 0.9.9, reload storm (`t5.py --plan storm`, `visus099-t5-storm-amd-1`): 48 reloads (20 at 2 s during a flight
    over unloaded terrain, 2 with the shader screen open, 20 at 10 s, 6 MakeUp/Photon switches) built 48 pipelines
    with no crash, no LWJGL leak lines and no `Unsafe` warning from Visus. The NMT snapshots were not written (a
    harness bug, now fixed), so the native-memory half is still to run.
  - 0.9.9, storm rerun (2026-12-17): reloads 48/48 and no leak lines again. NMT, baseline to end: committed memory
    outside the heap −35 MB, but the **Other** category (direct ByteBuffers, `Unsafe`) **+19 MB** (~740 KB per
    reload), hidden in the total by GC, compiler and code-cache shrinkage. No GC was forced before the snapshots, so
    uncollected direct buffers are not ruled out. Verdict **CHECK**; the next storm forces a GC and takes a middle
    snapshot.
  - 0.9.9, storm with a forced GC before each snapshot (2026-12-17, `visus099-t5-storm-gc-amd-1`): **native
    lifecycle PASS**. Other −179 KB after the 20 slow reloads and −136 KB after the 6 switches, so the +19 MB above
    was direct buffers waiting for a collection, not a leak. Committed memory outside the heap −34 MB (mid) and
    −13 MB (end). Metaspace +0.9 / +1.6 MB, from classes loaded on the first switch to MakeUp. 48 pipelines for 48
    reloads, no LWJGL leak lines, no `Unsafe` warning from Visus.

## 0.9.8 (2026-12-15) "Proof"
The first in-game test of a shader pack since 0.5.0 found that no pack could build a pipeline.
- **Shader packs load again (V-41).** Since 0.5.0, `GlResource.destroy()` marked a resource released before calling
  `destroyInternal()`. Every `destroyInternal()` deletes `getGlId()`, which throws on a released resource.
  - The first shader cleanup in `ProgramBuilder.begin` (`CenterDepthSampler`, the first program a pipeline builds)
    threw. The failed-build cleanup then threw the same way, and Visus disabled shaders: "Failed to create shader
    rendering pipeline". This happened on every pack.
  - No GL object was ever deleted through `destroy()`, so with shaders off, every resource release also leaked its GL name.
  - Fix: `getGlId()` is readable while `destroy()` runs. `destroy()` stays idempotent, and a failed delete is still not
    retried, so the 0.5.0 protection against deleting a recycled GL name is unchanged.
  - Why it was missed: `GlResourceTest`'s stub never read its id in `destroyInternal()`, and the TestClient sessions
    since 0.5.0 ran with `enableShaders=false`.
- **Repository:** test scripts moved from `tools/` to `docs/Testing/Scripts/` (local only). The two Gradle inputs are
  now in `buildtools/abi/`. `golden/`, the AI review bundles and `CLAUDE.md` are no longer published.
- **Tests:** 2 new T0 tests in `GlResourceTest`; `destroyInternalCanReadTheIdItDeletes` fails without the fix.
- **Measured** (Windows host, RX 7900 XTX, clientbench; Oculus 1.8.0 dumps from 2026-11-06):
  - 0.9.7, T1 on CU, Glimmer, MakeUp and Solas: FAIL. The pipeline was never built; only the 3 `.properties` files
    were dumped.

## 0.9.7 (2026-12-14) "Ledger check"
The rest of the research review's bug ledger (V-23…V-34), checked item by item against the source.
- **Transformed GLSL changed** (`golden/CHANGES.md`): DH programs written as `#version 150` or later, or as `core`,
  get the DH transforms. Before, they failed with "Unknown patch type". Nothing that transformed before changes.
- **Transform cache keys:**
  - `GeometryInfoParameters` compares `hasTesselation`. A stage of a program without tessellation could take the
    cached output of the same text in a program with it (different entity-info names), and the reverse.
  - A pack's own `never 0` alpha test no longer equals the internal vertex-alpha test, in memory or on disk.
- **Custom uniform expressions:**
  - Vector functions (`add`, `subtract`, `multiply`, `divide`, `negate`, `abs`, `floor` …) and the int and boolean
    vectorized functions get one instance per call site. One shared instance gave nested calls the same result
    object: `add(add(a, b), add(c, d))` computed `(c + d) + (c + d)`.
  - The variadic `if` evaluates its else value once. It ran after every false condition, so a `smooth()` there
    advanced several times per update.
- **Shadow pass:**
  - Flywheel's shadow flag is not set when the pass returns early (shadow distance 0). It stayed set for every later
    frame.
  - After shadowcomp, the main framebuffer and viewport are restored.
  - Shadowcomp keeps a pack's `shadowcolorNNearest`. It reset every shadow colour target to linear; this only showed
    once 0.9.5 made the directive work.
  - The Embeddium/Xenon block-entity callback clears its lights-only flag in `finally`.
- **GL state:**
  - Texture setup binds keep `GlStateManager`'s 2D binding cache in step. A stale cache could skip a later bind of
    the previous texture.
  - A deleted program is forgotten by the bind tracker, which the API's GL scope re-binds on close.
  - The GL scope restores scissor test and box.
- **API:**
  - `PipelineView.packUniforms` finds contributor uniforms (`uniformFloats`/`uniformInts`).
  - Sampler capture records every requested alias.
  - Bridge vertex snippets get every registered uniform block, so a snippet can read another mod's block (Gale
    reading AtmospheraLib's `AtmosFrame`).
- **Checked, no change:**
  - Per-buffer blend restore: per-buffer calls mark the cached blend state unknown.
  - Texture units 12 and up after a GL scope: each pack program re-binds its samplers on use.
- Measured: none yet.
- T0: 173 tests pass. New: `IrisFunctionsTest`, a snippet test, and 2 determinism cases. abiCheck 252/0 missing.

## 0.9.6 (2026-12-13) "Frame cost 2"
Fifth batch of the 2026-12 research review: per-frame work and allocation on the render thread. No transformed GLSL
changed (the determinism manifest is identical). The roadmap called this 0.10.0; at about 250 lines it is a patch bump.
- **Memory barriers** (`Program.use`):
  - A full-screen pass takes the image, texture-fetch and storage barrier only if something may have written since
    the last one. Before, it was issued before every composite, deferred, shadowcomp and final pass.
  - Writes are pending after:
    - a compute dispatch
    - a pass whose program has bound images, storage blocks or atomic counters (checked once, at link)
    - anything outside a pass batch: each batch marks pending on entry and on exit, so geometry before it is covered
- **Custom uniforms** (`CustomUniforms.push`):
  - Each pass walks flat arrays in uniform order. The map walk boxed every location and made an iterator.
  - A value is uploaded only if it changed since that pass's program last received it. Before, the "changed" flag
    was always true, so every custom uniform was re-sent to every program on every bind.
  - Float uniforms compare bits, so `0.0` to `-0.0` counts as a change.
- **PBR texture parameters:** the texture format's sampling setup runs once per PBR texture and format. Before, it ran
  on every texture bind in the world, with a `glGetTexParameteri` and two parameter calls each time.
- **Biome uniforms** (`biome`, `biome_category`, `biome_precipitation`, `rainfall`, `temperature`) look the biome up
  once per position per tick. Before, they did five lookups per program that declares them.
- **`skyColor`** is computed once per frame into a scratch vector. Before, it was computed in every program, and the
  vanilla call blends biome colours.
- **Particles** are frustum-culled in all four render branches. Three of them used Forge's overload without a
  frustum. Only off-screen particles are affected.
- **Allocation removed:**
  - the intensity swizzle array (every intensity draw)
  - the separate-AO all-ones array (every block quad)
  - the DH generic program's six matrices per bind and the DH terrain program's four
  - the regex in the API snippet names
- **Smaller changes:**
  - `FullyBufferedMultiBufferSource.getBuffer` resets only after an unfinished `readyUp`.
  - All mixin configs declare `JAVA_17`. This changes nothing at runtime.
- Measured: none yet; T4 on MakeUp and Photon is the gate for keeping the barrier change.
  - Check: alternating runs against 0.9.5.
  - Fallback: if any pack shows a visual difference, `Program.use` goes back to the unconditional barrier.
- T0: 169 tests pass. abiCheck 252/0 missing. mixinTargetCheck: Embeddium and Emberbium 0 missing.

## 0.9.5 (2026-12-13) "Pack semantics"
Fourth batch of the 2026-12 research review: shader pack behaviour that differs from what the pack asked for.
- **Transformed GLSL changed** (`golden/CHANGES.md`): entity info through tessellation and geometry stages now uses
  declared names. Entity programs with those stages that read `entityId` failed to compile or link before.
- **`drynessHalflife`** sets the dryness half-life. Before, it overwrote the wetness half-life.
- **Shadow colour `Mipmap`/`Nearest` directives**, including `generateShadowColorMipmap`, are read for every buffer up
  to the Iris maximum. They were never read before.
- **Rectangle custom textures** use `GL_TEXTURE_RECTANGLE` with clamp wrapping. Before, they were bound as 3D and the
  upload failed.
- **LabPBR mipmap check** uses `!= 0`. Mipmapped non-interpolated textures kept their mip filter; before, it was always
  dropped.
- **Composite compute programs** are read up to the composite count (was the deferred count).
- **5-argument dynamic samplers** go through the custom-texture override. Before, the sampler was dropped.
- **Custom uniform functions:** `min`/`max` with 3 or more arguments read every argument (was the second one, repeated).
- **Shadow program keys:** `ShaderKey.isShadow` covers the whole shadow group, so the Mekanism flame shadow program is
  built for the shadow targets.
- **Equality:**
  - `Tri` uses value equality, matching its hash code.
  - `ClearPassInformation` gains a null-safe `hashCode`, so buffers with the same clear colour and size clear in one
    pass.
  - Clear passes come out in insertion order.
- **Checked, no change:**
  - one- and two-argument `smooth`
  - the per-buffer blend restore (it marks the cached state unknown)
- **Cutout terrain** (Embeddium/Xenon path) draws into the cutout framebuffer. Before, it used the solid one, so a pack
  whose `gbuffers_terrain_cutout` has its own `DRAWBUFFERS` wrote the wrong targets.
- **Flywheel instancing:** `mc_Entity` gets a swizzle of its own declared width. It used `at_tangent`'s width before.
- **Standard macros** reach the preprocessor once. They were passed twice; the values were identical, so only the
  load-time cost changes.
- **Shadow culling frustum:** a plane past the 13-plane limit and an edge plane between parallel planes are skipped
  instead of overflowing or producing NaN. Neither case can be reached with a well-formed frustum, and skipping a
  plane only culls less.
- Measured: none yet.
- T0: all tests pass; the determinism manifest is updated for the 3 entity cases only. abiCheck 252/0 missing.

## 0.9.4 (2026-12-13) "Reload threading"
Third batch of the 2026-12 research review: what runs on which thread around a reload, and what survives a failure.
No transformed GLSL changed.
- **`Iris.reload()` from another thread** runs on the render thread at the next frame boundary, through the same
  deferral as a reload during level rendering. API callers, the DH frame check and the texture-format reload could
  destroy and build GL objects on their own thread. Requests are coalesced with an atomic flag.
- **Shadow pass failures** (`ShadowRenderer.renderShadows`): if anything in the pass throws (a mod's entity or block
  entity renderer, typically), `ACTIVE`, the player's render buffers, culling state, the main target and viewport and
  Flywheel's shadow flag are put back before the exception leaves. Before, every later frame ran as if still in the
  shadow pass. The method keeps its injection points (Flywheel's `TAIL` and `"draw entities"` hooks).
- **World info uniforms** (`bedrockLevel`, `cloudHeight`, `heightLimit`, `logicalHeightLimit`, `hasCeiling`,
  `hasSkylight`, `ambientLight`) read the current level. The level was captured when the pipeline was built: it was
  pinned in memory, and the overworld pipeline prepared at the title screen (no level yet) kept the defaults.
- **Glint skip in the shadow pass** checks at `HEAD` and only on the render thread (`hasFoil` is also called elsewhere,
  for tooltips and by other mods' workers).
- **`WorldRenderingSettings`** fields are volatile (written while a pack loads, read by chunk-build workers).
- **Transform disk cache:**
  - The LRU time is written on the cache thread instead of the render thread.
  - A `.tmp` file under an hour old is left alone by pruning: it may be another game instance's write in progress.
  - Keys are checked with a loop (`String.matches` compiled the regex on every lookup).
  - The self-check is taken with one atomic step.
  - The build stamp comes from the mod file's path. Under FML the class's code source is a `union:` path to the jar's
    root folder, so a rebuild without a version bump could reuse old output.
- Not adopted: a worker pool for the transform (glsl-transformer 2.0.0-pre13 keeps static mutable parser state).
- Measured: none yet. T0: all tests pass, 2 new cache tests; abiCheck 252/0 missing.

## 0.9.3 (2026-12-13) "Native lifecycles"
Second batch of the 2026-12 research review: GL objects and native memory that were leaked, freed twice or held
longer than needed. No transformed GLSL changed (determinism manifest identical).
- **Compiler contexts** (`CompileContexts`): at shutdown the queued backlog is dropped before the workers are told to
  stop (STOP went to the tail, so workers compiled every queued copy first, past the 2 s join, and their hidden windows
  then stayed). A worker whose `GL.createCapabilities` throws releases its context. Workers upload sources with the
  same AMD-safe `safeShaderSource` as the render thread.
- **Final pass:** its compute programs are deleted with it (one leak per program per reload).
- **Failed compiles and links** delete the shader or program handle before throwing (`GlShader`, `ProgramCreator`).
- **Debug output off** (`Iris.setDebug(false)`): Visus's callback is removed and freed and synchronous output is
  switched off before vanilla installs its own. Before, the callback stayed allocated and synchronous output stayed on.
- **Distant Horizons:**
  - `DHCompatInternal.clear()` no longer frees the solid program twice when there is no water program, and frees the
    generic program and the depth copy (only unbound and kept before).
  - `IrisGenericRenderProgram`: `iris_ProjectionMatrixInverse` is the inverse of the DH projection (Oculus 1.8.0 sent
    the inverse model-view); the vertex array is deleted with the program; no attribute pointer is set with no array
    buffer bound (GL_INVALID_OPERATION in the core profile).
- **Shader pack screen:** a resize no longer leaves the previous pack list and its directory `WatchService` open.
- **Noise texture:** the pixels are in memory freed right after the upload (was a direct buffer left to the GC), and
  the unpack alignment is put back to 4. Same bytes.
- **Flywheel:** the program linker keeps one fallback resolver, for the program set in use, instead of one per program
  set it ever saw. The mat3 upload buffer is 9 floats (was 12; same upload).
- **Entity batching:** the 32 segment builders (512 KB of native memory each) are created on first use. The hand
  renderer's source, which sees a few render types, no longer holds 16 MB.
- `zipFileSystem` is forgotten once closed.
- Checked and not changed: `MixinBufferBuilder.freeAndDeleteBuffer`, `ShadowRenderTargets.destroy`, the colour-space
  converter's swap texture.
- Measured: none yet (native-memory runbook in game pending). T0: all tests pass; abiCheck 252/0 missing.

## 0.9.2 (2026-12-13) "Vertex correctness" and stable shader text
First batch of the 2026-12 research review (`docs/Research/`, verdicts in `docs/VISUS-ARCHITECTURE.md` Appendix A.2).
Each fix below was checked against the 0.9.1 source; the vertex fixes change rendered data, not GLSL.
- **Transformed GLSL is now the same on every launch.** `CompatibilityTransformer` injected missing `out` declarations
  (and the `outColorN` layout declarations) in glsl-transformer's node-index order, which follows identity hash codes,
  so the same pack could print differently from one launch to the next. Both walks are now in source order
  (`golden/CHANGES.md`). Found by the new `TransformDeterminismTest`.
- **`TransformDeterminismTest`** (T0): 11 programs over every patch family (vanilla, entity with geometry and
  tessellation, Sodium, composite, DH, compute) are transformed twice and hashed against
  `src/test/resources/determinism/manifest.sha256`; `tools/jdk-matrix.sh` also compares the hashes across JDKs.
- **Entity vertices in terrain buffers** (`IrisEntityToTerrainVertexSerializer`): midTexCoord and the tangent were read
  from the terrain offsets (36/40/44) instead of the entity ones (42/46/50), and midBlock was never written. Each field
  now comes from its own offset; midBlock is zero.
- **Glyph quads** (`GlyphVertexExt`): the transformed-normal tangent was written at byte 44, over the high half of
  midV. It is written at the tangent offset (46).
- **Glyph serializer** (`GlyphExtVertexSerializer`): any vertex count is accepted; Oculus 1.8.0 threw for anything but
  4. Full quads are unchanged; a trailing partial quad gets its own UV as mid-texture and a zero normal and tangent.
- **Clouds** (`CloudVertex`): the matrix `write` counted each vertex twice, so the face normal was computed every
  second vertex over the wrong four.
- **Strip splitting** (`MixinBufferBuilder_SegmentRendering`): ensures capacity before duplicating a vertex, and uses
  LWJGL's copy instead of Sodium's `MemoryIntrinsics`, so core code no longer needs Embeddium.
- **Flywheel baked meshes** (`MixinMeshHelper`): a source that is not in the Iris terrain layout goes to Flywheel's own
  path instead of being read at the wrong offsets; the destination block is freed if the copy throws.
- **`NormI8.pack`** clamps to [-1, 1]; a component slightly over 1 wrapped to -128. Bytes inside the range are
  unchanged (100,000-sample test).
- **Text vertex sink** checks for room before writing a quad, instead of after four native writes.
- Serializer strides are literals, checked against `IrisVertexFormats` when Sodium's serializer cache is built.
- **Build:** a normal `build` leaves only the final jar in `build/libs` (shadow jar under `build/tmp/shadow`; sources and
  javadoc jars only with `-Psources`).
- Measured: none (no GPU run yet). T0: all tests pass on JDK 17, 21 and 25; the determinism manifest is identical.

## 0.9.1 (2026-12-09) "Frame cost", part 1: the uniform path stops allocating
The first item of the Frame cost capsule that can be checked without a GPU: per-frame and per-bind allocations in
Visus's built-in uniforms. Uniform values are unchanged: each rewrite is held to the old arithmetic bit for bit
(`FrameUniformMathTest`). One timing detail changed, for `lightningBoltPosition` (below). No transformed GLSL changed.
- **Matrices** (`MatrixUniforms`, `MatrixUniform`).
  - The inverse, previous, shadow-projection and DH-projection suppliers write into matrices they own.
  - `MatrixUniform` copies into one matrix with `set()`. Before, it allocated a new matrix on every change, which for
    the camera matrices is every frame.
  - The shadow model-view is computed once per frame for all programs. Before, each program computed it twice per
    frame (once more for its inverse), each time with a new `PoseStack`. Its inputs are captured at frame start.
  - The per-program `gbufferPrevious*` semantics are unchanged.
- **Celestial positions:** `sunPosition`, `moonPosition`, `shadowLightPosition` and `upPosition` are computed once per
  frame and shared by every program. Before, each program had its own `CelestialUniforms`, which computed the sun and
  moon twice (again for `shadowLightPosition`), with about 15 new objects each time.
  - `Axis.rotationDegrees` is replaced by the same `rotationX/Y/Z(d * 0.017453292f)` on a reused quaternion.
  - The public `getShadowLightPosition()` and `getShadowLightPositionInWorldSpace()` still return new vectors.
- **Shared per-frame values** are keyed on a new `FrameCounter.epoch()`. It changes at every frame start and every
  reset and never repeats, unlike the wrapping, resettable counter.
- **Listeners:** each uniform and sampler binding keeps one listener object. `notifier.setListener(this::updateValue)`
  made a new lambda on every update. For dynamic uniforms (`fogStart`, `fogEnd`, `gtextureSize`, `blendFunc`), that
  was every program bind.
- **Vector suppliers** write into one vector each instead of allocating:
  - `atlasSize`, `gtextureSize`, `blendFunc` (per bind and per texture or blend change)
  - `eyeBrightness`, `eyeBrightnessSmooth`, `fogColor`, `iris_FogColor`
  - `cameraPositionInt`/`Fract` and their `previous` forms
  - `eyePosition`, `relativeEyePosition`, `playerLookVector`, `playerBodyVector`
- **`lightningBoltPosition`** is found once per game tick for all programs, with a plain loop. Before, each program
  streamed over every rendered entity at its first bind of each tick. All programs of a tick now share the
  position at the first lookup's partial tick. Before, each program used its own bind's partial tick, so values
  could differ by less than one tick of bolt movement (bolts do not move).
- `ProgramUniforms`, `ProgramSamplers` and `ProgramImages` loop by index, so a program bind makes no iterator.
- **Not changed yet** (they need a JFR profile on a GPU, which the capsule requires first):
  - the shadow pass's few per-frame objects (frustums, a `BoxCuller`, 2 lists)
  - `FullyBufferedMultiBufferSource`
  - `CachedUniform`'s always-true `changed` flag and the compiled custom-uniform evaluator
  - the sort-key batcher, the shadow entity budget, IR-lite
- **Measured** (Linux host, no game run):
  - `FrameUniformMathTest`: one set of inverse, previous, shadow ortho, celestial and up-position computations
    allocated 430 bytes before and 0 after (`ThreadMXBean`, 100 000 calls, JDK 17).
  - Estimate by object count, not measured: about 3 KB per program per frame before (about 30 matrices, 2 pose
    stacks, about 25 vectors and quaternions). With 40 programs at 144 fps, that is about 17 MB/s of garbage
    removed. The capsule's gate (T4 on MakeUp: p50 ≥ 8 % or p99 ≥ 10 %) and `jfr_alloc.py` need the game.
  - T0: 157 tests in `visus` and 6 in `visus-api` pass on JDK 17, 21 and 25. T2: `abiCheck` 252 entries, 0 missing.

## 0.9.0 (2026-12-09) "Fast load": transform disk cache
Transformed shader sources are kept on disk, so a pack that was loaded once before skips the glsl-transformer pass
on the next load, after a restart too. No transformed GLSL changed: a cached program is the transformer's own
earlier output.
- **Tier 1 disk cache** in `.minecraft/cache/visus/t1/`, on by default (`cache.transformDisk` in `visus.properties`).
  - The key is SHA-256 over: the Visus version, the glsl-transformer version, the jar's size and time (so a rebuild
    without a version bump does not reuse old output), every field the transform reads from its parameters, and each
    stage's source after jcpp and includes, with its stage type.
  - `TransformDiskCacheTest` fails when a parameters class gains a field that the key does not cover.
  - Files are Deflate-compressed with a CRC32 check. A damaged or unreadable file is a miss and is deleted.
  - Writes run on one background thread: a temp file, then an atomic rename, with a plain replace where the file
    system refuses atomic moves (SMB, some Windows setups). Paths are built from hex names only.
  - Capped at 512 MB. The least recently used files go first, checked once per session.
  - **Self-check:** the first cache hit of each session is also transformed, and the two are compared. If they
    differ, the cache turns itself off for the session and empties itself, with a warning naming the program.
  - Skipped while a bridge mod has registrations (`BridgeHooks.version() != 0`), whose effect on the transform is
    not part of the key.
  - `/visus cache clear` (client command) empties it. Each pack load logs `[cache] Shader load: N programs from the
    disk cache, M transformed`.
  - Outside the game (no `FMLPaths`), the cache turns itself off with one warning and the transform runs as before.
- **Not adopted: the worker-pool transform.** glsl-transformer 2.0.0-pre13 is not thread-safe: the static
  `Root.activeBuildRoots` deque, per-instance `Matcher` state, the static `ASTParser.INSTANCE`, and static matchers
  and replacement lists in `CompatibilityTransformer` and `CommonTransformer`. Running transforms on several threads
  would need a fork of the library. With the disk cache, a warm load does not run the transform at all.
- **Deferred:** Tier 2 program binaries (`glGetProgramBinary`), extending warm-up to the composite, compute and
  terrain programs, and an apply-progress overlay. Each needs a GPU run to check.
- **Measured** (Linux host, JDK 17, no game run; synthetic composite programs, JIT warmed, 30 programs per size):
  - A 10 KB program: transform 6.7 ms, disk-cache read 0.09 ms, key 0.06 ms.
  - A 41 KB program: transform 11.3 ms, disk-cache read 0.45 ms, key 0.06 ms.
  - Estimate, not measured: a pack with 100 such programs spends 0.7–1.1 s in the transform on a cold load and
    under 0.1 s reading the cache on a warm one. jcpp and the GL compile and link are unchanged. The capsule's gate
    (warm apply ≥ 80 % faster on CU and Photon) needs T4 on a real pack.
  - T0: 151 tests in `visus` and 6 in `visus-api` pass on JDK 17, 21 and 25.
  - T2: `abiCheck` 252 entries, 0 missing.

## 0.8.0 (2026-12-09) "APIs": LOD and Distant Horizons
Completes the "APIs" capsule's LOD half. `visus-api` 0.3.0, `VisusApi.REVISION` 3, additions only: a mod compiled
against 0.1.0 or 0.2.0 runs unchanged. No transformed GLSL changed.
- **One owner per uniform or sampler name.** When two API contributors add the same name, the one registered first
  keeps it, and the other is skipped with one log line per pack load. Before, a contested uniform went to the first
  contributor (with a "Duplicate uniform" warning per program), and a contested sampler went to the last one, on a
  second texture unit. With Distant Horizons and NeoVoxy's DH stand-in both present, `dhFarPlane` came from DH and
  `dhDepthTex` from NeoVoxy. Without DH, each program logged duplicate warnings for Visus's own `dh*` defaults.
  `ContributorBridgeTest`.
- **Distant Horizons goes through the LOD API.** `DhLodAdapter` replaces `DhDefines` and is registered first. While DH
  is installed it adds `dhFarPlane`, `dhNearPlane`, `dhRenderDistance`, `dhProjection` (plus its inverse and previous
  value) and the `dhDepthTex*` samplers, with the names, types, frequencies and values of the Oculus registrations
  (`DhLodAdapterTest` checks the inverse and the per-program previous matrix against Oculus's code). Visus's built-in
  `dh*` defaults are added only for names no contributor claims. The defines are unchanged.
- **Shared sampler units.** Sampler names that a contributor gives the same supplier object share one texture unit,
  as Iris's own multi-name samplers do. NeoVoxy's `vxDepthTexTrans`/`dhDepthTex`/`dhDepthTex0` now take one unit
  instead of up to three.
- **New sink types (revision 3):** `vec2`, `vec4`, `mat3`, `ivec2`, `ivec3`, `ivec4` and `bool1`. They use the new
  `FloatArrayUniform`/`IntArrayUniform`, which upload only on change and do not allocate per frame.
  `ArrayUniformCacheTest`.
- **`PipelineView.depthTexture(0..2)`** and **`shadowDepthTexture(0..1)`** (0 until the pack has a shadow map), and
  **`FrameContext.gbufferModelView`/`gbufferProjection`**, written into the caller's array.
- `DHCompat.getProjection(Matrix4f)` uses the same math without allocating.
- **Checked and not changed:**
  - NeoVoxy's fixed `SAMPLER_BASE=6` binds units only inside its own LOD programs, within a GL scope that restores
    them. Reserving units through `SamplerUnits` would take them from every pack program, so NeoVoxy keeps it.
  - `GlScopeImpl` keeps its 3 `glGet` calls at open. `BindTracker` does not see raw binds, and the cull state is not
    reachable without an access transformer.
  - `DHCompat`'s method handles stay lazily set. Making them constants saves well under a microsecond per frame.
- **NeoVoxy:** 1.46.0-alpha needs no change and no rebuild. It uses revision-1 API only. With DH installed, its `dh*`
  stand-in uniforms are now skipped instead of overriding DH's depth samplers.
- **Measured** (Linux host, no game run):
  - T0: 149 tests in `visus` and 6 in `visus-api` pass.
  - T2: `abiCheck` 252 entries, 0 missing.
  - Not measured yet: T5 s8 (NeoVoxy LODs on 5 packs) and DH 2.x, both in game.

## 0.7.0 (2026-12-09) Audit: correctness fixes and dead code
About 1,250 lines removed, so this is a new minor under the version rule. The capsules after it move up one
(LOD/DH 0.8.0, Fast load 0.9.0, Frame cost 0.10.0, Mod shaders 0.11.0). No transformed GLSL changed.
- **Fixes** (each has a T0 test that fails without it, unless it needs a GL context):
  - `iris_ScreenSize` and other `Vector2Uniform`/`Vector4ArrayUniform` values went stale after the first upload. The
    supplier returns one object that it mutates, and the uniform cached that same object. Each uniform now keeps its
    own copy and a has-value flag, so the first upload of zero is not skipped either. `VectorUniformCacheTest`.
  - The perspective shadow matrix (`ShadowMatrices.createPerspectiveMatrix`, used when a pack
    sets `shadowFov`) wrote `1` in `m33`, so `w = -z + 1`. It is now `0`, as in `gluPerspective`. Iris kept a
    reference matrix for this in a private `main()` that nothing ran and whose check was inverted; it is now
    `ShadowMatricesTest`. Packs that set `shadowFov` render a corrected shadow projection: check in T5.
  - A shadow distance of 0 now culls everything as its F3 line says. The `CullEverythingFrustum` result was replaced
    by the advanced frustum on the next lines.
  - `BufferBuilder` restarts its primitive vertex counter at `begin`. A batch that ended mid-quad shifted the next
    batch's mid-block/tangent data by the leftover vertices.
  - `block.properties`: `IdMap` merged lines with a regex that dropped the character before `block.`
    (`"\\S\s*block\\."` to `"$1\nblock."`). `IdMapBlockSplitTest`.
  - `#include`d files that are not UTF-8 (Latin-1 packs) no longer fail to load: strict UTF-8, then ISO-8859-1.
    `TextFilesTest`.
  - The flywheel stand-in `ModelViewMat` uniform is closed with its `ExtendedShader` (it leaked one `Uniform` per
    program per reload).
  - The OIT path skips a draw whose program is missing instead of throwing.
  - `GLDebug` enables `GL_DEBUG_OUTPUT_SYNCHRONOUS` (except on AMD, as before) and frees the previous callback when
    it installs a new one or disables output. `DebugMessageLimiter` is thread-safe.
  - `glClearTexImage` is checked before the first `GlImage`: a driver without `ARB_clear_texture` gets a clear error.
  - The file dialog completes with "no file" instead of hanging when it fails. Failures to register the key bindings
    or the config screen are logged, not swallowed. `.ZIP` packs are recognised. The shader pack folder check
    resolves the folder name against the pack directory.
  - `Locale.ROOT` for every `String.format`/`toLowerCase` in Visus and Iris code: on Turkish or Arabic system locales
    these could change generated names, F3 text and flywheel function matching.
  - The LOD API's pipeline view lives on the pipeline. It was in a synchronized `WeakHashMap` whose value held its
    key, so views were freed only by `onPipelineDestroyed`, and each frame paid a lock and a lookup.
- **Removed** (none listed in `abi/abi-freeze.txt`; `abiCheck` 252 entries, 0 missing):
  - Unused classes: `OldFullyBufferedMultiBufferSource`, `SimpleRenderOrderManager`, `MixinBannerRenderer_Disabled`,
    `TextureExporter`, `OptionTests`, `ColorSpaceComputeConverter`.
  - The integration-test mixin and its unregistered config, and the vendored digraph `io/dot` and `io/tgf` exporters.
  - The `main()` harnesses in `ShadowMatrices` and `CommentDirectiveParser`, now JUnit tests (the latter's
    "duplicates" case searched the wrong directive type and is fixed).
  - Three copies of the `#version` regex and two of the semver regex are now `dev.visus.util.Patterns`.
    `ColorSpaceFragmentConverter.readResource` is now `dev.visus.util.Resources.readUtf8`, which names a missing
    resource.
  - Kept, despite the plan: the Indium compat (Sinytra Connector can load Indium on Forge), the `collections4`
    relocation (the jar ships `oculus/org/apache/commons/collections4`), `src/disabledTest` (its stareval corpus is the
    reference for the Frame cost evaluator test) and `colorSpace.csh` (the fragment converter reads it).
- **Measured** (Linux, RTX 2080 Ti host, no game run):
  - T0: 139 tests pass on JDK 17, 21 and 25 (`tools/jdk-matrix.sh`; 25 with ZGC and compact object headers).
  - T2: `abiCheck` 252 entries, 0 missing. `mixinTargetCheck` 0 missing against Embeddium 0.3.31 and Emberbium.
  - Not measured yet: T1 (should be identical), T5 s1/s3/s9 and a `shadowFov` pack, T4.

## 0.6.1 (2026-12-09) Emberbium
Support for Emberbium 0.3.32-beta.127, an Embeddium fork that keeps the mod id `embeddium`. Visus crashed at startup
with it: `MixinRenderRegionArenas` targets a constructor that Emberbium changed (`defaultRequire: 1`).
- **Detection by shape, not name.** `SodiumShape` reads the class bytes through the mixin bytecode provider:
  - a 3-argument `RenderRegion$DeviceResources(CommandList, StagingBuffer, ChunkVertexType)` means the region vertex
    type is passed in, so the new `MixinRenderRegionManagerVertexType` routes XHFP through
    `new RenderRegionManager(CommandList, ChunkVertexType)` instead of `MixinRenderRegionArenas`;
  - `SodiumWorldRenderer.SECTION_DISTANCE_BANDS` means banded chunk draws. They stay on under packs by default; the
    new `compat.sodiumDistanceBands` key in `visus.properties` turns them off.
  - The log names the fork: `[compat] Sodium fork: <name> <version> (...)`.
- `MixinGlProgram`'s helpers are renamed `iris$bindUniformIfPresent`/`iris$bindUniformBlockIfPresent`. Emberbium has
  its own `bindUniformIfPresent`, which the mixin overwrote.
- Checked and left as is: Emberbium's uniform-upload skip shares a mixin option with the 0.3.31 location cache, and
  Visus never relinks a `ShaderInstance` in place, so the option stays on. Hidden-block skip only drops faces that are
  already culled. PBR sprites still animate: the hook runs on each activation and the counter decays in step.
- **Tooling** (no jar change): `gradlew mixinTargetCheck` (part of `check`) resolves every target, selector, shadow
  and `@At` in the Sodium compat mixins against each Embeddium-family jar (`referencemods/sodium-forks/`,
  `-PsodiumJars=`), with the shape gates from `tools/abi/mixin-gates.txt`. It reports the Emberbium crash on the old
  tree. T0 runs on any JDK with `-PtestJdk=17|21|25`; `tools/jdk-matrix.sh|.ps1` runs all three. `tools/linux-build.sh`
  builds from a local mirror when the checkout path has a `:` (SMB mounts). clientbench and T5 run on Linux
  (`platform_impl.py`: psutil, xdotool, wmctrl, Prism Flatpak).
- **Measured:**
  - T0: 120 tests pass on JDK 17, 21 and 25.
  - T2: `mixinTargetCheck`: Embeddium 0.3.31 38 checked, 2 gated, 0 missing; Emberbium 39 checked, 1 gated, 0 missing.
  - Not measured yet: T1 and T5 s1/s3/s9 with Emberbium (needs Prism and the TestClient instance on this machine).

## 0.6.0 (2026-12-06) "APIs": the bridge
The bridge half of the "APIs" capsule (architecture §4.8): extension points for mods that cooperate with shader packs
instead of drawing with them, such as the Atmosphera family. `visus-api` 0.2.0 (MIT), `VisusApi.REVISION` 2,
`VisusApi.bridge()`. Each registration picks a policy: `DEFER` (recorded only), `ASSIST` (fills gaps) or
`OVERRIDE` (takes precedence). A registration made after a pack has loaded reloads it at the next frame boundary.
- **Pack option overrides.** A mod can set a pack option. ASSIST applies only where the player has not set the option.
  OVERRIDE wins and shows the option locked, with a "Set by <mod>" tooltip. Mod values build the pack but are never
  written to the pack's option file.
- **Material id assist.** A mod can map its blocks like a vanilla block, for example modded leaves like
  `minecraft:oak_leaves`, so they get the pack's own `mc_Entity` id and waving. ASSIST fills only states the pack
  leaves unmapped; OVERRIDE replaces them. Namespaced block ids only: tags are not bound at the title screen.
- **Vertex snippets.** Mod GLSL runs at the end of `_vert_init()` in Sodium terrain vertex programs, in the main and
  the shadow pass. It is gated by the mesh bits (material byte bits 3–7). ASSIST skips packs whose vertex source
  contains the snippet's marker identifier. A snippet is part of the transform cache key.
- **Frame uniform buffers.** A mod reserves a uniform buffer binding, counting down from
  `GL_MAX_UNIFORM_BUFFER_BINDINGS - 1`. The block is declared in the programs that get that mod's snippets and bound
  after link.
- **Light mask, always on.** Terrain programs read `a_LightCoord & 0xFF`, so a mod's hue bits in the high byte of
  each light axis no longer reach the pack's lightmap lookups. The high bytes are exposed as `atmos_LightHue`.
  - This applies to compat and core packs, and to the built-in default terrain shader.
  - Vanilla light values are below 256, so pack output is unchanged; it is listed in `golden/CHANGES.md`.
- Without any API user, the only change in transformed GLSL is the light mask.
- **Tests:** 4 new T0 classes (`BridgeRegistryTest`, `OptionOverridesTest`, `MaterialAssistTest`, `SnippetGlslTest`) and
  2 new `visus-api` checks: 112 tests in `visus`, 5 in `visus-api`.
- **Measured** (cloud container without a GPU):
  - T0 and T2: `gradlew build` passes on JDK 17, with `abiCheck` (252 entries, 0 missing) and `checkApiBoundary`.
  - The real Sodium transform, run outside the game on compat (`#version 120`) and core (`#version 330`) sample
    shaders, with and without a snippet and a uniform block: all 8 outputs compile with `glslangValidator`.
  - Not measured yet:
    - T1: only `*_sodium*` should differ.
    - T3: terrain lighting unchanged on all 5 packs.
    - T5: s1/s5/s9 and s8 NeoVoxy.
    - A test against an AtmospheraLib build that uses the bridge.

## 0.5.0 (2026-11-21)
A lifecycle, memory and JDK audit (Forge 1.20.1; Java 17, 21 and 25). This change adds about 900 lines, so it is a new
minor under the version rule. The API hooks already in the tree (`docs/CHANGES-FROM-OCULUS.md`, "0.5.0 (in progress)")
ship in this jar too and stay no-ops without an API user. No transformed GLSL changed, so T1 should stay identical.
- **No more GL and VRAM leak on every pipeline rebuild (V-19).**
  - `IrisRenderingPipeline.destroy()` never freed the begin pass, the setup and shadow computes, or the colour-space
    converter. The converter alone is a program, a framebuffer and a screen-size RGBA8 texture: about 15 MB at 1440p
    and 33 MB at 4K, lost on every reload, K toggle, dimension change and (V-20) world join.
  - Shadow targets created lazily for a pack without a shadow pass are freed too.
  - A pack that fails to build no longer leaks what the constructor had created before the failure (render targets,
    textures, buffers, programs). That happened again on every dimension change and reload with a broken pack.
  - `GlResource.destroy()` is idempotent, so a second release can never delete a recycled GL name. Shaders are closed
    once: a second close would free each uniform's native buffer twice.
  - After each pipeline destroy the log reads `[leak] live GL resources after pipeline destroy: n`. It must stay flat
    across rebuilds (T5 soak).
- **Joining a world reuses the pipeline built at the title screen (V-20).** The dimension check compared a freshly
  allocated id by reference, so it was always "changed": every world join destroyed the warm pipeline and built it
  again (1.2–2.4 s with the 5 test packs). The pipeline is now kept when the dimension is the same, and
  `frameCounter`/`frameTimeCounter` restart as they did on a rebuild. A pack that failed to build is retried with
  R, not on every join. `Iris.getCurrentDimension()` no longer allocates per call.
- **`worldTime` ticks in the Nether and the End (V-21).** Iris's own fix for Complementary's ender beams never ran
  (a reference comparison), so both dimensions reported their fixed time. This is a visible change for packs that
  animate with `worldTime` there.
- **Clean exit with parallel compile contexts (V-22).** The hidden GL contexts stayed current on their worker threads
  while Minecraft called `glfwTerminate`, which GLFW leaves undefined. They are released at `Window.close()`
  (`[compile] n of n shader compiler contexts released`).
- **Smaller leaks:**
  - Embeddium's cloud renderer now frees Visus's cloud vertex buffer when it is destroyed (resource reloads).
  - The shader-pack screen drops its queued tooltips when it closes.
  - The file-dialog thread is a daemon.
  - The resource streams opened in four classes are closed.
  - The vec2i and vec4i uniforms keep a copy of the value instead of the supplier's object.
- **Transform cache bounded by size (M5).** It held up to 400 programs' full sources and outputs for the whole session.
  It is now also capped at 32 Mi characters, is cleared when shaders are turned off, and does one lookup per hit
  instead of two.
- **Fewer per-frame allocations** (toward the roadmap's 0 B/frame target; the bigger items stay in the "Frame cost"
  capsule):
  - real-time uniforms: `LocalDateTime` refreshed once a second, not once a frame
  - GL debug-group labels built once
  - Flywheel binds reuse their normal-matrix scratch
  - one comparator for the shadow entity sort
  - no `Optional` or capturing lambda in the framebuffer-bind and particle hooks
- **Dedicated servers:**
  - Both mod constructors stop after the network display test when not on the client. The Visus one logs that the mod
    can be removed from the server.
  - The ScalableLux warning for the Flywheel backend is now checked on the client. It used to come from the server's
    login event and the server's mod list.
  - `gradlew runServer` has the mod's source sets, as `runClient` does.
- **Flywheel:** the backend reports itself unsupported, and Flywheel falls back, if a Flywheel build renames the
  `MeshPool` fields it reads. Before, it threw out of a constructor.
- **Build:** `options.release = 17` for every Java compile, so a JDK 21 or 25 host cannot link APIs that Java 17 lacks.
- **Tests:** 5 new T0 classes (`GlResourceTest`, `DimensionIdsTest`, `WeightedLruCacheTest`, `SecondGateTest`,
  `ColorSpaceConverterTest`), 92 tests in total. `GlResourceTest` fails against the old `destroy()`.
- **Measured** (this session, cloud container without a GPU):
  - T0: 92/92 pass on JDK 17 (Gradle build) and through the JUnit console on JDK 17, 21 and 25 with ZGC. JDK 25 also
    ran with `UseCompactObjectHeaders`, `--enable-native-access=ALL-UNNAMED` and
    `--sun-misc-unsafe-memory-access=allow`.
  - T2: `abiCheck` checked 252 entries, 0 missing.
  - `runServer` (Forge 47.1.105 userdev): every Visus mixin config initialises on a dedicated server. The run then
    stops at the EULA before mods are constructed.
  - Not measured yet: T1 dumps, the T3 Nether/End scene, the T5 soak and NeoVoxy s8, T4 and `jfr_alloc.py`. These
    need the RX 7900 XTX rig.

## 0.4.2 (2026-11-17)
- **Jar metadata: the Oculus alias description is accurate.**
  - The `oculus` entry in `mods.toml` no longer says "Not a separate mod" without context. It now states that the alias is this same Visus jar, which reports itself as Oculus, and that Oculus must not be installed alongside Visus.
  - No code change.

## 0.4.1 (2026-11-09)
- **Mod rendering keeps its blend state after a Flywheel compile (V-06b).**
  - When Flywheel compiled a program under a shader pack, the Flywheel backend (from irisflw) applied the pack program, which took its blend lock, and never released it.
  - Until some later pack draw released it, every `GlStateManager` blend call was dropped. That included the blend calls of mods drawing from Forge `RenderLevelStageEvent` handlers.
  - The post-link setup now clears the program.
  - A guard at every Forge render-stage dispatch releases any blend or depth/colour-mask lock that is still held. A lock can't legitimately be held between draws. The guard logs the first leak of each kind (`[V-06b] ...`).
  - The roadmap's planned reproduction, the Atmospherics horizon fade with its workaround removed, turned out to exercise V-14 (the bind cache, fixed in 0.2.0) instead: that fade is skipped under shader packs.
- **T5 harness:**
  - New plans: s3 (Vanillin/Flywheel), s4 (the GeckoLib mob set), s6 (particles) and s8 (LODs under all five packs, for 0.5.0).
  - New `--jvm-arg` option.
  - The report now counts leaked locks and particle phases.
- **Tests:** 5 new T0 tests (`StateLockGuardTest`), 55 in total. The two that check the release fail with it removed.
- **Measured** (clientbench, RatPack 2.9 TestClient, RX 7900 XTX):
  - **T1:** identical to Oculus 1.8.0 on all 5 packs: Photon 451, CU 425, Glimmer 458, MakeUp 375, Solas 427 files. The only extra files are the allowed Flywheel programs.
  - **T5:** s3, s4, s6, s5, s9 and s1 on Photon, against Oculus 1.8.0 + irisflw + RatOpt with the same plan:
    - PASS: no new ERROR kinds, 0 GL debug messages, no "Already in a group", no leaked lock logged.
    - The GeckoLib mobs and armor stands cast the same shadows in both.
    - The s3 framing missed the Flywheel block entities, so their shadows are still unchecked by eye.
  - **Pipeline builds, same runs:**
    - First load: 66 programs in 1.2 s (Oculus + RatOpt 1.5 s).
    - Warm reloads: 0.61–0.67 s (0.60–0.70 s).
    - CU switch: 2.2 s (2.3 s).
    - Terrain: the same throughout.
    - This settles 0.4.0's open question: warm reloads are not slower.
  - **T4, Complementary Unbound.** The first batch (Oculus first in each pair) looked 10 % slower, but both sides decayed over the hour and two Visus runs had 15–24 % external CPU. The rerun put Visus first:
    - Base within noise: fps −3.8 %, p99 +2.6 %.
    - Overview pooled: −11 %, all from the first two Visus runs (94–95 fps). The third pair is at parity (116.0 against 116.4 fps).
    - 0.4.0 → 0.4.1 back to back: within noise (fps −1.5 % / −2.3 %).
    - Not a demonstrated regression. The early-batch overview dip is open: it was seen only in Visus runs, and external load does not explain it.
  - **Shadow-pass entity CPU on MakeUp** (gate from 0.3 "Absorb": at least 20 % lower):
    - 3.34 against 3.58 ms per frame (−6.8 %), 3+3 runs, inclusive render-thread samples under `ShadowRenderer.renderEntities`. **Gate not met.**
    - The CoO shadow skips stay: they do what CoO's own options did, at no cost.
    - The earlier 0.39–0.54 ms baseline used a narrower sample definition, so the two sets of numbers are not comparable.

## 0.4.0 (2026-11-07) "Absorb", part 2: compile service
- **Shader pack loading is parallel, built in** (architecture §4.4, §5 L2). RatOptimization's `oculus_shaders`
  module is now Visus's compile service (`dev.visus.compile`, MIT code by SolarBiscuit, see `NOTICE`):
  - Before the pipeline builds its ~66 programs one by one, all of their links are warmed up at once, either on the
    driver's own compiler threads (`compile.parallelLink`) or on hidden shared GL contexts
    (`compile.parallelContexts`, 4 by default). The real build then finds them in the driver's cache.
  - Each path checks itself per GPU driver and switches off where it does not help. The verdicts are kept in
    `config/visus-driver.properties`, seeded from RatOptimization's driver file.
  - Build summary lines (`[compile] Visus pipeline: ...`, `[compile] Visus terrain: ...`) and an optional per-link
    log (`compile.linkLog`).
  - Settings are in `visus.properties` (`compile.*`), copied once from `ratoptimization.toml`.
- **Transform cache works.** Every transformed shader was cached under a key that included a field the transform sets
  only afterwards, so lookups never hit and identical programs were transformed again (RatOpt's `transform_cache`
  fix, now in Visus's source). The key also carries the two global settings the transform reads.
- **The `oculus` alias is now 1.8.100.** RatOptimization's `oculus_shaders` switches itself off ("Oculus 1.8.100 is not
  the checked 1.8.0"), since Visus does its job.
- Version: this change adds about 1,400 lines, so it is 0.4.0 under the version rule. The roadmap's release numbers
  shift by one from here.
- **Measured** (clientbench, RatPack 2.9 TestClient, Photon, RX 7900 XTX; RatOpt numbers from earlier runs on the same
  machine):
  - Pipeline: 66 programs in 1.3 s at load, 0.9–1.1 s on reloads (RatOpt: 1.3 s). Link wait 0.0–0.5 ms average.
  - Terrain: 5 programs in 116 ms, link wait 3.6 ms average, then 7–12 ms on reloads (RatOpt: 101 ms, 2.7 ms).
    The roadmap's ≤ 20 ms terrain link-wait target is met without a terrain warm-up.
  - T1: identical to 0.3.0 (Flywheel programs compare equal; irisflw names them by compile order).
  - T5 scenarios 1, 5 and 9 against Oculus 1.8.0 + RatOpt: PASS, no new ERROR kinds, 0 GL debug messages.
  - Same run, every pipeline build, against the Oculus + RatOpt reference run: first load 1.3 s on both; first load
    of Complementary Unbound 2.4 s (RatOpt 2.3 s); option apply 1.1 s on both; terrain the same throughout. Warm
    reloads after a K toggle took 0.59–0.63 s (RatOpt 0.36–0.57 s). One run per side with a different number of
    rebuilds, so not a measured regression; recheck with repeated runs.
- **Not in this release** (from the compile-service scope): warming up the 5 terrain programs and a progress screen
  during apply.

## 0.3.0 (2026-11-06) "Absorb", part 1: Flywheel
- **Oculus Flywheel Compat is built in** (architecture §4.6). Its code (irisflw 2.0.5, MIT, by Red Face) is now part of
  Visus as `dev.visus.flywheel`, with the MIT notice kept (`META-INF/visus/irisflw-LICENSE`, `NOTICE`).
  - Flywheel instances (Vanillin's block entities and entities in RatPack, Create 6 contraptions elsewhere) draw
    through the shader pack's programs, in the main and the shadow pass, as with irisflw.
  - Loaded only when Flywheel is installed. The backend is `visus:iris_instancing`.
  - irisflw itself is now declared incompatible (two copies would register two backends): remove
    `oculus-flywheel-compat` when updating.
- **No more GL error on every pipeline rebuild (V-18).** irisflw deleted its programs on top of the Iris pipeline,
  which had already deleted them, raising GL error 0x3F6 on every dimension change and pack toggle. The pipeline now
  deletes them, once.
- **No leaked program objects.** irisflw created an empty GL program for every Flywheel program it compiled under a
  shader pack and never used or deleted it.
- **V-08 status:** Flywheel 1.0.x already remembers uniform locations, including missing ones, so the `_flw_` uniform
  spam does not happen with it. Choosing the `flw_light` call from the shader's own declaration is still open:
  Flywheel 1.0.4 only has the 3-argument form, and no build with the other forms is available to test against.
- The `oculus` alias stays 1.8.0 until the compile service absorbs RatOpt's `oculus_shaders`.
- **Measured** (clientbench, RatPack 2.9 TestClient with irisflw removed, Photon):
  - T1: all 460 transformed files, Flywheel programs included, identical to Visus 0.2.1 with irisflw 2.0.3.
  - T5 scenarios 1, 5 and 9 against Oculus 1.8.0 + irisflw: PASS, no new or missing ERROR kinds. 0 GL debug messages
    over 15 pipeline rebuilds (irisflw runs: 0x3F6 on each).
  - Not yet checked by eye: Flywheel instances in the shadow map (needs a Vanillin or Create scene in T3).

## 0.2.5 (2026-11-06)
- **Add-on guard** (architecture §4.3).
  - Visus declares GeckoLibOculusCompat (`geckoanimfix`) and Oculus Particle Fix as incompatible
    (`versionRange = "(,0)"`, the RatPack convention). With either installed, Forge stops at load with "Mod visus only
    supports oculusparticlefix below 0" instead of starting. Both jobs are built in (0.2.3, 0.2.2).
  - Before, Oculus Particle Fix's mixin failed to apply to Oculus 1.8 and left the game in a broken mod state, and
    GeckoLib 4.8.4 already refuses to load with GeckoLibOculusCompat.
  - Tried first and dropped: emptying the add-ons' mixin configs at load time (the ModernFix technique). Visus's
    config plugin runs before Forge registers some mods' mixin configs, and those configs never pass through
    `Mixins.getConfigs()` where the plugin could reach them; Oculus Particle Fix's was one of them.
  - irisflw is not declared: it stays active until the native Flywheel backend replaces it.
- **Upstream Oculus #789** (MoePus): built against Embeddium 0.3.31, and `CuboidMixin` implements
  `embeddium$getSimpleCuboid`, which Xenon 0.3.31's `ModelCuboidAccessor` declares. Today only Xenon's fast-render
  entity mixins call it, and Visus turns those off, so nothing changes on screen.
- **Measured:** launching with Oculus Particle Fix installed stops at load with the message above (T5 harness run).

## 0.2.4 (2026-11-06)
- **Collections of Optimizations' `[oculus]` options are built in** (architecture §4.4).
  - In the shadow pass Visus skips sign text, entity name tags and banner pattern layers (the base cloth still casts
    its shadow), and items report no enchantment glint. None of these are visible in shadows; each costs draw calls.
  - While no shader pack is in use, entities draw through vanilla's buffer source instead of Oculus's batched one,
    which only rebuilds a translucency graph per frame for no visible difference. A skipped begin is counted, so it
    always pairs with its own end even when a pack is toggled in between.
  - The switches are in the new `config/visus.properties` (`shadow.skipSignText`, `shadow.skipGlint`,
    `shadow.skipNameTags`, `shadow.skipBannerPatterns`, `batching.skipWithoutShaders`), all on by default. When the
    file is first created, the user's values are copied once from `collections_of_optimizations-common.toml`.
  - CoO's own `[oculus]` mixins still work alongside; they do the same thing.
- **ABI census records injection points.** `tools/abi/AbiCensus.java` now also records members named in
  `@At(target = ...)`. Re-running it on RatPack 2.9 added 5 entries that RatOptimization and NeoVoxy depend on (for
  example `CompositeRenderer#renderAll`, used by RatOpt's frame timing, and `SodiumTerrainPipeline#patchShaders`).
  Nothing was removed. `abiCheck`: 252 entries, 0 missing.
- **Measured** (T5 scenarios 1, 5 and 9 against Oculus 1.8.0 with the same plan, Photon; the scene now also has a
  sign, a patterned banner, a visible name tag, an enchanted sword and modded particles): PASS, no new ERROR kinds.
  `visus.properties` was created from the pack's CoO values. Quark's magnet particles (a custom
  `PARTICLE_SHEET_ADDITIVE_TRANSLUCENT` type) were classified once, into the translucent phase. The 0.2.3 run of the
  same plan also passed, with the GeckoLib fix applied next to AllTheLeaks' own `GeoModel` mixin.
- **Tests:** 3 new T0 tests (`VisusConfigTest`: defaults, one-time migration, bad values).

## 0.2.3 (2026-11-06)
- **GeckoLib animations in both passes (V-09).**
  - GeckoLib 4 skips posing a model's bones when the same instance renders again at the same frame time. With a
    shader pack every entity renders twice per frame, shadow pass first, so the main-pass render of a GeckoLib mob or
    armor piece returned early and skipped `tickAnimation` and `setCustomAnimations`.
  - Visus forgets GeckoLib's "last rendered instance" whenever rendering switches between the shadow and the main
    pass. Animation time still advances once per frame; both passes pose the bones.
  - An injection at the head of `GeoModel.handleAnimations`, applied only to GeckoLib 4.x, with no GeckoLib
    dependency. GeckoLibOculusCompat replaced the whole method with a copy from an older GeckoLib, which dropped
    4.8's partial-tick timing for entities; GeckoLib's own timing is kept here.
- The first time a modded particle render type draws, its phase is logged once (V-10).
- **Tests:** 4 new T0 tests (`RenderPassTrackerTest`), replaying GeckoLib 4.8.4's early return: a lone mob is posed
  only in the shadow pass without the fix and in both with it.

## 0.2.2 (2026-11-06)
- **Modded particles draw once (V-10).**
  - With a pack's default `particles.ordering = mixed`, Oculus drew every modded particle type, and vanilla's
    `TERRAIN_SHEET`, in both of its particle phases: once with the opaque program before translucent terrain, then
    again after it. That doubled the cost and blended translucent particles twice.
  - Each type now draws in exactly one phase. Known opaque sheets draw in the opaque phase; everything else draws
    after translucent terrain, where vanilla draws all particles.
  - The first time a modded type draws, Visus reads the blending and depth-write state its `begin()` set (once per
    type). A type that draws without blending and writes depth moves to the opaque phase.
  - The order is Forge's: `ParticleEngine.particles` is a `TreeMap` sorted by Forge's particle comparator, and the
    phase filters keep it. oculusparticlefix only re-sorted that already sorted map, and it cannot apply to Oculus 1.8 (it
    targets the old `net.coderbot` package).
  - The two filtered views are made once, not every frame.
- **Tests:** 5 new T0 tests (`ParticlePhasesTest`), including the Oculus filters drawing a modded type twice.

## 0.2.1 (2026-11-06)
- **No GL errors on the first Flywheel draw (V-17).**
  - Each new irisflw instancing program drew its first frame with no program bound, so all of its uniform uploads failed.
    With debug options on this logged a burst of GL error 0x4AE (`GL_INVALID_OPERATION`) when Flywheel objects first rendered.
    It was harmless after that one draw.
  - Cause: `ExtendedShader.apply()` skipped `glUseProgram` when it was the last shader applied. Flywheel unbinds
    (`glUseProgram(0)`) after compiling a program without calling `clear()`, so that cache went stale. The code is
    unchanged from Oculus 1.8.0, so Oculus has the same bug; Oculus only printed it to stderr.
  - `apply()` now always binds its program. `clear()` already reset the cache after every normal draw, so the skip
    saved almost nothing.
- **Measured** (clientbench, RatPack 2.9 TestClient, Photon 1.3b RatPatch, debug options on):
  - 0.2.0: 7 copies of 0x4AE per session. A diagnostic build showed `skippedBind=true`, current program 0, upload
    error 0x502, on all 3 irisflw programs.
  - 0.2.1: 0 GL debug messages in the whole session (the Flywheel test rig placed and rendered). T1 against Oculus
    1.8.0: PASS (the only extra files are the allowed irisflw dumps).
  - Frame rate in that single debug-mode run: base 128.1 FPS (p99 15.05 ms), overview 148.2 FPS (p99 13.34 ms). The
    two 0.2.0 debug runs of the same jar gave 126.0–140.4 and 151.6–152.7 FPS, so this is within single-run noise;
    no T4 was run. The 0.3.0 T4 rechecks overview p99.

- **0.2.0 acceptance, measured on this build** (no code change):
  - T5 scenarios 1, 5 and 9 with the new `tools/t5/t5.py` harness: PASS against Oculus 1.8.0 with the same plan
    (no new ERROR kinds). Reload order matches Oculus at every step. No "Already in a group". The stencil main
    target (`GL_DEPTH32F_STENCIL8`, from Voidscape) and 4 dimension changes run without depth-format errors.
  - 30-minute nesting soak: PASS (60 outfit and camera phases, no GL messages).
  - T4, Complementary Unbound r5.9.3 (3 Visus runs alternating with Oculus, plus one extra Oculus run): base
    146.1 → 144.9 FPS (−0.8 %), overview 112.3 → 114.5 FPS (+2.0 %). Within noise.
  - Found V-18: irisflw deletes its programs twice on each pipeline destroy (GL error 0x3F6). The same happens with
    Oculus. Fixed by the 0.3.0 Flywheel backend.

## 0.2.0 (2026-11-06) "Stability"
Crash and corruption fixes. No pack-visible change except `centerDepth.fsh`'s NaN guard. Bug IDs refer to
`docs/VISUS-ARCHITECTURE.md` §7.
- **No more "Already in a group" crash (V-01).**
  - Entity render groups now nest. An entity rendered from inside another entity's renderer (Curios, armor layers, Mekasuit) joins the outer group instead of throwing.
  - An unmatched group end is ignored.
  - Any group left open by a renderer that threw is closed at the start of the next frame, with one log line.
- **NaN-safe smoothing (V-02).**
  - `SmoothedFloat` (exposure and other smoothed uniforms) and `centerDepth.fsh` (`centerDepthSmooth`) can no longer latch NaN or Inf, which caused a black or blown-out screen.
  - Covers a half-life of 0, a frame with no time step, and a NaN sample.
  - For finite input the values are bit-identical to Oculus.
- **No NaN tangents on modded models (V-03).**
  - Degenerate, collinear or single-texel UVs used to produce a zero tangent, which packs normalised to NaN (TAA and bloom smears).
  - They now get a unit tangent perpendicular to the normal.
  - Every other tangent is unchanged.
- **Shadow culling with an infinite far plane (V-04).** A plane with no normal is skipped instead of being used for back-plane and edge-plane tests. Finite projections cull exactly as before.
- **No "pipeline is null" crash (V-05).**
  - Sky, cloud and weather hooks that run outside `renderLevel` use a stateless no-op pipeline.
  - So does the rest of a frame in which the pipeline was destroyed.
  - `Iris.reload()` called during a level render now runs at the end of the frame (NeoVoxy #30).
- **Matching depth formats (V-06).**
  - `depthtex1`/`depthtex2` are allocated in the driver's real sized depth format, read back from the depth and stencil bits.
  - So copying the depth buffer can no longer fail with "depth formats do not match", for example with stencil mods.
- **Bind caches no longer skip binds (V-14).**
  - The framebuffer and program bind caches no longer cancel binds they think are redundant.
  - The program cache went stale when Xenon/Embeddium bound programs through raw GL.
  - Binds are now only recorded, in `dev.visus.gl.BindTracker`.
- **Quieter GL debug output (L8).**
  - The first 5 copies of each message are printed in full.
  - Repeats are counted and summarised once a minute.
- **Pack failure toast (L8).** When a pack fails to load, a toast appears as well as the chat line, and rendering falls back to vanilla as before.
- **Shader dumps (V-16).** Debug dumps now write the Oculus Flywheel Compat programs. Their names contained `/`, so writing failed. One failed file also no longer stops the rest.
- **Upstream Oculus fixes:**
  - #760: memory corruption in `GlyphExtVertexSerializer`.
  - #763: Mekanism flamethrower crash.
- **GL errors in the game log (L8, V-17).**
  - The first copies of each GL debug message now also go to `latest.log`, with a stack trace on the first.
  - Oculus wrote them only to stderr, which launchers often do not save.
  - Doing this found V-17: a burst of 7 copies of GL error 0x4AE at world join. Fixed in 0.2.1.
- **Tests.** 36 JUnit T0 tests (`gradlew test`), each tied to a bug ID. Most compare against the Oculus arithmetic.
- **Measured** (clientbench, RatPack 2.9 TestClient, RX 7900 XTX, Java 25):
  - **T1, all 5 packs: PASS.** Transformed GLSL is identical to Oculus 1.8.0 on every program:
    - Complementary Unbound r5.9.3: 425 files.
    - Photon 1.3b RatPatch: 451 files.
    - Glimmer 1.5.2: 458 files.
    - MakeUp-UltraFast 9.5e: 375 files.
    - Solas 3.7 RatPatch: 427 files.
    - The only additions are the 9–18 irisflw program files that V-16 now writes (`golden/CHANGES.md`).
  - **Log errors.** The same ERROR set as Oculus on all 5 packs, ignoring Xaero's online version check.
  - **Absent from all logs:** "Already in a group", "pipeline is null", leftover render groups, and deferred reloads.
  - **T4, Photon, 3 alternating runs per side, with a 3-minute GPU cooldown after each run** (2560x1421: the window came up 19 px short, the same in every run):
    - Base scene: 138.6 ± 4.9 → 136.0 ± 13.7 FPS (−1.9 %).
    - Overview scene: 155.4 ± 3.8 → 152.4 ± 5.5 FPS (−1.9 %).
    - Both are within the ±5–6 % noise. Overview p99 is 11.14 → 12.24 ms (+9.9 %), but one outlier run causes it (13.55 ms); without that run the change is about +4 %. Recheck in the 0.3.0 T4.
    - Single debug-mode dump runs had shown −17 % on Photon. These runs did not reproduce that: those dump runs ran back to back with no cooldown, in a different session from their references.
- **Moved:**
  - V-01's FIFO draw order goes to 0.6 (it changes draw order, so it needs T3).
  - V-06b's blend/depth override work goes to 0.3.
  - Upstream #806 (`IS_OCULUS`) goes to 0.8.
  - Upstream #789 goes to 0.3.

## 0.1.1 (2026-11-06)
- **Licence: AGPL-3.0-only.**
  - The Visus jar is now licensed under the GNU AGPL v3.0, because the bundled glsl-transformer library is AGPL.
  - Files from Oculus and Iris stay available under LGPL-3.0-only.
  - `NOTICE` adds an attribution term under section 7(b): forks must keep "Based on Visus by SolarBiscuit".
  - The jar now carries `LICENSE` (AGPL), `COPYING.LESSER` (LGPL), `COPYING.GPL-3.0` and `NOTICE` in `META-INF/visus/`.
  - `mods.toml` now says `license="AGPL-3.0-only"`.
  - See `docs/spikes/licences.md`.
- **No code or rendering changes.**
- **Checked:** Oculus Flywheel Compat (irisflw) 2.0.3 loads and draws Flywheel instances under Visus exactly as under
  Oculus. Keep it installed until 0.3.0, which builds its work into Visus.

## 0.1.0 (2026-11-06) "Baseline"
- **Fork of Oculus 1.8.0.** Imported from Asek3/Oculus `1.20.1-new` @ `5751a2f6b`, with the upstream git history.
  The commit was verified against the released jar: the same 1,645 files, and bytecode differs only by javac version.
- **Drop-in identity.**
  - The jar provides two mods: the alias `oculus` 1.8.0 (`provides=["iris"]`) and `visus` 0.1.0.
  - Mods that check for Oculus, or depend on `oculus [1.8.0,)` / `[1.7.0,)`, keep working.
  - The alias entry comes first: mods such as ImmediatelyFast and RatOptimization read the jar's version, which FML
    takes from the first entry. A test run with the alias second showed them reporting "Oculus 0.1.0".
  - The alias stays exactly 1.8.0 until 0.3.0, so RatOptimization's `oculus_shaders` (4 parallel compile contexts
    on the RX 7900 XTX) keeps working. A test run with the alias at 1.8.100 showed RatOpt switching it off.
- **ABI census and check.**
  - `tools/abi/AbiCensus.java` scanned the 497 RatPack 2.9 TestClient jars. Oculus and irisflw were excluded.
  - Result: 268 references into Oculus internals from 26 mods, written to `abi/abi-freeze.txt`.
  - `gradlew abiCheck` fails the build if any of those references disappears.
  - Self-test against Oculus 1.8.0: 247 checked, 0 missing, 1 unverifiable (an inherited vanilla method name).
- **Build guard.** `gradlew checkForbiddenResources` fails if the jar contains the Sodium terrain shader file that
  disables AtmospheraLib.
- **Rebrand.** Mod-list name, logo, F3 lines and logs now say "Visus". Config file, `shaderpacks/` layout and option
  files are unchanged.
- **No rendering changes.** Shader output, uniforms and pipeline behaviour are identical to Oculus 1.8.0.
- **Measured** (clientbench, RatPack 2.9 TestClient, 499 jars, 2560x1440, RX 7900 XTX, Java 25. Single dump runs with
  debug options on, so these are parity checks, not benchmarks):
  - Photon 1.3b RatPatch, Oculus 1.8.0 → Visus 0.1.0:
    - Base scene: 151.2 → 151.4 FPS, p99 12.44 → 12.24 ms.
    - Overview scene: 171.9 → 172.7 FPS, p99 9.81 → 9.66 ms.
  - T1 golden transform, PASS on both packs tested:
    - Photon: 451 dumped files, identical.
    - Complementary Unbound r5.9.3: 225 distinct programs and the id maps, identical.
  - RatOpt `oculus_shaders` starts its 4 compiler contexts under Visus. ImmediatelyFast reports "Iris/Oculus 1.8.0".
  - The set of ERROR log lines is the same as with Oculus. All are pre-existing pack errors.
- **Not adopted / open:** see `docs/spikes/`. One finding needs a decision before public release: glsl-transformer is
  AGPL-3.0 (`docs/spikes/licences.md`).
