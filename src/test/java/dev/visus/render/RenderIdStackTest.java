package dev.visus.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** V-68 (Visus 0.12.0): a nested entity or item render gives the outer one its ids back. */
class RenderIdStackTest {
	@Test
	void nestedRendersRestoreInOrder() {
		RenderIdStack stack = new RenderIdStack();
		stack.push(0, 0);
		stack.push(7, 3);
		stack.pop();
		assertEquals(7, stack.first());
		assertEquals(3, stack.second());
		stack.pop();
		assertEquals(0, stack.first());
		assertEquals(0, stack.second());
	}

	@Test
	void tooDeepOnlyLosesTheDeepestIds() {
		RenderIdStack stack = new RenderIdStack();
		int depth = RenderIdStack.MAX_DEPTH + 5;
		for (int i = 1; i <= depth; i++) stack.push(i, -i);
		for (int i = depth; i >= 1; i--) {
			stack.pop();
			assertEquals(i <= RenderIdStack.MAX_DEPTH ? i : 0, stack.first());
			assertEquals(i <= RenderIdStack.MAX_DEPTH ? -i : 0, stack.second());
		}
	}

	@Test
	void anEndWithoutABeginGivesNoIds() {
		RenderIdStack stack = new RenderIdStack();
		stack.push(7, 3);
		stack.clear();
		stack.pop();
		assertEquals(0, stack.first());
		assertEquals(0, stack.second());
	}
}
