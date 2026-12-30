# Feature flags and macros

## Feature flags

Ask for them in `shaders.properties`:

```properties
iris.features.required=SSBO COMPUTE_SHADERS
iris.features.optional=CAN_DISABLE_WEATHER
```

If a required one is missing, the player is told which. An optional one that is there defines `IRIS_FEATURE_<flag>`.

| Use | When | What a player without it sees |
|---|---|---|
| `required` | The pack cannot work without it | A message that names what is missing. The pack is not loaded |
| `optional` | The pack has another way | The pack, with the other way |

The other way goes into an `#else`:

```glsl
#ifdef IRIS_FEATURE_CAN_DISABLE_WEATHER
    // vanilla's rain is off, draw our own
    color.rgb = drawRain(color.rgb, uv);
#else
    // vanilla draws its rain, leave it
#endif
```

<!-- checked: flags -->

| Flag | Needs OpenGL | What it gives |
|---|---|---|
| `SEPARATE_HARDWARE_SAMPLERS` | | `shadowtex0HW` and `shadowtex1HW` beside the plain `shadowtex0` and `shadowtex1` |
| `HIGHER_SHADOWCOLOR` | | `shadowcolor2` to `shadowcolor7` |
| `CUSTOM_IMAGES` | 4.2 | `image.<name>` |
| `PER_BUFFER_BLENDING` | 4.0 | `blend.<program>.<buffer>` |
| `COMPUTE_SHADERS` | 4.3 | `.csh` files |
| `TESSELLATION_SHADERS` | 4.0 | `.tcs` and `.tes` files. Also understood as `TESSELATION_SHADERS` |
| `SSBO` | 4.4 | `bufferObject.<index>` |
| `ENTITY_TRANSLUCENT` | | `gbuffers_entities_translucent` and `gbuffers_block_translucent` |
| `REVERSED_CULLING` | | `shadow.culling=reversed` |
| `BLOCK_EMISSION_ATTRIBUTE` | | Light of a block in `at_midBlock.w` |
| `CAN_DISABLE_WEATHER` | | `weather=` |

<!-- end -->

macOS stops at OpenGL 4.1, so compute shaders, images and storage buffers are never there.

`FADE_VARIABLE`, `TEXTURE_FILTERING` and other flags of Iris 1.8 and newer
[are not offered](differences-from-oculus.md#newer-iris-features-that-are-left-out).

## Macros

A macro is a name the preprocessor knows before the shader runs. `#ifdef NAME` asks whether it is there, `#if NAME >= 2` compares its value:

```glsl
#ifdef MC_GL_VENDOR_NVIDIA
    // only on graphics cards of NVIDIA
#endif

#if MC_VERSION >= 11900
    // Minecraft 1.19 and newer
#endif
```

<!-- checked: macros -->

| Macro | Value |
|---|---|
| `IS_IRIS` | Defined. For features Visus shares with Iris |
| `IS_OCULUS` | Defined. For Forge |
| `MC_VERSION` | 12001 |
| `MC_GL_VERSION` | OpenGL version, such as 460 |
| `MC_GLSL_VERSION` | GLSL version, such as 460 |
| `IRIS_TAG_SUPPORT` | 2: block tags work in `block.properties` |
| `MAX_COLOR_BUFFERS` | 16 |
| `MC_MIPMAP_LEVEL` | The player's mipmap setting, 0 to 4 |
| `MC_NORMAL_MAP` | Defined: `normals` is there |
| `MC_SPECULAR_MAP` | Defined: `specular` is there |
| `MC_RENDER_QUALITY` | 1.0 |
| `MC_SHADOW_QUALITY` | 1.0 |
| `MC_HAND_DEPTH` | 0.125, scale of the hand's depth |

<!-- end -->

These depend on the computer:

| Macro | Value |
|---|---|
| `MC_OS_WINDOWS`, `MC_OS_LINUX`, `MC_OS_MAC`, `MC_OS_UNKNOWN` | One of them |
| `MC_GL_VENDOR_<vendor>` | `ATI`, `INTEL`, `NVIDIA`, `AMD`, `XORG` or `OTHER` |
| `MC_GL_RENDERER_<renderer>` | `RADEON`, `GEFORCE`, `QUADRO`, `INTEL`, `GALLIUM`, `MESA` or `OTHER` |
| `MC_<extension>` | Each OpenGL extension, such as `MC_GL_ARB_gpu_shader5` |
| `MC_TEXTURE_FORMAT_LAB_PBR` | A resource pack with labPBR textures is on |
| `DISTANT_HORIZONS` | Distant Horizons is on |
| `VOXY` | NeoVoxy is on |

Mods can add their own. `/visus dump` lists all that are defined on a computer.

`IRIS_VERSION` is not defined. It came with Iris 1.8, and packs use it to ask for things only that version has. An undefined macro
counts as 0 in `#if`, so `#if IRIS_VERSION >= 10800` is false here, which is right.

## Render stages

One program can draw several things. `renderStage` says which one it is now:

```glsl
uniform int renderStage;                    // gbuffers_skytextured.fsh

if (renderStage == MC_RENDER_STAGE_SUN) color.rgb *= 2.0;
if (renderStage == MC_RENDER_STAGE_MOON) color.rgb *= vec3(0.7, 0.8, 1.2);
```

<!-- checked: stages -->

| MC_RENDER_STAGE_... | Drawn |
|---|---|
| `NONE` | Nothing in particular |
| `SKY`, `SUNSET`, `CUSTOM_SKY`, `SUN`, `MOON`, `STARS`, `VOID` | Parts of the sky |
| `TERRAIN_SOLID`, `TERRAIN_CUTOUT_MIPPED`, `TERRAIN_CUTOUT`, `TERRAIN_TRANSLUCENT`, `TRIPWIRE` | Terrain, by layer |
| `ENTITIES`, `BLOCK_ENTITIES` | Entities, chests and so on |
| `DESTROY`, `OUTLINE`, `DEBUG` | Cracks, the outline of the block aimed at, debug lines |
| `HAND_SOLID`, `HAND_TRANSLUCENT` | The hand |
| `PARTICLES`, `CLOUDS`, `RAIN_SNOW`, `WORLD_BORDER` | As they are called |

<!-- end -->
