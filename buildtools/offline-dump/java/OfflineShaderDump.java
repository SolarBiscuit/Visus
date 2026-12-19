import com.google.common.collect.ImmutableList;
import dev.visus.api.impl.VisusApiImpl;
import dev.visus.api.lod.DefineSink;
import dev.visus.api.lod.LodProgramProvider;
import dev.visus.api.lod.PackSources;
import dev.visus.api.lod.UniformContributor;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.config.IrisConfig;
import net.irisshaders.iris.gl.shader.StandardMacros;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.helpers.OptionalBoolean;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.helpers.Tri;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.SodiumTerrainPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderCreator;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.ShaderPrinter;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.shaderpack.DimensionId;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.irisshaders.iris.shaderpack.programs.ComputeSource;
import net.irisshaders.iris.shaderpack.programs.ProgramFallbackResolver;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.texture.TextureStage;
import net.minecraftforge.fml.loading.FMLPaths;

import org.lwjgl.BufferUtils;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.Callback;
import org.lwjgl.system.CallbackI;
import org.lwjgl.system.Configuration;
import org.lwjgl.system.FunctionProvider;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Pointer;
import org.lwjgl.system.libffi.FFICIF;
import org.lwjgl.system.libffi.FFIType;
import org.lwjgl.system.libffi.LibFFI;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * T1 without the game (Visus testing debt, 2026-12-18): loads a shader pack with Visus's own code and writes the same
 * {@code patched_shaders/} tree the in-game debug dump writes, with no GL context and no Minecraft client.
 * <p>
 * What runs for real: pack loading ({@code ShaderPack}: zip, options from {@code <pack>.txt}, include graph, jcpp),
 * the program set and its fallback resolver, every {@code TransformPatcher} patch family, {@code ShaderPrinter},
 * {@code ShaderCreator.create}/{@code createFallback} (they print before they touch GL; the GL step after the print is
 * expected to fail and is checked to have printed first) and {@code SodiumTerrainPipeline.patchShaders}.
 * <p>
 * What this file stands in for (the T1 Glimmer launch per release catches drift in any of them):
 * <ul>
 *   <li>The driver: {@code StandardMacros} asks GL for the GL/GLSL version, vendor, renderer and extension list.
 *   {@link FakeGl} answers those three queries from a caps profile ({@code caps-<host>.properties}), so the real
 *   define list is built; any other GL call fails.</li>
 *   <li>Mods registered through the Visus API: a contributors profile says which (NeoVoxy's {@code VOXY} define and
 *   its LOD sources, nothing else in RatPack today).</li>
 *   <li>The order {@code IrisRenderingPipeline}'s constructor builds programs in, and whether shadow programs exist:
 *   in game the shadow targets are made when a GL-linked program has an active shadow sampler. Here a program counts
 *   when a shadow sampler name is used in its transformed text outside its declaration.</li>
 * </ul>
 * Not dumped: Flywheel programs (made when Flywheel content comes into view; {@code ALLOW *_flw_pipeline_*}) and
 * Distant Horizons programs (no DH in RatPack).
 * <p>
 * Usage: {@code java -cp <offlineDump runtime classpath> OfflineShaderDump <pack zip or folder> <out dir> <caps
 * profile> <contributors profile>}. Writes {@code <out>/patched_shaders/} and {@code <out>/summary.json}. Gradle:
 * {@code gradlew offlineShaderDump}.
 */
public final class OfflineShaderDump {
	private static final List<String> SHADOW_SAMPLERS;

	static {
		List<String> names = new ArrayList<>(List.of("shadowtex0", "shadowtex0DH", "shadowtex0HW", "shadowtex1",
			"shadowtex1HW", "shadowtex1DH", "shadow", "watershadow", "shadowcolor"));
		for (int i = 0; i < 8; i++) { // PackShadowDirectives.MAX_SHADOW_COLOR_BUFFERS_IRIS
			names.add("shadowcolor" + i);
			names.add("shadowcolorimg" + i);
		}
		SHADOW_SAMPLERS = List.copyOf(names);
	}

	private final Path out;
	private final List<String> notes = new ArrayList<>();
	private Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap;
	private IrisRenderingPipeline pipelineShell;
	private boolean shadowUsed;
	private int programs;

	private OfflineShaderDump(Path out) {
		this.out = out;
	}

	public static void main(String[] args) throws Exception {
		if (args.length < 4) {
			System.err.println("usage: OfflineShaderDump <pack zip or folder> <out dir> <caps profile> <contributors profile>");
			System.exit(2);
		}
		Path pack = Path.of(args[0]);
		Path out = Path.of(args[1]).toAbsolutePath();
		Properties caps = load(Path.of(args[2]));
		Properties contributors = load(Path.of(args[3]));
		long start = System.nanoTime();
		OfflineShaderDump dump = new OfflineShaderDump(out);
		boolean ok = false;
		String error = null;
		try {
			dump.boot(contributors);
			dump.run(pack, caps);
			ok = true;
		} catch (Throwable t) {
			error = t.toString();
			t.printStackTrace();
		}
		dump.writeSummary(pack, ok, error, (System.nanoTime() - start) / 1_000_000L);
		System.exit(ok ? 0 : 1);
	}

	private static Properties load(Path file) throws IOException {
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			p.load(r);
		}
		return p;
	}

	// ---- environment -------------------------------------------------------------------------------------------------

	private void boot(Properties contributors) throws Exception {
		Files.createDirectories(out);
		// ShaderPrinter writes to GAMEDIR/patched_shaders (read once, in its static initializer).
		FMLPaths.loadAbsolutePaths(out);
		// Debug options on, as in the bench instance: printing is active and the transform prints INDENTED.
		IrisConfig config = new IrisConfig(Files.createTempFile("visus-offline", ".properties"));
		config.setDebugEnabled(true);
		Field irisConfig = Iris.class.getDeclaredField("irisConfig");
		irisConfig.setAccessible(true);
		irisConfig.set(null, config);
		// No transform disk cache: every program is transformed.
		Field resolved = Class.forName("dev.visus.compile.TransformCaches").getDeclaredField("resolved");
		resolved.setAccessible(true);
		resolved.setBoolean(null, true);
		registerContributors(contributors);
		// StandardMacros reads the driver strings through GlStateManager, which asserts the render thread.
		com.mojang.blaze3d.systems.RenderSystem.initRenderThread();
	}

	/** What NeoVoxy's VisusPath registers (sources, colour targets, defines); its uniforms do not change the text. */
	private void registerContributors(Properties p) {
		if (!Boolean.parseBoolean(p.getProperty("voxy.installed", "false"))) {
			return;
		}
		boolean rendering = Boolean.parseBoolean(p.getProperty("voxy.renderingEnabled", "true"));
		String defineVersion = p.getProperty("voxy.defineVersion");
		boolean impersonate = Boolean.parseBoolean(p.getProperty("voxy.impersonateDistantHorizons", "false"));
		List<String> sources = Arrays.stream(p.getProperty("voxy.sourceNames", "").split(","))
			.map(String::trim).filter(s -> !s.isEmpty()).toList();
		int targets = Integer.parseInt(p.getProperty("voxy.extraColorTargets", "0"));
		VisusApiImpl.INSTANCE.lod().register(new LodProgramProvider() {
			@Override
			public String id() {
				return "voxy";
			}

			@Override
			public Collection<String> extraSourceNames() {
				return sources;
			}

			@Override
			public int extraColorTargets() {
				return targets;
			}

			@Override
			public void onProgramSetBuilt(PackSources packSources) {
			}
		});
		VisusApiImpl.INSTANCE.lod().register(new UniformContributor() {
			@Override
			public void defines(DefineSink sink) {
				if (rendering) {
					sink.define("VOXY", Objects.requireNonNull(defineVersion, "voxy.defineVersion"));
					if (impersonate) {
						sink.define("DISTANT_HORIZONS");
					}
				}
			}
		});
		notes.add("contributor stand-in: voxy (VOXY=" + defineVersion + (impersonate ? ", DISTANT_HORIZONS" : "") + ")");
	}

	/**
	 * A "GL context" on this thread that answers {@code glGetString}, {@code glGetStringi} and {@code glGetIntegerv}
	 * from the caps profile and nothing else, so the real {@code StandardMacros.createStandardEnvironmentDefines} runs
	 * (ShaderPack and IrisDefines both call it). Every other GL function has address 0, and LWJGL's checks turn a call
	 * to one into a Java exception. Same technique as AtmospheraLib's test FakeGl (LWJGL 3.3.1, libffi upcalls).
	 */
	static final class FakeGl {
		private static final List<Object> KEEP = new ArrayList<>();

		static void install(Properties caps) throws ReflectiveOperationException {
			Map<Integer, String> strings = Map.of(
				0x1F00, Objects.requireNonNull(caps.getProperty("gl.vendor"), "caps profile: gl.vendor"),
				0x1F01, Objects.requireNonNull(caps.getProperty("gl.renderer"), "caps profile: gl.renderer"),
				0x1F02, Objects.requireNonNull(caps.getProperty("gl.version"), "caps profile: gl.version"),
				0x8B8C, Objects.requireNonNull(caps.getProperty("glsl.version"), "caps profile: glsl.version"));
			List<String> extensions = Arrays.stream(caps.getProperty("gl.extensions", "").split("[,\\s]+"))
				.map(String::trim).filter(s -> !s.isEmpty()).toList();
			Map<Integer, Long> stringAddresses = new HashMap<>();
			strings.forEach((name, value) -> stringAddresses.put(name, utf8(value)));
			long[] extensionAddresses = extensions.stream().mapToLong(FakeGl::utf8).toArray();

			Callback getString = new StringCallback(LibFFI.ffi_type_pointer, 1) {
				@Override
				long answer(long args) {
					return stringAddresses.getOrDefault(MemoryUtil.memGetInt(MemoryUtil.memGetAddress(args)), 0L);
				}
			};
			Callback getStringi = new StringCallback(LibFFI.ffi_type_pointer, 2) {
				@Override
				long answer(long args) {
					int index = MemoryUtil.memGetInt(MemoryUtil.memGetAddress(args + Pointer.POINTER_SIZE));
					return index >= 0 && index < extensionAddresses.length ? extensionAddresses[index] : 0L;
				}
			};
			Callback getIntegerv = new StringCallback(LibFFI.ffi_type_void, 0) {
				@Override
				long answer(long args) {
					int pname = MemoryUtil.memGetInt(MemoryUtil.memGetAddress(args));
					long data = MemoryUtil.memGetAddress(MemoryUtil.memGetAddress(args + Pointer.POINTER_SIZE));
					MemoryUtil.memPutInt(data, pname == 0x821D ? extensionAddresses.length : 0); // GL_NUM_EXTENSIONS
					return 0L;
				}
			};
			KEEP.addAll(List.of(getString, getStringi, getIntegerv));
			Map<String, Long> functions = Map.of("glGetString", getString.address(), "glGetStringi", getStringi.address(),
				"glGetIntegerv", getIntegerv.address());

			Configuration.OPENGL_EXPLICIT_INIT.set(true);
			FunctionProvider provider = new FunctionProvider() {
				@Override
				public long getFunctionAddress(ByteBuffer name) {
					return functions.getOrDefault(MemoryUtil.memASCII(name), 0L);
				}

				@Override
				public long getFunctionAddress(CharSequence name) {
					return functions.getOrDefault(name.toString(), 0L);
				}
			};
			Constructor<GLCapabilities> c = GLCapabilities.class.getDeclaredConstructor(FunctionProvider.class, Set.class,
				boolean.class, IntFunction.class);
			c.setAccessible(true);
			IntFunction<PointerBuffer> buffers = BufferUtils::createPointerBuffer;
			GLCapabilities capabilities = c.newInstance(provider, new HashSet<>(Set.of("OpenGL11", "OpenGL20", "OpenGL30")), true, buffers);
			// LWJGL clears a version or extension flag whose entry points are missing (here: all of them). Pack loading
			// reads the flags (IrisRenderSystem.supportsBufferBlending, supportsSSBO, ...), so set them from the profile.
			Matcher v = Pattern.compile("^(\\d+)\\.(\\d+)").matcher(strings.get(0x1F02));
			if (!v.find()) {
				throw new IllegalStateException("caps profile: cannot read gl.version " + strings.get(0x1F02));
			}
			int version = Integer.parseInt(v.group(1)) * 10 + Integer.parseInt(v.group(2));
			Set<String> extensionSet = new HashSet<>(extensions);
			Pattern versionFlag = Pattern.compile("OpenGL(\\d)(\\d)");
			for (Field f : GLCapabilities.class.getFields()) {
				if (f.getType() != boolean.class) {
					continue;
				}
				Matcher m = versionFlag.matcher(f.getName());
				boolean on = m.matches() ? Integer.parseInt(m.group(1) + m.group(2)) <= version : extensionSet.contains(f.getName());
				if (on) {
					f.setAccessible(true);
					f.setBoolean(capabilities, true);
				}
			}
			GL.setCapabilities(capabilities);
			// Set by IrisRenderSystem.initRenderer from entry points; FeatureFlags reads them at pack load.
			Class<?> rs = Class.forName("net.irisshaders.iris.gl.IrisRenderSystem");
			setStatic(rs, "supportsCompute", version >= 43);
			setStatic(rs, "supportsTesselation", version >= 40 || extensionSet.contains("GL_ARB_tessellation_shader"));
		}

		private static void setStatic(Class<?> type, String name, Object value) throws ReflectiveOperationException {
			Field f = type.getDeclaredField(name);
			f.setAccessible(true);
			f.set(null, value);
		}

		private static long utf8(String s) {
			ByteBuffer b = MemoryUtil.memUTF8(s, true);
			KEEP.add(b);
			return MemoryUtil.memAddress(b);
		}

		/** A libffi upcall {@code ret f(uint32, ...)}: {@code args} is uint32 then pointers or uint32s. */
		private abstract static class StringCallback extends Callback implements CallbackI {
			private final FFICIF cif;

			StringCallback(FFIType ret, int kind) {
				this(cif(ret, kind));
			}

			private StringCallback(FFICIF cif) {
				super(cif);
				this.cif = cif;
			}

			private static FFICIF cif(FFIType ret, int kind) {
				return switch (kind) {
					case 1 -> APIUtil.apiCreateCIF(LibFFI.FFI_DEFAULT_ABI, ret, LibFFI.ffi_type_uint32);
					case 2 -> APIUtil.apiCreateCIF(LibFFI.FFI_DEFAULT_ABI, ret, LibFFI.ffi_type_uint32, LibFFI.ffi_type_uint32);
					default -> APIUtil.apiCreateCIF(LibFFI.FFI_DEFAULT_ABI, ret, LibFFI.ffi_type_uint32, LibFFI.ffi_type_pointer);
				};
			}

			@Override
			public FFICIF getCallInterface() {
				return cif;
			}

			/** Never throws: an exception must not unwind through the native frame. */
			@Override
			public void callback(long ret, long args) {
				long value;
				try {
					value = answer(args);
				} catch (Throwable t) {
					value = 0L;
				}
				if (cif.rtype().address() == LibFFI.ffi_type_pointer.address()) {
					MemoryUtil.memPutAddress(ret, value);
				}
			}

			abstract long answer(long args);
		}
	}

	// ---- pack ----------------------------------------------------------------------------------------------------------

	private void run(Path packPath, Properties caps) throws Exception {
		Map<String, String> options = new HashMap<>();
		Path txt = packPath.resolveSibling(packPath.getFileName() + ".txt");
		if (Files.exists(txt)) {
			load(txt).forEach((k, v) -> options.put((String) k, (String) v));
		}
		options.putAll(dev.visus.api.impl.bridge.BridgeHooks.applyOptionOverrides(options).effective());

		FileSystem zip = null;
		Path shaders;
		if (Files.isDirectory(packPath)) {
			shaders = packPath.resolve("shaders");
		} else {
			zip = FileSystems.newFileSystem(packPath, OfflineShaderDump.class.getClassLoader());
			shaders = findShaders(zip);
		}
		try {
			FakeGl.install(caps);
			ImmutableList<StringPair> env = StandardMacros.createStandardEnvironmentDefines();
			ShaderPack pack = new ShaderPack(shaders, options, env);
			ProgramSet set = pack.getProgramSet(DimensionId.OVERWORLD);
			// From here on no GL query is wanted. ShaderCreator's GL step after each print must fail in Java:
			// RenderSystem.assertOnRenderThread throws once no render thread is set, before LWJGL's native code
			// (which aborts the JVM on a missing entry point).
			GL.setCapabilities(null);
			Field renderThread = com.mojang.blaze3d.systems.RenderSystem.class.getDeclaredField("renderThread");
			renderThread.setAccessible(true);
			renderThread.set(null, null);
			buildLikeThePipeline(set);
			referencedExtensions(shaders, caps);
		} finally {
			if (zip != null) {
				zip.close();
			}
		}
	}

	private static Path findShaders(FileSystem zip) throws IOException {
		Path direct = zip.getPath("shaders");
		if (Files.exists(direct)) {
			return direct;
		}
		try (Stream<Path> s = Files.walk(zip.getRootDirectories().iterator().next())) {
			return s.filter(Files::isDirectory).filter(p -> p.getFileName() != null && p.getFileName().toString().replace("/", "").equals("shaders"))
				.findFirst().orElseThrow(() -> new IOException("no shaders directory in the pack"));
		}
	}

	/** The pack's {@code MC_GL_*} extension tests that the caps profile leaves undefined, for the summary. */
	private void referencedExtensions(Path shaders, Properties caps) throws IOException {
		Set<String> defined = new TreeSet<>(Arrays.asList(caps.getProperty("gl.extensions", "").split("[,\\s]+")));
		Set<String> asked = new TreeSet<>();
		Pattern ext = Pattern.compile("\\bMC_(GL_[A-Z]+_\\w+)");
		try (Stream<Path> s = Files.walk(shaders)) {
			for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
				String name = p.getFileName().toString();
				if (!(name.endsWith(".glsl") || name.endsWith(".vsh") || name.endsWith(".fsh") || name.endsWith(".gsh") || name.endsWith(".csh")
					|| name.endsWith(".tcs") || name.endsWith(".tes"))) {
					continue;
				}
				Matcher m = ext.matcher(new String(Files.readAllBytes(p), StandardCharsets.UTF_8));
				while (m.find()) {
					if (!m.group(1).startsWith("GL_VENDOR_") && !m.group(1).startsWith("GL_RENDERER_") && !m.group(1).equals("GL_VERSION")) {
						asked.add(m.group(1));
					}
				}
			}
		}
		asked.removeAll(defined);
		if (!asked.isEmpty()) {
			notes.add("extension tests the caps profile does not define: " + asked);
		}
	}

	// ---- IrisRenderingPipeline's constructor, transform steps only ----------------------------------------------------

	private void buildLikeThePipeline(ProgramSet set) throws Exception {
		ShaderPrinter.resetPrintState();
		textureMap = set.getPackDirectives().getTextureMap();
		pipelineShell = shell(IrisRenderingPipeline.class);
		setField(IrisRenderingPipeline.class, pipelineShell, "customTextureMap", textureMap);
		ProgramFallbackResolver resolver = new ProgramFallbackResolver(set);

		computes(set.getShadowCompute(), TextureStage.GBUFFERS_AND_SHADOW);
		composites(set.getBegin(), set.getBeginCompute(), TextureStage.BEGIN);
		composites(set.getPrepare(), set.getPrepareCompute(), TextureStage.PREPARE);
		composites(set.getDeferred(), set.getDeferredCompute(), TextureStage.DEFERRED);
		composites(set.getComposite(), set.getCompositeCompute(), TextureStage.COMPOSITE_AND_FINAL);
		Optional<ProgramSource> fin = set.getCompositeFinal();
		if (fin.isPresent()) {
			composite(fin.get(), TextureStage.COMPOSITE_AND_FINAL);
			computes(set.getFinalCompute(), TextureStage.COMPOSITE_AND_FINAL);
		}

		// ShaderMap: every key in order. Shadow keys only once the shadow targets exist; in game the gbuffer keys
		// before them can make the targets (their samplers), so the decision is taken key by key.
		for (ShaderKey key : ShaderKey.values()) {
			if (key.isShadow() && !shadowUsed) {
				continue;
			}
			Optional<ProgramSource> source = resolver.resolve(key.getProgram());
			Path last = newestBefore();
			if (source.isEmpty()) {
				expectGlFailure(key.getName(), last, () -> ShaderCreator.createFallback(key.getName(), null, null,
					key.getAlphaTest(), key.getVertexFormat(), key.isShadow() ? net.irisshaders.iris.gl.blending.BlendModeOverride.OFF : null,
					pipelineShell, key.getFogMode(), key == ShaderKey.GLINT, key.isText(), key.hasDiffuseLighting(), key.isIntensity(),
					key.shouldIgnoreLightmap()));
			} else {
				ProgramId id = key.getProgram();
				boolean isLines = id == ProgramId.Line && resolver.has(ProgramId.Line);
				boolean glint = !key.isShadow() && key.isGlint();
				ShaderAttributeInputs inputs = new ShaderAttributeInputs(key.getVertexFormat(), key.shouldIgnoreLightmap(), isLines, glint, key.isText());
				FogMode fog = key.isShadow() ? FogMode.PER_VERTEX : key.getFogMode();
				expectGlFailure(key.getName(), last, () -> ShaderCreator.create(pipelineShell, key.getName(), source.get(), id, null, null,
					key.getAlphaTest(), key.getVertexFormat(), inputs, null, pipelineShell, null, fog, key.isIntensity(),
					key.shouldIgnoreLightmap(), key.isShadow(), isLines, null));
				if (!key.isShadow()) {
					noteShadowUse(key.getName());
				}
			}
		}

		WorldRenderingSettings.INSTANCE.setUseSeparateAo(set.getPackDirectives().shouldUseSeparateAo());
		if (!shadowUsed && set.getPackDirectives().getShadowDirectives().isShadowEnabled() == OptionalBoolean.TRUE) {
			shadowUsed = true;
			notes.add("shadow targets from shadow.enabled=true (after the ShaderMap: no shadow gbuffer programs)");
		}
		if (shadowUsed) {
			composites(set.getShadowComposite(), set.getShadowCompCompute(), TextureStage.SHADOWCOMP);
		}

		// SodiumTerrainPipeline: the real patchShaders (Sodium calls it when it makes the chunk programs).
		SodiumTerrainPipeline sodium = shell(SodiumTerrainPipeline.class);
		setField(SodiumTerrainPipeline.class, sodium, "parent", pipelineShell);
		setField(SodiumTerrainPipeline.class, sodium, "programSet", set);
		sodium.patchShaders(null);

		computes(set.getSetup(), TextureStage.SETUP);
		programs = countFiles();
	}

	private void composites(ProgramSource[] sources, ComputeSource[][] computes, TextureStage stage) throws IOException {
		for (int i = 0; i < sources.length; i++) {
			ProgramSource source = sources[i];
			if (source != null && source.isValid()) {
				composite(source, stage);
			}
			if (computes[i] != null) {
				computes(computes[i], stage);
			}
		}
	}

	/** {@code CompositeRenderer.createProgram} / {@code FinalPassRenderer} / {@code ShadowCompositeRenderer}, up to the print. */
	private void composite(ProgramSource source, TextureStage stage) throws IOException {
		Map<PatchShaderType, String> transformed = TransformPatcher.patchComposite(source.getName(),
			source.getVertexSource().orElseThrow(NullPointerException::new), source.getGeometrySource().orElse(null),
			source.getFragmentSource().orElseThrow(NullPointerException::new), stage, textureMap);
		ShaderPrinter.printProgram(source.getName()).addSources(transformed).print();
		if (stage != TextureStage.SHADOWCOMP) {
			noteShadowUse(source.getName());
		}
	}

	private void computes(ComputeSource[] sources, TextureStage stage) {
		for (ComputeSource source : sources) {
			if (source == null || source.getSource().isEmpty()) {
				continue;
			}
			String transformed = TransformPatcher.patchCompute(source.getName(), source.getSource().orElse(null), stage, textureMap);
			ShaderPrinter.printProgram(source.getName()).addSource(PatchShaderType.COMPUTE, transformed).print();
		}
	}

	// ---- shadow use (in game: an active shadow sampler after the GL link) ----------------------------------------------

	private void noteShadowUse(String program) throws IOException {
		if (shadowUsed) {
			return;
		}
		Path dir = out.resolve("patched_shaders");
		try (Stream<Path> s = Files.list(dir)) {
			for (Path p : (Iterable<Path>) s::iterator) {
				String name = p.getFileName().toString();
				if (name.replaceFirst("^\\d+_", "").replaceFirst("\\.[a-z]+$", "").equals(program) && !name.endsWith(".json")) {
					String sampler = usedShadowSampler(Files.readString(p, StandardCharsets.UTF_8));
					if (sampler != null) {
						shadowUsed = true;
						notes.add("shadow targets from " + program + " (" + sampler + ")");
						return;
					}
				}
			}
		}
	}

	static String usedShadowSampler(String glsl) {
		for (String name : SHADOW_SAMPLERS) {
			Pattern word = Pattern.compile("\\b" + name + "\\b");
			for (String line : glsl.split("\n")) {
				if (word.matcher(line).find() && !line.matches("\\s*(layout\\s*\\(.*\\)\\s*)?uniform\\b.*")) {
					return name;
				}
			}
		}
		return null;
	}

	// ---- helpers ------------------------------------------------------------------------------------------------------

	private interface GlStep {
		Object run() throws Exception;
	}

	/** Runs a ShaderCreator step that prints and then builds a GL program; the build must fail only after the print. */
	private void expectGlFailure(String name, Path before, GlStep step) throws Exception {
		try {
			step.run();
		} catch (Exception | LinkageError e) {
			// Any failure counts as the GL step only if the program's files were printed first.
			Path after = newestBefore();
			if (Objects.equals(before, after)) {
				throw new IllegalStateException(name + ": failed before its transform was printed", e);
			}
			return;
		}
		throw new IllegalStateException(name + ": built a GL program without a GL context?");
	}

	/** The name of the newest file in patched_shaders (by program counter), or null. */
	private Path newestBefore() throws IOException {
		Path dir = out.resolve("patched_shaders");
		if (!Files.isDirectory(dir)) {
			return null;
		}
		try (Stream<Path> s = Files.list(dir)) {
			return s.filter(p -> p.getFileName().toString().matches("\\d+_.*"))
				.max((a, b) -> a.getFileName().toString().compareTo(b.getFileName().toString())).orElse(null);
		}
	}

	private int countFiles() throws IOException {
		try (Stream<Path> s = Files.list(out.resolve("patched_shaders"))) {
			return (int) s.count();
		}
	}

	/** An instance without running its constructor (the constructors create GL objects). */
	@SuppressWarnings("unchecked")
	private static <T> T shell(Class<T> type) throws ReflectiveOperationException {
		Class<?> rf = Class.forName("sun.reflect.ReflectionFactory");
		Object factory = rf.getMethod("getReflectionFactory").invoke(null);
		Constructor<?> c = (Constructor<?>) rf.getMethod("newConstructorForSerialization", Class.class, Constructor.class)
			.invoke(factory, type, Object.class.getDeclaredConstructor());
		return (T) c.newInstance();
	}

	private static void setField(Class<?> type, Object target, String name, Object value) throws ReflectiveOperationException {
		Field f = type.getDeclaredField(name);
		f.setAccessible(true);
		f.set(target, value);
	}

	private void writeSummary(Path pack, boolean ok, String error, long millis) throws IOException {
		int files = Files.isDirectory(out.resolve("patched_shaders")) ? countFiles() : 0;
		Map<String, Object> s = new LinkedHashMap<>();
		s.put("tag", "offline-" + out.getFileName());
		s.put("mode", "offline");
		s.put("shaders", pack.getFileName().toString());
		s.put("pipeline_created", ok);
		s.put("pipeline_failed", !ok);
		s.put("dumped_files", files);
		s.put("terrain_programs", ok);
		s.put("shadow", shadowUsed);
		s.put("millis", millis);
		s.put("notes", notes);
		if (error != null) {
			s.put("error", error);
		}
		StringBuilder json = new StringBuilder("{\n");
		int i = 0;
		for (Map.Entry<String, Object> e : s.entrySet()) {
			json.append(" \"").append(e.getKey()).append("\": ").append(jsonValue(e.getValue()));
			json.append(++i < s.size() ? ",\n" : "\n");
		}
		json.append("}\n");
		Files.writeString(out.resolve("summary.json"), json.toString(), StandardCharsets.UTF_8);
		System.out.println("offline dump " + pack.getFileName() + ": " + (ok ? "OK" : "FAILED") + ", " + files + " files, "
			+ millis + " ms" + (notes.isEmpty() ? "" : "; " + String.join("; ", notes)));
	}

	private static String jsonValue(Object v) {
		if (v instanceof String str) {
			return '"' + str.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + '"';
		}
		if (v instanceof List<?> list) {
			StringBuilder b = new StringBuilder("[");
			for (int i = 0; i < list.size(); i++) {
				b.append(i == 0 ? "" : ", ").append(jsonValue(list.get(i)));
			}
			return b.append(']').toString();
		}
		return String.valueOf(v);
	}
}
