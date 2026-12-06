// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.bridge;

import java.util.List;

/**
 * GLSL run in shader pack terrain vertex programs (main pass and shadow pass) right after the vertex inputs are
 * decoded, so it may change {@code _vert_position} and the other {@code _vert_*} values the pack reads.
 *
 * <p>It only runs for vertices whose mesh bits (bits 3 to 7 of the terrain material byte) intersect
 * {@link #meshMask()}, or for every vertex when the mask is 0. Entity, vanilla and LOD programs are not affected.
 *
 * @param id           unique within the owner; becomes part of a GLSL function name, so letters, digits and {@code _}
 * @param declarations global GLSL added before the snippet, one complete declaration per entry (a function, a
 *                     constant or a variable); may be empty
 * @param body         statements of the snippet function
 * @param meshMask     the mesh bits (1 to 31, applied to bits 3 to 7) this snippet is for, or 0 for every vertex
 * @param packMarker   an identifier that, when present in a pack's vertex source, means the pack already does this
 *                     itself; with {@link Policy#ASSIST} the snippet is then skipped. Empty for none.
 */
public record VertexSnippet(String id, List<String> declarations, String body, int meshMask, String packMarker) {
	public VertexSnippet {
		if (id == null || !id.matches("[A-Za-z0-9_]+")) {
			throw new IllegalArgumentException("snippet id must be letters, digits or _: " + id);
		}
		if (packMarker != null && !packMarker.isEmpty() && !packMarker.matches("[A-Za-z_][A-Za-z0-9_]*")) {
			throw new IllegalArgumentException("packMarker must be a GLSL identifier: " + packMarker);
		}
		if (meshMask < 0 || meshMask > 31) {
			throw new IllegalArgumentException("meshMask must be 0..31: " + meshMask);
		}
		declarations = declarations == null ? List.of() : List.copyOf(declarations);
		body = body == null ? "" : body;
		packMarker = packMarker == null ? "" : packMarker;
	}
}
