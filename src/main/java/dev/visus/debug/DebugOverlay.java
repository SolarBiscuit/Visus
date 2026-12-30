package dev.visus.debug;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.event.RenderGuiEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The text of {@code /visus timings} (right) and {@code /visus view} (left). */
public final class DebugOverlay {
	private static final int MAX_ROWS = 24;
	private static final long REFRESH_NS = 400_000_000L;

	private static List<String[]> rows = List.of();
	private static long refreshed;

	private DebugOverlay() {
	}

	public static void onGui(RenderGuiEvent.Post event) {
		if (!Passes.timings() && TargetView.choice() == null) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.renderDebug) return; // F3 needs the space
		GuiGraphics gui = event.getGuiGraphics();
		String view = TargetView.describe();
		int y = 18; // below a frame rate counter; maps are mostly on the right
		if (view != null) {
			line(gui, mc.font, view, 6, y);
			y += mc.font.lineHeight + 6;
		}
		if (!Passes.timings()) return;
		long now = System.nanoTime();
		if (now - refreshed > REFRESH_NS) { // slow enough to read
			refreshed = now;
			rows = table(Passes.TIMES);
		}
		int[] widths = new int[3];
		for (String[] row : rows) for (int c = 0; c < 3; c++) widths[c] = Math.max(widths[c], mc.font.width(row[c]));
		int left = 6, height = mc.font.lineHeight + 1;
		gui.fill(left - 2, y - 2, left + widths[0] + widths[1] + widths[2] + 18, y + rows.size() * height + 1, 0x90000000);
		for (String[] row : rows) {
			gui.drawString(mc.font, row[0], left, y, 0xFFFFFF);
			int right = left + widths[0] + 8 + widths[1];
			gui.drawString(mc.font, row[1], right - mc.font.width(row[1]), y, 0xFFFFFF);
			right += 8 + widths[2];
			gui.drawString(mc.font, row[2], right - mc.font.width(row[2]), y, 0xA0A0A0);
			y += height;
		}
	}

	private static void line(GuiGraphics gui, Font font, String text, int x, int y) {
		gui.fill(x - 2, y - 2, x + font.width(text) + 2, y + font.lineHeight + 1, 0x90000000);
		gui.drawString(font, text, x, y, 0xFFFFFF);
	}

	/** Name, average and highest, the most expensive first. */
	static List<String[]> table(PassTimes times) {
		List<String[]> table = new ArrayList<>();
		table.add(new String[]{"GPU ms", "average", "highest"});
		if (times.frames() == 0) return table;
		table.add(row(times.total()));
		List<PassTimes.Row> all = times.rows().stream().filter(row -> row.average() >= 0.005).toList(); // the others read 0.00
		for (PassTimes.Row row : all.subList(0, Math.min(MAX_ROWS, all.size()))) table.add(row(row));
		if (all.size() > MAX_ROWS) {
			double rest = all.subList(MAX_ROWS, all.size()).stream().mapToDouble(PassTimes.Row::average).sum();
			table.add(new String[]{(all.size() - MAX_ROWS) + " more", String.format(Locale.ROOT, "%.2f", rest), ""});
		}
		return table;
	}

	private static String[] row(PassTimes.Row row) {
		return new String[]{row.name(), String.format(Locale.ROOT, "%.2f", row.average()), String.format(Locale.ROOT, "%.2f", row.max())};
	}
}
