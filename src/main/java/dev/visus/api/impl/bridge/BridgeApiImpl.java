package dev.visus.api.impl.bridge;

import dev.visus.Visus;
import dev.visus.api.bridge.BridgeApi;
import dev.visus.api.bridge.FrameUbo;
import dev.visus.api.bridge.MaterialIdAssist;
import dev.visus.api.bridge.PackOptionOverrides;
import dev.visus.api.bridge.Policy;
import dev.visus.api.bridge.VertexSnippet;
import dev.visus.api.bridge.VertexSnippets;

import java.util.function.Consumer;

/** The bridge API (revision 2). Each registration made after a pack loaded asks for a reload through {@code afterChange}. */
public final class BridgeApiImpl implements BridgeApi, PackOptionOverrides, MaterialIdAssist, VertexSnippets, FrameUbo {
	private final BridgeRegistry registry;
	private final Consumer<String> afterChange;

	public BridgeApiImpl(BridgeRegistry registry, Consumer<String> afterChange) {
		this.registry = registry;
		this.afterChange = afterChange;
	}

	@Override
	public PackOptionOverrides options() {
		return this;
	}

	@Override
	public MaterialIdAssist materials() {
		return this;
	}

	@Override
	public VertexSnippets snippets() {
		return this;
	}

	@Override
	public FrameUbo frameUbo() {
		return this;
	}

	@Override
	public void set(String owner, String option, String value, Policy policy) {
		int before = registry.version();
		registry.setOption(owner, option, value, policy);
		if (registry.version() == before) return; // Visus 0.13.0: the same again; it used to reload the pack
		Visus.LOGGER.info("[api] {} sets pack option {}={} ({})", owner, option, value, policy);
		afterChange.accept("pack option " + option + " from " + owner);
	}

	@Override
	public void clear(String owner) {
		int before = registry.version();
		registry.clearOptions(owner);
		if (registry.version() != before) {
			afterChange.accept("pack options cleared by " + owner);
		}
	}

	@Override
	public void mapLike(String owner, String block, String referenceBlock, Policy policy) {
		int before = registry.version();
		registry.addMaterial(owner, block, referenceBlock, policy);
		if (registry.version() == before) return;
		Visus.LOGGER.info("[api] {} maps {} like {} ({})", owner, block, referenceBlock, policy);
		afterChange.accept("material id for " + block + " from " + owner);
	}

	@Override
	public void add(String owner, VertexSnippet snippet, Policy policy) {
		int before = registry.version();
		registry.addSnippet(owner, snippet, policy);
		if (registry.version() == before) return;
		Visus.LOGGER.info("[api] {} adds vertex snippet {} (mesh mask {}, {})", owner, snippet.id(), snippet.meshMask(), policy);
		afterChange.accept("vertex snippet " + snippet.id() + " from " + owner);
	}

	@Override
	public int reserve(String owner, String blockName, String declaration) {
		int before = registry.version();
		int binding = registry.reserveUbo(owner, blockName, declaration, BridgeHooks.maxUniformBufferBindings());
		if (registry.version() != before) {
			Visus.LOGGER.info("[api] Uniform buffer binding {} reserved for {} ({})", binding, owner, blockName);
			afterChange.accept("uniform block " + blockName + " from " + owner);
		}
		return binding;
	}
}
