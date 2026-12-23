package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;
import dev.visus.api.bridge.VertexSnippet;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;
import java.util.function.Function;

/**
 * Registrations of the bridge API (architecture §4.8). Writers are synchronized and publish copy-on-write snapshots,
 * so readers on the render thread never lock. No Minecraft or GL types, so it is unit-tested directly.
 */
public final class BridgeRegistry {
	public record OptionOverride(String owner, String option, String value, Policy policy) {
	}

	public record MaterialMapping(String owner, String block, String referenceBlock, Policy policy) {
	}

	public record Snippet(String owner, VertexSnippet snippet, Policy policy) {
	}

	public record Ubo(String owner, String blockName, String declaration, int binding) {
	}

	private static final OptionOverride[] NO_OPTIONS = {};
	private static final MaterialMapping[] NO_MATERIALS = {};
	private static final Snippet[] NO_SNIPPETS = {};
	private static final Ubo[] NO_UBOS = {};
	/** {@link #glslFingerprint()} while no snippet is registered: the transform then adds nothing. */
	public static final String NO_GLSL = "none";

	private volatile OptionOverride[] options = NO_OPTIONS;
	private volatile MaterialMapping[] materials = NO_MATERIALS;
	private volatile Snippet[] snippets = NO_SNIPPETS;
	private volatile Ubo[] ubos = NO_UBOS;
	private volatile int version;
	private volatile String glslFingerprint = NO_GLSL;

	/** Sets or replaces {@code owner}'s value for {@code option}. */
	public synchronized void setOption(String owner, String option, String value, Policy policy) {
		OptionOverride entry = new OptionOverride(requireOwner(owner), requireText(option, "option"),
			Objects.requireNonNull(value, "value"), Objects.requireNonNull(policy, "policy"));
		// Visus 0.13.0: the same registration again changes nothing; here and below.
		if (Arrays.asList(options).contains(entry)) return;
		OptionOverride[] next = Arrays.stream(options)
			.filter(o -> !(o.owner.equals(owner) && o.option.equals(option)))
			.toArray(OptionOverride[]::new);
		options = append(next, entry);
		version++;
	}

	public synchronized void clearOptions(String owner) {
		OptionOverride[] next = Arrays.stream(options).filter(o -> !o.owner.equals(owner)).toArray(OptionOverride[]::new);
		if (next.length != options.length) {
			options = next;
			version++;
		}
	}

	public synchronized void addMaterial(String owner, String block, String referenceBlock, Policy policy) {
		MaterialMapping entry = new MaterialMapping(requireOwner(owner), requireId(block), requireId(referenceBlock),
			Objects.requireNonNull(policy, "policy"));
		if (Arrays.asList(materials).contains(entry)) return;
		materials = append(materials, entry);
		version++;
	}

	/**
	 * Adds a snippet; one with the same owner and id replaces the earlier one. Kept in owner order (Visus 0.12.0), so
	 * the GLSL does not depend on which mod loaded first.
	 */
	public synchronized void addSnippet(String owner, VertexSnippet snippet, Policy policy) {
		requireOwner(owner);
		Objects.requireNonNull(snippet, "snippet");
		if (Arrays.asList(snippets).contains(new Snippet(owner, snippet, policy))) return;
		Snippet[] next = Arrays.stream(snippets)
			.filter(s -> !(s.owner.equals(owner) && s.snippet.id().equals(snippet.id())))
			.toArray(Snippet[]::new);
		snippets = insert(next, new Snippet(owner, snippet, Objects.requireNonNull(policy, "policy")), Snippet::owner);
		glslFingerprint = fingerprint(snippets, ubos);
		version++;
	}

	/**
	 * Reserves a uniform buffer binding, counting down from {@code maxBindings - 1}. The same owner and block name get
	 * the same binding again.
	 *
	 * @throws IllegalStateException if the limit is not known yet, no binding is left, or the block is re-declared
	 *                               differently
	 */
	public synchronized int reserveUbo(String owner, String blockName, String declaration, int maxBindings) {
		requireOwner(owner);
		requireText(blockName, "blockName");
		requireText(declaration, "declaration");
		for (Ubo ubo : ubos) {
			if (ubo.blockName.equals(blockName)) {
				if (!ubo.owner.equals(owner) || !ubo.declaration.equals(declaration)) {
					throw new IllegalStateException("Uniform block " + blockName + " is already reserved by " + ubo.owner);
				}
				return ubo.binding;
			}
		}
		if (maxBindings <= 0) {
			throw new IllegalStateException("The uniform buffer binding limit is not known before the render system starts");
		}
		int binding = maxBindings - 1 - ubos.length;
		// Binding 0 is Sodium's ubo_DrawParameters; Flywheel uses the low bindings too.
		if (binding < 8) {
			throw new IllegalStateException("No uniform buffer binding left for " + owner + " (" + blockName + ")");
		}
		ubos = insert(ubos, new Ubo(owner, blockName, declaration, binding), Ubo::owner);
		glslFingerprint = fingerprint(snippets, ubos);
		version++;
		return binding;
	}

	public OptionOverride[] options() {
		return options;
	}

	public MaterialMapping[] materials() {
		return materials;
	}

	public Snippet[] snippets() {
		return snippets;
	}

	public Ubo[] ubos() {
		return ubos;
	}

	/** Changes with every registration. */
	public int version() {
		return version;
	}

	/**
	 * Visus 0.12.0 (V-29): what the registrations add to a terrain vertex program, as a hash. Equal in every session
	 * with the same mods, whatever order they registered in, so it can be part of the disk cache key. Options and
	 * material ids are left out: they change the pack's sources and the block ids, not the transform.
	 */
	public String glslFingerprint() {
		return glslFingerprint;
	}

	private static String fingerprint(Snippet[] snippets, Ubo[] ubos) {
		// SnippetGlsl declares the blocks only when a snippet runs.
		if (snippets.length == 0) {
			return NO_GLSL;
		}
		MessageDigest sha;
		try {
			sha = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required of every JDK", e);
		}
		for (Snippet s : snippets) {
			VertexSnippet v = s.snippet;
			hash(sha, "snippet", s.owner, s.policy.name(), v.id(), v.body(), Integer.toString(v.meshMask()), v.packMarker(),
				Integer.toString(v.declarations().size()));
			hash(sha, v.declarations().toArray(String[]::new));
		}
		for (Ubo u : ubos) {
			// Not the binding number: it is set on the linked program, never written into the source.
			hash(sha, "block", u.owner, u.blockName, u.declaration);
		}
		return HexFormat.of().formatHex(sha.digest());
	}

	/** Each text with its length first, so moving characters between two fields changes the hash. */
	private static void hash(MessageDigest sha, String... texts) {
		for (String text : texts) {
			byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
			sha.update((byte) (bytes.length >>> 24));
			sha.update((byte) (bytes.length >>> 16));
			sha.update((byte) (bytes.length >>> 8));
			sha.update((byte) bytes.length);
			sha.update(bytes);
		}
	}

	private static String requireOwner(String owner) {
		return requireText(owner, "owner");
	}

	private static String requireText(String text, String what) {
		if (text == null || text.isBlank()) {
			throw new IllegalArgumentException(what + " must not be blank");
		}
		return text;
	}

	private static String requireId(String id) {
		requireText(id, "block id");
		if (id.indexOf(':') <= 0 || id.indexOf(':') != id.lastIndexOf(':') || id.startsWith("#")) {
			throw new IllegalArgumentException("Expected a namespaced block id such as minecraft:oak_leaves, got " + id);
		}
		return id;
	}

	/** A copy with {@code element} after the last entry whose owner sorts before or equal to its own. */
	private static <T> T[] insert(T[] array, T element, Function<T, String> owner) {
		int at = array.length;
		while (at > 0 && owner.apply(array[at - 1]).compareTo(owner.apply(element)) > 0) {
			at--;
		}
		T[] next = Arrays.copyOf(array, array.length + 1);
		System.arraycopy(array, at, next, at + 1, array.length - at);
		next[at] = element;
		return next;
	}

	private static <T> T[] append(T[] array, T element) {
		T[] next = Arrays.copyOf(array, array.length + 1);
		next[array.length] = element;
		return next;
	}
}
