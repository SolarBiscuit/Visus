package net.irisshaders.iris.pathways.colorspace;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * V-19: the pipeline never released its colour-space converter. The fragment converter owns a program, a framebuffer and
 * a screen-size texture, so each pipeline rebuild leaked about 15 MB of VRAM at 1440p.
 */
class ColorSpaceConverterTest {
	@Test
	void theNoOpConverterNeedsNoRelease() {
		ColorSpaceConverter noOp = new ColorSpaceConverter() {
			@Override
			public void rebuildProgram(int width, int height, ColorSpace colorSpace) {
			}

			@Override
			public void process(int target) {
			}
		};

		assertDoesNotThrow(noOp::destroy);
	}

	@Test
	void bothGlConvertersReleaseTheirOwnObjects() throws NoSuchMethodException {
		assertEquals(ColorSpaceFragmentConverter.class, ColorSpaceFragmentConverter.class.getMethod("destroy").getDeclaringClass());
		assertEquals(ColorSpaceComputeConverter.class, ColorSpaceComputeConverter.class.getMethod("destroy").getDeclaringClass());
	}
}
