# Visus for shader pack authors

Visus runs shader packs written for OptiFine and for Iris 1.7 and older on Minecraft 1.20.1 with Forge. A pack that works on
Oculus 1.8.0 works here without changes. These pages say how to write one, what it can use, and how to find out why something does
not work.

## Start here

| You... | Go to |
|---|---|
| have never written a shader | [Your first shader pack](first-pack.md): from an empty folder to a small working pack, step by step |
| know the basics and want to add something | [Recipes](recipes.md): shadows, a second buffer, day and night, compute shaders and more, ready to copy |
| want a pack to begin with | [`example-pack`](example-pack): the finished pack of the tutorial, free to use (MIT) |
| have a pack that works on Oculus or Iris | [Differences from Oculus](differences-from-oculus.md) |
| have a pack that does not work | [Debugging](debugging.md) |

## Look something up

| Page | What is in it |
|---|---|
| [Uniforms](uniforms.md) | Every uniform with type, how often it changes, and what it holds |
| [Properties](properties.md) | `shaders.properties`, block, item and entity ids, constants in shader files |
| [Feature flags and macros](feature-flags.md) | What to ask for with `iris.features.*`, what to test with `#ifdef` |
| [Visus extensions](visus-extensions.md) | What Visus adds: block tags, weather control, shaders of other mods |
| [Debugging](debugging.md) | Errors with file and line, GPU time per pass, a view of each buffer, a dump for bug reports |
| [Differences from Oculus](differences-from-oculus.md) | Where a pack can behave differently, and what is left out |
| [Mod integration](mod-integration.md) | For mods: the `visus-api` |

The uniforms, properties, constants, flags and macros on these pages are compared with the code in every build.

## Which file draws what

A pack needs only the files it wants to change. For a missing one, Visus takes the next one in the last column that is there.

| File | Draws | If it is missing |
|---|---|---|
| `shadow` | The world as the sun sees it, for shadows | Write one when a shader reads the shadow map |
| `gbuffers_terrain` | Blocks | `gbuffers_textured_lit`, `gbuffers_textured`, `gbuffers_basic` |
| `gbuffers_water` | Water, ice, stained glass | `gbuffers_terrain` |
| `gbuffers_entities` | Mobs, players, item frames | `gbuffers_textured_lit` |
| `gbuffers_block` | Chests, signs and other block entities | `gbuffers_terrain` |
| `gbuffers_hand` | The hand and what it holds | `gbuffers_textured_lit` |
| `gbuffers_particles` | Particles | `gbuffers_textured_lit` |
| `gbuffers_weather` | Rain and snow | `gbuffers_textured_lit` |
| `gbuffers_skybasic`, `gbuffers_skytextured` | The sky; sun and moon | `gbuffers_basic`; `gbuffers_textured` |
| `deferred` to `deferred99` | Full screen, before water and other translucent things | Nothing |
| `composite` to `composite99` | Full screen, after the world | Nothing |
| `final` | Full screen, the last pass | The picture is shown as it is |

If none of the files in the last column is there, Visus draws it much like vanilla. Files in a folder such as `world-1` (Nether), `world0` (Overworld)
or `world1` (End) are used for that dimension only.

## Words

| Word | Meaning |
|---|---|
| Pass | One round of drawing, with one pair of files |
| Program | The files of a pass together: `.vsh` and `.fsh`, sometimes `.gsh`, `.tcs`, `.tes`, or a `.csh` alone |
| Buffer | A picture in the memory of the graphics card, such as `colortex0` |
| Uniform | A value the game gives to a shader |
| Attribute | A value that belongs to a corner, such as `mc_Entity` |
| Macro | A name the preprocessor knows, for `#ifdef` and `#if` |
| G-buffer | The buffers the world is drawn into: color, normals, light and so on |

For how passes, buffers and programs work in general, the [Iris documentation](https://shaders.properties/) is the best
reference. Where it says that something needs Iris 1.8 or newer, look here first.
