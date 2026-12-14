package dev.visus.api.impl;

import dev.visus.Visus;
import dev.visus.api.lod.DefineSink;
import dev.visus.api.lod.FloatArraySource;
import dev.visus.api.lod.IntArraySource;
import dev.visus.api.lod.UniformContributor;
import dev.visus.api.lod.UniformSink;
import dev.visus.api.lod.UpdateFrequency;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.gl.uniform.LocationalUniformHolder;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.gl.uniform.UniformType;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.helpers.StringPair;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

/**
 * Feeds {@link UniformContributor}s into Iris's define list, uniform holders and sampler holders.
 *
 * <p><b>First claim wins.</b> When two contributors add the same uniform or sampler name, the one registered first
 * keeps it. Without this, a uniform went to the first (Iris's holder ignores a second location for a name, with a
 * warning per program) and a sampler to the last (each name got its own texture unit and the last upload won), so a
 * Distant Horizons stand-in and Distant Horizons itself split the {@code dh*} names between them.
 *
 * <p>Sampler names a contributor gives the same supplier object share one texture unit, as Iris's own multi-name
 * samplers do.
 */
final class ContributorBridge {
	/** Names already reported as contested, so each is logged once per pack load. */
	private static final Set<String> REPORTED = new HashSet<>();

	private ContributorBridge() {
	}

	/** Forgets the reported conflicts; called when a pipeline is built. */
	static void resetReports() {
		synchronized (REPORTED) {
			REPORTED.clear();
		}
	}

	private static void contested(String name, UniformContributor loser) {
		synchronized (REPORTED) {
			if (!REPORTED.add(name)) return;
		}
		Visus.LOGGER.info("[api] {} is added by more than one contributor; {} skips it (the first registered keeps it)",
			name, loser.getClass().getName());
	}

	/** Appends every contributor's defines, as {@code StandardMacros} writes its own ({@code key, ""} for a flag). */
	static void defines(UniformContributor[] contributors, List<StringPair> out) {
		DefineSink sink = new DefineSink() {
			@Override
			public void define(String name) {
				out.add(new StringPair(name, ""));
			}

			@Override
			public void define(String name, String value) {
				out.add(new StringPair(name, value));
			}
		};
		for (UniformContributor contributor : contributors) {
			try {
				contributor.defines(sink);
			} catch (RuntimeException e) {
				Visus.LOGGER.error("[api] A uniform contributor ({}) failed while adding defines", contributor.getClass().getName(), e);
			}
		}
	}

	/** Every uniform and sampler name the contributors add, in order. Pack-load time only. */
	static Set<String> claimedNames(UniformContributor[] contributors) {
		Set<String> names = new LinkedHashSet<>();
		NameSink sink = new NameSink() {
			@Override
			void accept(String name) {
				names.add(name);
			}
		};
		for (UniformContributor contributor : contributors) {
			try {
				contributor.uniforms(sink);
			} catch (RuntimeException e) {
				Visus.LOGGER.error("[api] A uniform contributor ({}) failed while listing its uniforms", contributor.getClass().getName(), e);
			}
		}
		return names;
	}

	/** Adds every contributor's uniforms to a holder (called while Iris builds its common uniforms). */
	static void uniforms(UniformContributor[] contributors, UniformHolder holder) {
		Set<String> seen = new HashSet<>();
		for (UniformContributor contributor : contributors) {
			try {
				contributor.uniforms(new UniformTarget(holder, seen, contributor));
			} catch (RuntimeException e) {
				Visus.LOGGER.error("[api] A uniform contributor ({}) failed while adding uniforms", contributor.getClass().getName(), e);
			}
		}
	}

	/** Adds every contributor's samplers to a program's sampler holder (at the end, as Oculus adds the DH samplers). */
	static void samplers(UniformContributor[] contributors, SamplerHolder samplers) {
		Set<String> seen = new HashSet<>();
		for (UniformContributor contributor : contributors) {
			Map<IntSupplier, List<String>> groups = new LinkedHashMap<>();
			NameSink sink = new NameSink() {
				@Override
				public void sampler(String name, IntSupplier glTexture) {
					if (!seen.add(name)) {
						contested(name, contributor);
						return;
					}
					groups.computeIfAbsent(glTexture, k -> new ArrayList<>(2)).add(name);
				}

				@Override
				void accept(String name) {
				}
			};
			try {
				contributor.uniforms(sink);
			} catch (RuntimeException e) {
				Visus.LOGGER.error("[api] A uniform contributor ({}) failed while adding samplers", contributor.getClass().getName(), e);
				continue;
			}
			groups.forEach((texture, names) -> samplers.addDynamicSampler(texture, names.toArray(String[]::new)));
		}
	}

	private static UniformUpdateFrequency map(UpdateFrequency frequency) {
		return switch (frequency) {
			case ONCE -> UniformUpdateFrequency.ONCE;
			case PER_TICK -> UniformUpdateFrequency.PER_TICK;
			case PER_FRAME -> UniformUpdateFrequency.PER_FRAME;
		};
	}

	/** A sink that only sees names: every uniform method calls {@link #accept}, and so does {@link #sampler}. */
	private abstract static class NameSink implements UniformSink {
		abstract void accept(String name);

		@Override
		public void mat4(String name, UpdateFrequency frequency, FloatArraySource value) {
			accept(name);
		}

		@Override
		public void mat3(String name, UpdateFrequency frequency, FloatArraySource value) {
			accept(name);
		}

		@Override
		public void vec2(String name, UpdateFrequency frequency, FloatArraySource value) {
			accept(name);
		}

		@Override
		public void vec3(String name, UpdateFrequency frequency, FloatArraySource value) {
			accept(name);
		}

		@Override
		public void vec4(String name, UpdateFrequency frequency, FloatArraySource value) {
			accept(name);
		}

		@Override
		public void ivec2(String name, UpdateFrequency frequency, IntArraySource value) {
			accept(name);
		}

		@Override
		public void ivec3(String name, UpdateFrequency frequency, IntArraySource value) {
			accept(name);
		}

		@Override
		public void ivec4(String name, UpdateFrequency frequency, IntArraySource value) {
			accept(name);
		}

		@Override
		public void float1(String name, UpdateFrequency frequency, DoubleSupplier value) {
			accept(name);
		}

		@Override
		public void int1(String name, UpdateFrequency frequency, IntSupplier value) {
			accept(name);
		}

		@Override
		public void bool1(String name, UpdateFrequency frequency, BooleanSupplier value) {
			accept(name);
		}

		@Override
		public void sampler(String name, IntSupplier glTexture) {
			accept(name);
		}
	}

	/** Registers one contributor's uniforms into a holder, skipping names an earlier contributor took. */
	private static final class UniformTarget implements UniformSink {
		private final UniformHolder holder;
		private final Set<String> seen;
		private final UniformContributor contributor;

		UniformTarget(UniformHolder holder, Set<String> seen, UniformContributor contributor) {
			this.holder = holder;
			this.seen = seen;
			this.contributor = contributor;
		}

		private boolean claim(String name) {
			if (seen.add(name)) return true;
			contested(name, contributor);
			return false;
		}

		private LocationalUniformHolder locational(String name) {
			if (holder instanceof LocationalUniformHolder locational) return locational;
			// Every holder Visus builds pack programs with is locational; another mod's holder may not be.
			Visus.LOGGER.warn("[api] {} cannot be added to a {}", name, holder.getClass().getName());
			return null;
		}

		@Override
		public void mat4(String name, UpdateFrequency frequency, FloatArraySource value) {
			if (!claim(name)) return;
			float[] scratch = new float[16];
			Matrix4f matrix = new Matrix4f();
			holder.uniformMatrix(map(frequency), name, () -> {
				value.write(scratch);
				return matrix.set(scratch);
			});
		}

		@Override
		public void vec3(String name, UpdateFrequency frequency, FloatArraySource value) {
			if (!claim(name)) return;
			float[] scratch = new float[3];
			Vector3f vector = new Vector3f();
			holder.uniform3f(map(frequency), name, () -> {
				value.write(scratch);
				return vector.set(scratch[0], scratch[1], scratch[2]);
			});
		}

		private void floats(String name, UpdateFrequency frequency, UniformType type, FloatArraySource value) {
			if (!claim(name)) return;
			LocationalUniformHolder target = locational(name);
			if (target != null) target.uniformFloats(map(frequency), name, type, value::write);
		}

		private void ints(String name, UpdateFrequency frequency, UniformType type, IntArraySource value) {
			if (!claim(name)) return;
			LocationalUniformHolder target = locational(name);
			if (target != null) target.uniformInts(map(frequency), name, type, value::write);
		}

		@Override
		public void mat3(String name, UpdateFrequency frequency, FloatArraySource value) {
			floats(name, frequency, UniformType.MAT3, value);
		}

		@Override
		public void vec2(String name, UpdateFrequency frequency, FloatArraySource value) {
			floats(name, frequency, UniformType.VEC2, value);
		}

		@Override
		public void vec4(String name, UpdateFrequency frequency, FloatArraySource value) {
			floats(name, frequency, UniformType.VEC4, value);
		}

		@Override
		public void ivec2(String name, UpdateFrequency frequency, IntArraySource value) {
			ints(name, frequency, UniformType.VEC2I, value);
		}

		@Override
		public void ivec3(String name, UpdateFrequency frequency, IntArraySource value) {
			ints(name, frequency, UniformType.VEC3I, value);
		}

		@Override
		public void ivec4(String name, UpdateFrequency frequency, IntArraySource value) {
			ints(name, frequency, UniformType.VEC4I, value);
		}

		@Override
		public void float1(String name, UpdateFrequency frequency, DoubleSupplier value) {
			if (claim(name)) holder.uniform1f(map(frequency), name, value);
		}

		@Override
		public void int1(String name, UpdateFrequency frequency, IntSupplier value) {
			if (claim(name)) holder.uniform1i(map(frequency), name, value);
		}

		@Override
		public void bool1(String name, UpdateFrequency frequency, BooleanSupplier value) {
			if (claim(name)) holder.uniform1b(map(frequency), name, value);
		}

		@Override
		public void sampler(String name, IntSupplier glTexture) {
			// Samplers are added separately, from IrisSamplers#addRenderTargetSamplers.
		}
	}
}
