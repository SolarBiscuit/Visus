package net.irisshaders.iris.compat.sodium.impl;

import dev.visus.render.ShadowRegionWalk;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.occlusion.OcclusionCuller;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import me.jellysquid.mods.sodium.client.render.viewport.Viewport;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.compat.sodium.mixin.shadow_map.OcclusionCullerAccessor;
import net.minecraft.core.SectionPos;

import java.util.HashSet;
import java.util.Set;

/** Visus V-87: {@link ShadowRegionWalk} over Sodium's regions, with Sodium's own test for each section. */
public final class ShadowRegionSearch extends ShadowRegionWalk<RenderRegion, RenderSection> {
	/** Set when the hooks that keep the active sections ran once. Without them the lists would stay empty. */
	public static boolean infoTracked, updatesTracked;

	/** Half a region, with the same room for models and rounding as Sodium gives a section. */
	private static final float MARGIN = 1.125f;
	private static final float HALF_WIDTH = WIDTH * 8 + MARGIN, HALF_HEIGHT = HEIGHT * 8 + MARGIN, HALF_LENGTH = LENGTH * 8 + MARGIN;

	private Viewport viewport;
	private float distance;
	private OcclusionCuller.Visitor visitor;

	public void search(OcclusionCuller.Visitor visitor, Viewport viewport, float distance) {
		this.viewport = viewport;
		this.distance = distance;
		this.visitor = visitor;
		SectionPos camera = viewport.getChunkCoord();
		walk(camera.getX(), camera.getY(), camera.getZ());
		this.viewport = null;
		this.visitor = null;
	}

	public void verify(OcclusionCuller culler, Viewport viewport, float distance, int frame) {
		Set<RenderSection> expected = new HashSet<>(), found = new HashSet<>();
		culler.findVisible((section, visible) -> {
			if (visible && isActive(section)) expected.add(section);
		}, viewport, distance, false, frame);
		search((section, visible) -> found.add(section), viewport, distance);
		int before = expected.size();
		expected.removeAll(found);
		missingSections += expected.size();
		additionalSections += found.size() - (before - expected.size());
		if (!expected.isEmpty()) {
			RenderSection first = expected.iterator().next();
			Iris.logger.error("Shadow search: {} of {} sections missing, first {} {} {}", expected.size(), before, first.getChunkX(), first.getChunkY(), first.getChunkZ());
		}
		if (++verifiedPasses % 1024 == 0) {
			Iris.logger.info("Shadow search verified: {} passes, {} sections missing, {} additional, {} in this one", verifiedPasses, missingSections, additionalSections, found.size());
		}
	}

	public static boolean isActive(RenderSection section) {
		return section.getFlags() != 0 || section.getPendingUpdate() != null;
	}

	@Override
	protected int x(RenderRegion region) {
		return region.getChunkX();
	}

	@Override
	protected int y(RenderRegion region) {
		return region.getChunkY();
	}

	@Override
	protected int z(RenderRegion region) {
		return region.getChunkZ();
	}

	@Override
	protected long[] active(RenderRegion region) {
		return ((ShadowRenderListHolder) region).visus$activeSections();
	}

	@Override
	protected RenderSection section(RenderRegion region, int index) {
		return region.getSection(index);
	}

	@Override
	protected boolean regionVisible(RenderRegion region) {
		return viewport.isBoxVisible(region.getChunkX() + WIDTH / 2 << 4, region.getChunkY() + HEIGHT / 2 << 4, region.getChunkZ() + LENGTH / 2 << 4,
			HALF_WIDTH, HALF_HEIGHT, HALF_LENGTH);
	}

	@Override
	protected boolean sectionVisible(RenderSection section) {
		return OcclusionCullerAccessor.visus$isSectionVisible(section, viewport, distance);
	}

	@Override
	protected void visit(RenderSection section) {
		visitor.visit(section, true);
	}
}
