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
 * <p>With {@code -Dvisus.probeSwitch=true} it also turns V-37 (list reuse) and V-74 (fast vertices) on and off every
 * {@link #BLOCK_S} seconds, so both sides are measured in one launch. The order is the same read backwards, which cancels
 * a steady drift. All values are kept in arrays and written once at the end. Render thread only. No Minecraft types.
 */
public final class FrameProbe {
	public static final boolean ENABLED = Boolean.getBoolean("visus.frameProbe");
	public static final boolean SWITCH = ENABLED && Boolean.getBoolean("visus.probeSwitch");
	public static final String FILE_NAME = "visus-frames.csv";

	/** Length of a block, and of one round of the moving camera. */
	public static final int BLOCK_S = 15;
	/** Shorter blocks while a scene warms up, so Java has compiled every combination before it is measured. */
	static final int WARMUP_BLOCK_S = 5;
	/** Bit 0: list reuse, bit 1: fast vertices. */
	static final int[] ORDER = {3, 0, 1, 2, 2, 1, 0, 3};

	/** Read by the features under test. Always true outside a block that turns one off. */
	public static boolean reuseList = true, fastVertices = true;

	// Written by the hooks during a frame, in nanoseconds.
	public static long render, tick, shadow, shadowList, mainList, swap;
	public static int ticks;
	public static boolean reused;
	public static double x, y, z;
	public static float yaw;

	static final String HEADER = "epoch_ms,frame_ms,scene,block,t_s,reuse,fast,render_ms,tick_ms,ticks,shadow_ms,shadow_list_ms,"
		+ "main_list_ms,swap_ms,gpu_ms,list_reused,x,y,z,yaw";
	private static final int CAPACITY = 1 << 16, FLOATS = 16;

	public static final FrameProbe INSTANCE = ENABLED ? new FrameProbe() : null;

	private final long[] epoch = new long[CAPACITY];
	private final byte[] sceneOf = new byte[CAPACITY], blockOf = new byte[CAPACITY], stateOf = new byte[CAPACITY];
	private final float[] values = new float[CAPACITY * FLOATS];
	private final List<String> scenes = new ArrayList<>();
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
		render = tick = shadow = shadowList = mainList = swap = 0;
		ticks = 0;
		reused = false;
		if (!active) return -1;

		float length = measuring ? BLOCK_S : WARMUP_BLOCK_S;
		double elapsed = sceneTime(now);
		block = (int) (elapsed / length);
		blockTime = (float) (elapsed - block * length);
		if (SWITCH) apply(ORDER[block % ORDER.length]);
		frameStart = now;
		return measuring && rows < CAPACITY ? rows : -1;
	}

	public double sceneTime(long now) {
		return (now - sceneStart) / 1e9;
	}

	public boolean active() {
		return active;
	}

	private void apply(int state) {
		this.state = state;
		reuseList = (state & 1) != 0;
		fastVertices = (state & 2) != 0;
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
	}

	/** GPU times arrive a few frames late, even before their row is stored. A row without one keeps 0. */
	public void gpu(int row, long nanos) {
		values[row * FLOATS + 9] = ms(nanos);
	}

	private static float ms(long nanos) {
		return nanos / 1e6f;
	}

	public int write(Path file) throws IOException {
		try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			w.write(HEADER + "\n");
			for (int i = 0; i < rows; i++) {
				int o = i * FLOATS;
				w.write(String.format(Locale.ROOT, "%d,%.4f,%s,%d,%.3f,%d,%d,%.4f,%.4f,%d,%.4f,%.4f,%.4f,%.4f,%.4f,%d,%.2f,%.2f,%.2f,%.2f\n",
					epoch[i], values[o], scenes.get(sceneOf[i]), blockOf[i], values[o + 1], stateOf[i] & 1, stateOf[i] >> 1, values[o + 2],
					values[o + 3], (int) values[o + 4], values[o + 5], values[o + 6], values[o + 7], values[o + 8], values[o + 9],
					(int) values[o + 10], values[o + 11], values[o + 12], values[o + 13], values[o + 14]));
			}
		}
		return rows;
	}

	FrameProbe() {
	}
}
