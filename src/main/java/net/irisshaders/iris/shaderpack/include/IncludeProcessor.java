package net.irisshaders.iris.shaderpack.include;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

// TODO: Write tests for this code
public class IncludeProcessor {
	private final IncludeGraph graph;
	private final Map<AbsolutePackPath, ImmutableList<String>> cache;

	public IncludeProcessor(IncludeGraph graph) {
		this.graph = graph;
		this.cache = new HashMap<>();
	}

	// TODO: Actual error handling

	public ImmutableList<String> getIncludedFile(AbsolutePackPath path) {
		ImmutableList<String> lines = cache.get(path);

		if (lines == null) {
			lines = process(path);
			cache.put(path, lines);
		}

		return lines;
	}

	/** Visus 0.17.0: a line of a pack file, counted from 1. */
	public record Origin(AbsolutePackPath file, int line) {
		@Override
		public String toString() {
			return file.getPathString() + ":" + line;
		}
	}

	/** Visus 0.17.0: where each line of {@link #getIncludedFile} was written. Worked out on request, for error messages. */
	public java.util.List<Origin> visus$origins(AbsolutePackPath path) {
		java.util.List<Origin> origins = new java.util.ArrayList<>();
		visus$origins(path, origins);
		return origins;
	}

	private void visus$origins(AbsolutePackPath path, java.util.List<Origin> to) {
		FileNode file = Objects.requireNonNull(graph.getNodes().get(path));
		for (int i = 0; i < file.getLines().size(); i++) {
			AbsolutePackPath include = file.getIncludes().get(i);
			if (include != null) visus$origins(include, to);
			else to.add(new Origin(path, i + 1));
		}
	}

	/** Visus 0.15.2 (V-84): forgets the joined files. They are joined again if another dimension's programs are read. */
	public void visus$clear() {
		cache.clear();
	}

	private ImmutableList<String> process(AbsolutePackPath path) {
		FileNode fileNode = graph.getNodes().get(path);

		if (fileNode == null) {
			return null;
		}

		ImmutableList.Builder<String> builder = ImmutableList.builder();

		ImmutableList<String> lines = fileNode.getLines();
		ImmutableMap<Integer, AbsolutePackPath> includes = fileNode.getIncludes();

		for (int i = 0; i < lines.size(); i++) {
			AbsolutePackPath include = includes.get(i);

			if (include != null) {
				// TODO: Don't recurse like this, and check for cycles
				// TODO: Better diagnostics
				builder.addAll(Objects.requireNonNull(getIncludedFile(include)));
			} else {
				builder.add(lines.get(i));
			}
		}

		return builder.build();
	}
}
