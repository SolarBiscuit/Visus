package net.irisshaders.iris.shaderpack;

import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 0.12.0: the files preprocessed ahead are the ones a program set of that folder can ask for. */
class ProgramFilesTest {
	private static List<AbsolutePackPath> paths(String... paths) {
		return Stream.of(paths).map(AbsolutePackPath::fromAbsolutePath).toList();
	}

	@Test
	void onlyStagesDirectlyInTheFolder() {
		List<AbsolutePackPath> files = paths("/final.fsh", "/voxy.json", "/world0/final.fsh", "/world0/shadow.gsh", "/world0/begin_a.csh",
			"/world0/voxy.json", "/world0/lib/noise.fsh", "/world1/final.vsh");
		assertEquals(paths("/world0/final.fsh", "/world0/shadow.gsh", "/world0/begin_a.csh"),
			ShaderPack.visus$programFiles(files, AbsolutePackPath.fromAbsolutePath("/world0")));
		assertEquals(paths("/final.fsh"), ShaderPack.visus$programFiles(files, AbsolutePackPath.fromAbsolutePath("/")), "a pack without folders");
	}
}
