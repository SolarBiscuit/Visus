<!-- Written by gradlew packdevDocs. Edit buildtools/packdev/uniforms.txt, not this file. -->
# Uniforms

A uniform is a value that the game hands to your shader, such as the time of day. Declare it with its name and type, and
Visus fills it in:

```glsl
uniform float rainStrength;   // 0.0 when dry, 1.0 in full rain
uniform vec3 skyColor;

void main() {
    vec3 fog = mix(skyColor, vec3(0.4), rainStrength);
}
```

New to this? [Your first shader pack](first-pack.md) uses uniforms step by step. A value that is not in the list can often be
computed once for all shaders as a [custom uniform](properties.md#custom-uniforms).

Names that start with `iris_` are internal; a pack that
uses one does not load.

"Updated" says how often the value can change.

These depend on what is being drawn and cannot be used in [custom uniforms](properties.md#custom-uniforms):
`alphaTestRef`, `atlasSize`, `blendFunc`, `entityId`, `fogColor`, `fogDensity`, `fogEnd`, `fogMode`, `fogShape`, `fogStart`, `gtextureSize`, `renderStage`.

## Camera and screen

| Name | Type | Updated | Value |
|---|---|---|---|
| `near` | float | never | Near plane distance, always 0.05. |
| `far` | float | each frame | Render distance in blocks. |
| `cameraPosition` | vec3 | each frame | Position of the camera. Moved closer to 0 far from the world's origin, so do not use it for absolute positions; use `cameraPositionInt` and `cameraPositionFract`. |
| `previousCameraPosition` | vec3 | each frame | `cameraPosition` of the last frame. |
| `cameraPositionInt` | ivec3 | each frame | Whole part of the real camera position. |
| `cameraPositionFract` | vec3 | each frame | Fraction of the real camera position, 0 to 1. |
| `previousCameraPositionInt` | ivec3 | each frame | `cameraPositionInt` of the last frame. |
| `previousCameraPositionFract` | vec3 | each frame | `cameraPositionFract` of the last frame. |
| `eyeAltitude` | float | each frame | Height of the camera. |
| `eyePosition` | vec3 | each frame | Position of the player's eyes, also in third person. |
| `relativeEyePosition` | vec3 | each frame | Camera position minus eye position. |
| `playerLookVector` | vec3 | each frame | Direction the player looks, in world space. |
| `playerBodyVector` | vec3 | each frame | Direction the player's body faces. |
| `firstPersonCamera` | bool | each frame | The camera is in first person. |
| `viewWidth` | float | each frame | Width of the picture in pixels. |
| `viewHeight` | float | each frame | Height of the picture in pixels. |
| `aspectRatio` | float | each frame | `viewWidth / viewHeight`. |
| `screenBrightness` | float | each frame | The brightness setting, 0 to 1. |
| `hideGUI` | bool | each frame | The interface is hidden (F1). |
| `isRightHanded` | bool | each frame | The main hand is the right one. |
| `currentColorSpace` | int | each tick | Output colour space from the video settings: 0 sRGB, 1 DCI-P3, 2 Display P3, 3 Rec. 2020, 4 Adobe RGB. |

## Matrices

| Name | Type | Updated | Value |
|---|---|---|---|
| `gbufferModelView` | mat4 | each frame | World (relative to the camera) to view space. |
| `gbufferModelViewInverse` | mat4 | each frame | Its inverse. |
| `gbufferPreviousModelView` | mat4 | each frame | `gbufferModelView` of the last frame. |
| `gbufferProjection` | mat4 | each frame | View to clip space. |
| `gbufferProjectionInverse` | mat4 | each frame | Its inverse. |
| `gbufferPreviousProjection` | mat4 | each frame | `gbufferProjection` of the last frame. |
| `shadowModelView` | mat4 | each frame | World (relative to the camera) to shadow view space. |
| `shadowModelViewInverse` | mat4 | each frame | Its inverse. |
| `shadowProjection` | mat4 | each frame | Shadow view to shadow clip space. |
| `shadowProjectionInverse` | mat4 | each frame | Its inverse. |

## Time

| Name | Type | Updated | Value |
|---|---|---|---|
| `worldTime` | int | each tick | Time of day in ticks, 0 to 23999. |
| `worldDay` | int | each tick | Days since the world began. |
| `moonPhase` | int | each tick | 0 (full) to 7. |
| `frameCounter` | int | each frame | Frame number, 0 to 720719, then again. |
| `frameTime` | float | each frame | Length of the last frame in seconds. |
| `frameTimeCounter` | float | each frame | Seconds of run time, starts again at 3600. |
| `cloudTime` | float | each tick | Position of the clouds, as vanilla moves them. |
| `currentDate` | ivec3 | each tick | Year, month, day of the computer's clock. |
| `currentTime` | ivec3 | each tick | Hour, minute, second of the computer's clock. |
| `currentYearTime` | ivec2 | each tick | Seconds since the year began, and seconds until it ends. |

## Sun, moon and weather

| Name | Type | Updated | Value |
|---|---|---|---|
| `sunAngle` | float | each frame | 0 to 1; 0 is sunrise, 0.25 noon, 0.5 sunset, 0.75 midnight. |
| `shadowAngle` | float | each frame | `sunAngle` by day, `sunAngle - 0.5` at night. |
| `sunPosition` | vec3 | each frame | Direction of the sun in view space, length 100. |
| `moonPosition` | vec3 | each frame | Direction of the moon in view space, length 100. |
| `shadowLightPosition` | vec3 | each frame | `sunPosition` by day, `moonPosition` at night. |
| `upPosition` | vec3 | each frame | Up in view space, length 100. |
| `rainStrength` | float | each tick | 0 to 1. |
| `wetness` | float | each tick | `rainStrength`, smoothed with `wetnessHalflife` and `drynessHalflife`. |
| `thunderStrength` | float | each frame | 0 to 1. |
| `lightningBoltPosition` | vec4 | each tick | Position of a lightning bolt relative to the camera; `w` is 1 while there is one, otherwise all 0. |
| `skyColor` | vec3 | each frame | Colour of the sky at the camera. |

## Fog

| Name | Type | Updated | Value |
|---|---|---|---|
| `fogColor` | vec3 | each frame | Colour of the fog. |
| `fogMode` | int | when it changes | `GL_LINEAR` (9729) or `GL_EXP2` (2049); 0 where there is no fog. |
| `fogShape` | int | each frame | 0 sphere, 1 cylinder, -1 where there is no fog. |
| `fogDensity` | float | when it changes | Density of `GL_EXP2` fog, otherwise 0. |
| `fogStart` | float | when it changes | Where linear fog starts, in blocks. |
| `fogEnd` | float | when it changes | Where linear fog ends, in blocks. |

## Player

| Name | Type | Updated | Value |
|---|---|---|---|
| `isEyeInWater` | int | each frame | 0 air, 1 water, 2 lava, 3 powder snow. |
| `blindness` | float | each frame | Strength of the Blindness effect, 0 to 1. |
| `darknessFactor` | float | each frame | Strength of the Darkness effect, 0 to 1. |
| `darknessLightFactor` | float | each frame | How much the Darkness effect dims the light now, 0 to 1. |
| `nightVision` | float | each frame | Strength of Night Vision or Conduit Power, 0 to 1. |
| `eyeBrightness` | ivec2 | each frame | Block light and sky light at the camera, each 0 to 240. |
| `eyeBrightnessSmooth` | ivec2 | each frame | `eyeBrightness`, smoothed with `eyeBrightnessHalflife`. |
| `playerMood` | float | each tick | Cave mood of vanilla's ambient sounds, 0 to 1. |
| `is_sneaking` | bool | each frame | The player sneaks. |
| `is_sprinting` | bool | each frame | The player sprints. |
| `is_hurt` | bool | each frame | The player was just hurt. |
| `is_invisible` | bool | each frame | The player is invisible. |
| `is_burning` | bool | each frame | The player is on fire. |
| `is_on_ground` | bool | each frame | The player stands on something. |
| `isSpectator` | bool | each tick | The player is a spectator. |
| `currentPlayerHealth` | float | each tick | Health, 0 to 1; -1 outside survival and adventure. |
| `maxPlayerHealth` | float | each tick | Highest health in half hearts; -1 outside survival and adventure. |
| `currentPlayerHunger` | float | each tick | Hunger, 0 to 1; -1 outside survival and adventure. |
| `maxPlayerHunger` | float | each tick | Always 20. |
| `currentPlayerAir` | float | each tick | Air, 0 to 1; -1 outside survival and adventure. |
| `maxPlayerAir` | float | each tick | Most air in ticks; -1 outside survival and adventure. |
| `currentPlayerArmor` | float | each tick | Armor points divided by 50; -1 outside survival and adventure. |
| `maxPlayerArmor` | float | each tick | Always 50. |
| `heldItemId` | int | each frame | Id of the item in the main hand from `item.properties`, otherwise -1. |
| `heldItemId2` | int | each frame | The same for the other hand. |
| `heldBlockLightValue` | int | each frame | Light of the item in the main hand. With `oldHandLight`, of the brighter hand. |
| `heldBlockLightValue2` | int | each frame | Light of the item in the other hand. |
| `heldBlockLightColor` | vec3 | each frame | Colour of that light. White, unless a mod sets it. |
| `heldBlockLightColor2` | vec3 | each frame | The same for the other hand. |

## World

| Name | Type | Updated | Value |
|---|---|---|---|
| `biome` | int | each tick | Biome of the player; compare with the `BIOME_<name>` macros in custom uniforms. |
| `biome_category` | int | each tick | Kind of biome; compare with the `CAT_<name>` macros in custom uniforms. |
| `biome_precipitation` | int | each tick | 0 none, 1 rain, 2 snow, at the player. |
| `rainfall` | float | each tick | Rainfall of the biome, 0 to 1. |
| `temperature` | float | each tick | Temperature of the biome. |
| `bedrockLevel` | int | each frame | Lowest height of the dimension. |
| `heightLimit` | int | each frame | Height of the dimension in blocks. |
| `logicalHeightLimit` | int | each frame | Height up to which portals and chorus fruit work. |
| `cloudHeight` | float | each frame | Height of the clouds; not a number in a dimension without clouds. |
| `hasCeiling` | bool | each frame | The dimension has a ceiling, like the Nether. |
| `hasSkylight` | bool | each frame | The dimension has sky light. |
| `ambientLight` | float | each frame | Lowest light of the dimension, 0 to 1. |

## What is being drawn

| Name | Type | Updated | Value |
|---|---|---|---|
| `renderStage` | int | when it changes | Compare with the `MC_RENDER_STAGE_<name>` macros. |
| `entityId` | int | when it changes | Id of the entity from `entity.properties`, otherwise -1. |
| `blockEntityId` | int | never | Id of the block entity from `block.properties`, otherwise -1. |
| `currentRenderedItemId` | int | never | Id of the item or armor from `item.properties`, otherwise -1. While an armor trim is drawn, that of `trim_<material>`. |
| `entityColor` | vec4 | never | Colour laid over a hurt mob or a primed creeper; `a` is its strength. |
| `blendFunc` | ivec4 | when it changes | Source and target factor for colour, then for alpha; all 0 when blending is off. |
| `atlasSize` | ivec2 | when it changes | Size of the block texture atlas while it is bound, otherwise 0. |
| `gtextureSize` | ivec2 | when it changes | Size of the bound texture. |
| `alphaTestRef` | float | when it changes | Discard below this alpha. |
| `pi` | float | never | 3.14159... |

## Distant Horizons

| Name | Type | Updated | Value |
|---|---|---|---|
| `dhProjection` | mat4 | each frame | Projection of the distant terrain. |
| `dhProjectionInverse` | mat4 | each frame | Its inverse. |
| `dhPreviousProjection` | mat4 | each frame | `dhProjection` of the last frame. |
| `dhNearPlane` | float | each frame | Near plane of the distant terrain. |
| `dhFarPlane` | float | each frame | Far plane of the distant terrain. |
| `dhRenderDistance` | int | each frame | Render distance of Distant Horizons in blocks. |
