// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.bridge;

/**
 * Material ids ({@code mc_Entity}) for blocks a pack's {@code block.properties} does not know. Ids are namespaced
 * block ids such as {@code "minecraft:oak_leaves"}. Tags are not accepted: they are not bound yet when Visus builds
 * the pipeline at the title screen.
 */
public interface MaterialIdAssist {
	/**
	 * Gives every state of {@code block} the id the pack assigns to the default state of {@code referenceBlock}, so for
	 * example modded leaves get the pack's own waving. Nothing happens if the pack maps neither.
	 *
	 * <ul>
	 *   <li>{@link Policy#ASSIST}: only states of {@code block} the pack leaves unmapped.</li>
	 *   <li>{@link Policy#OVERRIDE}: every state of {@code block}, replacing the pack's id.</li>
	 *   <li>{@link Policy#DEFER}: recorded only.</li>
	 * </ul>
	 */
	void mapLike(String owner, String block, String referenceBlock, Policy policy);
}
