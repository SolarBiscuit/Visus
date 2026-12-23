package net.irisshaders.iris.uniforms;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.irisshaders.iris.gl.uniform.FloatSupplier;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.parsing.BiomeCategories;
import net.irisshaders.iris.parsing.ExtendedBiome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;

import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;

import static net.irisshaders.iris.gl.uniform.UniformUpdateFrequency.PER_TICK;

public class BiomeUniforms {
	private static final Object2IntMap<ResourceKey<Biome>> biomeMap = new Object2IntOpenHashMap<>();

	public static Object2IntMap<ResourceKey<Biome>> getBiomeMap() {
		return biomeMap;
	}

	public static void addBiomeUniforms(UniformHolder uniforms) {
		uniforms
			.uniform1i(PER_TICK, "biome", playerI(player ->
				biomeMap.getInt(biomeAt(player).unwrapKey().orElse(null))))
			.uniform1i(PER_TICK, "biome_category", playerI(player -> {
				Holder<Biome> holder = biomeAt(player);
				ExtendedBiome extendedBiome = ((ExtendedBiome) (Object) holder.value());
				if (extendedBiome.getBiomeCategory() == -1) {
					extendedBiome.setBiomeCategory(getBiomeCategory(holder).ordinal());
					return extendedBiome.getBiomeCategory();
				} else {
					return extendedBiome.getBiomeCategory();
				}
			}))
			.uniform1i(PER_TICK, "biome_precipitation", playerI(player -> {
				Biome.Precipitation precipitation = biomeAt(player).value().getPrecipitationAt(player.blockPosition());
				return switch (precipitation) {
					case NONE -> 0;
					case RAIN -> 1;
					case SNOW -> 2;
				};
			}))
			.uniform1f(PER_TICK, "rainfall", playerF(player ->
				((ExtendedBiome) (Object) biomeAt(player).value()).getDownfall()))
			.uniform1f(PER_TICK, "temperature", playerF(player ->
				biomeAt(player).value().getBaseTemperature()));
	}

	private static BiomeCategories getBiomeCategory(Holder<Biome> holder) {
		if (holder.is(BiomeTags.WITHOUT_WANDERING_TRADER_SPAWNS)) {
			// Literally only the void has this...
			return BiomeCategories.NONE;
		} else if (holder.is(BiomeTags.HAS_VILLAGE_SNOWY)) {
			return BiomeCategories.ICY;
		} else if (holder.is(BiomeTags.IS_HILL)) {
			return BiomeCategories.EXTREME_HILLS;
		} else if (holder.is(BiomeTags.IS_TAIGA)) {
			return BiomeCategories.TAIGA;
		} else if (holder.is(BiomeTags.IS_OCEAN)) {
			return BiomeCategories.OCEAN;
		} else if (holder.is(BiomeTags.IS_JUNGLE)) {
			return BiomeCategories.JUNGLE;
		} else if (holder.is(BiomeTags.IS_FOREST)) {
			return BiomeCategories.FOREST;
		} else if (holder.is(BiomeTags.IS_BADLANDS)) {
			return BiomeCategories.MESA;
		} else if (holder.is(BiomeTags.IS_NETHER)) {
			return BiomeCategories.NETHER;
		} else if (holder.is(BiomeTags.IS_END)) {
			return BiomeCategories.THE_END;
		} else if (holder.is(BiomeTags.IS_BEACH)) {
			return BiomeCategories.BEACH;
		} else if (holder.is(BiomeTags.HAS_DESERT_PYRAMID)) {
			return BiomeCategories.DESERT;
		} else if (holder.is(BiomeTags.IS_RIVER)) {
			return BiomeCategories.RIVER;
		} else if (holder.is(BiomeTags.HAS_CLOSER_WATER_FOG)) {
			return BiomeCategories.SWAMP;
		} else if (holder.is(BiomeTags.PLAYS_UNDERWATER_MUSIC)) {
			return BiomeCategories.UNDERGROUND;
		} else if (holder.is(BiomeTags.WITHOUT_ZOMBIE_SIEGES)) {
			return BiomeCategories.MUSHROOM;
		} else if (holder.is(BiomeTags.IS_MOUNTAIN)) {
			return BiomeCategories.MOUNTAIN;
		} else {
			return BiomeCategories.PLAINS;
		}
	}

	// Visus 0.10.0: one biome lookup per player position per tick. The five biome uniforms each looked it up, in every
	// program that declares them (PER_TICK runs per program). Render thread only; the level is held weakly.
	private static java.lang.ref.WeakReference<net.minecraft.world.level.Level> memoLevel = new java.lang.ref.WeakReference<>(null);
	private static long memoPos = Long.MIN_VALUE;
	private static long memoTime = Long.MIN_VALUE;
	private static Holder<Biome> memoBiome;

	/** Visus 0.14.0: on a world change; a biome holder keeps the registries of the world it came from. */
	public static void visus$forgetBiome() {
		memoBiome = null;
		memoLevel = new java.lang.ref.WeakReference<>(null);
	}

	static Holder<Biome> biomeAt(LocalPlayer player) {
		net.minecraft.world.level.Level level = player.level();
		long pos = player.blockPosition().asLong();
		long time = level.getGameTime();
		if (memoBiome == null || memoLevel.get() != level || memoPos != pos || memoTime != time) {
			if (memoLevel.get() != level) {
				memoLevel = new java.lang.ref.WeakReference<>(level);
			}
			memoPos = pos;
			memoTime = time;
			memoBiome = level.getBiome(player.blockPosition());
		}
		return memoBiome;
	}

	static IntSupplier playerI(ToIntFunction<LocalPlayer> function) {
		return () -> {
			LocalPlayer player = Minecraft.getInstance().player;
			if (player == null) {
				return 0; // TODO: I'm not sure what I'm supposed to do here?
			} else {
				return function.applyAsInt(player);
			}
		};
	}

	static FloatSupplier playerF(ToFloatFunction<LocalPlayer> function) {
		return () -> {
			LocalPlayer player = Minecraft.getInstance().player;
			if (player == null) {
				return 0.0f; // TODO: I'm not sure what I'm supposed to do here?
			} else {
				return function.applyAsFloat(player);
			}
		};
	}

	@FunctionalInterface
	public interface ToFloatFunction<T> {
		/**
		 * Applies this function to the given argument.
		 *
		 * @param value the function argument
		 * @return the function result
		 */
		float applyAsFloat(T value);
	}
}
