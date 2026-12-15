package dev.visus.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * docs/Testing/Scripts/jdk-matrix.sh (local) runs T0 with -PtestJdk=17/21/25. This fails if the tests did not really run on that JVM (a
 * toolchain that silently fell back to the build JDK would otherwise report a green 25 that never ran on 25).
 */
class TestJvmTest {
	@Test
	void testsRunOnTheRequestedJdk() {
		String expected = System.getProperty("visus.expectedJdk");
		System.out.println("T0 JVM: " + System.getProperty("java.vm.name") + " " + Runtime.version());
		if (expected != null) {
			assertEquals(Integer.parseInt(expected), Runtime.version().feature());
		}
	}
}
