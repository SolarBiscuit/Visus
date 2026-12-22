package dev.visus.render;

import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;

import java.util.function.Function;

/**
 * Pack ids for the entity, item and armor-trim being rendered, cached by object identity (V-35, Visus 0.10.0).
 *
 * <p>The entity-context mixins built a {@link NamespacedId} (and for trims a concatenated string) on every render of an
 * entity, item, armor piece or horse armor, then hashed it into the pack's id map. Here each key (an {@link EntityType},
 * an {@link Item}, a trim material) is looked up once per id map: the first lookup builds the {@code NamespacedId} as
 * before and the result is kept. A cache belongs to one id map object. When the pack reloads,
 * {@code WorldRenderingSettings} gets a new map and the cache empties itself on its next lookup, so the ids are always
 * the ones the old code would have computed.
 *
 * <p>Render thread only, like the mixins that call it.
 */
public final class RenderIds {
	// Visus 0.12.0: large packs register more than 4096 items, and the cache then kept starting over.
	private static final int MAX_ITEMS = 65536;
	private static final Cache<EntityType<?>> ENTITY = new Cache<>(RenderIds::entityId);
	private static final Cache<Item> ITEM = new Cache<>(RenderIds::itemId, MAX_ITEMS);
	private static final Cache<String> TRIM = new Cache<>(assetName -> new NamespacedId("minecraft", "trim_" + assetName));

	private RenderIds() {
	}

	/** The pack id of {@code type} in {@code ids}, as {@code ids.applyAsInt(new NamespacedId(key of type))}. */
	public static int entity(Object2IntFunction<NamespacedId> ids, EntityType<?> type) {
		return ENTITY.get(ids, type);
	}

	/** The pack id of {@code item} in {@code ids}, as {@code ids.applyAsInt(new NamespacedId(key of item))}. */
	public static int item(Object2IntFunction<NamespacedId> ids, Item item) {
		return ITEM.get(ids, item);
	}

	/**
	 * The pack id of the armor trim {@code minecraft:trim_<assetName>}. The asset name is the trim material's own
	 * string, so it is the same object on every render of that material and a cheap identity key.
	 */
	public static int trim(Object2IntFunction<NamespacedId> ids, String assetName) {
		return TRIM.get(ids, assetName);
	}

	private static NamespacedId entityId(EntityType<?> type) {
		ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
		return new NamespacedId(key.getNamespace(), key.getPath());
	}

	private static NamespacedId itemId(Item item) {
		ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
		return new NamespacedId(key.getNamespace(), key.getPath());
	}

	/** One identity map from key to pack id, valid for one id map object. Package-private for the T0 test. */
	static final class Cache<K> {
		private static final int MISSING = Integer.MIN_VALUE;
		// Keys are compared by identity. Registry objects and the trim materials' asset names are stable, but a mod
		// that passed a new String every render would grow the map, so it is cleared once it holds this many.
		static final int MAX_ENTRIES = 4096;
		private final Reference2IntOpenHashMap<K> ids = new Reference2IntOpenHashMap<>();
		private final Function<K, NamespacedId> idOf;
		private final int maxEntries;
		private Object source;

		Cache(Function<K, NamespacedId> idOf) {
			this(idOf, MAX_ENTRIES);
		}

		Cache(Function<K, NamespacedId> idOf, int maxEntries) {
			this.maxEntries = maxEntries;
			this.idOf = idOf;
			ids.defaultReturnValue(MISSING);
		}

		int get(Object2IntFunction<NamespacedId> map, K key) {
			if (map != source) {
				ids.clear();
				source = map;
			}
			int id = ids.getInt(key);
			if (id == MISSING && !ids.containsKey(key)) {
				id = map.applyAsInt(idOf.apply(key));
				if (ids.size() >= maxEntries) {
					ids.clear();
				}
				ids.put(key, id);
			}
			return id;
		}

		int size() {
			return ids.size();
		}
	}
}
