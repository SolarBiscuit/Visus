package dev.visus.debug;

import net.irisshaders.iris.shaderpack.programs.ComputeSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassesTest {
	@AfterEach
	void close() {
		while (Passes.depth() > 0) Passes.end();
	}

	/** The shadow pass sets phases too; they must neither close its group nor count as the scene's terrain. */
	@Test
	void phasesInsideAPass() {
		Passes.phase("Sky");
		assertEquals("Sky", Passes.current());
		Passes.begin("shadow");
		Passes.phase("Terrain solid");
		assertEquals("shadow", Passes.current());
		assertEquals(3, Passes.depth());
		Passes.phase("Entities");
		assertEquals(3, Passes.depth());
		Passes.begin("shadowcomp");
		assertEquals("shadowcomp", Passes.current());
		Passes.end();
		Passes.phase(null);
		Passes.end();
		assertEquals("Sky", Passes.current());
		Passes.phase(null);
		assertEquals(0, Passes.depth());
		assertEquals("other", Passes.current());
		Passes.phase(null);
		Passes.end();
		assertEquals(0, Passes.depth(), "one end too many");
	}

	@Test
	void aPassEndsItsPhase() {
		Passes.begin("shadow");
		Passes.phase("Terrain solid");
		Passes.end();
		assertEquals(0, Passes.depth());
	}

	@Test
	void neverMoreGroupsThanAllowed() {
		for (int i = 0; i < 200; i++) Passes.begin("forgotten");
		assertTrue(Passes.depth() <= 60);
	}

	/** 0.17.0 and 0.17.1 ran out of marks in the empty places of a stage, and called the whole frame "compute". */
	@Test
	void emptyPlacesAreNoPasses() {
		assertNull(ComputeSource.visus$name(new ComputeSource[27]));
		assertNull(ComputeSource.visus$name(null));
		assertEquals("composite3", Passes.part(253, "composite3"));
		assertTrue(Passes.part(254, "composite3").startsWith("too many parts"));
	}

	@Test
	void timesAddUp() {
		PassTimes times = new PassTimes();
		String[] names = {"other", "Sky", "composite", "Sky", null};
		times.frame(names, new long[]{0, 1_000_000, 3_000_000, 6_000_000, 7_000_000}, 5);
		times.frame(names, new long[]{0, 1_000_000, 3_000_000, 10_000_000, 11_000_000}, 5);
		assertEquals("composite", times.rows().get(0).name());
		assertEquals(5, times.rows().get(0).average(), 1e-9);
		assertEquals(7, times.rows().get(0).max(), 1e-9);
		assertEquals(3, times.rows().get(1).average(), 1e-9, "Sky, twice in a frame");
		assertEquals(9, times.total().average(), 1e-9);
		assertEquals(times.total().average(), times.rows().stream().mapToDouble(PassTimes.Row::average).sum(), 1e-9);
	}

	/** Only the last frames count, and a part that is gone leaves the list. */
	@Test
	void window() {
		PassTimes times = new PassTimes();
		times.frame(new String[]{"old", null}, new long[]{0, 9_000_000}, 2);
		for (int i = 0; i < PassTimes.FRAMES; i++) times.frame(new String[]{"new", null}, new long[]{0, 2_000_000}, 2);
		assertEquals(1, times.rows().size());
		assertEquals(2, times.total().average(), 1e-9);
		assertEquals(2, times.total().max(), 1e-9);
		assertEquals(3, DebugOverlay.table(times).size());
	}
}
