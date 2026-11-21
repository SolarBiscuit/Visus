package dev.visus.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M7: the real-time uniforms read LocalDateTime.now() every frame although they change once per second. */
class SecondGateTest {
	@Test
	void opensOncePerSecond() {
		SecondGate gate = new SecondGate();

		assertTrue(gate.advance(10_000));
		assertFalse(gate.advance(10_001));
		assertFalse(gate.advance(10_999));
		assertTrue(gate.advance(11_000));
		assertFalse(gate.advance(11_500));
	}

	@Test
	void opensWhenTheClockGoesBack() {
		SecondGate gate = new SecondGate();

		assertTrue(gate.advance(50_000));
		assertTrue(gate.advance(49_000));
	}

	@Test
	void handlesTimesBeforeTheEpoch() {
		SecondGate gate = new SecondGate();

		assertTrue(gate.advance(-1));     // second -1
		assertFalse(gate.advance(-999));  // still second -1
		assertTrue(gate.advance(0));
	}
}
