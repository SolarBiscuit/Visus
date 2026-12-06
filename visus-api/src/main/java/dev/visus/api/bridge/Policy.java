// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.bridge;

/**
 * How a bridge registration relates to the shader pack and the player, chosen per registration by the calling mod.
 */
public enum Policy {
	/** Registered for diagnostics only: the pack and the player decide, and Visus changes nothing. */
	DEFER,
	/** Fills gaps only: applies where neither the pack nor the player has decided. */
	ASSIST,
	/** Takes precedence over the pack and the player. Options set this way are shown locked. */
	OVERRIDE
}
