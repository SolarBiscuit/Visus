package dev.visus.render;

import dev.visus.Visus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

import java.io.IOException;

/**
 * Feeds {@link FrameProbe}. Only registered when the probe is on. The bench's datapack says in chat when a scene starts
 * and ends ("RATBENCH begin base"); in a scene whose name starts with "moving" the camera walks a circle, one round per
 * block, so every block sees the same path.
 */
public final class FrameProbeHooks {
	private static final String MARK = "RATBENCH ";
	private static final int RING = 16;
	/** 4.3 blocks per second, a player's walking speed. */
	private static final double RADIUS = 4.3 * FrameProbe.BLOCK_S / (2 * Math.PI);
	private static final float SWING = 45;

	private static final FrameProbe PROBE = FrameProbe.INSTANCE;
	private static final int[] startQuery = new int[RING], endQuery = new int[RING], row = new int[RING];
	private static int head, pending, open = -1;
	/** Timed parts of a frame: up to this many, one after the other (a part inside another belongs to the outer one). */
	private static final int SPANS = 16;
	private static final int[][] spanStart = new int[RING][SPANS], spanEnd = new int[RING][SPANS];
	private static final FrameProbe.Part[][] spanPart = new FrameProbe.Part[RING][SPANS];
	private static final int[] spans = new int[RING];
	private static FrameProbe.Part part;
	private static boolean partOnGpu;
	private static long partStart;
	private static long renderStart, tickStart;
	private static boolean moving;
	private static double anchorX, anchorY, anchorZ;
	private static float anchorYaw, anchorPitch;

	private FrameProbeHooks() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, FrameProbeHooks::onChat);
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (TickEvent.RenderTickEvent e) -> {
			if (e.phase == TickEvent.Phase.START) frame();
		});
		MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (TickEvent.RenderTickEvent e) -> {
			if (e.phase == TickEvent.Phase.END) FrameProbe.render = System.nanoTime() - renderStart;
		});
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (TickEvent.ClientTickEvent e) -> {
			if (e.phase == TickEvent.Phase.START) tickStart = System.nanoTime();
		});
		MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (TickEvent.ClientTickEvent e) -> {
			if (e.phase == TickEvent.Phase.END) {
				FrameProbe.tick += System.nanoTime() - tickStart;
				FrameProbe.ticks++;
			}
		});
		Visus.LOGGER.info("Frame probe on, switching {}", FrameProbe.SWITCH ? java.util.Arrays.toString(FrameProbe.SWITCHED) : "nothing");
	}

	private static void onChat(ClientChatReceivedEvent e) {
		String text = e.getMessage().getString();
		if (!text.startsWith(MARK)) return;
		String[] words = text.substring(MARK.length()).split(" ");
		long now = System.nanoTime();
		switch (words[0]) {
			case "warmup" -> {
				moving = words[1].startsWith("moving");
				LocalPlayer p = Minecraft.getInstance().player;
				anchorX = p.getX();
				anchorY = p.getY();
				anchorZ = p.getZ();
				anchorYaw = p.getYRot();
				anchorPitch = p.getXRot();
				PROBE.begin(words[1], false, now);
			}
			case "begin" -> PROBE.begin(words[1], true, now);
			case "end" -> PROBE.end();
			case "done" -> {
				try {
					int rows = PROBE.write(FMLPaths.GAMEDIR.get().resolve(FrameProbe.FILE_NAME));
					Visus.LOGGER.info("Frame probe: {} frames written", rows);
				} catch (IOException ex) {
					Visus.LOGGER.error("Frame probe: could not write the frames", ex);
				}
			}
			default -> {
			}
		}
	}

	private static void frame() {
		long now = System.nanoTime();
		int next = PROBE.nextFrame(now, System.currentTimeMillis());
		renderStart = now;
		LocalPlayer p = Minecraft.getInstance().player;
		if (p != null && PROBE.active()) {
			if (moving) {
				double t = PROBE.sceneTime(now) / FrameProbe.BLOCK_S * 2 * Math.PI;
				// Sets the previous position too, so the camera does not lag behind.
				p.absMoveTo(anchorX + RADIUS * Math.sin(t), anchorY, anchorZ + RADIUS * (1 - Math.cos(t)),
					anchorYaw + SWING * (float) Math.sin(t), anchorPitch);
			}
			FrameProbe.x = p.getX();
			FrameProbe.y = p.getY();
			FrameProbe.z = p.getZ();
			FrameProbe.yaw = p.getYRot();
		}
		readQueries();
		if (next >= 0 && pending < RING) {
			int slot = (head + pending) % RING;
			if (startQuery[slot] == 0) {
				startQuery[slot] = GL15C.glGenQueries();
				endQuery[slot] = GL15C.glGenQueries();
			}
			GL33C.glQueryCounter(startQuery[slot], GL33C.GL_TIMESTAMP);
			row[slot] = next;
			spans[slot] = 0;
			open = slot;
		}
	}

	/** Oldest first, and only what the GPU has finished: never waits. */
	private static void readQueries() {
		while (pending > 0 && GL15C.glGetQueryObjecti(endQuery[head], GL15C.GL_QUERY_RESULT_AVAILABLE) != 0) {
			PROBE.gpu(row[head], GL33C.glGetQueryObjecti64(endQuery[head], GL15C.GL_QUERY_RESULT)
				- GL33C.glGetQueryObjecti64(startQuery[head], GL15C.GL_QUERY_RESULT));
			for (int i = 0; i < spans[head]; i++) { // older than the frame's last query, so finished too
				PROBE.gpu(row[head], spanPart[head][i], GL33C.glGetQueryObjecti64(spanEnd[head][i], GL15C.GL_QUERY_RESULT)
					- GL33C.glGetQueryObjecti64(spanStart[head][i], GL15C.GL_QUERY_RESULT));
			}
			head = (head + 1) % RING;
			pending--;
		}
	}

	/**
	 * A part of the frame starts. Call only when the probe is on, and {@link #finish()} only if this gave true: inside
	 * another part it gives false and times nothing.
	 */
	public static boolean begin(FrameProbe.Part next) {
		if (part != null) return false;
		part = next;
		partStart = System.nanoTime();
		partOnGpu = open >= 0 && spans[open] < SPANS;
		if (partOnGpu) {
			int i = spans[open];
			if (spanStart[open][i] == 0) {
				spanStart[open][i] = GL15C.glGenQueries();
				spanEnd[open][i] = GL15C.glGenQueries();
			}
			spanPart[open][i] = next;
			GL33C.glQueryCounter(spanStart[open][i], GL33C.GL_TIMESTAMP);
		}
		return true;
	}

	public static void finish() {
		if (part == null) return;
		if (partOnGpu) GL33C.glQueryCounter(spanEnd[open][spans[open]++], GL33C.GL_TIMESTAMP);
		if (part == FrameProbe.Part.LOD || part == FrameProbe.Part.LOD_WATER) FrameProbe.lod += System.nanoTime() - partStart;
		part = null;
	}

	/** Right before the buffer swap: the last GL command of the frame. */
	public static void beforeSwap() {
		part = null; // left open by an exception
		if (open >= 0) {
			GL33C.glQueryCounter(endQuery[open], GL33C.GL_TIMESTAMP);
			open = -1;
			pending++;
		}
	}
}
