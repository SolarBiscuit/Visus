package net.irisshaders.iris.shaderpack.properties;

public enum ShadowCullState {
	DEFAULT,
	ADVANCED,
	REVERSED,
	DISTANCE;

	/**
	 * Visus 0.17.0 (V-51a): whether the shadow pass keeps everything within the shadow distance. A pack that voxelizes and
	 * says nothing about culling needs that; a pack with a {@code shadow.culling} line has decided for itself.
	 */
	public boolean visus$keepsWholeDistance(boolean packVoxelizes) {
		return this == DISTANCE || (this == DEFAULT && packVoxelizes);
	}
}
