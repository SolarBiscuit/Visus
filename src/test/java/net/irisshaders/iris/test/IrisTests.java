package net.irisshaders.iris.test;

import com.google.common.collect.ImmutableList;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.config.IrisConfig;
import net.irisshaders.iris.helpers.StringPair;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Shared parts of the upstream Iris tests (they were in src/disabledTest until Visus 0.12.0). */
public class IrisTests {
	public static final ImmutableList<StringPair> TEST_ENVIRONMENT_DEFINES = ImmutableList.of(
		new StringPair("MC_OS_WINDOWS", ""),
		new StringPair("MC_VERSION", "11605"),
		new StringPair("MC_GL_VERSION", "460"),
		new StringPair("MC_GLSL_VERSION", "460"),
		new StringPair("MC_GL_RENDERER_GEFORCE", ""),
		new StringPair("MC_GL_VENDOR_NVIDIA", ""),
		new StringPair("MC_RENDER_QUALITY", "1.0"),
		new StringPair("MC_SHADOW_QUALITY", "1.0"),
		new StringPair("MC_NORMAL_MAP", ""),
		new StringPair("MC_SPECULAR_MAP", ""),
		new StringPair("MC_HAND_DEPTH", "0.125")
	);

	/** A default config, if no other test has made one: the code under test asks {@code Iris.getIrisConfig()}. */
	public static void ensureConfig() throws ReflectiveOperationException, IOException {
		Field config = Iris.class.getDeclaredField("irisConfig");
		config.setAccessible(true);
		if (config.get(null) == null) {
			Path file = Files.createTempFile("visus-iris", ".properties");
			file.toFile().deleteOnExit();
			config.set(null, new IrisConfig(file));
		}
	}

	/** The shaders folder of a small pack in src/test/resources/shaderpacks. */
	public static Path getTestShaderPackPath(String name) {
		try {
			return Paths.get(IrisTests.class.getResource("/shaderpacks/" + name + "/shaders/").toURI());
		} catch (URISyntaxException e) {
			throw new RuntimeException(e);
		}
	}
}
