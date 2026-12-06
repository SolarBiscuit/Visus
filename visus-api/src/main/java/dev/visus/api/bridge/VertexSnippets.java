// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.bridge;

/** Adds {@link VertexSnippet}s to shader pack terrain vertex programs. */
public interface VertexSnippets {
	/**
	 * <ul>
	 *   <li>{@link Policy#ASSIST}: skipped in programs whose vertex source contains the snippet's pack marker.</li>
	 *   <li>{@link Policy#OVERRIDE}: added to every terrain vertex program.</li>
	 *   <li>{@link Policy#DEFER}: recorded only.</li>
	 * </ul>
	 */
	void add(String owner, VertexSnippet snippet, Policy policy);
}
