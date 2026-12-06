package dev.visus.api.impl.bridge;

import dev.visus.api.bridge.Policy;
import dev.visus.api.bridge.VertexSnippet;

import java.util.Arrays;
import java.util.Objects;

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

	private volatile OptionOverride[] options = NO_OPTIONS;
	private volatile MaterialMapping[] materials = NO_MATERIALS;
	private volatile Snippet[] snippets = NO_SNIPPETS;
	private volatile Ubo[] ubos = NO_UBOS;
	private volatile int version;

	/** Sets or replaces {@code owner}'s value for {@code option}. */
	public synchronized void setOption(String owner, String option, String value, Policy policy) {
		OptionOverride entry = new OptionOverride(requireOwner(owner), requireText(option, "option"),
			Objects.requireNonNull(value, "value"), Objects.requireNonNull(policy, "policy"));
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
		materials = append(materials, new MaterialMapping(requireOwner(owner), requireId(block), requireId(referenceBlock),
			Objects.requireNonNull(policy, "policy")));
		version++;
	}

	/** Adds a snippet; one with the same owner and id replaces the earlier one. */
	public synchronized void addSnippet(String owner, VertexSnippet snippet, Policy policy) {
		requireOwner(owner);
		Objects.requireNonNull(snippet, "snippet");
		Snippet[] next = Arrays.stream(snippets)
			.filter(s -> !(s.owner.equals(owner) && s.snippet.id().equals(snippet.id())))
			.toArray(Snippet[]::new);
		snippets = append(next, new Snippet(owner, snippet, Objects.requireNonNull(policy, "policy")));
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
		ubos = append(ubos, new Ubo(owner, blockName, declaration, binding));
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

	/** Changes with every registration. Part of the shader transform cache key. */
	public int version() {
		return version;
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

	private static <T> T[] append(T[] array, T element) {
		T[] next = Arrays.copyOf(array, array.length + 1);
		next[array.length] = element;
		return next;
	}
}
