// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.bridge;

/**
 * Shader pack option values supplied by a mod. They are applied each time a pack loads, before its sources are
 * preprocessed, and are never written to the pack's option file. An option a pack does not have is ignored.
 */
public interface PackOptionOverrides {
	/**
	 * Sets {@code option} to {@code value} for every pack that has that option.
	 *
	 * <ul>
	 *   <li>{@link Policy#ASSIST}: only when the player has not set the option; it stays editable.</li>
	 *   <li>{@link Policy#OVERRIDE}: always; the option is shown locked, naming {@code owner}.</li>
	 *   <li>{@link Policy#DEFER}: recorded only.</li>
	 * </ul>
	 *
	 * @param owner your mod id, shown to the player
	 * @param value {@code "true"}/{@code "false"} for a boolean option, otherwise one of the option's values
	 */
	void set(String owner, String option, String value, Policy policy);

	/** Removes every override {@code owner} set. Takes effect at the next pack load. */
	void clear(String owner);
}
