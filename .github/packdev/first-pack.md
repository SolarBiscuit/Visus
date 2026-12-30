# Your first shader pack

This page goes from an empty folder to a small pack with warm torchlight, waving leaves, fog and settings for the player. You need no
experience with shaders. It helps if you have seen some code before.

You need Minecraft 1.20.1 with Visus and a text editor. The finished pack is in [`example-pack`](example-pack), and you may use
it for your own pack.

## How a pack works

A **shader** is a small program that runs on the graphics card. A shader pack is a folder of them. Minecraft draws the world in two rounds,
and a pack can change both:

1. **The world is drawn, kind by kind.** Terrain, entities, water, sky and so on. The files for this start with `gbuffers_`, for example
   `gbuffers_terrain`.
2. **The finished picture is changed.** A shader runs over the whole screen, once for each pixel. These files are `composite`, `composite1` and so
   on, and at the end `final`.

Each of these is a **pass**, and most passes have two files with the same name:

| File | Name | Runs for | Its job |
|---|---|---|---|
| `.vsh` | Vertex shader | Each corner of each shape | Says where the corner is on the screen |
| `.fsh` | Fragment shader | Each pixel the shape covers | Says which color the pixel gets |

Three more words come up all the time:

| Word | Meaning |
|---|---|
| **Buffer** | A picture in the memory of the graphics card. Passes write to `colortex0` to `colortex15`, and later passes read them. `colortex0` is the picture the player sees in the end |
| **Uniform** | A value Visus gives to your shader, such as the time of day. [All of them](uniforms.md) |
| **Sampler** | A uniform that is a picture, such as a buffer or the texture of a block |

You only write the passes you want to change. For a pass that is not in your pack, Visus uses another one of your files that fits, or draws it
much like vanilla.

## Step 1: An empty pack

In the game, open **Options > Video Settings > Shader Packs** (or press **O**) and click **Open Shader Pack Folder**. Make this folder in it:

```
shaderpacks/
  my-first-pack/
    shaders/
```

Everything goes into `shaders`. A folder is easier to work with than a zip file. Zip it when you give it to others, so that `shaders` is at the top
of the zip.

## Step 2: Color the whole picture

`final` is the last pass, so it is the easiest place to start. It needs two files.

<!-- file: shaders/final.vsh -->
**`shaders/final.vsh`**

```glsl
#version 330 compatibility

out vec2 uv;

void main() {
    gl_Position = ftransform();
    uv = gl_MultiTexCoord0.xy;
}
```

- `#version` has to be the first line. `330 compatibility` works on every computer that runs the game.
- `ftransform()` puts the corner where it belongs. Here the shape is a rectangle over the whole screen.
- `uv` says where on the screen we are: `0, 0` is the lower left corner, `1, 1` the upper right one. `out` hands it to the next file.

<!-- file: shaders/final.fsh -->
**`shaders/final.fsh`**

```glsl
#version 330 compatibility

uniform sampler2D colortex0;

in vec2 uv;

layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);
    color.rgb *= vec3(1.0, 0.8, 0.6);
}
```

- `uniform sampler2D colortex0` asks for the picture so far. The name says what you get.
- `in vec2 uv` receives what the other file handed over. Name and type must be the same in both.
- `texture(colortex0, uv)` reads the color at this place. `color` has four parts: red, green, blue and alpha, each from 0 to 1.
- The last line keeps red, and takes away some green and blue. The picture gets warmer.

Select the pack in the list and click **Apply**. The world is orange now.

**From here on, press R in the game after each change.** It loads the pack again.

## Step 3: A setting for the player

Nobody wants the picture to be this orange all the time. Settings are `#define` lines with a list of values. Put them into a file of their own,
so that several shaders can use them:

<!-- file: shaders/lib/settings.glsl -->
**`shaders/lib/settings.glsl`**

```glsl
#define WARMTH 0.25 // [0.00 0.25 0.50 0.75 1.00]
```

The list in the comment is what makes it a setting. Now use it in `final.fsh`:

<!-- file: shaders/final.fsh -->
**`shaders/final.fsh`**

```glsl
#version 330 compatibility

#include "/lib/settings.glsl"

uniform sampler2D colortex0;

in vec2 uv;

layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);
    vec3 warm = color.rgb * vec3(1.0, 0.8, 0.6);
    color.rgb = mix(color.rgb, warm, WARMTH);
}
```

- `#include` puts the text of the other file here. The path starts at `shaders`.
- `mix(a, b, x)` goes from `a` to `b`: with `x` at 0 you get `a`, at 1 you get `b`, and in between a blend.

Then say how the settings page looks, and give the setting a proper name:

<!-- file: shaders/shaders.properties -->
**`shaders/shaders.properties`**

```properties
screen=WARMTH
sliders=WARMTH
```

<!-- file: shaders/lang/en_us.lang -->
**`shaders/lang/en_us.lang`**

```properties
option.WARMTH=Warmth
option.WARMTH.comment=How warm the whole picture looks.
```

Press **R**, open the shader pack screen and click **Shader Pack Settings**. There is a slider now.

## Step 4: Draw the terrain yourself

So far you changed the finished picture. Now you draw the blocks. This pass runs for every corner and every pixel of the terrain.

<!-- file: shaders/gbuffers_terrain.vsh -->
**`shaders/gbuffers_terrain.vsh`**

```glsl
#version 330 compatibility

out vec2 uv;
out vec2 light;
out vec4 tint;

void main() {
    gl_Position = ftransform();
    uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    tint = gl_Color;
}
```

- `uv` is now a place in the block's texture.
- `light` holds two values from 0 to 1: `light.x` is the light of torches and other blocks, `light.y` the light of the sky.
- `tint` is the color of grass, leaves and water, and the dark corners between blocks.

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

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(gtexture, uv) * tint;
    if (color.a < alphaTestRef) discard;

    vec3 brightness = texture(lightmap, light).rgb;
    vec3 torch = mix(vec3(1.0), vec3(1.2, 0.9, 0.6), light.x);
    color.rgb *= brightness * torch;
}
```

- `gtexture` is the texture of the block, `lightmap` is Minecraft's table of light colors.
- `discard` drops a pixel. It makes the holes in leaves and grass.
- `/* RENDERTARGETS: 0 */` says that `color` goes to `colortex0`. It looks like a comment, but Visus reads it.
- `torch` is white in the dark and orange next to a torch.

One more line. A pack that draws terrain has to shade the sides of blocks itself. To let Minecraft do that for now, add `oldLighting`:

<!-- file: shaders/shaders.properties -->
**`shaders/shaders.properties`**

```properties
oldLighting=true

screen=WARMTH
sliders=WARMTH
```

Look at a torch at night. Its light is orange, and by day you still see a little of it around the torch.

The far end of the terrain now has a hard edge. Minecraft hides it in fog, and your own terrain shader does not draw fog. Step 6 brings it back.

## Step 5: Leaves that move

A vertex shader can move corners. For that it has to know which block it is drawing. You give blocks numbers of your own in
`block.properties`:

<!-- file: shaders/block.properties -->
**`shaders/block.properties`**

```properties
#if IRIS_TAG_SUPPORT >= 2
block.10001=%minecraft:leaves
#else
block.10001=oak_leaves spruce_leaves birch_leaves jungle_leaves acacia_leaves dark_oak_leaves mangrove_leaves cherry_leaves azalea_leaves flowering_azalea_leaves
#endif
```

`%minecraft:leaves` means every block with this tag, those of other mods too. Oculus and older Iris do not know tags, so they get the list.

Add a second setting, one that is only on or off:

<!-- file: shaders/lib/settings.glsl -->
**`shaders/lib/settings.glsl`**

```glsl
#define WARMTH 0.25 // [0.00 0.25 0.50 0.75 1.00]
#define WAVING_LEAVES // Leaves move in the wind.
```

The shader finds the number in `mc_Entity.x`:

<!-- file: shaders/gbuffers_terrain.vsh -->
**`shaders/gbuffers_terrain.vsh`**

```glsl
#version 330 compatibility

#include "/lib/settings.glsl"

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;

in vec2 mc_Entity;

out vec2 uv;
out vec2 light;
out vec4 tint;

void main() {
    uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    tint = gl_Color;

    // From the block to the camera's view, and from there to directions of the world.
    vec4 viewPosition = gl_ModelViewMatrix * gl_Vertex;
    vec3 position = (gbufferModelViewInverse * viewPosition).xyz;

#ifdef WAVING_LEAVES
    if (int(mc_Entity.x + 0.5) == 10001) {
        vec3 world = position + cameraPosition;
        float wave = sin(frameTimeCounter * 2.0 + world.x + world.y + world.z);
        position.xz += wave * 0.05 * light.y;
    }
#endif

    gl_Position = gl_ProjectionMatrix * gbufferModelView * vec4(position, 1.0);
}
```

- `frameTimeCounter` counts seconds, so `sin(...)` goes up and down with time.
- The place in the world is part of the sum. Without it, all leaves would move the same way.
- `light.y` keeps leaves still where no sky light reaches them, for example in a cave.
- `#ifdef` keeps the lines only while the setting is on.

Name the setting and put it on the page:

<!-- file: shaders/shaders.properties -->
**`shaders/shaders.properties`**

```properties
oldLighting=true

screen=WARMTH WAVING_LEAVES
sliders=WARMTH
```

<!-- file: shaders/lang/en_us.lang -->
**`shaders/lang/en_us.lang`**

```properties
option.WARMTH=Warmth
option.WARMTH.comment=How warm the whole picture looks.
option.WAVING_LEAVES=Waving Leaves
option.WAVING_LEAVES.comment=Leaves move in the wind.
```

## Step 6: Fog

Fog needs to know how far away a pixel is. The **depth buffer** `depthtex0` holds that, as a number from 0 (near) to 1 (far or sky). A `composite`
pass can read it once the world is drawn. Its vertex shader is the same as in `final`:

<!-- file: shaders/composite.vsh -->
**`shaders/composite.vsh`**

```glsl
#version 330 compatibility

out vec2 uv;

void main() {
    gl_Position = ftransform();
    uv = gl_MultiTexCoord0.xy;
}
```

<!-- file: shaders/composite.fsh -->
**`shaders/composite.fsh`**

```glsl
#version 330 compatibility

#include "/lib/settings.glsl"

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform mat4 gbufferProjectionInverse;
uniform vec3 fogColor;
uniform float far;

in vec2 uv;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);

    float depth = texture(depthtex0, uv).r;
    if (depth == 1.0) return; // the sky

    // From the screen back to a place in front of the camera, in blocks.
    vec4 place = gbufferProjectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    float blocksAway = length(place.xyz / place.w);

    float fog = smoothstep(far * FOG_START, far, blocksAway);
    color.rgb = mix(color.rgb, fogColor, fog);
}
```

- The numbers in the depth buffer are not blocks. `gbufferProjectionInverse` turns them into a place in front of the camera, and its length is the
  distance.
- `far` is the render distance in blocks, so the fog fits every setting.
- `smoothstep(a, b, x)` is 0 before `a`, 1 after `b`, and rises softly in between.

<!-- file: shaders/lib/settings.glsl -->
**`shaders/lib/settings.glsl`**

```glsl
#define WARMTH 0.25 // [0.00 0.25 0.50 0.75 1.00]
#define WAVING_LEAVES // Leaves move in the wind.
#define FOG_START 0.50 // [0.00 0.25 0.50 0.75 0.90]
```

<!-- file: shaders/shaders.properties -->
**`shaders/shaders.properties`**

```properties
oldLighting=true

screen=WARMTH FOG_START WAVING_LEAVES
sliders=WARMTH FOG_START
```

<!-- file: shaders/lang/en_us.lang -->
**`shaders/lang/en_us.lang`**

```properties
option.WARMTH=Warmth
option.WARMTH.comment=How warm the whole picture looks.
option.WAVING_LEAVES=Waving Leaves
option.WAVING_LEAVES.comment=Leaves move in the wind.
option.FOG_START=Fog Start
option.FOG_START.comment=Where the fog begins, as a part of the render distance.
```

That is the finished pack.

## When something goes wrong

Everybody forgets a semicolon. Take one away in `composite.fsh`, press **R**, and the chat names the file and the line. The game goes on
without shaders until the pack works again.

```
/composite.fsh:19: missing ';' at 'float'
```

The line is the one where the compiler stumbled. The mistake is often in the line before it, as here: the semicolon belongs at the end of
line 17.

If the pack loads but looks wrong, look into its buffers:

```
/visus view depthtex0
/visus view colortex0
/visus view off
```

| What you see | Look at this first |
|---|---|
| The pack is not in the list | The folder `shaders` is missing, or it is one folder too deep |
| Nothing changes | Is the pack selected and are shaders on (**K**)? Did you press **R**? |
| A black picture | `/visus view colortex0`. If it is right, the mistake is in `final` |
| Leaves and grass have black squares | The `discard` line in `gbuffers_terrain.fsh` |
| Flat blocks without shading | `oldLighting=true` in `shaders.properties` |
| A setting is not on the page | Its list of values in `[ ]`, and its name in `screen` |

[Debugging](debugging.md) has the rest.

## Where to go from here

- **[Recipes](recipes.md):** shadows, a second buffer, day and night, compute shaders. Each one works on top of this pack.
- **[Uniforms](uniforms.md)** and **[properties](properties.md):** what else you can ask for.
- **Read other packs,** but look at their license before you copy from them. This example is free to use (MIT).
