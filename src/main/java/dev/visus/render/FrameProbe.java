package dev.visus.render;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Test aid, off unless {@code -Dvisus.frameProbe=true}: what every frame of a bench scene spent its time on.
 *
 * <p>With {@code -Dvisus.probeSwitch=<name>} or {@code <name>,<name>} it also turns those {@link Feature}s on and off every
 * {@link #BLOCK_S} seconds, so both sides are measured in one launch ({@code true} means {@code reuse,fast}). The order
 * of the blocks cancels a steady drift. All values are kept in arrays and written once at the end. Render thread only. No Minecraft types.
 */
public final class FrameProbe {
	public static final boolean ENABLED = Boolean.getBoolean("visus.frameProbe");
	/** What this launch switches: none, one or two. */
	static final Feature[] SWITCHED = ENABLED ? parse(System.getProperty("visus.probeSwitch", "")) : new Feature[0];
	public static final boolean SWITCH = SWITCHED.length != 0;
	public static final String FILE_NAME = "visus-frames.csv";

	/** Length of a block, and of one round of the moving camera. */
	public static final int BLOCK_S = 15;
	/** Shorter blocks while a scene warms up, so Java has compiled every combination before it is measured. */
	static final int WARMUP_BLOCK_S = 5;
	/** Two features. Bit 0: the first, bit 1: the second. */
	static final int[] ORDER = {3, 0, 1, 2, 2, 1, 0, 3};
	/**
	 * Two features, second launch (-Dvisus.probeOrder=2). In each order alone a state always has the same distance from the middle, so
	 * "dearer at both ends" looks like the features. Here the distances are swapped, and both launches together tell them apart.
	 */
	static final int[] ORDER_2 = {2, 1, 0, 3, 3, 0, 1, 2};
	private static final int[] PAIR = Integer.getInteger("visus.probeOrder", 1) == 2 ? ORDER_2 : ORDER;
	/**
	 * One feature. The order above would give it the first and the last block, and those cost more (the client tick by
	 * 0.3 ms, 2026-12-24); this one cancels a bend as well as a steady drift.
	 */
	static final int[] SINGLE = {1, 0, 0, 1, 0, 1, 1, 0};

	/** Something a launch can turn off for a block. Give a new feature a name here and read {@code on} where it acts. */
	public enum Feature {
		/** V-37: the shadow chunk list of the last frame is used again. */
		REUSE,
		/** V-74: entity vertices are written whole, not element by element. */
		FAST,
		/** V-75, PM-17, PM-18: tangents and texture middles that no program reads are left out. */
		LEAN,
		/** V-87: the shadow pass finds its chunk sections by region. */
		REGIONS,
		/** V-88: parts of villager clothing that cannot change the outline are left out of the shadow pass. */
		OVERLAYS,
		/** PM-25 to PM-27: Distant Horizons state is set once per pass, not per LOD section, box group and frame. */
		DH_PASS,
		/** V-15: shaders of mods are drawn under a shader pack; off is Oculus' way, without a look at the draw. */
		MOD_SHADERS,
		/** 0.17.0: {@code /visus timings}, so what it costs while it runs. */
		PASS_TIMING;

		/** Always true outside a block that turns the feature off. */
		public boolean on = true;
		/** A test named this feature, so {@link #on} decides also when the setting is off by default. */
		public boolean asked;

		public boolean active(boolean setting) {
			return on && (setting || asked);
		}

		String id() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	/** The probe turns this feature on and off in turns. */
	public static boolean switches(Feature feature) {
		if (SWITCH) for (Feature f : SWITCHED) if (f == feature) return true;
		return false;
	}

	/** What {@link FrameProbeHooks#begin} times on the GPU. In the order of the columns. */
	public enum Part {
		SHADOW, LOD, LOD_WATER, POST
	}

	// Written by the hooks during a frame, in nanoseconds. "lod" is the render thread's time in the LOD passes.
	public static long render, tick, shadow, shadowList, mainList, swap, lod;
	public static int ticks;
	public static boolean reused;
	public static double x, y, z;
	public static float yaw;

	private static final int CAPACITY = 1 << 16, FLOATS = 20;

	public static final FrameProbe INSTANCE = ENABLED ? new FrameProbe(SWITCHED) : null;

	private final long[] epoch = new long[CAPACITY];
	private final byte[] sceneOf = new byte[CAPACITY], blockOf = new byte[CAPACITY], stateOf = new byte[CAPACITY];
	private final float[] values = new float[CAPACITY * FLOATS];
	private final List<String> scenes = new ArrayList<>();
	private final Feature[] switched;
	private int rows;

	private boolean active, measuring;
	private long sceneStart, frameStart;
	private int block, state = 3;
	private float blockTime;

	/** A scene starts to warm up ({@code measure} false) or to be measured. */
	public void begin(String scene, boolean measure, long now) {
		if (measure) scenes.add(scene);
		active = true;
		measuring = measure;
		sceneStart = now;
		frameStart = 0;
	}

	public void end() {
		active = measuring = false;
		frameStart = 0;
		apply(3);
	}

	/**
	 * A frame ends and the next one starts.
	 *
	 * @return the row the new frame will get, or -1 if it is not recorded
	 */
	public int nextFrame(long now, long epochMs) {
		if (measuring && frameStart != 0 && rows < CAPACITY) store(now, epochMs);
		render = tick = shadow = shadowList = mainList = swap = lod = 0;
		ticks = 0;
		reused = false;
		if (!active) return -1;

		float length = measuring ? BLOCK_S : WARMUP_BLOCK_S;
		double elapsed = sceneTime(now);
		block = (int) (elapsed / length);
		blockTime = (float) (elapsed - block * length);
		if (switched.length != 0) apply(order()[block % ORDER.length]);
		frameStart = now;
		return measuring && rows < CAPACITY ? rows : -1;
	}

	public double sceneTime(long now) {
		return (now - sceneStart) / 1e9;
	}

	public boolean active() {
		return active;
	}

	private int[] order() {
		return switched.length == 1 ? SINGLE : PAIR;
	}

	private void apply(int state) {
		this.state = state;
		for (int i = 0; i < switched.length; i++) {
			switched[i].on = (state >> i & 1) != 0;
		}
	}

	/** @throws IllegalArgumentException for a name that does not exist or a third one: a typing error must not cost a launch */
	static Feature[] parse(String names) {
		if (names.isBlank() || names.equals("false")) return new Feature[0];
		if (names.equals("true")) return new Feature[]{Feature.REUSE, Feature.FAST};
		String[] parts = names.split(",");
		if (parts.length > 2) throw new IllegalArgumentException("visus.probeSwitch takes one or two names: " + names);
		Feature[] out = new Feature[parts.length];
		for (int i = 0; i < parts.length; i++) out[i] = Feature.valueOf(parts[i].trim().toUpperCase(Locale.ROOT));
		return out;
	}

	/** One column "on:name" for each switched feature. */
	String header() {
		StringBuilder s = new StringBuilder("epoch_ms,frame_ms,scene,block,t_s,");
		for (Feature f : switched) s.append("on:").append(f.id()).append(',');
		return s + "render_ms,tick_ms,ticks,shadow_ms,shadow_list_ms,main_list_ms,swap_ms,gpu_ms,list_reused,x,y,z,yaw,lod_ms,gpu_shadow_ms,gpu_lod_ms,gpu_lod_water_ms,gpu_post_ms";
	}

	private void store(long now, long epochMs) {
		int i = rows++;
		epoch[i] = epochMs;
		sceneOf[i] = (byte) (scenes.size() - 1);
		blockOf[i] = (byte) block;
		stateOf[i] = (byte) state;
		int o = i * FLOATS;
		values[o] = ms(now - frameStart);
		values[o + 1] = blockTime;
		values[o + 2] = ms(render);
		values[o + 3] = ms(tick);
		values[o + 4] = ticks;
		values[o + 5] = ms(shadow);
		values[o + 6] = ms(shadowList);
		values[o + 7] = ms(mainList);
		values[o + 8] = ms(swap);
		values[o + 10] = reused ? 1 : 0;
		values[o + 11] = (float) x;
		values[o + 12] = (float) y;
		values[o + 13] = (float) z;
		values[o + 14] = yaw;
		values[o + 15] = ms(lod);
	}

	/** GPU times arrive a few frames late, even before their row is stored. A row without one keeps 0. */
	public void gpu(int row, long nanos) {
		values[row * FLOATS + 9] = ms(nanos);
	}

	/** As {@link #gpu}. A part can run several times in a frame, so the times add up. */
	public void gpu(int row, Part part, long nanos) {
		values[row * FLOATS + 16 + part.ordinal()] += ms(nanos);
	}

	private static float ms(long nanos) {
		return nanos / 1e6f;
	}

	public int write(Path file) throws IOException {
		try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			w.write(header() + "\n");
			for (int i = 0; i < rows; i++) {
				int o = i * FLOATS;
				w.write(String.format(Locale.ROOT, "%d,%.4f,%s,%d,%.3f,%s%.4f,%.4f,%d,%.4f,%.4f,%.4f,%.4f,%.4f,%d,%.2f,%.2f,%.2f,%.2f,%.4f,%.4f,%.4f,%.4f,%.4f\n",
					epoch[i], values[o], scenes.get(sceneOf[i]), blockOf[i], values[o + 1], states(stateOf[i]), values[o + 2],
					values[o + 3], (int) values[o + 4], values[o + 5], values[o + 6], values[o + 7], values[o + 8], values[o + 9],
					(int) values[o + 10], values[o + 11], values[o + 12], values[o + 13], values[o + 14],
					values[o + 15], values[o + 16], values[o + 17], values[o + 18], values[o + 19]));
			}
		}
		return rows;
	}

	private String states(int state) {
		return switch (switched.length) {
			case 0 -> "";
			case 1 -> (state & 1) + ",";
			default -> (state & 1) + "," + (state >> 1) + ",";
		};
	}

	FrameProbe(Feature... switched) {
		for (Feature f : switched) f.asked = true;
		this.switched = switched;
	}
}
