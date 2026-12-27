package dev.visus.api.impl;

import dev.visus.api.lod.DefineSink;
import dev.visus.api.lod.FloatArraySource;
import dev.visus.api.lod.IntArraySource;
import dev.visus.api.lod.UniformSink;
import dev.visus.api.lod.UpdateFrequency;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Distant Horizons through the LOD API. Defines: exactly Oculus 1.8.0's, in order (T1). Uniforms and samplers: the
 * names, types and values of Oculus's built-in registrations, claimed only while DH is installed.
 */
class DhLodAdapterTest {
	/** Oculus 1.8.0, StandardMacros lines 54-73, as key=value ("" for a flag). */
	private static final List<String> OCULUS_1_8_0 = List.of(
		"DH_BLOCK_UNKNOWN=0", "DH_BLOCK_LEAVES=1", "DH_BLOCK_STONE=2", "DH_BLOCK_WOOD=3", "DH_BLOCK_METAL=4",
		"DH_BLOCK_DIRT=5", "DH_BLOCK_LAVA=6", "DH_BLOCK_DEEPSLATE=7", "DH_BLOCK_SNOW=8", "DH_BLOCK_SAND=9",
		"DH_BLOCK_TERRACOTTA=10", "DH_BLOCK_NETHER_STONE=11", "DH_BLOCK_WATER=12", "DH_BLOCK_GRASS=13",
		"DH_BLOCK_AIR=14", "DH_BLOCK_ILLUMINATED=15");

	static final class FakeDh implements DhLodAdapter.Source {
		boolean installed;
		boolean rendering;
		final Matrix4f projection = new Matrix4f().setPerspective(1.2f, 16f / 9f, 16f, 4096f);

		@Override
		public boolean installed() {
			return installed;
		}

		@Override
		public boolean rendering() {
			return rendering;
		}

		@Override
		public float nearPlane() {
			return 16f;
		}

		@Override
		public float farPlane() {
			return 4096f;
		}

		@Override
		public int renderDistance() {
			return 256;
		}

		@Override
		public void projection(Matrix4f dst) {
			dst.set(projection);
		}

		@Override
		public int depthTexture() {
			return 7;
		}

		@Override
		public int depthTextureNoTranslucent() {
			return 8;
		}
	}

	/** Records what the adapter adds: kind per name, matrix sources, sampler suppliers. */
	static final class Recorder implements UniformSink {
		final Map<String, String> kinds = new LinkedHashMap<>();
		final Map<String, FloatArraySource> matrices = new LinkedHashMap<>();
		final Map<String, IntSupplier> samplers = new LinkedHashMap<>();
		final Map<String, DoubleSupplier> floats = new LinkedHashMap<>();

		@Override
		public void mat4(String name, UpdateFrequency frequency, FloatArraySource value) {
			kinds.put(name, "mat4/" + frequency);
			matrices.put(name, value);
		}

		@Override
		public void mat3(String name, UpdateFrequency frequency, FloatArraySource value) {
			kinds.put(name, "mat3/" + frequency);
		}

		@Override
		public void vec2(String name, UpdateFrequency frequency, FloatArraySource value) {
			kinds.put(name, "vec2/" + frequency);
		}

		@Override
		public void vec3(String name, UpdateFrequency frequency, FloatArraySource value) {
			kinds.put(name, "vec3/" + frequency);
		}

		@Override
		public void vec4(String name, UpdateFrequency frequency, FloatArraySource value) {
			kinds.put(name, "vec4/" + frequency);
		}

		@Override
		public void ivec2(String name, UpdateFrequency frequency, IntArraySource value) {
			kinds.put(name, "ivec2/" + frequency);
		}

		@Override
		public void ivec3(String name, UpdateFrequency frequency, IntArraySource value) {
			kinds.put(name, "ivec3/" + frequency);
		}

		@Override
		public void ivec4(String name, UpdateFrequency frequency, IntArraySource value) {
			kinds.put(name, "ivec4/" + frequency);
		}

		@Override
		public void float1(String name, UpdateFrequency frequency, DoubleSupplier value) {
			kinds.put(name, "float/" + frequency);
			floats.put(name, value);
		}

		@Override
		public void int1(String name, UpdateFrequency frequency, IntSupplier value) {
			kinds.put(name, "int/" + frequency);
		}

		@Override
		public void bool1(String name, UpdateFrequency frequency, BooleanSupplier value) {
			kinds.put(name, "bool/" + frequency);
		}

		@Override
		public void sampler(String name, IntSupplier glTexture) {
			kinds.put(name, "sampler");
			samplers.put(name, glTexture);
		}
	}

	private static List<String> defines(FakeDh dh) {
		List<String> out = new ArrayList<>();
		new DhLodAdapter(dh).defines(new DefineSink() {
			@Override
			public void define(String name) {
				out.add(name + "=");
			}

			@Override
			public void define(String name, String value) {
				out.add(name + "=" + value);
			}
		});
		return out;
	}

	@Test
	void withoutDistantHorizonsTheBlockIdsOnly() {
		assertEquals(OCULUS_1_8_0, defines(new FakeDh()));
	}

	@Test
	void withDistantHorizonsTheFlagComesFirst() {
		FakeDh dh = new FakeDh();
		dh.installed = true;
		dh.rendering = true;
		List<String> expected = new ArrayList<>();
		expected.add("DISTANT_HORIZONS=");
		expected.addAll(OCULUS_1_8_0);
		assertEquals(expected, defines(dh));
	}

	@Test
	void withoutDistantHorizonsNothingIsClaimed() {
		Recorder r = new Recorder();
		new DhLodAdapter(new FakeDh()).uniforms(r);
		assertTrue(r.kinds.isEmpty(), "a stand-in (or the built-in defaults) must get the dh* names: " + r.kinds);
	}

	@Test
	void withDistantHorizonsTheOculusNamesAndTypes() {
		FakeDh dh = new FakeDh();
		dh.installed = true;
		Recorder r = new Recorder();
		new DhLodAdapter(dh).uniforms(r);
		Map<String, String> expected = new LinkedHashMap<>();
		expected.put("dhFarPlane", "float/PER_FRAME");
		expected.put("dhNearPlane", "float/PER_FRAME");
		expected.put("dhRenderDistance", "int/PER_FRAME");
		expected.put("dhProjection", "mat4/PER_FRAME");
		expected.put("dhProjectionInverse", "mat4/PER_FRAME");
		expected.put("dhPreviousProjection", "mat4/PER_FRAME");
		expected.put("dhDepthTex", "sampler");
		expected.put("dhDepthTex0", "sampler");
		expected.put("dhDepthTex1", "sampler");
		assertEquals(expected, r.kinds);
		assertEquals(4096.0, r.floats.get("dhFarPlane").getAsDouble());
		// dhDepthTex and dhDepthTex0 are one Oculus sampler (one texture unit): one supplier object.
		assertSame(r.samplers.get("dhDepthTex"), r.samplers.get("dhDepthTex0"));
		assertEquals(8, r.samplers.get("dhDepthTex1").getAsInt());
	}

	@Test
	void theInverseIsSharedAndFollowsTheProjection() {
		FakeDh dh = new FakeDh();
		dh.installed = true;
		DhLodAdapter adapter = new DhLodAdapter(dh);
		Recorder first = new Recorder(), second = new Recorder();
		adapter.uniforms(first);
		adapter.uniforms(second);
		float[] got = new float[16], want = new float[16];
		for (float near : new float[]{16f, 16f, 7.5f, 2f}) {
			dh.projection.setPerspective(1.2f, 16f / 9f, near, 4096f);
			new Matrix4f(dh.projection).invert().get(want);
			for (Recorder program : List.of(first, second)) {
				program.matrices.get("dhProjectionInverse").write(got);
				assertArrayEquals(want, got);
			}
		}
	}

	@Test
	void matricesMatchOculusInvertedAndPrevious() {
		FakeDh dh = new FakeDh();
		dh.installed = true;
		Recorder r = new Recorder();
		new DhLodAdapter(dh).uniforms(r);
		float[] got = new float[16];
		float[] want = new float[16];

		r.matrices.get("dhProjection").write(got);
		dh.projection.get(want);
		assertArrayEquals(want, got);

		r.matrices.get("dhProjectionInverse").write(got);
		new Matrix4f(dh.projection).invert().get(want);
		assertArrayEquals(want, got);

		// Oculus's Previous: identity first, then the value of the call before.
		r.matrices.get("dhPreviousProjection").write(got);
		new Matrix4f().get(want);
		assertArrayEquals(want, got);
		Matrix4f first = new Matrix4f(dh.projection);
		dh.projection.setPerspective(1.0f, 1.5f, 16f, 2048f);
		r.matrices.get("dhPreviousProjection").write(got);
		first.get(want);
		assertArrayEquals(want, got);
	}
}
