package dev.visus.flywheel.backend;

import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.api.material.Transparency;
import dev.engine_room.flywheel.api.material.WriteMask;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Visus 0.12.0 (V-46): MaterialRenderState.setup skips ORDER_INDEPENDENT, so such a draw needs a translucent stand-in. */
class OitStateTest {
	@Test
	void onlyTheBlendingChanges() {
		Material oit = SimpleMaterial.builder().transparency(Transparency.ORDER_INDEPENDENT).writeMask(WriteMask.COLOR)
			.backfaceCulling(false).build();
		Material state = IrisInstancedDrawManager.asTranslucent(oit);
		assertEquals(Transparency.TRANSLUCENT, state.transparency());
		assertEquals(oit.writeMask(), state.writeMask());
		assertEquals(oit.backfaceCulling(), state.backfaceCulling());
		assertEquals(oit.texture(), state.texture());
		assertEquals(oit.depthTest(), state.depthTest());
	}
}
