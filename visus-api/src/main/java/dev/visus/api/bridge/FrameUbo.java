// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.bridge;

/**
 * A uniform buffer binding reserved for a mod, declared into the pack programs that receive that mod's
 * {@link VertexSnippet}s. Bind the buffer yourself: {@code glBindBufferBase(GL_UNIFORM_BUFFER, binding, buffer)}.
 * Reserve on the render thread once the game window exists (for example from the first reload listener call).
 */
public interface FrameUbo {
	/**
	 * Reserves a binding for the block, counting down from {@code GL_MAX_UNIFORM_BUFFER_BINDINGS - 1}. Asking again with
	 * the same owner and block name returns the same binding.
	 *
	 * @param blockName   the GLSL block name, for example {@code "AtmosFrame"}
	 * @param declaration the full std140 block declaration, for example
	 *                    {@code "layout(std140) uniform AtmosFrame { vec4 atmos_time; };"}
	 * @return the binding index
	 * @throws IllegalStateException before the render system has started (the binding limit is read from the GL
	 *                               driver), or when no binding is left
	 */
	int reserve(String owner, String blockName, String declaration);
}
