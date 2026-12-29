package dev.visus.config;

import dev.visus.shader.ModShaderRules;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Visus's own settings, in {@code config/visus.properties}. Oculus's settings stay in {@code oculus.properties}.
 *
 * <p>Some settings come from mods whose job Visus has built in (architecture §4.4): the shadow-pass skips and the
 * batching skip from Collections of Optimizations' {@code [oculus]} section (0.2.4), and the compile service from
 * RatOptimization's {@code [oculus_shaders]} section (0.3.1). A key missing from this file (a new file, or one written
 * by an older Visus) is taken once from that mod's config if present, otherwise from the default, and the file is
 * rewritten with every key. After that this file is the only source.
 *
 * <p>Values are read once at startup into public fields (read on hot render paths, so plain fields).
 */
public final class VisusConfig {
	public static final String FILE_NAME = "visus.properties";
	public static final String COO_FILE_NAME = "collections_of_optimizations-common.toml";
	public static final String RATOPT_FILE_NAME = "ratoptimization.toml";
	/** Per-driver verdicts of the compile service's self-checks (the driver quirks file). */
	public static final String DRIVER_FILE_NAME = "visus-driver.properties";
	public static final String RATOPT_DRIVER_FILE_NAME = "ratoptimization-oculus-driver.properties";

	/** How a parallel compile path is chosen: always, never, or where the other path cannot run. */
	public enum Mode {
		OFF, ON, AUTO;

		public String id() {
			return name().toLowerCase(Locale.ROOT);
		}

		static Mode parse(String v) {
			if (v == null) {
				return null;
			}
			return switch (v.trim().toLowerCase(Locale.ROOT)) {
				case "on", "true" -> ON;
				case "off", "false" -> OFF;
				case "auto" -> AUTO;
				default -> null;
			};
		}
	}

	/** Where a missing key is migrated from. NONE: a Visus-only key, taken from the default. */
	private enum Source { COO, RATOPT, NONE }

	private enum Kind { BOOL, MODE, CONTEXTS, ORDER, PREPROCESSOR, DISTANCE, WAY, WAYS }

	private record Key(String name, Source source, String section, String sourceKey, String def, Kind kind) {
	}

	private static final List<Key> KEYS = List.of(
		new Key("shadow.skipSignText", Source.COO, "oculus", "skipSignTextInShadowPass", "true", Kind.BOOL),
		new Key("shadow.skipGlint", Source.COO, "oculus", "skipGlintInShadowPass", "true", Kind.BOOL),
		new Key("shadow.skipNameTags", Source.COO, "oculus", "skipNameTagsInShadowPass", "true", Kind.BOOL),
		new Key("shadow.skipBannerPatterns", Source.COO, "oculus", "skipBannerPatternsInShadowPass", "true", Kind.BOOL),
		new Key("shadow.skipHiddenOverlays", Source.NONE, null, null, "false", Kind.BOOL),
		new Key("shadow.entityDistance", Source.NONE, null, null, "0", Kind.DISTANCE),
		new Key("shadow.regionSearch", Source.NONE, null, null, "false", Kind.BOOL),
		new Key("shadow.reuseTerrainList", Source.NONE, null, null, "false", Kind.BOOL),
		new Key("batching.skipWithoutShaders", Source.COO, "oculus", "skipBatchingWithoutShaders", "true", Kind.BOOL),
		new Key("batching.order", Source.NONE, null, null, "sortkey", Kind.ORDER),
		new Key("uniforms.compiled", Source.NONE, null, null, "true", Kind.BOOL),
		new Key("compile.parallelLink", Source.RATOPT, "oculus_shaders", "parallel_link", "true", Kind.BOOL),
		new Key("compile.parallelContexts", Source.RATOPT, "oculus_shaders", "parallel_contexts", "auto", Kind.MODE),
		new Key("compile.contexts", Source.RATOPT, "oculus_shaders", "compile_contexts", "4", Kind.CONTEXTS),
		new Key("compile.auditMixins", Source.RATOPT, "oculus_shaders", "audit_mixins", "true", Kind.BOOL),
		new Key("compile.linkLog", Source.RATOPT, "oculus_shaders", "link_log", "false", Kind.BOOL),
		new Key("compat.sodiumDistanceBands", Source.NONE, null, null, "true", Kind.BOOL),
		new Key("cache.transformDisk", Source.NONE, null, null, "true", Kind.BOOL),
		new Key("loading.preprocessor", Source.NONE, null, null, "visus", Kind.PREPROCESSOR),
		new Key("modShaders.mode", Source.NONE, null, null, "pack", Kind.WAY),
		new Key("modShaders.perShader", Source.NONE, null, null, "", Kind.WAYS)
	);

	private static volatile VisusConfig instance = new VisusConfig(defaults(), "defaults");
	private static volatile Path configDir = Path.of("config");

	/** Skip sign text in the shadow pass. */
	public final boolean skipSignTextInShadow;
	/** Report items as having no enchantment glint in the shadow pass. */
	public final boolean skipGlintInShadow;
	/** Skip entity name tags in the shadow pass. */
	public final boolean skipNameTagsInShadow;
	/** Skip banner pattern layers in the shadow pass, keeping the base cloth. */
	public final boolean skipBannerPatternsInShadow;
	/** Skip the parts of villager clothing that cannot change the outline in the shadow pass (V-88). */
	public final boolean skipHiddenOverlaysInShadow;
	/** Entities further away than this many blocks cast no shadow; 0 leaves it to the pack. */
	public final int shadowEntityDistance;
	/** Find the shadow pass's chunk sections by region (V-87). Off uses Sodium's own search. */
	public final boolean shadowRegionSearch;
	/** Keep the shadow pass's terrain list while it still covers the view (V-37). Off searches the chunks every frame. */
	public final boolean reuseShadowTerrainList;
	/** Use the vanilla entity buffer source while no shader pack is in use. */
	public final boolean skipBatchingWithoutShaders;
	/** Order entity draws with the graph library, as before 0.14.0. The result is the same; this is for comparing. */
	public final boolean graphOrder;
	/** Compile a pack's custom uniforms to bytecode. Off evaluates the expression tree each frame. */
	public final boolean compiledUniforms;
	/** Compile service: warm up pipeline links on the driver's own compiler threads (KHR/ARB_parallel_shader_compile). */
	public final boolean compileParallelLink;
	/** Compile service: compile and link copies on hidden shared GL contexts. */
	public final Mode compileParallelContexts;
	/** Compile service: how many hidden compiler contexts (1 to 8). */
	public final int compileContexts;
	/** Compile service: switch the warm-ups off if other mods patch the classes they run twice. */
	public final boolean compileAuditMixins;
	/** Compile service: log every program link with its time. */
	public final boolean compileLinkLog;
	/**
	 * Emberbium: let its distance-banded terrain draws (front to back, for early depth rejection) run under a shader pack.
	 * Off draws each terrain layer once, as Embeddium does. Read only on Sodium forks that have the bands.
	 */
	public final boolean sodiumDistanceBands;
	/** Keep transformed GLSL on disk between sessions (Fast load, Tier 1). */
	public final boolean transformDiskCache;
	/** Preprocess shader files with {@link dev.visus.glsl.StreamingPreprocessor}; jcpp only for what it does not take. */
	public final boolean streamingPreprocessor;
	/** How shaders of other mods are drawn under a shader pack (V-15). */
	public final ModShaderRules.Way modShaderMode;
	/** Exceptions from {@link #modShaderMode}: {@code mod:shader} or {@code mod:*}. */
	public final Map<String, ModShaderRules.Way> modShaderList;
	/** Values in the file that were not understood, one line each, for the log. */
	public final List<String> problems;
	/** Where the values came from, for the log. */
	public final String source;
	/** Every key with its value in use, for the log. */
	public final String values;

	private VisusConfig(Properties p, String source) {
		this.skipSignTextInShadow = bool(p, "shadow.skipSignText");
		this.skipGlintInShadow = bool(p, "shadow.skipGlint");
		this.skipNameTagsInShadow = bool(p, "shadow.skipNameTags");
		this.skipBannerPatternsInShadow = bool(p, "shadow.skipBannerPatterns");
		this.skipHiddenOverlaysInShadow = bool(p, "shadow.skipHiddenOverlays");
		this.shadowEntityDistance = Integer.parseInt(p.getProperty("shadow.entityDistance"));
		this.shadowRegionSearch = bool(p, "shadow.regionSearch");
		this.reuseShadowTerrainList = bool(p, "shadow.reuseTerrainList");
		this.skipBatchingWithoutShaders = bool(p, "batching.skipWithoutShaders");
		this.graphOrder = p.getProperty("batching.order").equals("graph");
		this.compiledUniforms = bool(p, "uniforms.compiled");
		this.compileParallelLink = bool(p, "compile.parallelLink");
		this.compileParallelContexts = Mode.parse(p.getProperty("compile.parallelContexts"));
		this.compileContexts = Integer.parseInt(p.getProperty("compile.contexts"));
		this.compileAuditMixins = bool(p, "compile.auditMixins");
		this.compileLinkLog = bool(p, "compile.linkLog");
		this.sodiumDistanceBands = bool(p, "compat.sodiumDistanceBands");
		this.transformDiskCache = bool(p, "cache.transformDisk");
		this.streamingPreprocessor = p.getProperty("loading.preprocessor").equals("visus");
		this.modShaderMode = ModShaderRules.Way.parse(p.getProperty("modShaders.mode"));
		List<String> problems = new ArrayList<>();
		this.modShaderList = ModShaderRules.parseList(p.getProperty("modShaders.perShader"), problems);
		this.problems = List.copyOf(problems);
		this.source = source;
		this.values = KEYS.stream().map(k -> k.name() + "=" + p.getProperty(k.name())).collect(java.util.stream.Collectors.joining(", "));
	}

	public static VisusConfig get() {
		return instance;
	}

	/** The config directory given to {@link #init}. */
	public static Path configDir() {
		return configDir;
	}

	/** Loads (or creates) the file in {@code dir}, makes it current, and seeds the driver file from RatOptimization's. */
	public static VisusConfig init(Path dir) throws IOException {
		configDir = dir;
		VisusConfig c = load(dir.resolve(FILE_NAME), dir.resolve(COO_FILE_NAME), dir.resolve(RATOPT_FILE_NAME));
		Path driver = dir.resolve(DRIVER_FILE_NAME);
		Path ratoptDriver = dir.resolve(RATOPT_DRIVER_FILE_NAME);
		if (!Files.exists(driver) && Files.exists(ratoptDriver)) {
			Files.copy(ratoptDriver, driver);
		}
		instance = c;
		return c;
	}

	public static VisusConfig load(Path file, Path cooFile) throws IOException {
		return load(file, cooFile, null);
	}

	/**
	 * Reads {@code file}. Keys it does not have are taken from CoO's or RatOptimization's config (if that file exists)
	 * or the defaults, and then the file is rewritten with every key.
	 */
	public static VisusConfig load(Path file, Path cooFile, Path ratOptFile) throws IOException {
		Properties p = defaults();
		Set<String> present = new LinkedHashSet<>();
		if (Files.exists(file)) {
			Properties read = new Properties();
			try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				read.load(r);
			}
			for (Key k : KEYS) {
				String v = read.getProperty(k.name());
				if (v != null) {
					present.add(k.name());
					String value = normalise(k, v);
					if (value != null) {
						p.setProperty(k.name(), value);
					}
				}
			}
		}
		if (present.size() == KEYS.size()) {
			return new VisusConfig(p, "file");
		}

		Map<Source, Map<String, String>> sections = new HashMap<>();
		sections.put(Source.COO, readSection(cooFile, "oculus"));
		sections.put(Source.RATOPT, readSection(ratOptFile, "oculus_shaders"));
		sections.put(Source.NONE, Map.of());
		List<String> migrated = new ArrayList<>();
		for (Key k : KEYS) {
			if (present.contains(k.name())) {
				continue;
			}
			String value = k.sourceKey() == null ? null : normalise(k, sections.get(k.source()).get(k.sourceKey()));
			if (value != null) {
				p.setProperty(k.name(), value);
				String from = k.source() == Source.COO ? "CoO" : "RatOptimization";
				if (!migrated.contains(from)) {
					migrated.add(from);
				}
			}
		}
		String source = migrated.isEmpty() ? (present.isEmpty() ? "defaults" : "file, new keys from defaults")
			: "migrated from " + String.join(" and ", migrated);
		write(file, p, source);
		return new VisusConfig(p, source);
	}

	private static Map<String, String> readSection(Path toml, String section) throws IOException {
		if (toml == null || !Files.exists(toml)) {
			return Map.of();
		}
		return readTomlSection(Files.readAllLines(toml, StandardCharsets.UTF_8), section);
	}

	private static String normalise(Key k, String v) {
		if (v == null) {
			return null;
		}
		String t = v.trim().toLowerCase(Locale.ROOT);
		return switch (k.kind()) {
			case BOOL -> t.equals("true") || t.equals("false") ? t : null;
			case ORDER -> t.equals("sortkey") || t.equals("graph") ? t : null;
			case PREPROCESSOR -> t.equals("visus") || t.equals("jcpp") ? t : null;
			case MODE -> {
				Mode m = Mode.parse(t);
				yield m == null ? null : m.id();
			}
			case CONTEXTS -> number(t, 1, 8);
			case DISTANCE -> number(t, 0, 1024);
			case WAY -> {
				ModShaderRules.Way way = ModShaderRules.Way.parse(t);
				yield way == null ? null : way.id();
			}
			case WAYS -> t; // read entry by entry, so that one mistake does not drop the others
		};
	}

	private static String number(String t, int min, int max) {
		try {
			return String.valueOf(Math.max(min, Math.min(max, Integer.parseInt(t))));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static void write(Path file, Properties p, String source) throws IOException {
		Files.createDirectories(file.getParent());
		try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			w.write("# Visus settings (Oculus's own settings stay in oculus.properties).\n");
			w.write("# Last written from: " + source + ".\n");
			w.write("#\n");
			w.write("# Shadow pass: skip sign text, enchantment glint, name tags and banner pattern layers. They are rarely\n");
			w.write("# visible in shadows and cost draw calls.\n");
			w.write("# shadow.skipHiddenOverlays: leave out the parts of villager clothing that cannot change the shadow's outline.\n");
			w.write("#   Off: the shadow pass gets cheaper, but the slowest frames got longer on MakeUp (2026-12-24).\n");
			w.write("# shadow.entityDistance: entities further away than this many blocks cast no shadow. 0 leaves it to the pack.\n");
			w.write("# shadow.regionSearch: find the shadow's chunks region by region. false uses Embeddium's search. Off for the same reason.\n");
			w.write("# batching.skipWithoutShaders: use the vanilla entity buffers while no shader pack is in use.\n");
			w.write("# batching.order: sortkey | graph. How entity draws are ordered; graph is the older, slower way to the same order.\n");
			w.write("# uniforms.compiled: compile a pack's custom uniforms to bytecode. false evaluates them step by step.\n");
			w.write("#\n");
			w.write("# Compile service (pack load and apply):\n");
			w.write("#   compile.parallelLink: warm up the pipeline's program links on the driver's compiler threads.\n");
			w.write("#   compile.parallelContexts: auto | on | off. Compile copies on hidden shared GL contexts; auto uses them\n");
			w.write("#     only where parallelLink cannot run (for example AMD on Windows).\n");
			w.write("#   compile.contexts: how many hidden contexts (1 to 8).\n");
			w.write("#   compile.auditMixins: turn the warm-ups off if other mods patch the shader build classes they run twice.\n");
			w.write("#   compile.linkLog: log every program link with its time.\n");
			w.write("#   Each path checks itself per driver; verdicts are kept in " + DRIVER_FILE_NAME + " (delete it to test again).\n");
			w.write("#\n");
			w.write("# compat.sodiumDistanceBands: on Emberbium, keep its front-to-back distance bands for terrain under a shader\n");
			w.write("#   pack (more draw calls, less overdraw). false draws each terrain layer once.\n");
			w.write("# cache.transformDisk: keep transformed shader sources in .minecraft/cache/visus/t1 (512 MB, oldest\n");
			w.write("#   dropped first) so the first apply after a launch skips the transform. /visus cache clear empties it.\n");
			w.write("# loading.preprocessor: visus | jcpp. What reads the #if and #define lines of a pack; jcpp is the older, slower\n");
			w.write("#   one with the same result.\n");
			w.write("# modShaders.mode: pack | own | off. What other mods' own shaders do while a shader pack is in use.\n");
			w.write("#   pack: the shader pack draws them, with its light and fog; the mod's special effect is lost.\n");
			w.write("#   own: the mod's shader draws, laid over the finished picture, without the pack's light and fog.\n");
			w.write("#   off: they stay invisible, as in Oculus.\n");
			w.write("# modShaders.perShader: exceptions, for example botania:starfield=own, some_mod:*=off. The log names each shader\n");
			w.write("#   the first time it is drawn ([mod shaders]).\n");
			for (Key k : KEYS) {
				w.write(k.name() + "=" + p.getProperty(k.name()) + "\n");
			}
		}
	}

	/**
	 * Reads {@code key = value} lines from one {@code [section]} of a flat TOML file. Enough for CoO's and
	 * RatOptimization's configs: no nested tables, no multi-line values.
	 */
	static Map<String, String> readTomlSection(List<String> lines, String section) {
		Map<String, String> out = new HashMap<>();
		boolean in = false;
		for (String raw : lines) {
			String line = raw.trim();
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}
			if (line.startsWith("[")) {
				in = line.equals("[" + section + "]");
				continue;
			}
			int eq = line.indexOf('=');
			if (in && eq > 0) {
				String value = line.substring(eq + 1).trim();
				int quote = value.startsWith("\"") ? value.indexOf('"', 1) : -1;
				int hash = value.indexOf('#', quote + 1); // Visus 0.14.0: a # inside the quotes is part of the value
				if (hash >= 0) {
					value = value.substring(0, hash).trim();
				}
				if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
					value = value.substring(1, value.length() - 1);
				}
				out.put(line.substring(0, eq).trim(), value);
			}
		}
		return out;
	}

	private static Properties defaults() {
		Properties p = new Properties();
		for (Key k : KEYS) {
			p.setProperty(k.name(), k.def());
		}
		return p;
	}

	private static boolean bool(Properties p, String key) {
		return Boolean.parseBoolean(p.getProperty(key));
	}
}
