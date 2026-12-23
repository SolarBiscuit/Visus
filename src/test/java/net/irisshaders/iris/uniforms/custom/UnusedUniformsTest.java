package net.irisshaders.iris.uniforms.custom;

import net.irisshaders.iris.gl.uniform.LocationalUniformHolder;
import net.irisshaders.iris.gl.uniform.Uniform;
import net.irisshaders.iris.gl.uniform.UniformType;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Visus 0.14.0 (V-56): nothing unused is evaluated, and a program built after optimise() still gets its uniforms. */
class UnusedUniformsTest {
	private final AtomicInteger usedReads = new AtomicInteger();
	private final AtomicInteger unusedReads = new AtomicInteger();

	private CustomUniforms build() {
		CustomUniforms.Builder builder = new CustomUniforms.Builder();
		builder.addVariable("float", "half", "usedInput * 0.5", false);
		builder.addVariable("float", "shown", "half + 1.0", true);
		// A chain nothing reads: the end was dropped, the two in front of it were kept and evaluated every frame.
		builder.addVariable("float", "first", "unusedInput * 2.0", false);
		builder.addVariable("float", "second", "first + 1.0", false);
		builder.addVariable("float", "hidden", "second * 3.0", true);
		return builder.build(inputs -> inputs
			.uniform1f(UniformUpdateFrequency.PER_FRAME, "usedInput", () -> (float) usedReads.incrementAndGet())
			.uniform1f(UniformUpdateFrequency.PER_FRAME, "unusedInput", () -> (float) unusedReads.incrementAndGet()));
	}

	/** A program that has the named uniforms. */
	private static LocationalUniformHolder program(String... names) {
		return new LocationalUniformHolder() {
			@Override
			public LocationalUniformHolder addUniform(UniformUpdateFrequency updateFrequency, Uniform uniform) {
				return this;
			}

			@Override
			public OptionalInt location(String name, UniformType type) {
				int index = List.of(names).indexOf(name);
				return index < 0 ? OptionalInt.empty() : OptionalInt.of(index);
			}

			@Override
			public LocationalUniformHolder externallyManagedUniform(String name, UniformType type) {
				return this;
			}
		};
	}

	@Test
	void anUnusedChainIsNotEvaluated() {
		CustomUniforms uniforms = build();
		uniforms.assignTo(program("shown"));
		uniforms.optimise();
		for (int i = 0; i < 5; i++) uniforms.update();
		assertEquals(5, usedReads.get());
		assertEquals(0, unusedReads.get());
	}

	@Test
	void aLateProgramGetsADroppedUniformAndAllItNeeds() {
		CustomUniforms uniforms = build();
		uniforms.assignTo(program("shown"));
		uniforms.optimise();
		uniforms.update();
		LocationalUniformHolder late = program("hidden");
		uniforms.assignTo(late);
		assertEquals(1, unusedReads.get(), "evaluated at once: the program may draw this frame");
		assertEquals((1 * 2 + 1) * 3, value(uniforms, late));
		uniforms.update();
		assertEquals(2, unusedReads.get());
		assertEquals((2 * 2 + 1) * 3, value(uniforms, late), "compiled by the next update");
		assertEquals(2, usedReads.get(), "the others are updated once a frame as before");
	}

	@Test
	void aLateProgramBeforeTheFirstUpdateEvaluatesNothingEarly() {
		CustomUniforms uniforms = build();
		uniforms.optimise();
		uniforms.assignTo(program("hidden"));
		assertEquals(0, unusedReads.get());
		uniforms.update();
		assertEquals(1, unusedReads.get());
		assertEquals(0, usedReads.get());
	}

	private static float value(CustomUniforms uniforms, LocationalUniformHolder holder) {
		var found = uniforms.visus$removeHolder(holder);
		assertEquals(1, found.size());
		var value = found.keySet().iterator().next();
		uniforms.assignTo(holder);
		assertTrue(value instanceof net.irisshaders.iris.uniforms.custom.cached.FloatCachedUniform);
		kroppeb.stareval.function.FunctionReturn out = new kroppeb.stareval.function.FunctionReturn();
		value.writeTo(out);
		return out.floatReturn;
	}
}
