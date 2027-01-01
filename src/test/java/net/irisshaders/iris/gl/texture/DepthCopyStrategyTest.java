package net.irisshaders.iris.gl.texture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/** Visus 0.17.5: Mesa refuses glCopyImageSubData from vanilla's unsized depth buffer to a sized copy. */
class DepthCopyStrategyTest {
	@Test
	void usesCopyImageWhereTheDriverAcceptsIt() {
		assertInstanceOf(DepthCopyStrategy.Gl43CopyImage.class, DepthCopyStrategy.choose(true, false, () -> true));
		assertInstanceOf(DepthCopyStrategy.Gl43CopyImage.class, DepthCopyStrategy.choose(true, true, () -> true));
	}

	@Test
	void usesAnotherCopyWhereTheDriverRefuses() {
		assertInstanceOf(DepthCopyStrategy.Gl20CopyTexture.class, DepthCopyStrategy.choose(true, false, () -> false));
		assertInstanceOf(DepthCopyStrategy.Gl30BlitFbCombinedDepthStencil.class, DepthCopyStrategy.choose(true, true, () -> false));
	}

	@Test
	void doesNotAskADriverWithoutTheCall() {
		assertInstanceOf(DepthCopyStrategy.Gl20CopyTexture.class, DepthCopyStrategy.choose(false, false, () -> {
			throw new AssertionError("asked");
		}));
	}
}
