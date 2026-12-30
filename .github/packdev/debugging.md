# Debugging

| What is wrong | Start with |
|---|---|
| The pack does not load | The [error](#errors) in the chat. It names the file and the line |
| The picture is wrong | [`/visus view`](#visus-view), pass by pass, until you find the first buffer that is wrong |
| The game is slow | [`/visus timings`](#visus-timings). Work on the pass at the top |
| It works for you and not for somebody else | Ask them for a [`/visus dump`](#visus-dump) |

## Errors

Visus joins the included files, runs the preprocessor and rewrites the result for OpenGL 3.3 core before the driver sees it. A
driver's error therefore names a line that is in none of the pack's files. When a pack fails, Visus looks for the line that was
written:

```
/lib/lighting.glsl:48  mismatched input ';' expecting ')'
    float shade = max(dot(normal, light), 0.0;
```

- An error in the grammar is found before the driver sees the program. File and line are exact.
- An error from the driver is about the rewritten program. Visus looks for the statement that is most like it, and says
  **probably**. Below it is the line as it was sent to the driver.

The first one is in the chat. All of them are in the log after `[pack error]`, and on the error screen while debug mode is on.

## Commands

They work while a pack is on. Until one is used, they cost nothing.

### /visus timings

Shows how long the GPU works on each part of the frame, the most expensive first, as average and highest of the last 120 frames.
Passes have the names of their files. Parts of the shadow map count as `shadow`, except for `shadowcomp`. `other` is what
belongs to no part, such as clearing buffers.

The parts add up to the total. A GPU works on several things at once, so time can move between neighbours. Compare two versions
of a pass by the total as well. Use the command again to turn it off.

### /visus view

Shows a buffer in place of the picture:

```
/visus view colortex2
/visus view colortex2 a
/visus view colortex0 rgb 0 8
/visus view depthtex1
/visus view shadowtex0
/visus view off
```

- The buffer is shown as the last pass left it.
- Channels are `rgb`, `r`, `g`, `b` and `a`. The two numbers are the values shown as black and white; without them 0 and 1.
- `depthtex` buffers show distance: black is near, white is the render distance. Give two numbers to see the raw value.
- `colortex16` and above belong to a mod for distant terrain, not to the pack.
- Magenta is a value that is not a number, or infinite.

**An example.** The whole picture is black with a pack that has `gbuffers_terrain`, `composite` and `final`:

1. `/visus view depthtex0` shows the shapes of the world, so it was drawn.
2. `/visus view colortex0` is black. So the mistake is not in `final`.
3. Rename `composite.fsh` and press **R**. The picture is back, so `composite` is the one.
4. Its last line reads `color.rgb *= fog;` where it should mix. With fog at 0, everything is black.

A value that has no buffer can be looked at in the picture itself. Write it into the color at the end of `final.fsh`, for a moment:

```glsl
color.rgb = vec3(light.x, light.y, 0.0);    // red: block light, green: sky light
```

Magenta usually comes from one of these. The right column gives the same picture without the bad value:

| Can go wrong | Safe |
|---|---|
| `pow(x, 2.2)` with `x` below 0 | `pow(max(x, 0.0), 2.2)` |
| `normalize(v)` with a `v` of length 0 | `v / max(length(v), 0.0001)` |
| `a / b` with a `b` of 0 | `a / max(b, 0.0001)` when `b` is never below 0 |
| `sqrt(x)`, `log(x)` with `x` below 0 | `sqrt(max(x, 0.0))`, `log(max(x, 0.0001))` |

### /visus dump

Loads the pack again and writes to `visus-dump/<pack>-<time>/` in the game folder:

- each program as it is sent to the driver
- `info.txt`: versions, graphics driver, changed options, feature flags, buffers with format and size, all macros, and the errors
  if the pack failed

It has no player name and no path outside the game folder, so it can be attached to a bug report.

## Debug mode

Press Ctrl + D on the shader pack screen, or set `enableDebugOptions=true` in `config/oculus.properties`. Then:

- each program is written to `patched_shaders` in the game folder with every load, and one that cannot be read as `errored_...`
- a pack that fails opens a screen with the whole error
- OpenGL errors go to the log
- **RenderDoc and similar tools** show the names of passes, buffers and programs. Without debug mode they show numbers

## What the rewriting does

- Comments and formatting are gone, and `#define` and `#if` are resolved.
- `gl_Vertex`, `gl_ModelViewMatrix`, `varying`, `texture2D` and other old names are replaced.
- Functions nothing calls are removed. Not in debug mode.
- An input that the stage before does not write is added there with a default value. A wrong type is corrected.
- `const` is removed where a value depends on a `const` parameter, because some drivers refuse it.

A program needs a `#version` line. Names that start with `iris_`, and `irisMain`, are not allowed.
