# Visus for shader pack authors

Visus runs shader packs written for OptiFine and for Iris 1.7 and older on Minecraft 1.20.1 with Forge. A pack that works on
Oculus 1.8.0 works here without changes. These pages say what a pack can use, and how to find out why something does not work.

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

For how passes, buffers and programs work in general, the [Iris documentation](https://shaders.properties/) is the best
reference. Where it says that something needs Iris 1.8 or newer, look here first.
