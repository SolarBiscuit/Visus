package dev.visus.debug;

import net.irisshaders.iris.shaderpack.include.IncludeProcessor;

import java.util.List;

/**
 * A program file of a shader pack, and where its lines come from.
 *
 * @param program      the file that includes the others, such as {@code /world0/composite1.fsh}
 * @param lines        its text with every #include resolved
 * @param written      for each of {@code lines}, the file and line it was written in
 * @param preprocessed for each line of the preprocessed text, the index in {@code lines}, or -1
 */
public record PackSource(String program, List<String> lines, List<IncludeProcessor.Origin> written, int[] preprocessed) {
	/** @param line a line of the preprocessed text, counted from 1; @return its index in {@link #lines}, or -1 */
	public int index(int line) {
		return line < 1 || line > preprocessed.length ? -1 : preprocessed[line - 1];
	}
}
