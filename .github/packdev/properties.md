# Properties

All of these go into files in the pack's `shaders` folder. `#if`, `#ifdef` and the pack's options work in them. A line that cannot
be read is ignored, and the game's log names it.

## shaders.properties

<!-- checked: properties -->

### What is drawn

| Name | Value | Default | What it does |
|---|---|---|---|
| `clouds` | `off`, `fast`, `fancy` | player's setting | Vanilla clouds |
| `dhClouds` | `off`, `on` | as `clouds` | Clouds of Distant Horizons |
| `sun` | `true`, `false` | `true` | Vanilla sun |
| `moon` | `true`, `false` | `true` | Vanilla moon |
| `weather` | `<rain and snow> [<splashes>]` | `true true` | Vanilla rain and snow, and the splashes on the ground. See [weather](visus-extensions.md#weather) |
| `vignette` | `true`, `false` | `false` | Dark edges of the screen |
| `underwaterOverlay` | `true`, `false` | `false` | Vanilla's overlay under water |

### Light and geometry

| Name | Value | Default | What it does |
|---|---|---|---|
| `oldLighting` | `true`, `false` | `false` | Vanilla's darker block sides |
| `separateAo` | `true`, `false` | `false` | Ambient occlusion in the alpha of the vertex colour, not multiplied into it |
| `oldHandLight` | `true`, `false` | `true` | `heldBlockLightValue` is that of the brighter hand |
| `voxelizeLightBlocks` | `true`, `false` | `false` | Light blocks are put into the terrain as empty geometry, for packs that voxelize |
| `separateEntityDraws` | `true`, `false` | `false` | Translucent entities are drawn apart from solid ones |
| `rain.depth` | `true`, `false` | `false` | Rain and snow write depth |
| `frustum.culling` | `true`, `false` | `true` | Skip chunks outside the view |
| `occlusion.culling` | `true`, `false` | `true` | Skip chunks hidden behind others |

### Shadows

| Name | Value | Default | What it does |
|---|---|---|---|
| `shadow.enabled` | `true`, `false` | when a program reads the shadow map | Draw the shadow map at all |
| `dhShadow.enabled` | `true`, `false` | as `shadow.enabled` | Distant Horizons terrain in the shadow map |
| `shadow.culling` | `true`, `false`, `reversed` | see below | Which chunks are left out of the shadow map |
| `shadowTerrain` | `true`, `false` | `true` | Solid terrain |
| `shadowTranslucent` | `true`, `false` | `true` | Water, glass |
| `shadowEntities` | `true`, `false` | `true` | Entities |
| `shadowPlayer` | `true`, `false` | `false` | The player, also when `shadowEntities` is off |
| `shadowBlockEntities` | `true`, `false` | `true` | Chests, signs and so on |
| `shadowLightBlockEntities` | `true`, `false` | `false` | Those that give light, also when `shadowBlockEntities` is off |

`shadow.culling=true` leaves out everything that cannot throw a shadow into the view. `false` keeps all within the shadow
distance. `reversed` keeps all within `voxelDistance` and culls beyond it. Without the line, Visus culls, unless the pack has a
geometry shader or writes images in its shadow pass, because then it probably voxelizes.

### Passes and programs

| Name | Value | What it does |
|---|---|---|
| `program.<program>.enabled` | an option, `true` or `false` | Turns a program on or off |
| `scale.<program>` | `<scale> [<x> <y>]` | Draws a full-screen pass into a part of its target |
| `size.buffer.<buffer>` | `<width> <height>` | Size of a buffer: whole numbers are pixels, numbers with a point a part of the screen |
| `flip.<program>.<buffer>` | `true`, `false` | Whether the buffer's two textures swap after the pass |
| `alphaTest.<program>` | `off` or `<function> <value>` | Alpha test |
| `blend.<program>` | `off` or four factors | Blending; `blend.<program>.<buffer>` for one buffer |
| `indirect.<program>` | `<buffer object> <offset>` | The size of a compute pass comes from a buffer object |
| `prepareBeforeShadow` | `true`, `false` | `prepare` passes run before the shadow map; default `false` |
| `particles.ordering` | `before`, `mixed`, `after` | When particles are drawn: before, around or after the `deferred` passes. Default: `after` with `deferred` passes and without `separateEntityDraws`, otherwise `mixed` |
| `particles.before.deferred` | `true` | The same as `particles.ordering=before` |
| `allowConcurrentCompute` | `true`, `false` | No memory barrier between the compute shaders of one pass; default `false` |
| `supportsColorCorrection` | `true`, `false` | The pack converts to the player's colour space itself; default `false` |

### Textures, images and buffers

| Name | Value | What it does |
|---|---|---|
| `texture.noise` | path | Picture for `noisetex` |
| `texture.<stage>.<sampler>` | path, or raw texture | Replaces a sampler in one stage |
| `customTexture.<name>` | path, or raw texture | A new sampler, in every program |
| `image.<name>` | `<sampler or none> <format> <internal format> <type> <clear> <relative> <size...>` | An image to write to; up to 16. Needs `CUSTOM_IMAGES` |
| `bufferObject.<index>` | `<bytes>` or `<bytes> <relative> <x> <y>` | A storage buffer, index 0 to 8. Needs `SSBO` |

A raw texture is `<path> <type> <internal format> <width> [<height> [<depth>]] <format> <pixel type>`.

### Custom uniforms

| Name | Value | What it does |
|---|---|---|
| `uniform.<type>.<name>` | expression | A uniform the pack computes |
| `variable.<type>.<name>` | expression | A value for other expressions |

Only those that something reads are computed.

### Options and features

| Name | Value | What it does |
|---|---|---|
| `iris.features.required` | flags | The pack does not load without them. See [flags](feature-flags.md) |
| `iris.features.optional` | flags | Tested with `#ifdef IRIS_FEATURE_<flag>` |
| `screen` | options | Main page of the options |
| `screen.<name>` | options | Another page |
| `screen.columns` | number | Columns of the main page; `screen.<name>.columns` for another |
| `sliders` | options | Shown as sliders |
| `profile.<name>` | options | A profile |

### Read, but without effect

| Name | Instead |
|---|---|
| `dynamicHandLight` | There is no dynamic light to turn off |
| `beacon.beam.depth` | Beacon beams write depth as in vanilla |
| `backFace.solid`, `backFace.cutout`, `backFace.cutoutMipped`, `backFace.translucent` | Back faces are culled as in vanilla |

<!-- end -->

## Ids

`block.properties`, `item.properties` and `entity.properties` give numbers to things. A shader reads them from `mc_Entity.x`,
`currentRenderedItemId`, `heldItemId`, `entityId` and `blockEntityId`.

```properties
block.10001=oak_leaves birch_leaves minecraft:spruce_leaves
block.10002=redstone_ore:lit=true
block.10003=%minecraft:logs %forge:ores/iron
layer.translucent=ice
item.20001=torch lantern
entity.30001=creeper
```

A word with `%` is a [block tag](visus-extensions.md#block-tags). `dimension.properties` maps folders to dimensions:
`dimension.world1=minecraft:the_end some_mod:void`, with `*` for all others.

## Constants in shader files

Written as `const <type> <name> = <value>;`, or as `/* NAME:value */` for names in capitals. `<buffer>` is `colortex0` to
`colortex15` (or an old name such as `gaux1`), and `shadowcolor0` to `shadowcolor7` for the format and clear settings.

<!-- checked: constants -->

| Name | Default | What it does |
|---|---|---|
| `<buffer>Format` | `RGBA` | Format of a buffer; also in a comment |
| `<buffer>Clear` | `true` | Clear the buffer each frame |
| `<buffer>ClearColor` | black; fog colour for 0, white for 1 | With which colour |
| `<buffer>MipmapEnabled` | `false` | Make mipmaps before this pass reads the buffer |
| `GAUX4FORMAT` | | Old way to set the format of `colortex7` |
| `shadowMapResolution`, `SHADOWRES` | 1024 | Size of the shadow map |
| `shadowDistance`, `SHADOWHPL` | 160 | Half the width the shadow map covers, in blocks |
| `shadowDistanceRenderMul` | -1 | Positive: draw shadows only within `shadowDistance` times this |
| `entityShadowDistanceMul` | 1 | The same for entities, times the one above |
| `voxelDistance` | 0 | Distance kept with `shadow.culling=reversed` |
| `shadowNearPlane` | 0.05 | Near plane; negative: from the render distance |
| `shadowFarPlane` | 256 | Far plane; negative: from the render distance |
| `shadowMapFov`, `SHADOWFOV` | | Perspective shadow map with this angle |
| `shadowIntervalSize` | 2 | Step in blocks in which the shadow map follows the camera |
| `shadowHardwareFiltering` | `false` | Compare in hardware (`sampler2DShadow`); `shadowHardwareFiltering0` and `1` for one map |
| `generateShadowMipmap`, `shadowtexMipmap` | `false` | Mipmaps for the shadow depth |
| `shadowtexNearest` | `false` | No smoothing of the shadow depth |
| `generateShadowColorMipmap`, `shadowcolor<n>Mipmap`, `shadowColor<n>Mipmap` | `false` | Mipmaps for the shadow colours |
| `shadowcolor<n>Nearest`, `shadowColor<n>Nearest`, `shadowColor<n>MinMagNearest` | `false` | No smoothing of the shadow colours |
| `sunPathRotation` | 0 | Tilt of the sun's path in degrees |
| `ambientOcclusionLevel` | 1 | Strength of vanilla's ambient occlusion |
| `noiseTextureResolution` | 256 | Size of the generated `noisetex` |
| `wetnessHalflife` | 600 | How fast `wetness` rises, in ticks |
| `drynessHalflife` | 200 | How fast it falls |
| `eyeBrightnessHalflife` | 10 | Smoothing of `eyeBrightnessSmooth`, in ticks |
| `centerDepthHalflife` | 1 | Smoothing of `centerDepthSmooth`, in ticks |

<!-- end -->
