package dev.visus.debug;

import net.irisshaders.iris.gl.texture.InternalTextureFormat;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TargetViewTest {
	/** A buffer read with the wrong kind of sampler gives nothing, without an error. */
	@Test
	void everyFormatHasItsSampler() {
		for (InternalTextureFormat format : InternalTextureFormat.values()) {
			int expected = format.name().endsWith("UI") ? 2 : format.name().endsWith("I") ? 1 : 0;
			assertEquals(expected, TargetView.kind(format), format.name());
		}
	}

	@Test
	void shadowMapsStaySquare() {
		Vector2f size = new Vector2f();
		TargetView.fit(new TargetView.Buffer(1, "depth", 2048, 2048, 0, true, true), 2560, 1440, size);
		assertEquals(new Vector2f(1440, 1440), size);
		TargetView.fit(new TargetView.Buffer(1, "RGBA16F", 1280, 720, 0, false, false), 2560, 1440, size);
		assertEquals(new Vector2f(2560, 1440), size);
	}
}
