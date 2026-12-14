package dev.visus.api.impl;

import dev.visus.api.lod.UniformContributor;
import dev.visus.api.lod.UniformSink;
import dev.visus.api.lod.UpdateFrequency;
import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.gl.state.ValueUpdateNotifier;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.gl.uniform.LocationalUniformHolder;
import net.irisshaders.iris.gl.uniform.Uniform;
import net.irisshaders.iris.gl.uniform.UniformType;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * First claim wins. Before 0.8.0 a uniform added by two contributors went to the first (Iris ignores a second
 * location, with a warning per program) and a sampler to the last (two texture units, the last upload won), so with
 * Distant Horizons and NeoVoxy's DH stand-in both present, dhDepthTex came from NeoVoxy and dhFarPlane from DH.
 */
class ContributorBridgeTest {
	/** Records registered uniforms by name, as their location order. */
	static final class Holder implements LocationalUniformHolder {
		final Map<String, UniformType> located = new LinkedHashMap<>();
		final List<Uniform> added = new ArrayList<>();

		@Override
		public LocationalUniformHolder addUniform(UniformUpdateFrequency updateFrequency, Uniform uniform) {
			added.add(uniform);
			return this;
		}

		@Override
		public OptionalInt location(String name, UniformType type) {
			if (located.containsKey(name)) return OptionalInt.empty();
			located.put(name, type);
			return OptionalInt.of(located.size());
		}

		@Override
		public LocationalUniformHolder externallyManagedUniform(String name, UniformType type) {
			return this;
		}
	}

	/** Records each addDynamicSampler call: its names and supplier. */
	static final class Samplers implements SamplerHolder {
		final List<String> calls = new ArrayList<>();
		final Map<String, IntSupplier> suppliers = new LinkedHashMap<>();

		@Override
		public void addExternalSampler(int textureUnit, String... names) {
		}

		@Override
		public boolean hasSampler(String name) {
			return false;
		}

		@Override
		public boolean addDefaultSampler(TextureType type, IntSupplier texture, ValueUpdateNotifier notifier, GlSampler sampler, String... names) {
			return false;
		}

		@Override
		public boolean addDynamicSampler(TextureType type, IntSupplier texture, GlSampler sampler, String... names) {
			calls.add(String.join("+", names));
			for (String name : names) suppliers.put(name, texture);
			return true;
		}

		@Override
		public boolean addDynamicSampler(TextureType type, IntSupplier texture, ValueUpdateNotifier notifier, GlSampler sampler, String... names) {
			return addDynamicSampler(type, texture, sampler, names);
		}
	}

	private static UniformContributor dh() {
		DhLodAdapterTest.FakeDh fake = new DhLodAdapterTest.FakeDh();
		fake.installed = true;
		return new DhLodAdapter(fake);
	}

	/** A DH stand-in: the dh* names from its own sources, plus one of its own, as NeoVoxy's impersonation does. */
	private static final IntSupplier STAND_IN_DEPTH = () -> 99;

	private static UniformContributor standIn() {
		return new UniformContributor() {
			@Override
			public void uniforms(UniformSink sink) {
				sink.int1("dhRenderDistance", UpdateFrequency.PER_FRAME, () -> 1);
				sink.float1("vxFarPlane", UpdateFrequency.PER_FRAME, () -> 1);
				sink.sampler("vxDepthTexTrans", STAND_IN_DEPTH);
				sink.sampler("dhDepthTex", STAND_IN_DEPTH);
				sink.sampler("dhDepthTex0", STAND_IN_DEPTH);
			}
		};
	}

	@Test
	void theFirstRegisteredKeepsAContestedUniform() {
		Holder holder = new Holder();
		ContributorBridge.uniforms(new UniformContributor[]{dh(), standIn()}, holder);
		// dhRenderDistance is located once, as DH's int; the stand-in keeps only its own name.
		assertEquals(List.of("dhFarPlane", "dhNearPlane", "dhRenderDistance", "dhProjection", "dhProjectionInverse",
			"dhPreviousProjection", "vxFarPlane"), List.copyOf(holder.located.keySet()));
		assertEquals(UniformType.INT, holder.located.get("dhRenderDistance"));
	}

	@Test
	void theFirstRegisteredKeepsAContestedSamplerAndSharedSuppliersShareAUnit() {
		Samplers samplers = new Samplers();
		ContributorBridge.samplers(new UniformContributor[]{dh(), standIn()}, samplers);
		assertEquals(List.of("dhDepthTex+dhDepthTex0", "dhDepthTex1", "vxDepthTexTrans"), samplers.calls);
		assertEquals(7, samplers.suppliers.get("dhDepthTex").getAsInt());
	}

	@Test
	void withoutDistantHorizonsTheStandInGetsTheNamesInOneUnit() {
		Samplers samplers = new Samplers();
		ContributorBridge.samplers(new UniformContributor[]{new DhLodAdapter(new DhLodAdapterTest.FakeDh()), standIn()}, samplers);
		assertEquals(List.of("vxDepthTexTrans+dhDepthTex+dhDepthTex0"), samplers.calls);
		assertEquals(Set.of("dhRenderDistance", "vxFarPlane", "vxDepthTexTrans", "dhDepthTex", "dhDepthTex0"),
			ContributorBridge.claimedNames(new UniformContributor[]{new DhLodAdapter(new DhLodAdapterTest.FakeDh()), standIn()}));
	}

	@Test
	void newSinkTypesReachTheHolderWithTheirGlslTypes() {
		Holder holder = new Holder();
		ContributorBridge.uniforms(new UniformContributor[]{new UniformContributor() {
			@Override
			public void uniforms(UniformSink sink) {
				sink.vec2("a", UpdateFrequency.PER_FRAME, dst -> {
				});
				sink.vec4("b", UpdateFrequency.PER_FRAME, dst -> {
				});
				sink.mat3("c", UpdateFrequency.ONCE, dst -> {
				});
				sink.ivec2("d", UpdateFrequency.PER_TICK, dst -> {
				});
				sink.ivec3("e", UpdateFrequency.PER_TICK, dst -> {
				});
				sink.ivec4("f", UpdateFrequency.PER_TICK, dst -> {
				});
				sink.bool1("g", UpdateFrequency.PER_FRAME, () -> true);
			}
		}}, holder);
		Map<String, UniformType> expected = new LinkedHashMap<>();
		expected.put("a", UniformType.VEC2);
		expected.put("b", UniformType.VEC4);
		expected.put("c", UniformType.MAT3);
		expected.put("d", UniformType.VEC2I);
		expected.put("e", UniformType.VEC3I);
		expected.put("f", UniformType.VEC4I);
		expected.put("g", UniformType.INT);
		assertEquals(expected, holder.located);
		assertEquals(7, holder.added.size());
	}
}
