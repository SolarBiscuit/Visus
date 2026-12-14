// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.lod;

/** Writes a value into an int array that the caller owns and reuses. Revision 3. */
@FunctionalInterface
public interface IntArraySource {
	void write(int[] dst);
}
