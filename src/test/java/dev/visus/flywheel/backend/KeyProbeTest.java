package dev.visus.flywheel.backend;

import dev.engine_room.flywheel.api.instance.InstanceType;
import dev.engine_room.flywheel.api.material.LightShader;
import dev.engine_room.flywheel.api.material.MaterialShaders;
import dev.engine_room.flywheel.backend.compile.ContextShader;
import dev.engine_room.flywheel.backend.compile.PipelineCompiler.OitMode;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Visus 0.11.0: the reused probe finds exactly the program a new PipelineProgramKey would find. */
class KeyProbeTest {
	private static <T> T stub(Class<T> type) {
		Object identity = new Object();
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> switch (method.getName()) {
			case "equals" -> proxy == args[0];
			case "hashCode" -> identity.hashCode();
			case "toString" -> type.getSimpleName();
			default -> null;
		}));
	}

	@Test
	void theProbeFindsWhatTheKeyFinds() {
		InstanceType<?>[] instances = {stub(InstanceType.class), stub(InstanceType.class)};
		LightShader[] lights = {stub(LightShader.class), stub(LightShader.class)};
		MaterialShaders[] shaders = {stub(MaterialShaders.class), stub(MaterialShaders.class)};
		ContextShader[] contexts = ContextShader.values();
		OitMode[] oits = OitMode.values();
		IrisPipelineCompiler.KeyProbe probe = new IrisPipelineCompiler.KeyProbe();
		Map<IrisPipelineCompiler.PipelineProgramKey, Integer> programs = new HashMap<>();

		// Every combination; only every other one is "compiled", so misses are checked too.
		for (int pass = 0; pass < 2; pass++) {
			int n = 0;
			for (InstanceType<?> instance : instances) for (ContextShader context : contexts) for (LightShader light : lights)
				for (MaterialShaders shader : shaders) for (OitMode oit : oits) for (int flags = 0; flags < 8; flags++) {
					boolean cutout = (flags & 1) != 0, debug = (flags & 2) != 0, shadow = (flags & 4) != 0;
					var key = new IrisPipelineCompiler.PipelineProgramKey(instance, context, light, shader, cutout, debug, oit, shadow);
					n++;
					if (pass == 0) {
						if (n % 2 == 0) programs.put(key, n);
					} else {
						assertEquals(programs.get(key), programs.get(probe.set(instance, context, light, shader, cutout, debug, oit, shadow)));
						assertEquals(n % 2 == 0 ? n : null, programs.get(key));
					}
				}
		}
	}
}
