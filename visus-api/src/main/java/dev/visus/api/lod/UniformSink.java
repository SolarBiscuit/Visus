// SPDX-License-Identifier: MIT
// Copyright (c) 2026 SolarBiscuit. Part of visus-api; see visus-api/LICENSE.
package dev.visus.api.lod;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

/**
 * Receives uniforms; see {@link UniformContributor#uniforms}. Value sources are called when the uniform is uploaded,
 * at the given frequency, and must not allocate. A value is uploaded only when it differs from the last upload.
 *
 * <p>Only Visus implements this interface. The methods marked "revision 3" exist on Visus builds whose
 * {@link dev.visus.api.VisusApi#revision()} is 3 or more; check that before calling them.
 */
public interface UniformSink {
	/** A {@code mat4}. The source writes 16 floats, column-major, into the array it is given. */
	void mat4(String name, UpdateFrequency frequency, FloatArraySource value);

	/** A {@code mat3}. The source writes 9 floats, column-major. Revision 3. */
	void mat3(String name, UpdateFrequency frequency, FloatArraySource value);

	/** A {@code vec2}. The source writes 2 floats. Revision 3. */
	void vec2(String name, UpdateFrequency frequency, FloatArraySource value);

	/** A {@code vec3}. The source writes 3 floats into the array it is given. */
	void vec3(String name, UpdateFrequency frequency, FloatArraySource value);

	/** A {@code vec4}. The source writes 4 floats. Revision 3. */
	void vec4(String name, UpdateFrequency frequency, FloatArraySource value);

	/** An {@code ivec2}. The source writes 2 ints. Revision 3. */
	void ivec2(String name, UpdateFrequency frequency, IntArraySource value);

	/** An {@code ivec3}. The source writes 3 ints. Revision 3. */
	void ivec3(String name, UpdateFrequency frequency, IntArraySource value);

	/** An {@code ivec4}. The source writes 4 ints. Revision 3. */
	void ivec4(String name, UpdateFrequency frequency, IntArraySource value);

	/** A {@code float}. */
	void float1(String name, UpdateFrequency frequency, DoubleSupplier value);

	/** An {@code int}. */
	void int1(String name, UpdateFrequency frequency, IntSupplier value);

	/** A {@code bool} (uploaded as an int, 1 or 0). Revision 3. */
	void bool1(String name, UpdateFrequency frequency, BooleanSupplier value);

	/** A sampler bound to the texture the supplier returns when the program is used. */
	void sampler(String name, IntSupplier glTexture);
}
