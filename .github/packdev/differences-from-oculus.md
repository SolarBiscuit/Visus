# Differences from Oculus

Visus is made from Oculus 1.8.0, which has the features of Iris 1.7. Packs get the same uniforms, programs and buffers, and the
shaders sent to the driver are compared with those of Oculus in every release. This page lists what a pack can notice.

## Fixed

| What | Before |
|---|---|
| `drynessHalflife` sets how fast `wetness` falls | It replaced `wetnessHalflife` |
| A line in a `.properties` file that cannot be read is ignored, and the log names it | The pack did not load |
| `currentRenderedItemId` is that of `trim_<material>` while an armor trim is drawn | It was that of the armor |
| Custom uniforms have their value in programs for Distant Horizons and Create | They were 0 |
| Custom uniforms are ready for `setup` compute shaders after the world has loaded | They were 0 |
| `fmod` and `%` with 0, and `randomInt` with an empty range, give a result | The game stopped |
| Compute shaders of `shadowcomp` cover the whole shadow map | They covered the size of the window |
| A pack without `shadow.culling` that writes images in its shadow pass keeps the terrain around the player (0.17.0) | Terrain out of view was missing |

## Added

- [Block tags, weather control and shaders of other mods](visus-extensions.md)
- [Tools for authors](debugging.md)
- `IS_OCULUS`, `IRIS_TAG_SUPPORT`, `MAX_COLOR_BUFFERS` and `MC_MIPMAP_LEVEL` ([macros](feature-flags.md#macros))

## Newer Iris features that are left out

A flag or macro is there only when Visus does exactly what it promises.

| Name | Why not |
|---|---|
| `FADE_VARIABLE` | Chunks that fade in belong to newer Minecraft versions |
| `TEXTURE_FILTERING` | The setting belongs to newer Minecraft versions |
| `IRIS_VERSION` | Packs use it to ask for Iris 1.8 |
| `IRIS_HAS_CONNECTED_TEXTURES` | Depends on another mod, and Visus cannot promise it |
| `IRIS_HAS_TRANSLUCENCY_SORTING` | Depends on the Sodium version. Embeddium sorts in another way |
| `IRIS_REQUIRES_SEPARATE_ENTITY_DRAWS` | Not needed on 1.20.1 |
| `ALLOWS_UNKNOWN_SHADERS` | Visus has [its own setting](visus-extensions.md#shaders-of-other-mods) for the player |

## Telling Visus from Oculus

There is no macro for Visus alone. Test for the feature you need, such as `IRIS_TAG_SUPPORT` or `IRIS_FEATURE_CAN_DISABLE_WEATHER`.
Then the pack also works with everything else that has it.
