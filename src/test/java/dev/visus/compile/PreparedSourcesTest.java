package dev.visus.compile;

import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.12.0: program files are preprocessed at the same time; what the pack reads must not depend on it. */
class PreparedSourcesTest {
	private static final List<StringPair> DEFINES = List.of(new StringPair("MC_VERSION", "12001"), new StringPair("QUALITY", "3"));

	/** Macros with arguments, counters, nesting and skipped branches, different in every file. */
	private static String shader(int n) {
		StringBuilder sb = new StringBuilder("#version 330\n#extension GL_ARB_shading_language_packing : enable\n");
		sb.append("#define MIX(a, b) ((a) * ").append(n).append(".0 + (b))\n#define TWICE(x) MIX(x, MIX(x, x))\n");
		for (int i = 0; i < 60; i++) {
			sb.append("#if QUALITY > ").append(i % 5).append(" && MC_VERSION >= 11300\nfloat f").append(i).append(" = TWICE(")
				.append(i).append(".0); // line __LINE__ ").append(i).append("\nint l").append(i).append(" = __LINE__ + __COUNTER__;\n")
				.append("#elif defined(NEVER)\n#error no\n#else\nfloat g").append(i).append(";\n#endif\n");
		}
		return sb.toString();
	}

	@Test
	void parallelPreprocessingGivesTheSameText() {
		Function<String, String> jcpp = text -> JcppProcessor.glslPreprocessSource(text, DEFINES);
		List<Integer> files = new ArrayList<>();
		List<String> expected = new ArrayList<>();
		for (int i = 0; i < 150; i++) {
			files.add(i);
			expected.add(jcpp.apply(shader(i)));
		}
		assertTrue(expected.get(7).contains("* 7.0"), "the macros were expanded");
		Set<String> threads = ConcurrentHashMap.newKeySet();
		PreparedSources<Integer, String> sources = new PreparedSources<>(PreparedSourcesTest::shader, text -> {
			threads.add(Thread.currentThread().getName());
			return jcpp.apply(text);
		});
		assertEquals(expected, sources.with(files, () -> files.stream().map(sources).toList()));
		assertFalse(threads.contains(Thread.currentThread().getName()), "every file was started before it was asked for");
	}

	@Test
	void aFileFailsWhenThePackAsksForItAndNotBefore() {
		IllegalStateException broken = new IllegalStateException("bad #if");
		PreparedSources<String, String> sources = new PreparedSources<>(path -> path.equals("missing") ? null : path, text -> {
			if (text.equals("broken")) throw broken;
			return text + "!";
		});
		assertEquals("good!", sources.with(List.of("broken", "good", "missing"), () -> sources.apply("good")));
		assertSame(broken, assertThrows(IllegalStateException.class, () -> sources.with(List.of("broken"), () -> sources.apply("broken"))));
		assertEquals("later!", sources.apply("later"), "works without preparation, also after a failure");
		assertNull(sources.with(List.of("missing"), () -> sources.apply("missing")));
	}

	@Test
	void includesAreResolvedOnTheCallingThreadOnly() {
		Set<Thread> threads = new HashSet<>();
		PreparedSources<Integer, String> sources = new PreparedSources<>(path -> {
			threads.add(Thread.currentThread()); // IncludeProcessor's cache is a HashMap
			return "x";
		}, text -> text);
		sources.with(List.of(1, 2, 3), () -> sources.apply(4));
		assertEquals(Set.of(Thread.currentThread()), threads);
	}
}
