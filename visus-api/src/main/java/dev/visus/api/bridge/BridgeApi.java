// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.bridge;

/**
 * Capabilities for mods that cooperate with shader packs instead of drawing with them (API revision 2). Register
 * during mod construction or client setup; a registration made after a pack has loaded reloads it at the next frame
 * boundary.
 */
public interface BridgeApi {
	PackOptionOverrides options();

	MaterialIdAssist materials();

	VertexSnippets snippets();

	FrameUbo frameUbo();
}
