package dev.visus.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.irisshaders.iris.Iris;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.ZombieVillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * V-88: which parts of a villager's clothing layers cannot change its shadow. A layer draws the whole model again with
 * another texture, but only the jacket, the hat and its brim have pixels where the villager itself has none.
 *
 * <p>Decided from the textures of the loaded resource packs, once for each pair of layers. Belongs to one clothing
 * layer; the game makes a new one on every resource reload. Whatever is not understood is drawn in full.
 */
public final class ShadowOverlayParts {
	/** Draw everything. */
	public static final ModelPart[] NONE = new ModelPart[0];
	/** The layer adds nothing at all. */
	public static final ModelPart[] ALL = new ModelPart[0];

	/** For tests: layers drawn in the shadow pass, those left out, and those drawn without some of their parts. */
	public static long layers, layersLeftOut, layersTrimmed;

	private static final String[] VARIANT_FOLDERS = {"textures/", "optifine/random/", "etf/random/"};
	private static final String[] VARIANT_ENDINGS = {"2.png", ".properties"};

	private final ResourceManager resources;
	private final Map<ResourceLocation, OverlayCoverage.Mask> masks = new HashMap<>();
	/** By the villager's type (its first layer), then by the layer's texture. */
	private final Map<ResourceLocation, Map<ResourceLocation, ModelPart[]>> hidden = new HashMap<>();
	private EntityModel<?> model;
	private ResourceLocation base;

	private record Part(ModelPart part, float[] uv, boolean hat) {
	}

	private List<Part> parts;

	public ShadowOverlayParts(ResourceManager resources) {
		this.resources = resources;
	}

	/**
	 * @param base  the villager's own texture
	 * @param type  the first layer's texture; may be {@code layer} itself
	 * @param layer the texture of the layer about to be drawn
	 */
	public ModelPart[] hidden(EntityModel<?> model, ResourceLocation base, ResourceLocation type, ResourceLocation layer) {
		if (this.model == null) {
			this.model = model;
			this.base = base;
			parts = partsOf(model);
		}
		if (model != this.model || !this.base.equals(base) || parts == null) {
			layers++;
			return NONE;
		}
		Map<ResourceLocation, ModelPart[]> ofType = hidden.get(type);
		if (ofType == null) hidden.put(type, ofType = new HashMap<>());
		ModelPart[] result = ofType.get(layer);
		if (result == null) {
			result = decide(type, layer);
			ofType.put(layer, result);
		}
		layers++;
		if (result == ALL) layersLeftOut++;
		else if (result.length > 0) layersTrimmed++;
		return result;
	}

	private ModelPart[] decide(ResourceLocation type, ResourceLocation layer) {
		OverlayCoverage.Mask below = mask(base), first = mask(type), over = mask(layer);
		if (below == null || first == null || over == null) return NONE;
		List<ModelPart> out = new ArrayList<>();
		for (Part p : parts) {
			// The first layer's hat is not drawn when the profession brings one of its own.
			boolean covered = type.equals(layer) || p.hat ? OverlayCoverage.hidden(p.uv, over, below) : OverlayCoverage.hidden(p.uv, over, below, first);
			if (covered) out.add(p.part);
		}
		return out.size() == parts.size() ? ALL : out.toArray(NONE);
	}

	/** Every part with boxes of its own, or null if this is not the model the game brings. */
	private static List<Part> partsOf(EntityModel<?> model) {
		List<ModelPart> roots;
		ModelPart hat;
		if (model.getClass() == VillagerModel.class) {
			ModelPart root = ((VillagerModel<?>) model).root();
			roots = List.of(root);
			hat = root.getChild("head").getChild("hat");
		} else if (model.getClass() == ZombieVillagerModel.class) {
			ZombieVillagerModel<?> m = (ZombieVillagerModel<?>) model;
			roots = List.of(m.head, m.hat, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg);
			hat = m.hat;
		} else {
			return null;
		}
		List<ModelPart> hats = hat.getAllParts().toList();
		List<Part> parts = new ArrayList<>();
		for (ModelPart part : roots.stream().flatMap(ModelPart::getAllParts).toList()) {
			if (part.getClass() != ModelPart.class) return null; // replaced by a model mod
			TextureCoordinates uv = new TextureCoordinates();
			part.visit(new PoseStack(), (pose, path, index, cube) -> {
				if (path.isEmpty()) cube.compile(pose, uv, 0, 0, 1, 1, 1, 1);
			});
			if (!uv.values.isEmpty()) parts.add(new Part(part, uv.toArray(), hats.contains(part)));
		}
		return parts.size() <= 64 ? parts : null; // the caller keeps one bit for each
	}

	/** Null if the pixels on screen may not be the ones in the file. */
	private OverlayCoverage.Mask mask(ResourceLocation texture) {
		if (masks.containsKey(texture)) return masks.get(texture);
		OverlayCoverage.Mask mask = read(texture);
		masks.put(texture, mask);
		return mask;
	}

	private OverlayCoverage.Mask read(ResourceLocation texture) {
		AbstractTexture loaded = Minecraft.getInstance().getTextureManager().getTexture(texture, null);
		if (loaded != null && loaded.getClass() != SimpleTexture.class || hasVariants(texture)) return null;
		Resource resource = resources.getResource(texture).orElse(null);
		if (resource == null) return null;
		try (InputStream in = resource.open(); NativeImage image = NativeImage.read(in)) {
			return OverlayCoverage.mask(image.getWidth(), image.getHeight(), (x, y) -> image.getPixelRGBA(x, y) >>> 24);
		} catch (IOException | RuntimeException e) {
			Iris.logger.warn("Shadow overlays: could not read {}, its layer is drawn in full", texture, e);
			return null;
		}
	}

	/** Random textures of OptiFine-style resource packs, which Entity Texture Features picks per entity. */
	private boolean hasVariants(ResourceLocation texture) {
		String path = texture.getPath();
		if (!path.startsWith("textures/") || !path.endsWith(".png")) return true;
		String name = path.substring("textures/".length(), path.length() - ".png".length());
		for (String folder : VARIANT_FOLDERS) {
			for (String ending : VARIANT_ENDINGS) {
				if (resources.getResource(new ResourceLocation(texture.getNamespace(), folder + name + ending)).isPresent()) return true;
			}
		}
		return false;
	}

	/** Takes the texture coordinates of a box and nothing else. */
	private static final class TextureCoordinates implements VertexConsumer {
		final List<Float> values = new ArrayList<>();

		float[] toArray() {
			float[] out = new float[values.size()];
			for (int i = 0; i < out.length; i++) out[i] = values.get(i);
			return out;
		}

		@Override
		public VertexConsumer vertex(double x, double y, double z) {
			return this;
		}

		@Override
		public VertexConsumer color(int r, int g, int b, int a) {
			return this;
		}

		@Override
		public VertexConsumer uv(float u, float v) {
			values.add(u);
			values.add(v);
			return this;
		}

		@Override
		public VertexConsumer overlayCoords(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer uv2(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer normal(float x, float y, float z) {
			return this;
		}

		@Override
		public void endVertex() {
		}

		@Override
		public void defaultColor(int r, int g, int b, int a) {
		}

		@Override
		public void unsetDefaultColor() {
		}
	}
}
