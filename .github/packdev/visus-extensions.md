# Visus extensions

Things a pack can use here that Oculus 1.8.0 does not have. Block tags and `weather` are the same as in newer Iris, so a pack
needs one version for both.

## Block tags

Since 0.17.0. A word with `%` in `block.properties` stands for all blocks with that tag, those of other mods too:

```properties
#if IRIS_TAG_SUPPORT >= 2
block.10001=%minecraft:leaves
block.10002=%logs %forge:ores/iron
block.10003=%minecraft:candles:lit=true
#endif
block.10004=cherry_leaves
```

A shader sees only the number, whether it came from a name or a tag:

```glsl
in vec2 mc_Entity;                          // gbuffers_terrain.vsh
bool leaves = int(mc_Entity.x + 0.5) == 10001;
```

- Without a namespace, `minecraft` is meant.
- A block that is named itself keeps that id, wherever the line is. Here cherry leaves are 10004.
- A block in several tags gets the id of the first line.
- Tags belong to the world. They are read again when a world or server sends them.
- Older loaders do not know `%`, so keep the `#if`.

## Weather

Since 0.17.0. `weather=false` turns off vanilla's rain and snow, for packs that draw their own. A second word does the same for the
splashes and the smoke on the ground:

```properties
iris.features.optional=CAN_DISABLE_WEATHER
weather=false false
```

The sound stays. `rainStrength` and `wetness` do not change, so your own rain can use them:

```glsl
#ifdef IRIS_FEATURE_CAN_DISABLE_WEATHER
    color.rgb = mix(color.rgb, rainColor, rainStrength * rainShape(uv, frameTimeCounter));
#endif
```

`rainColor` and `rainShape` are yours to write.

## Shaders of other mods

Some mods draw with their own core shaders, such as an energy field or a portal. Oculus does not draw these under a pack. Visus lets the
player choose with `modShaders.mode` in `config/visus.properties`:

| Way | What happens |
|---|---|
| `pack` (default) | The pack's program for that kind of geometry draws it, with the pack's light and fog |
| `own` | The mod's shader draws it into a layer that is laid over the picture after the `final` pass |
| `off` | It is not drawn |

A pack does not have to do anything for this. With `pack`, the geometry reaches the program that vanilla geometry of the same vertex
format would use.

## Tools

`/visus timings`, `/visus view` and `/visus dump`, and errors that name the pack's own file and line:
[Debugging](debugging.md).
