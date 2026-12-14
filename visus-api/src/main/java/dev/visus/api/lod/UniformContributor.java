// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.lod;

/**
 * Adds defines and uniforms to every pack program, for example {@code VOXY} and the LOD projection matrices. Asked on
 * every pack load. Both methods have empty defaults.
 *
 * <p><b>Precedence (revision 3).</b> When two contributors add a uniform or sampler of the same name, the one
 * registered first keeps it and the later one is skipped, with one log line per pack load. Visus registers its own
 * Distant Horizons adapter first, and it claims the {@code dh*} uniforms and {@code dhDepthTex*} samplers only while
 * Distant Horizons is installed. So a mod that stands in for Distant Horizons gets those names exactly when Distant
 * Horizons is absent. Visus's built-in defaults for those names (zeros when Distant Horizons is absent) are added only
 * when no contributor claims them.
 */
public interface UniformContributor {
	/** Adds preprocessor defines to every pack program. */
	default void defines(DefineSink sink) {
	}

	/** Adds uniforms and samplers to every pack program. */
	default void uniforms(UniformSink sink) {
	}
}
