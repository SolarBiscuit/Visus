# Visus (Forge 1.20.1 shader mod, fork of Oculus 1.8.0)

Start here, then read only what your task needs:
- `docs/VISUS-ROADMAP.md`: the "Standing context" block, then the capsule for your release
- `docs/VISUS-ARCHITECTURE.md`: only the sections (A§n) your capsule lists
- `docs/MOD-INCOMPATIBILITY.md`: blocked, superseded and conditional mods, with workarounds. Update it with any `mods.toml` guard.
- `docs/Testing/TESTING.md`: how to test; then the runbook for your tier in `docs/Testing/Runbooks/` and the `LESSONS.md` entries it lists.
- `docs/Research/README.md`: index of all research. Verdicts are in Architecture Appendix A, A.2 and A.3; do not re-read the research files.
- `referencemods/`: the Oculus 1.8.0 jar and the add-on jars, used only for comparison and golden references

## Decisions (2026-11-06)
- Fork and re-architect Oculus 1.8.0. Licence: the jar is AGPL-3.0-only (because glsl-transformer is AGPL); files from Oculus/Iris stay LGPL-3.0-only (`docs/spikes/licences.md`). Keep `net.irisshaders.*` shapes listed in `abi/abi-freeze.txt`.
- Mod ids: alias `oculus` (FIRST `[[mods]]` entry; 1.8.100 since 0.4.0, when the compile service absorbed RatOpt `oculus_shaders`; it was 1.8.0 before) and `visus`, `provides=["iris"]` (a no-op on FML 47).
- Visus absorbs irisflw, oculusparticlefix, GeckoLibOculusCompat, RatOpt `oculus_shaders` and CoO `[oculus]`.
- NeoVoxy is co-developed against `dev.visus.api.lod`. Release them in lockstep.
- `visus-api` is MIT and written from scratch. No Oculus-derived code or GLSL goes in it.

## Never
- Ship `assets/sodium/shaders/blocks/block_layer_opaque.vsh` (it disables AtmospheraLib terrain features).
- Remove or change a member in `abi/abi-freeze.txt` without a dated note naming the dependent that moved off it.
- Change transformed GLSL without listing the change in `golden/CHANGES.md`.
- Keep a nullable pipeline field in a mixin. Use the accessor that cannot return null.
- Call `sun.misc.Unsafe` directly, or allocate on hot render paths.

## Versioning (global rule)
- +0.0.1 for each rebuilt change.
- +0.1.0 when a change adds or removes 500+ lines (patch resets to 0).
- 1.0.0 only when the user asks.
- Record every bump in `CHANGELOG.md` (`## x.y.z (date)`, with "Measured:" lines for performance work).
- Then refresh the roadmap header: `python -I docs/Testing/Scripts/stats/update_stats.py`.

## Testing
- Tiers T0–T5 are in the roadmap ("Test tiers") and A§9; the workflow, runbooks, scripts and lessons are in `docs/Testing/`.
- Reuse a runbook before writing a new test; record any mistake that cost time in `docs/Testing/LESSONS.md` the same session.
- Scripts: test, bench and doc scripts live in `docs/Testing/Scripts/` (local only); build inputs Gradle reads live in the tracked `buildtools/`.
- Haiku 5.5: T0, T1, T2 and log triage.
- Sonnet 5.5: T3, T4, T5 and fixes that come with a failing test.
- Opus: transformer, IR, GL lifecycle, API design.
- clientbench noise is ±5–6 %. Only trust differences of 8–10 % or more, from ≥ 3 alternating runs per side.
- After every in-game test, give the GPU a cooldown: 3 min after a run shorter than 10 min, 4 min after a longer one. `bench.py run` does this for you; never pass `--no-cooldown` for a real batch.
- T1: wait for `results/<tag>/summary.json` before comparing a dump. Bench copies `patched_shaders/` before it writes the summary.
