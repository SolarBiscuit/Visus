package net.irisshaders.iris.gl.program;

import net.irisshaders.iris.gl.IrisRenderSystem;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL43C;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** V-71: an indirect dispatch read its group counts without a command barrier. */
class ComputeBarrierTest {
	@Test
	void indirectDispatchesWaitForTheirArguments() {
		assertEquals(IrisRenderSystem.PASS_BARRIER_BITS, ComputeProgram.barriers(false, false));
		assertEquals(IrisRenderSystem.PASS_BARRIER_BITS | GL43C.GL_COMMAND_BARRIER_BIT, ComputeProgram.barriers(false, true));
		assertEquals(0, ComputeProgram.barriers(true, false), "concurrent compute asks for no ordering");
		assertEquals(GL43C.GL_COMMAND_BARRIER_BIT, ComputeProgram.barriers(true, true), "but the arguments must be there");
	}
}
