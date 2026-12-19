package net.irisshaders.iris.shadows.frustum;

import net.minecraft.client.renderer.culling.Frustum;

public class FrustumHolder {
	private Frustum frustum;
	private String distanceInfo = "(unavailable)";
	private String cullingInfo = "(unavailable)";
	// Visus 0.10.0: ShadowRenderer sets the frustum twice a frame. The distance text is kept as its parts and only
	// formatted when the F3 screen asks for it, instead of two string concatenations per frame. The text is the same.
	private int cappedRenderDistanceBlocks = -1;
	private boolean localServer;
	private double distance;
	private String distanceSuffix;

	public FrustumHolder setInfo(Frustum frustum, String distanceInfo, String cullingInfo) {
		this.frustum = frustum;
		this.distanceInfo = distanceInfo;
		this.cullingInfo = cullingInfo;
		this.distanceSuffix = null;
		this.cappedRenderDistanceBlocks = -1;
		return this;
	}

	/** Visus 0.10.0: distance capped by the render distance; {@code cullingInfo} must be a constant. */
	public FrustumHolder setCapped(Frustum frustum, int renderDistanceBlocks, boolean localServer, String cullingInfo) {
		this.frustum = frustum;
		this.distanceInfo = null;
		this.cappedRenderDistanceBlocks = renderDistanceBlocks;
		this.localServer = localServer;
		this.distanceSuffix = null;
		this.cullingInfo = cullingInfo;
		return this;
	}

	/** Visus 0.10.0: a set distance with its source ("(set by shader pack)"); both strings must be constants. */
	public FrustumHolder setDistance(Frustum frustum, double distance, String distanceSuffix, String cullingInfo) {
		this.frustum = frustum;
		this.distanceInfo = null;
		this.cappedRenderDistanceBlocks = -1;
		this.distance = distance;
		this.distanceSuffix = distanceSuffix;
		this.cullingInfo = cullingInfo;
		return this;
	}

	/** Visus 0.10.0: takes the frustum and the info of another holder (the entity pass sharing the terrain's). */
	public FrustumHolder copyFrom(FrustumHolder other) {
		this.frustum = other.frustum;
		this.distanceInfo = other.distanceInfo;
		this.cullingInfo = other.cullingInfo;
		this.cappedRenderDistanceBlocks = other.cappedRenderDistanceBlocks;
		this.localServer = other.localServer;
		this.distance = other.distance;
		this.distanceSuffix = other.distanceSuffix;
		return this;
	}

	public Frustum getFrustum() {
		return frustum;
	}

	public String getDistanceInfo() {
		if (distanceInfo != null) {
			return distanceInfo;
		}
		if (cappedRenderDistanceBlocks >= 0) {
			return "render distance = " + cappedRenderDistanceBlocks + " blocks "
				+ (localServer ? "(capped by normal render distance)" : "(capped by normal/server render distance)");
		}
		return distance + " blocks " + distanceSuffix;
	}

	public String getCullingInfo() {
		return cullingInfo;
	}
}
