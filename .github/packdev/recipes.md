# Recipes

Short, complete examples for things most packs need. Each one works on top of the pack from [Your first shader pack](first-pack.md): add the
files, press **R**. They do not depend on each other, so try them one at a time.

| I want to... | Recipe |
|---|---|
| Know where in the world a pixel is | [World position from depth](#world-position-from-depth) |
| Change the look with the time of day | [Day and night with a custom uniform](#day-and-night-with-a-custom-uniform) |
| Pass more than a color to a later pass | [A second buffer](#a-second-buffer) |
| Have the sun throw shadows | [A shadow map](#a-shadow-map) |
| Make some blocks special | [Blocks that glow](#blocks-that-glow) |
| Use a compute shader | [A compute pass](#a-compute-pass) |
| Draw my own rain | [No vanilla rain](#no-vanilla-rain) |
| Support several loaders | [Ask for a feature, not for a loader](#ask-for-a-feature-not-for-a-loader) |

Every full-screen pass (`composite`, `deferred`, `final`) needs a vertex shader. It is always this one. The recipes with a `composite1.fsh` use it as
`composite1.vsh`:

<!-- file: shaders/composite1.vsh -->
**`shaders/composite1.vsh`**

```glsl
#version 330 compatibility

out vec2 uv;

void main() {
    gl_Position = ftransform();
    uv = gl_MultiTexCoord0.xy;
}
```

## World position from depth

A full-screen pass sees only a flat picture. With the depth buffer it can work out which place in the world a pixel shows. This example draws the
borders of chunks, so you can see that it is right.

<!-- file: shaders/composite1.fsh -->
**`shaders/composite1.fsh`**

```glsl
#version 330 compatibility

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;

in vec2 uv;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);
    float depth = texture(depthtex0, uv).r;
    if (depth == 1.0) return;

    vec4 view = gbufferProjectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 fromCamera = (gbufferModelViewInverse * vec4(view.xyz / view.w, 1.0)).xyz;
    vec3 world = fromCamera + cameraPosition;

    vec2 inChunk = mod(world.xz, 16.0);
    if (min(inChunk.x, inChunk.y) < 0.1) color.rgb = vec3(1.0, 0.0, 0.0);
}
```

| Space | Where 0, 0, 0 is | You get it with |
|---|---|---|
| Screen | Lower left corner of the screen, near | `vec3(uv, depth)` |
| View | The camera, turned with it | `gbufferProjectionInverse`, then divide by `w` |
| From the camera | The camera, turned like the world | `gbufferModelViewInverse` |
| World | The middle of the world | add `cameraPosition` |

Use the position from the camera for light and shadows. World positions get large and lose precision far from the middle of the world.

## Day and night with a custom uniform

A value that is the same for the whole picture does not have to be worked out for each pixel. Write it into `shaders.properties`, and Visus computes it
once and hands it to your shaders.

<!-- file: shaders/shaders.properties -->
**`shaders/shaders.properties`** (add the line that starts with `uniform`)

```properties
oldLighting=true

screen=WARMTH FOG_START WAVING_LEAVES
sliders=WARMTH FOG_START

uniform.float.daylight=clamp(sin(sunAngle * 6.2831853) * 4.0 + 0.5, 0.0, 1.0)
```

<!-- file: shaders/composite1.fsh -->
**`shaders/composite1.fsh`**

```glsl
#version 330 compatibility

uniform sampler2D colortex0;
uniform float daylight;

in vec2 uv;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);
    float gray = dot(color.rgb, vec3(0.2126, 0.7152, 0.0722));
    vec3 night = mix(vec3(gray), color.rgb, 0.4) * vec3(0.7, 0.8, 1.2);
    color.rgb = mix(night, color.rgb, daylight);
}
```

`daylight` is 1 by day and 0 at night, with a soft change at sunrise and sunset. The night loses color and turns blue. `smooth(value, up, down)` makes a
value follow another one slowly.

## A second buffer

A pass can write to several buffers at once. Here the terrain also writes which way each surface faces, and a later pass uses it.

<!-- file: shaders/gbuffers_terrain.vsh -->
**`shaders/gbuffers_terrain.vsh`**

```glsl
#version 330 compatibility

uniform mat4 gbufferModelViewInverse;

out vec2 uv;
out vec2 light;
out vec4 tint;
out vec3 normal;

void main() {
    gl_Position = ftransform();
    uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    tint = gl_Color;
    normal = mat3(gbufferModelViewInverse) * (gl_NormalMatrix * gl_Normal);
}
```

<!-- file: shaders/gbuffers_terrain.fsh -->
**`shaders/gbuffers_terrain.fsh`**

```glsl
#version 330 compatibility

/*
const int colortex1Format = RGBA16F;
*/

uniform sampler2D gtexture;
uniform sampler2D lightmap;
uniform float alphaTestRef;

in vec2 uv;
in vec2 light;
in vec4 tint;
in vec3 normal;

/* RENDERTARGETS: 0,1 */
layout(location = 0) out vec4 color;
layout(location = 1) out vec4 surface;

void main() {
    color = texture(gtexture, uv) * tint;
    if (color.a < alphaTestRef) discard;
    color.rgb *= texture(lightmap, light).rgb;
    surface = vec4(normalize(normal), 1.0);
}
```

<!-- file: shaders/composite1.fsh -->
**`shaders/composite1.fsh`**

```glsl
#version 330 compatibility

const vec4 colortex1ClearColor = vec4(0.0, 0.0, 0.0, 0.0);

uniform sampler2D colortex0;
uniform sampler2D colortex1;

in vec2 uv;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);
    vec4 surface = texture(colortex1, uv);
    float up = max(surface.y, 0.0) * surface.a;
    color.rgb = mix(color.rgb, vec3(0.9, 0.95, 1.0), up * 0.6); // snow on everything that faces up
}
```

- To keep it short, this terrain shader leaves out the waving leaves of the tutorial. In your own pack, add the new lines to the file you have.
- The numbers after `RENDERTARGETS` are the buffers, in the order of the `location` numbers.
- A buffer holds 0 to 1 unless you say otherwise. Directions go from -1 to 1, so `colortex1` needs a format such as `RGBA16F`. The line sits in a comment
  because `RGBA16F` means nothing to GLSL. Visus reads it there.
- Buffers are cleared in each frame. `colortex1` becomes white without the `ClearColor` line, and the sky would count as a surface.

`/visus view colortex1` shows the result.

## A shadow map

For shadows, the world is drawn a second time, from the sun. That picture holds only distances. A place whose distance to the sun is greater than the one in
the picture has something in front of it, so it is in shadow.

<!-- file: shaders/shadow.vsh -->
**`shaders/shadow.vsh`**

```glsl
#version 330 compatibility

out vec2 uv;
out vec4 tint;

void main() {
    gl_Position = ftransform();
    uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    tint = gl_Color;
}
```

<!-- file: shaders/shadow.fsh -->
**`shaders/shadow.fsh`**

```glsl
#version 330 compatibility

uniform sampler2D gtexture;

in vec2 uv;
in vec4 tint;

layout(location = 0) out vec4 color;

void main() {
    color = texture(gtexture, uv) * tint;
    if (color.a < 0.1) discard;
}
```

<!-- file: shaders/composite1.fsh -->
**`shaders/composite1.fsh`**

```glsl
#version 330 compatibility

const int shadowMapResolution = 2048; // [1024 2048 4096]
const float shadowDistance = 96.0;

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform sampler2D shadowtex1;
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelViewInverse;
uniform mat4 shadowModelView;
uniform mat4 shadowProjection;

in vec2 uv;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);
    float depth = texture(depthtex0, uv).r;
    if (depth == 1.0) return;

    vec4 view = gbufferProjectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 fromCamera = (gbufferModelViewInverse * vec4(view.xyz / view.w, 1.0)).xyz;

    // The same place as the sun sees it, 0 to 1.
    vec3 sunView = (shadowProjection * shadowModelView * vec4(fromCamera, 1.0)).xyz * 0.5 + 0.5;
    if (clamp(sunView, 0.0, 1.0) != sunView) return; // outside the shadow map

    float nearest = texture(shadowtex1, sunView.xy).r;
    if (sunView.z - 0.001 > nearest) color.rgb *= 0.5;
}
```

- `shadowtex1` is the shadow map without water and glass. `shadowtex0` has them too.
- `0.001` is there because the picture is coarse. Without it, surfaces throw stripes of shadow onto themselves.
- The shadow map is drawn only because a shader reads it. It costs time: the world is drawn twice. Smaller `shadowDistance`, less work.
- Next steps are soft edges (read several places around `sunView.xy`) and more detail near the player (bend `gl_Position.xy` in `shadow.vsh`, and
  `sunView.xy` in the same way).

## Blocks that glow

Give the blocks a number in `block.properties`, hand it to the fragment shader, and leave the light out:

<!-- file: shaders/block.properties -->
**`shaders/block.properties`**

```properties
block.10002=glowstone sea_lantern shroomlight redstone_lamp:lit=true
```

<!-- file: shaders/gbuffers_terrain.vsh -->
**`shaders/gbuffers_terrain.vsh`**

```glsl
#version 330 compatibility

in vec2 mc_Entity;

out vec2 uv;
out vec2 light;
out vec4 tint;
flat out int block;

void main() {
    gl_Position = ftransform();
    uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    tint = gl_Color;
    block = int(mc_Entity.x + 0.5);
}
```

<!-- file: shaders/gbuffers_terrain.fsh -->
**`shaders/gbuffers_terrain.fsh`**

```glsl
#version 330 compatibility

uniform sampler2D gtexture;
uniform sampler2D lightmap;
uniform float alphaTestRef;

in vec2 uv;
in vec2 light;
in vec4 tint;
flat in int block;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(gtexture, uv) * tint;
    if (color.a < alphaTestRef) discard;
    color.rgb *= block == 10002 ? vec3(1.5) : texture(lightmap, light).rgb;
}
```

- This version also leaves out the waving leaves. In your own pack, add the new lines to the files you have.
- `redstone_lamp:lit=true` means only lamps that are on.
- `flat` is needed for whole numbers. Without it the graphics card would try to blend them between the corners.

## A compute pass

A compute shader is not tied to pixels of a shape. It can read and write any place. It needs OpenGL 4.3, which macOS does not have, so ask for it. A
player without it then gets a clear message.

<!-- file: shaders/shaders.properties -->
**`shaders/shaders.properties`**

```properties
oldLighting=true
iris.features.required=COMPUTE_SHADERS

screen=WARMTH FOG_START WAVING_LEAVES
sliders=WARMTH FOG_START
```

<!-- file: shaders/composite1.csh -->
**`shaders/composite1.csh`**

```glsl
#version 430 compatibility

/*
const int colortex0Format = RGBA16F;
*/

layout(local_size_x = 16, local_size_y = 16) in;
const vec2 workGroupsRender = vec2(1.0, 1.0);

layout(rgba16f) uniform image2D colorimg0;
uniform float viewWidth;
uniform float viewHeight;

void main() {
    ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
    vec2 middle = vec2(pixel) / vec2(viewWidth, viewHeight) - 0.5;
    vec4 color = imageLoad(colorimg0, pixel);
    color.rgb *= 1.0 - dot(middle, middle); // darker corners
    imageStore(colorimg0, pixel, color);
}
```

- One group works on 16 x 16 pixels at once. `workGroupsRender` makes as many groups as the picture needs; `1.0` means the full size.
- `colorimg0` is `colortex0` as an image. The format in `layout(...)` has to match the format of the buffer.
- A `composite1.csh` runs before `composite1.fsh`, if there is one. Here there is none.

## No vanilla rain

For packs that draw their own. Visus and newer Iris know this line, others ignore it:

<!-- file: shaders/shaders.properties -->
**`shaders/shaders.properties`**

```properties
oldLighting=true
iris.features.optional=CAN_DISABLE_WEATHER
weather=false false

screen=WARMTH FOG_START WAVING_LEAVES
sliders=WARMTH FOG_START
```

The first `false` is rain and snow, the second one the splashes on the ground. In a shader, `#ifdef IRIS_FEATURE_CAN_DISABLE_WEATHER` tells you whether it
worked, and `rainStrength` how much it rains.

## Ask for a feature, not for a loader

A pack usually runs on several loaders. Test for what you need, and it also works with a loader you have never heard of:

<!-- file: shaders/composite1.fsh -->
**`shaders/composite1.fsh`**

```glsl
#version 330 compatibility

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
#ifdef DISTANT_HORIZONS
uniform sampler2D dhDepthTex0;
#endif

in vec2 uv;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);
    bool sky = texture(depthtex0, uv).r == 1.0;
#ifdef DISTANT_HORIZONS
    sky = sky && texture(dhDepthTex0, uv).r == 1.0;
#endif
    if (sky) color.rgb *= vec3(0.8, 0.9, 1.1);
}
```

| Test | True when |
|---|---|
| `#ifdef IRIS_FEATURE_SSBO` | The pack asked for the flag, and the computer has it. [All flags](feature-flags.md) |
| `#if IRIS_TAG_SUPPORT >= 2` | `%tags` work in `block.properties` |
| `#ifdef DISTANT_HORIZONS` | Distant Horizons draws the far terrain |
| `#if MC_GL_VERSION >= 430` | The graphics card can run compute shaders |
