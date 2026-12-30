package dev.visus.debug;

import dev.visus.render.FrameProbe;
import net.irisshaders.iris.gl.GLDebug;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

import java.util.Arrays;

/**
 * Names the parts of a frame (Visus 0.17.0): for RenderDoc and other tools as debug groups, when debug options are on, and
 * for {@code /visus timings} as GPU times. When neither is wanted, a call site costs one look at {@link #active}.
 *
 * <p>A <b>pass</b> is something the pack wrote (composite1) or the shadow map, and has a beginning and an end. A <b>phase</b>
 * is what the game draws (terrain, entities); one ends where the next begins. Both can be inside a pass, a phase then belongs
 * to that pass. Time is measured from each change to the next one, so the parts never overlap and add up to the whole.
 */
public final class Passes {
	/** Check this before {@link #begin}, {@link #end} and {@link #phase}. */
	public static boolean active;

	private static final int RING = 16, STAMPS = 256;
	private static final int MAX_DEPTH = 60; // OpenGL promises 64 groups

	private static boolean labels, timings;
	private static final String[] names = new String[MAX_DEPTH];
	private static final boolean[] phases = new boolean[MAX_DEPTH];
	private static int depth;

	private static final int[][] queries = new int[RING][];
	private static final String[][] stampNames = new String[RING][STAMPS];
	private static final int[] stamps = new int[RING];
	private static int head, pending, open = -1;
	private static final long[] nanos = new long[STAMPS];

	static final PassTimes TIMES = new PassTimes();

	private Passes() {
	}

	/** Debug groups are wanted, or not. Called before the way to make them changes. */
	public static void labels(boolean on) {
		clear();
		labels = on;
		active = labels || timings;
	}

	public static void timings(boolean on) {
		if (on == timings) return;
		timings = on;
		active = labels || timings;
		TIMES.clear();
	}

	public static boolean timings() {
		return timings;
	}

	/** A pass starts. */
	public static void begin(String name) {
		push(name, false);
		stamp();
	}

	/** The pass that started last ends, and with it a phase inside it. */
	public static void end() {
		while (depth > 0 && phases[depth - 1]) pop();
		if (depth > 0) pop();
		stamp();
	}

	/** The game draws something else now; null for nothing in particular. */
	public static void phase(String name) {
		boolean was = depth > 0 && phases[depth - 1];
		if (was) pop();
		if (name != null) push(name, true);
		if (was || name != null) stamp();
	}

	private static void push(String name, boolean phase) {
		if (depth == MAX_DEPTH) clear(); // something never ended
		names[depth] = name;
		phases[depth++] = phase;
		if (labels) GLDebug.pushGroup(depth, name);
	}

	private static void pop() {
		depth--;
		if (labels) GLDebug.popGroup();
	}

	private static void clear() {
		while (depth > 0) pop();
	}

	/** What the time goes to from here on. */
	static String current() {
		for (int i = depth - 1; i >= 0; i--) if (!phases[i]) return names[i];
		return depth > 0 ? names[depth - 1] : "other";
	}

	static int depth() {
		return depth;
	}

	private static void stamp() {
		if (open < 0 || stamps[open] == STAMPS - 1) return; // the last one is the end of the frame
		query(part(stamps[open], current()));
	}

	/** What a mark is called: the last free one stands for all that is left of the frame, and says so. */
	static String part(int marks, String name) {
		return marks == STAMPS - 2 ? "too many parts, the rest" : name;
	}

	private static void query(String name) {
		int i = stamps[open]++;
		int[] ids = queries[open];
		if (ids[i] == 0) ids[i] = GL15C.glGenQueries();
		stampNames[open][i] = name;
		GL33C.glQueryCounter(ids[i], GL33C.GL_TIMESTAMP);
	}

	/** The level starts to render. */
	public static void frameStart() {
		if (FrameProbe.switches(FrameProbe.Feature.PASS_TIMING)) timings(FrameProbe.Feature.PASS_TIMING.on);
		if (!active) return;
		clear(); // left by an exception
		open = -1;
		if (!timings) return;
		read();
		if (pending == RING) return;
		int slot = (head + pending) % RING;
		if (queries[slot] == null) queries[slot] = new int[STAMPS];
		stamps[slot] = 0;
		open = slot;
		stamp();
	}

	/** The picture of the level is done; the hand is part of it, menus are not. */
	public static void frameEnd() {
		if (!active) return;
		clear();
		if (open < 0) return;
		query(null);
		open = -1;
		pending++;
	}

	/** Oldest first, and only what the GPU has finished: never waits. */
	private static void read() {
		while (pending > 0) {
			int[] ids = queries[head];
			int n = stamps[head];
			if (GL15C.glGetQueryObjecti(ids[n - 1], GL15C.GL_QUERY_RESULT_AVAILABLE) == 0) return;
			for (int i = 0; i < n; i++) nanos[i] = GL33C.glGetQueryObjecti64(ids[i], GL15C.GL_QUERY_RESULT);
			TIMES.frame(stampNames[head], nanos, n);
			Arrays.fill(stampNames[head], null);
			head = (head + 1) % RING;
			pending--;
		}
	}
}
