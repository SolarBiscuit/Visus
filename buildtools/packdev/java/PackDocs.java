import net.irisshaders.iris.features.FeatureFlags;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.gl.uniform.DynamicLocationalUniformHolder;
import net.irisshaders.iris.gl.uniform.UniformType;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.irisshaders.iris.shaderpack.IdMap;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.uniforms.CommonUniforms;
import net.irisshaders.iris.uniforms.FrameUpdateNotifier;
import net.irisshaders.iris.uniforms.IrisInternalUniforms;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keeps .github/packdev in step with the code.
 * <ul>
 *   <li>uniforms.md is written from the uniforms Visus really registers and the descriptions in uniforms.txt.</li>
 *   <li>The other pages are written by hand. A table between {@code <!-- checked: name -->} and {@code <!-- end -->} must
 *   have a row for each name in the code and none besides; the first cell holds the names, in backticks.</li>
 * </ul>
 * Usage: {@code PackDocs write|check <project folder>}. Gradle: {@code packdevDocs}, {@code packdevCheck}.
 */
public final class PackDocs {
	private static final String IRIS = "src/main/java/net/irisshaders/iris/";
	private static final List<String> problems = new ArrayList<>();
	/** Uniforms that depend on what is being drawn. */
	private static final Set<String> drawn = new TreeSet<>();

	private record Uniform(String type, String updated) {
	}

	public static void main(String[] args) throws Exception {
		boolean write = args[0].equals("write");
		Path root = Path.of(args[1]);
		Path pages = root.resolve(".github/packdev");
		Path uniformsPage = pages.resolve("uniforms.md");
		String text = uniformsPage(uniforms(), Files.readAllLines(root.resolve("buildtools/packdev/uniforms.txt")));
		if (write) Files.writeString(uniformsPage, text);
		else if (!Files.exists(uniformsPage) || !lf(Files.readString(uniformsPage)).equals(text)) {
			problems.add("uniforms.md is out of date: run gradlew packdevDocs");
		}

		String properties = read(root, "shaderpack/properties/ShaderProperties.java");
		checked(pages, "properties.md", "properties", directives(properties));
		Set<String> constants = new TreeSet<>();
		for (String file : List.of("PackDirectives", "PackShadowDirectives", "PackRenderTargetDirectives", "ProgramDirectives")) {
			constants.addAll(constants(read(root, "shaderpack/properties/" + file + ".java")));
		}
		checked(pages, "properties.md", "constants", constants);
		Set<String> flags = new TreeSet<>();
		for (FeatureFlags flag : FeatureFlags.values()) if (flag != FeatureFlags.UNKNOWN) flags.add(flag.name());
		checked(pages, "feature-flags.md", "flags", flags);
		checked(pages, "feature-flags.md", "macros", all("define\\(standardDefines, \"(\\w+)\"", read(root, "gl/shader/StandardMacros.java")));
		Set<String> stages = new TreeSet<>();
		for (WorldRenderingPhase phase : WorldRenderingPhase.values()) stages.add(phase.name());
		checked(pages, "feature-flags.md", "stages", stages);
		links(pages);

		if (!problems.isEmpty()) {
			System.err.println("Pack author docs (.github/packdev) do not match the code:");
			problems.forEach(problem -> System.err.println("  " + problem));
			System.exit(1);
		}
		System.out.println("Pack author docs: " + (write ? "written" : "in step with the code"));
	}

	private static String lf(String text) {
		return text.replace("\r\n", "\n");
	}

	private static String read(Path root, String file) throws IOException {
		return lf(Files.readString(root.resolve(IRIS + file)));
	}

	// ---- uniforms ---------------------------------------------------------------------------------------------------

	private static Map<String, Uniform> uniforms() throws Exception {
		Map<String, Uniform> found = new LinkedHashMap<>();
		DynamicLocationalUniformHolder[] self = new DynamicLocationalUniformHolder[1];
		InvocationHandler collect = (proxy, method, args) -> {
			String kind = method.getName();
			if (kind.equals("location")) return java.util.OptionalInt.empty();
			String name = null, updated = "when it changes";
			for (Object arg : args == null ? new Object[0] : args) {
				if (arg instanceof String s) name = s;
				if (arg instanceof UniformUpdateFrequency f) {
					updated = switch (f) {
						case ONCE -> "never";
						case PER_TICK -> "each tick";
						default -> "each frame";
					};
				}
			}
			if (name != null && !kind.equals("externallyManagedUniform")) found.putIfAbsent(name, new Uniform(type(kind), updated));
			return self[0];
		};
		self[0] = (DynamicLocationalUniformHolder) Proxy.newProxyInstance(PackDocs.class.getClassLoader(),
			new Class<?>[]{DynamicLocationalUniformHolder.class}, collect);
		PackDirectives directives = new PackDirectives(Set.of(), ShaderProperties.empty());
		FrameUpdateNotifier notifier = new FrameUpdateNotifier();
		CommonUniforms.addNonDynamicUniforms(self[0], emptyIdMap(), directives, notifier);
		Set<String> perFrame = new TreeSet<>(found.keySet());
		CommonUniforms.addDynamicUniforms(self[0], FogMode.PER_FRAGMENT);
		for (String name : found.keySet()) if (!perFrame.contains(name) && !name.startsWith("iris_")) drawn.add(name);
		found.keySet().removeIf(name -> name.startsWith("iris_") || name.startsWith("u_"));
		return found;
	}

	private static IdMap emptyIdMap() throws Exception {
		Path folder = Files.createTempDirectory("visus-packdocs");
		try {
			var create = IdMap.class.getDeclaredConstructors()[0];
			create.setAccessible(true);
			return (IdMap) create.newInstance(folder, null, List.of());
		} finally {
			Files.delete(folder);
		}
	}

	private static String type(String method) {
		return switch (method) {
			case "uniform1f" -> "float";
			case "uniform1i" -> "int";
			case "uniform1b" -> "bool";
			case "uniform2f" -> "vec2";
			case "uniform2i" -> "ivec2";
			case "uniform3f", "uniform3d", "uniformTruncated3f", "uniformVanilla3f" -> "vec3";
			case "uniform3i" -> "ivec3";
			case "uniform4f", "uniform4fArray" -> "vec4";
			case "uniform4i" -> "ivec4";
			case "uniformMatrix", "uniformMatrixFromArray" -> "mat4";
			default -> throw new IllegalArgumentException("PackDocs does not know the type of " + method);
		};
	}

	private static String uniformsPage(Map<String, Uniform> uniforms, List<String> data) {
		StringBuilder out = new StringBuilder("""
			<!-- Written by gradlew packdevDocs. Edit buildtools/packdev/uniforms.txt, not this file. -->
			# Uniforms

			A uniform is a value that the game hands to your shader, such as the time of day. Declare it with its name and type, and
			Visus fills it in:

			```glsl
			uniform float rainStrength;   // 0.0 when dry, 1.0 in full rain
			uniform vec3 skyColor;

			void main() {
			    vec3 fog = mix(skyColor, vec3(0.4), rainStrength);
			}
			```

			New to this? [Your first shader pack](first-pack.md) uses uniforms step by step. A value that is not in the list can often be
			computed once for all shaders as a [custom uniform](properties.md#custom-uniforms).

			Names that start with `iris_` are internal; a pack that
			uses one does not load.

			"Updated" says how often the value can change.

			These depend on what is being drawn and cannot be used in [custom uniforms](properties.md#custom-uniforms):
			""");
		out.append(String.join(", ", drawn.stream().map(name -> "`" + name + "`").toList())).append(".\n");
		Set<String> described = new LinkedHashSet<>();
		for (String line : data) {
			if (line.isBlank() || line.startsWith("#")) continue;
			if (line.startsWith("== ")) {
				out.append("\n## ").append(line.substring(3)).append("\n\n| Name | Type | Updated | Value |\n|---|---|---|---|\n");
				continue;
			}
			int bar = line.indexOf(" | ");
			String name = line.substring(0, bar);
			Uniform uniform = uniforms.get(name);
			if (!described.add(name)) problems.add("uniforms.txt describes " + name + " twice");
			if (uniform == null) {
				problems.add("uniforms.txt describes " + name + ", which is not registered");
				continue;
			}
			out.append("| `").append(name).append("` | ").append(uniform.type).append(" | ").append(uniform.updated).append(" | ")
				.append(line.substring(bar + 3)).append(" |\n");
		}
		for (String name : uniforms.keySet()) if (!described.contains(name)) problems.add("uniforms.txt does not describe " + name);
		return out.toString();
	}

	// ---- names in the code ------------------------------------------------------------------------------------------

	/** Names in shaders.properties; a prefix ends with a dot. */
	private static Set<String> directives(String source) {
		Set<String> names = new TreeSet<>();
		names.addAll(all("\"([\\w.]+)\"\\.equals\\(key\\)", source));
		names.addAll(all("key\\.startsWith\\(\"([\\w.]+)\"\\)", source));
		names.addAll(all("handle(?:Boolean|Int|WhitespacedList)Directive\\(key, value, \"([\\w.]+)\"", source));
		names.addAll(all("handle(?:Pass|TwoArg|ProgramEnabled|AffixedInt|PrefixedWhitespacedList)Directive\\(\"([\\w.]+)\"", source));
		return names;
	}

	/** Names of constants and comments in shader files; a part that depends on a buffer is written as <buffer>. */
	private static Set<String> constants(String source) {
		Set<String> names = new TreeSet<>(all("accept(?:Const|Comment)\\w+Directive\\(\"(\\w+)\",", source));
		for (String suffix : all("accept(?:Const|Comment)\\w+Directive\\((?:bufferName|LEGACY_RENDER_TARGETS\\.get\\(index\\)) \\+ \"(\\w+)\"", source)) {
			names.add("<buffer>" + suffix);
		}
		Matcher m = Pattern.compile("accept(?:Const|Comment)\\w+Directive\\(\"(\\w+)\" \\+ (?:index|i)(?: \\+ \"(\\w+)\")?").matcher(source);
		while (m.find()) {
			boolean known = m.group(1).equals("colortex");
			names.add((known ? "<buffer>" : m.group(1) + "<n>") + (m.group(2) == null ? "" : m.group(2)));
		}
		return names;
	}

	private static Set<String> all(String regex, String source) {
		Set<String> names = new TreeSet<>();
		Matcher m = Pattern.compile(regex).matcher(source);
		while (m.find()) names.add(m.group(1));
		return names;
	}

	// ---- names on the pages -----------------------------------------------------------------------------------------

	private static final Pattern CODE = Pattern.compile("`([^`]+)`");

	private static void checked(Path pages, String page, String part, Set<String> expected) throws IOException {
		Set<String> found = new TreeSet<>();
		boolean inside = false, any = false;
		for (String line : lf(Files.readString(pages.resolve(page))).split("\n")) {
			if (line.startsWith("<!-- checked: ")) inside = line.equals("<!-- checked: " + part + " -->");
			else if (line.equals("<!-- end -->")) inside = false;
			any |= inside;
			if (!inside || !line.startsWith("| `")) continue;
			Matcher m = CODE.matcher(line.substring(0, line.indexOf(" | ", 2)));
			while (m.find()) found.add(m.group(1));
		}
		if (!any) problems.add(page + " has no part <!-- checked: " + part + " -->");
		// `scale.<program>` on the page is the prefix "scale." in the code.
		Map<String, String> byPrefix = new TreeMap<>();
		for (String name : found) {
			int at = name.indexOf('<');
			byPrefix.put(at > 0 && name.charAt(at - 1) == '.' && !expected.contains(name) ? name.substring(0, at) : name, name);
		}
		for (String name : expected) if (!byPrefix.containsKey(name)) problems.add(page + ": " + part + " lacks " + name);
		for (String name : byPrefix.keySet()) if (!expected.contains(name)) problems.add(page + ": " + byPrefix.get(name) + " is not in the code (" + part + ")");
	}

	/** Links between the pages, with their headings. */
	private static void links(Path pages) throws IOException {
		try (var files = Files.list(pages)) {
			for (Path file : files.filter(f -> f.toString().endsWith(".md")).sorted().toList()) {
				Matcher m = Pattern.compile("\\]\\(([^)#:]*)(?:#([^)]+))?\\)").matcher(Files.readString(file));
				while (m.find()) {
					Path target = m.group(1).isEmpty() ? file : pages.resolve(m.group(1)).normalize();
					if (!Files.exists(target)) problems.add(file.getFileName() + " links to " + m.group(1) + ", which does not exist");
					else if (m.group(2) != null && !headings(target).contains(m.group(2))) problems.add(file.getFileName() + " links to " + m.group() + ", which has no such heading");
				}
			}
		}
	}

	private static Set<String> headings(Path page) throws IOException {
		Set<String> names = new TreeSet<>();
		for (String line : Files.readAllLines(page)) {
			if (line.startsWith("#")) names.add(line.replaceFirst("^#+ ", "").toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\w\\- ]", "").replace(' ', '-'));
		}
		return names;
	}
}
