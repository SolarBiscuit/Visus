package net.irisshaders.iris.shaderpack;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** block.properties: an entry joined onto the previous line is split off without eating the previous id's last char. */
class IdMapBlockSplitTest {
	private static String split(String s) {
		return s.replaceAll(IdMap.BLOCK_ENTRY_SPLIT, "$1\nblock.");
	}

	@Test
	void keepsTheCharacterBeforeTheEntry() {
		assertEquals("block.1=minecraft:stone\nblock.2=minecraft:sand", split("block.1=minecraft:stone  block.2=minecraft:sand"));
		// Oculus 1.8.0's pattern and replacement: the "e" of minecraft:stone is lost.
		assertEquals("block.1=minecraft:ston\nblock.2=minecraft:sand",
			"block.1=minecraft:stone  block.2=minecraft:sand".replaceAll("\\S\s*block\\.", "\nblock."));
	}

	@Test
	void leavesNormalFilesAlone() {
		String normal = "block.1=minecraft:stone minecraft:dirt\nblock.2=minecraft:sand\n";
		assertEquals(normal, split(normal));
	}
}
