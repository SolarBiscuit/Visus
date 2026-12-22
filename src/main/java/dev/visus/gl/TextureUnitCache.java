package dev.visus.gl;

/**
 * Visus 0.12.0 (V-63): how {@code glBindTextureUnit} and Minecraft's cached binding of a texture unit fit together. The
 * cache ({@code GlStateManager.TEXTURES[unit].binding}) is the unit's 2D texture. Binding a texture of another target
 * changes only that target, and binding texture 0 clears every target of the unit.
 */
public final class TextureUnitCache {
	private static final int GL_TEXTURE_2D = 0x0DE1;

	private TextureUnitCache() {
	}

	/** Whether the bind must be made; only a 2D bind can be answered from the cache. */
	public static boolean needsBind(int target, int cached2D, int texture) {
		return target != GL_TEXTURE_2D || cached2D != texture;
	}

	/** The cached 2D binding after the bind. */
	public static int cachedAfterBind(int target, int cached2D, int texture) {
		return target == GL_TEXTURE_2D || texture == 0 ? texture : cached2D;
	}
}
