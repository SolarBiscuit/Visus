package net.irisshaders.iris.pipeline.transform;

import io.github.douira.glsl_transformer.ast.node.Profile;
import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.Version;
import io.github.douira.glsl_transformer.ast.node.VersionStatement;
import io.github.douira.glsl_transformer.ast.print.PrintType;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.query.RootSupplier;
import io.github.douira.glsl_transformer.ast.transform.EnumASTTransformer;
import io.github.douira.glsl_transformer.ast.transform.TransformationException;
import io.github.douira.glsl_transformer.parser.ParsingException;
import io.github.douira.glsl_transformer.token_filter.ChannelFilter;
import io.github.douira.glsl_transformer.token_filter.TokenChannel;
import io.github.douira.glsl_transformer.token_filter.TokenFilter;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import dev.visus.util.WeightedLruCache;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.IrisLimits;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.shader.ShaderCompileException;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.helpers.Tri;
import net.irisshaders.iris.pipeline.transform.parameter.ComputeParameters;
import net.irisshaders.iris.pipeline.transform.parameter.DHParameters;
import net.irisshaders.iris.pipeline.transform.parameter.Parameters;
import net.irisshaders.iris.pipeline.transform.parameter.SodiumParameters;
import net.irisshaders.iris.pipeline.transform.parameter.TextureStageParameters;
import net.irisshaders.iris.pipeline.transform.parameter.VanillaParameters;
import net.irisshaders.iris.pipeline.transform.transformer.CommonTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.CompatibilityTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.CompositeCoreTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.CompositeTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.DHGenericTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.DHTerrainTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.SodiumCoreTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.SodiumTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.TextureTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.VanillaCoreTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.VanillaTransformer;
import net.irisshaders.iris.shaderpack.texture.TextureStage;
import oculus.org.antlr.v4.runtime.Token;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The transform patcher (triforce 2) uses glsl-transformer's ASTTransformer to
 * do shader transformation.
 * <p>
 * The TransformPatcher does caching on the source string and associated
 * parameters. For this to work, all objects contained in a parameter must have
 * an equals method and they must never be changed after having been used for
 * patching. Since the cache also contains the source string, it doesn't need to
 * be disabled when developing shaderpacks. However, when changes are made to
 * the patcher, the cache should be disabled with {@link #useCache}.
 * <p>
 * NOTE: This patcher expects (and ensures) that the string doesn't contain any
 * (!) preprocessor directives. The only allowed ones are #extension and #pragma
 * as they are considered "parsed" directives. If any other directive appears in
 * the string, it will throw.
 */
public class TransformPatcher {
	private static final boolean useCache = true;
	// Visus (M5): bounded by weight as well as count. Each entry holds a program's full sources and output, so 400
	// entries could keep tens of megabytes of strings; 32 Mi chars covers several packs' programs.
	private static final WeightedLruCache<CacheKey, Map<PatchShaderType, String>> cache =
		new WeightedLruCache<>(400, 32L << 20, CacheKey::weight, TransformPatcher::outputWeight);
	private static final List<String> internalPrefixes = List.of("iris_", "irisMain", "moj_import");
	private static final EnumASTTransformer<Parameters, PatchShaderType> transformer;
	private static final int PARSED_PROGRAMS = 400; // the library's own default
	static Logger LOGGER = LogManager.getLogger(TransformPatcher.class);
	// TODO: Only do the NewLines patches if the source code isn't from
	// gbuffers_lines (what does this mean?)
	static TokenFilter<Parameters> parseTokenFilter = new ChannelFilter<>(TokenChannel.PREPROCESSOR) {
		@Override
		public boolean isTokenAllowed(Token token) {
			if (!super.isTokenAllowed(token)) {
				throw new IllegalArgumentException("Unparsed preprocessor directives such as '" + token.getText()
					+ "' may not be present at this stage of shader processing!");
			}
			return true;
		}
	};

	static {
		transformer = new EnumASTTransformer<>(PatchShaderType.class) {
			{
				setRootSupplier(RootSupplier.PREFIX_UNORDERED_ED_EXACT);
			}

			@Override
			public TranslationUnit parseTranslationUnit(Root rootInstance, String input) {
				// find the #version directive before parsing so that the parser can be set to the correct version
				int version = dev.visus.util.GlslVersionDirective.find(input);
				if (version < 0) {
					throw new IllegalArgumentException(
						"No #version directive found in source code! See debugging.md for more information.");
				}
				transformer.getLexer().version = Version.fromNumber(version);

				visus$parsing = input;
				TranslationUnit tree = super.parseTranslationUnit(rootInstance, input);
				visus$parsing = null;
				if (dev.visus.glsl.rewrite.RewriterShadow.ON) dev.visus.glsl.rewrite.RewriterShadow.compare(input, tree);
				return tree;
			}
		};
		transformer.setTransformation((trees, parameters) -> {
			for (PatchShaderType type : PatchShaderType.values()) {
				TranslationUnit tree = trees.get(type);
				if (tree == null) {
					continue;
				}
				tree.outputOptions.enablePrintInfo();

				parameters.type = type;
				Root root = tree.getRoot();

				// check for illegal references to internal Iris shader interfaces
				internalPrefixes.stream()
					.flatMap(root.getPrefixIdentifierIndex()::prefixQueryFlat)
					.findAny()
					.ifPresent(id -> {
						throw new IllegalArgumentException(
							"Detected a potential reference to unstable and internal Iris shader interfaces (iris_, irisMain and moj_import). This isn't currently supported. Violation: "
								+ id.getName() + ". See debugging.md for more information.");
					});

				root.indexBuildSession(() -> {
					VersionStatement versionStatement = tree.getVersionStatement();
					if (versionStatement == null) {
						throw new IllegalStateException("Missing the version statement!");
					}
					Profile profile = versionStatement.profile;
					Version version = versionStatement.version;
					if (Objects.requireNonNull(parameters.patch) == Patch.COMPUTE) {// we can assume the version is at least 400 because it's a compute shader
						versionStatement.profile = Profile.CORE;
						CommonTransformer.transform(transformer, tree, root, parameters, true);
					} else {// handling of Optifine's special core profile mode
						boolean isLine = (parameters.patch == Patch.VANILLA && ((VanillaParameters) parameters).isLines());

						if (profile == Profile.CORE || version.number >= 150 && profile == null || isLine) {
							// patch the version number to at least 330
							if (version.number < 410) {
								versionStatement.version = Version.GLSL41;
							}

							switch (parameters.patch) {
								case COMPOSITE:
									CompositeCoreTransformer.transform(transformer, tree, root, parameters);
									break;
								case SODIUM:
									SodiumParameters sodiumParameters = (SodiumParameters) parameters;
									SodiumCoreTransformer.transform(transformer, tree, root, sodiumParameters);
									break;
								case VANILLA:
									VanillaCoreTransformer.transform(transformer, tree, root, (VanillaParameters) parameters);
									break;
								// Visus 0.9.7: DH programs declared #version 150+ or core reached the default case and
								// failed ("Unknown patch type"). They take the same DH transforms as the other branch.
								case DH_TERRAIN:
									DHTerrainTransformer.transform(transformer, tree, root, parameters);
									break;
								case DH_GENERIC:
									DHGenericTransformer.transform(transformer, tree, root, parameters);
									break;
								default:
									throw new UnsupportedOperationException("Unknown patch type: " + parameters.patch);
							}

							if (parameters.type == PatchShaderType.FRAGMENT) {
								CompatibilityTransformer.transformFragmentCore(transformer, tree, root, parameters);
							}
						} else {
							// patch the version number to at least 330
							if (version.number < 410) {
								versionStatement.version = Version.GLSL41;
							}
							versionStatement.profile = Profile.CORE;

							switch (parameters.patch) {
								case COMPOSITE:
									CompositeTransformer.transform(transformer, tree, root, parameters);
									break;
								case SODIUM:
									SodiumParameters sodiumParameters = (SodiumParameters) parameters;
									SodiumTransformer.transform(transformer, tree, root, sodiumParameters);
									break;
								case VANILLA:
									VanillaTransformer.transform(transformer, tree, root, (VanillaParameters) parameters);
									break;
								case DH_TERRAIN:
									DHTerrainTransformer.transform(transformer, tree, root, parameters);
									break;
								case DH_GENERIC:
									DHGenericTransformer.transform(transformer, tree, root, parameters);
									break;
								default:
									throw new UnsupportedOperationException("Unknown patch type: " + parameters.patch);
							}
						}
					}
					TextureTransformer.transform(transformer, tree, root,
						parameters.getTextureStage(), parameters.getTextureMap());
					CompatibilityTransformer.transformEach(transformer, tree, root, parameters);
				});
			}

			// the compatibility transformer does a grouped transformation
			CompatibilityTransformer.transformGrouped(transformer, trees, parameters);
		});
		transformer.setTokenFilter(parseTokenFilter);
	}

	/**
	 * Visus (Fast load, Tier 1): the disk cache, then the transform. Until 0.12.0 any bridge API registration turned the
	 * disk cache off, so it never worked next to Gale, Lumis or Torrente; what those add is now in the terrain keys.
	 */
	private static Map<PatchShaderType, String> diskOrTransform(String name, Map<PatchShaderType, String> inputs, Parameters parameters) {
		dev.visus.compile.TransformDiskCache disk = dev.visus.compile.TransformCaches.disk();
		String diskKey = null;
		if (disk != null && disk.enabled()) {
			diskKey = disk.key(dev.visus.compile.TransformDiskCache.parametersKey(parameters), inputs);
			Map<PatchShaderType, String> hit = disk.get(diskKey);
			if (hit != null) {
				if (!disk.takeSelfCheck()) {
					dev.visus.compile.TransformCaches.countHit();
					return hit;
				}
				long start = System.nanoTime();
				Map<PatchShaderType, String> fresh = transformInternal(name, inputs, parameters);
				dev.visus.compile.TransformCaches.selfCheckTook(System.nanoTime() - start);
				disk.selfChecked(name, fresh.equals(hit));
				return fresh;
			}
		}
		Map<PatchShaderType, String> result = transformInternal(name, inputs, parameters);
		if (diskKey != null && bridgeUnchanged(parameters)) {
			disk.put(diskKey, result);
		}
		return result;
	}

	private static boolean holdsParsedPrograms;

	/**
	 * Visus 0.15.2 (V-83): the library keeps the syntax trees of the last 400 programs it parsed. During a load that saves
	 * work, because one source is patched for several vertex formats. Afterwards nothing reads them, and they took 48 to 160 MB
	 * of heap until the game closed. Render thread, after a load and at the start of a frame.
	 */
	public static void visus$releaseParsedPrograms() {
		if (!holdsParsedPrograms) {
			return;
		}
		holdsParsedPrograms = false;
		transformer.setParseCacheSizeAndClear(PARSED_PROGRAMS);
		// The parser itself still points at the last program: give it a tiny one.
		transformer.parseSeparateExpression("0");
	}

	/** For {@code TransformWarmup}: one small program through the parser, the patches and the printer; the result is dropped. */
	public static void visus$warmUp() {
		Map<PatchShaderType, String> inputs = new EnumMap<>(PatchShaderType.class);
		inputs.put(PatchShaderType.VERTEX, "#version 330 compatibility\nvarying vec2 uv;\n"
			+ "void main() { gl_Position = ftransform(); uv = gl_MultiTexCoord0.xy; }\n");
		inputs.put(PatchShaderType.FRAGMENT, "#version 330 compatibility\nuniform sampler2D colortex0; varying vec2 uv;\n"
			+ "const float K[2] = float[2](1.0, 2.0); struct S { vec3 a; float b; };\n"
			+ "float f(in vec3 p, float q) { for (int i = 0; i < 3; ++i) { q += p.x * K[i & 1]; if (q > 1.0 && p.y != 0.0) break;"
			+ " else q -= 0.5; } return q < 0.0 ? 1.0 : q; }\n"
			+ "void main() { S s; s.a = texture2D(colortex0, uv).rgb; s.b = f(s.a, 0.25); gl_FragData[0] = vec4(s.a * s.b, 1.0); }\n");
		transformer.setPrintType(PrintType.SIMPLE);
		transformer.transform(inputs, new TextureStageParameters(Patch.COMPOSITE, TextureStage.COMPOSITE_AND_FINAL,
			new it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<>()));
	}

	/** A mod that registered GLSL while the transform ran: the output may hold it, but the key does not. */
	private static boolean bridgeUnchanged(Parameters parameters) {
		return !(parameters instanceof SodiumParameters sodium)
			|| sodium.visus$bridgeGlsl().equals(dev.visus.api.impl.bridge.BridgeHooks.glslFingerprint());
	}

	private static Map<PatchShaderType, String> transformInternal(
		String name,
		Map<PatchShaderType, String> inputs,
		Parameters parameters) {
		dev.visus.compile.TransformWarmup.await();
		transformer.setPrintType(Iris.getIrisConfig().areDebugOptionsEnabled() ? PrintType.INDENTED : PrintType.SIMPLE);
		dev.visus.compile.TransformCaches.countTransform();
		holdsParsedPrograms = true;
		try {
			return transformer.transform(inputs, parameters);
		} catch (TransformationException | ParsingException | IllegalStateException | IllegalArgumentException e) {
			// print the offending programs and rethrow to stop the loading process
			ShaderPrinter.printProgram("errored_" + name).addSources(inputs).print();
			String text = visus$parsing;
			visus$parsing = null;
			throw new ShaderCompileException(name, e).visus$about(text, false);
		}
	}

	private static Map<PatchShaderType, String> transform(String name, String vertex, String geometry, String tessControl, String tessEval, String fragment,
														  Parameters parameters) {
		// stop if all are null
		if (vertex == null && geometry == null && tessControl == null && tessEval == null && fragment == null) {
			return null;
		}

		// check if this has been cached
		CacheKey key;
		Map<PatchShaderType, String> result = null;
		if (useCache) {
			key = new CacheKey(parameters, vertex, geometry, tessControl, tessEval, fragment);
			result = cache.get(key);
			if (result != null) dev.visus.compile.TransformCaches.countMemoryHit();
		}

		// if there is no cache result, transform the shaders
		if (result == null) {
			EnumMap<PatchShaderType, String> inputs = new EnumMap<>(PatchShaderType.class);
			inputs.put(PatchShaderType.VERTEX, vertex);
			inputs.put(PatchShaderType.GEOMETRY, geometry);
			inputs.put(PatchShaderType.TESS_CONTROL, tessControl);
			inputs.put(PatchShaderType.TESS_EVAL, tessEval);
			inputs.put(PatchShaderType.FRAGMENT, fragment);

			result = diskOrTransform(name, inputs, parameters);
			if (useCache) {
				cache.put(key, result);
			}
		}
		return result;
	}

	private static Map<PatchShaderType, String> transformCompute(String name, String compute, Parameters parameters) {
		// stop if all are null
		if (compute == null) {
			return null;
		}

		// check if this has been cached
		CacheKey key;
		Map<PatchShaderType, String> result = null;
		if (useCache) {
			key = new CacheKey(parameters, compute);
			result = cache.get(key);
			if (result != null) dev.visus.compile.TransformCaches.countMemoryHit();
		}

		// if there is no cache result, transform the shaders
		if (result == null) {
			EnumMap<PatchShaderType, String> inputs = new EnumMap<>(PatchShaderType.class);
			inputs.put(PatchShaderType.COMPUTE, compute);

			result = diskOrTransform(name, inputs, parameters);
			if (useCache) {
				cache.put(key, result);
			}
		}
		return result;
	}

	public static Map<PatchShaderType, String> patchVanilla(
		String name, String vertex, String geometry, String tessControl, String tessEval, String fragment,
		AlphaTest alpha, boolean isLines,
		boolean hasChunkOffset,
		ShaderAttributeInputs inputs,
		Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap) {
		return transform(name, vertex, geometry, tessControl, tessEval, fragment,
			new VanillaParameters(Patch.VANILLA, textureMap, alpha, isLines, hasChunkOffset, inputs, geometry != null, tessControl != null || tessEval != null));
	}


	public static Map<PatchShaderType, String> patchDHTerrain(
		String name, String vertex, String tessControl, String tessEval, String geometry, String fragment,
		Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap) {
		return transform(name, vertex, geometry, tessControl, tessEval, fragment,
			new DHParameters(Patch.DH_TERRAIN, textureMap));
	}


	public static Map<PatchShaderType, String> patchDHGeneric(
		String name, String vertex, String tessControl, String tessEval, String geometry, String fragment,
		Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap) {
		return transform(name, vertex, geometry, tessControl, tessEval, fragment,
			new DHParameters(Patch.DH_GENERIC, textureMap));
	}

	public static Map<PatchShaderType, String> patchSodium(String name, String vertex, String geometry, String tessControl, String tessEval, String fragment,
														   AlphaTest alpha, ShaderAttributeInputs inputs,
														   Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap) {
		return transform(name, vertex, geometry, tessControl, tessEval, fragment,
			new SodiumParameters(Patch.SODIUM, textureMap, alpha, inputs));
	}

	public static Map<PatchShaderType, String> patchComposite(
		String name, String vertex, String geometry, String fragment,
		TextureStage stage,
		Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap) {
		return transform(name, vertex, geometry, null, null, fragment, new TextureStageParameters(Patch.COMPOSITE, stage, textureMap));
	}

	public static String patchCompute(
		String name, String compute,
		TextureStage stage,
		Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap) {
		return transformCompute(name, compute, new ComputeParameters(Patch.COMPUTE, stage, textureMap))
			.getOrDefault(PatchShaderType.COMPUTE, null);
	}

	/** The text being parsed; still set when that failed. */
	private static String visus$parsing;

	/** Visus 0.17.0: what a rewritten program was made from, or null if it is no longer known. */
	public static String visus$inputOf(String output) {
		return cache.search((key, result) -> {
			if (result == null) return null;
			for (Map.Entry<PatchShaderType, String> stage : result.entrySet()) {
				if (output.equals(stage.getValue())) return key.input(stage.getKey());
			}
			return null;
		});
	}

	/** Visus (M5): drops every cached transform, for example when shaders are turned off. */
	public static void clearCache() {
		cache.clear();
	}

	private static long outputWeight(Map<PatchShaderType, String> output) {
		long chars = 0;
		for (String source : output.values()) {
			if (source != null) {
				chars += source.length();
			}
		}
		return chars;
	}

	private static class CacheKey {
		final Parameters parameters;
		final String vertex;
		final String geometry;
		final String tessControl;
		final String tessEval;
		final String fragment;
		final String compute;

		public CacheKey(Parameters parameters, String vertex, String geometry, String tessControl, String tessEval, String fragment) {
			this.parameters = parameters;
			this.vertex = vertex;
			this.geometry = geometry;
			this.tessControl = tessControl;
			this.tessEval = tessEval;
			this.fragment = fragment;
			this.compute = null;
		}

		public CacheKey(Parameters parameters, String compute) {
			this.parameters = parameters;
			this.vertex = null;
			this.geometry = null;
			this.tessControl = null;
			this.tessEval = null;
			this.fragment = null;
			this.compute = compute;
		}

		String input(PatchShaderType stage) {
			return switch (stage) {
				case VERTEX -> vertex;
				case GEOMETRY -> geometry;
				case TESS_CONTROL -> tessControl;
				case TESS_EVAL -> tessEval;
				case FRAGMENT -> fragment;
				case COMPUTE -> compute;
			};
		}

		long weight() {
			return length(vertex) + length(geometry) + length(tessControl) + length(tessEval) + length(fragment) + length(compute);
		}

		private static long length(String source) {
			return source != null ? source.length() : 0;
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = 1;
			result = prime * result + ((parameters == null) ? 0 : parameters.hashCode());
			result = prime * result + ((vertex == null) ? 0 : vertex.hashCode());
			result = prime * result + ((geometry == null) ? 0 : geometry.hashCode());
			result = prime * result + ((tessControl == null) ? 0 : tessControl.hashCode());
			result = prime * result + ((tessEval == null) ? 0 : tessEval.hashCode());
			result = prime * result + ((fragment == null) ? 0 : fragment.hashCode());
			result = prime * result + ((compute == null) ? 0 : compute.hashCode());
			return result;
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj)
				return true;
			if (obj == null)
				return false;
			if (getClass() != obj.getClass())
				return false;
			CacheKey other = (CacheKey) obj;
			if (parameters == null) {
				if (other.parameters != null)
					return false;
			} else if (!parameters.equals(other.parameters))
				return false;
			if (vertex == null) {
				if (other.vertex != null)
					return false;
			} else if (!vertex.equals(other.vertex))
				return false;
			if (geometry == null) {
				if (other.geometry != null)
					return false;
			} else if (!geometry.equals(other.geometry))
				return false;
			if (tessControl == null) {
				if (other.tessControl != null)
					return false;
			} else if (!tessControl.equals(other.tessControl))
				return false;
			if (tessEval == null) {
				if (other.tessEval != null)
					return false;
			} else if (!tessEval.equals(other.tessEval))
				return false;
			if (fragment == null) {
				if (other.fragment != null)
					return false;
			} else if (!fragment.equals(other.fragment))
				return false;
			if (compute == null) {
				return other.compute == null;
			} else return compute.equals(other.compute);
		}
	}
}
