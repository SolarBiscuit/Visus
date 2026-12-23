package net.irisshaders.iris.uniforms;

import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import net.irisshaders.iris.api.v0.item.IrisItemLightProvider;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.shaderpack.IdMap;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

import static net.irisshaders.iris.gl.uniform.UniformUpdateFrequency.PER_FRAME;

public final class IdMapUniforms {

	private IdMapUniforms() {
	}

	public static void addIdMapUniforms(FrameUpdateNotifier notifier, UniformHolder uniforms, IdMap idMap, boolean isOldHandLight) {
		HeldItemSupplier mainHandSupplier = heldItem(notifier, InteractionHand.MAIN_HAND, idMap, isOldHandLight);
		HeldItemSupplier offHandSupplier = heldItem(notifier, InteractionHand.OFF_HAND, idMap, false);

		uniforms
			.uniform1i(UniformUpdateFrequency.PER_FRAME, "heldItemId", mainHandSupplier::getIntID)
			.uniform1i(UniformUpdateFrequency.PER_FRAME, "heldItemId2", offHandSupplier::getIntID)
			.uniform1i(PER_FRAME, "heldBlockLightValue", mainHandSupplier::getLightValue)
			.uniform1i(PER_FRAME, "heldBlockLightValue2", offHandSupplier::getLightValue)
			.uniform3f(PER_FRAME, "heldBlockLightColor", mainHandSupplier::getLightColor)
			.uniform3f(PER_FRAME, "heldBlockLightColor2", offHandSupplier::getLightColor);
	}

	/** Visus 0.14.0: one per hand and pipeline (it was one per hand and program). */
	private static HeldItemSupplier heldItem(FrameUpdateNotifier notifier, InteractionHand hand, IdMap idMap, boolean isOldHandLight) {
		return notifier.visus$frameState().shared(new HeldItemKey(hand, System.identityHashCode(idMap), idMap, isOldHandLight), () -> {
			HeldItemSupplier supplier = new HeldItemSupplier(hand, idMap.getItemIdMap(), isOldHandLight);
			notifier.addListener(supplier::update);
			return supplier;
		});
	}

	private record HeldItemKey(InteractionHand hand, int identity, IdMap idMap, boolean oldHandLight) {
		// The id map by identity: IdMap.equals compares whole maps.
		@Override
		public boolean equals(Object o) {
			return o instanceof HeldItemKey k && k.hand == hand && k.idMap == idMap && k.oldHandLight == oldHandLight;
		}

		@Override
		public int hashCode() {
			return identity * 31 + hand.ordinal() * 2 + (oldHandLight ? 1 : 0);
		}
	}

	/**
	 * Provides the currently held item, and it's light value, in the given hand as a uniform. Uses the item.properties ID map to map the item
	 * to an integer, and the old hand light value to map offhand to main hand.
	 */
	private static class HeldItemSupplier {
		private final InteractionHand hand;
		private final Object2IntFunction<NamespacedId> itemIdMap;
		private final boolean applyOldHandLight;
		private int intID;
		private int lightValue;
		private Vector3f lightColor;

		HeldItemSupplier(InteractionHand hand, Object2IntFunction<NamespacedId> itemIdMap, boolean shouldApplyOldHandLight) {
			this.hand = hand;
			this.itemIdMap = itemIdMap;
			this.applyOldHandLight = shouldApplyOldHandLight && hand == InteractionHand.MAIN_HAND;
		}

		private void invalidate() {
			intID = -1;
			lightValue = 0;
			lightColor = IrisItemLightProvider.DEFAULT_LIGHT_COLOR;
		}

		public void update() {
			LocalPlayer player = Minecraft.getInstance().player;

			if (player == null) {
				// Not valid when the player doesn't exist
				invalidate();
				return;
			}

			ItemStack heldStack = player.getItemInHand(hand);

			if (heldStack == null) {
				invalidate();
				return;
			}

			Item heldItem = heldStack.getItem();

			if (heldItem == null) {
				invalidate();
				return;
			}

			// Visus 0.10.0 (V-35): cached per item instead of a NamespacedId per hand per frame.
			intID = dev.visus.render.RenderIds.item(itemIdMap, heldItem);

			IrisItemLightProvider lightProvider = (IrisItemLightProvider) heldItem;
			lightValue = lightProvider.getLightEmission(Minecraft.getInstance().player, heldStack);

			// Visus 0.12.0 (V-57): the colour comes from the stack that gives the light. The off-hand item was asked about
			// the main-hand stack.
			ItemStack lightStack = heldStack;
			if (applyOldHandLight) {
				ItemStack offHandStack = player.getItemInHand(InteractionHand.OFF_HAND);
				int offHandLight = ((IrisItemLightProvider) offHandStack.getItem()).getLightEmission(player, offHandStack);
				if (offHandLight > lightValue) {
					lightValue = offHandLight;
					lightStack = offHandStack;
				}
			}

			lightColor = ((IrisItemLightProvider) lightStack.getItem()).getLightColor(player, lightStack);
		}

		public int getIntID() {
			return intID;
		}

		public int getLightValue() {
			return lightValue;
		}

		public Vector3f getLightColor() {
			return lightColor;
		}
	}
}
