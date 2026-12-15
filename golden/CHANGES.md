# Intended differences in transformed GLSL (T1)

The rule: transformed GLSL must be identical to Oculus 1.8.0 unless the difference is listed here.

**Format:** one line per program file, with its name taken from `patched_shaders/` and the leading counter
removed. Read by `docs/Testing/Scripts/golden/diff_dumps.py --allow golden/CHANGES.md`.

```
ALLOW <program-file-name> <release> <reason>
```

The name may be a glob pattern. An allowed name may differ, or exist in only one of the two dumps.

## Listed differences
```
ALLOW *_sodium* 0.6.0 Light mask (architecture §4.8): Sodium terrain vertex programs read a_LightCoord & 0xFF, and the high byte of each light axis is exposed as atmos_LightHue. Vanilla light values are below 256, so pack output is unchanged. Core packs' vaUV2 now reads the masked _vert_tex_light_coord.
ALLOW *_flw_pipeline_* 0.2.0 V-16: the irisflw (Oculus Flywheel Compat) programs, main and shadow pass, are now written to the dump. Oculus failed to write them because their names contain '/'. They come from irisflw, not from the pack.
```

## Changed GLSL that is not in the dumps
These are Visus's own internal programs. They are not pack programs, so `patched_shaders/` does not contain them.
- **0.6.0, built-in default terrain shader (`SodiumTerrainPipeline`, light mask).** Used when a pack has no terrain
  program. It masks `a_LightCoord & 0xFF` like the transformed programs.
- **0.2.0, `centerDepth.fsh` (V-02).** NaN or Inf in the current depth, the previous smoothed depth or the decay is replaced
  before the `mix()`. The decay factor is clamped to [0, 1]. Finite inputs give the same `centerDepthSmooth` as Oculus 1.8.0.

## 0.9.2 (unreleased, 2026-12-13): declaration order is source order
- `CompatibilityTransformer.transformGrouped` (missing `out` declarations injected into the previous stage) and
  `transformFragmentCore` (`outColorN` layout declarations) walked glsl-transformer's node index, whose order follows
  identity hash codes. The same pack could get its injected declarations in a different order from one launch to the
  next (shown by `TransformDeterminismTest`; seen on the tess + geometry case). Both now walk the translation unit in
  source order. Only programs where more than one declaration is injected change; the GLSL means the same.

## 0.9.5 (unreleased, 2026-12-13): entity info through tessellation and geometry stages
- `EntityPatcher.patchEntityId` (packs whose entity programs have tessellation or geometry stages and read `entityId`,
  `blockEntityId` or `currentRenderedItemId`):
  - tessellation control: reads `iris_entityInfo[gl_InvocationID]` (was the undeclared `iris_EntityInfo[...]`);
  - tessellation evaluation: reads `iris_entityInfoTCS[0]` (was the undeclared `iris_EntityInfoTCS[0]`);
  - geometry after tessellation: reads `iris_entityInfoTES[0]` (was the undeclared `iris_entityInfo[0]`);
  - fragment after geometry: the input is `iris_entityInfoGS`, the name the geometry stage writes (was
    `iris_EntityInfoGS`, which did not link).
  These programs failed to compile or link before; programs without those stages are unchanged. Determinism manifest:
  `vanilla_entity_geometry`, `vanilla_entity_tessellation` and `vanilla_entity_tess_geometry` changed, nothing else.

## 0.9.7 (unreleased, 2026-12-14): core-profile Distant Horizons programs
- `TransformPatcher`: DH terrain and generic programs written as `#version 150` or later, or with the `core` profile,
  take the DH transforms in the core branch too. They failed with "Unknown patch type" before, so there was no output
  to compare. Programs that transformed before are unchanged.
- Determinism manifest: `dh_terrain_core` and `dh_generic_core` added; every existing line is identical.
