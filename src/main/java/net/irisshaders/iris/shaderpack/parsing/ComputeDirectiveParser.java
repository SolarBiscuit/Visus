package net.irisshaders.iris.shaderpack.parsing;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.programs.ComputeSource;
import org.joml.Vector2f;
import org.joml.Vector3i;

public class ComputeDirectiveParser {
	public static void setComputeWorkGroups(ComputeSource source, ConstDirectiveParser.ConstDirective directive) {
		String[] parts = dev.visus.util.ConstructorArguments.of(directive, directive.getValue(), "ivec3", 3);
		if (parts == null) return;

		try {
			source.setWorkGroups(new Vector3i(
				Integer.parseInt(parts[0]),
				Integer.parseInt(parts[1]),
				Integer.parseInt(parts[2])));
		} catch (NumberFormatException e) {
			Iris.logger.error("Failed to process " + directive, e);
		}
	}

	public static void setComputeWorkGroupsRelative(ComputeSource source, ConstDirectiveParser.ConstDirective directive) {
		String[] parts = dev.visus.util.ConstructorArguments.of(directive, directive.getValue(), "vec2", 2);
		if (parts == null) return;

		try {
			source.setWorkGroupRelative(new Vector2f(
				Float.parseFloat(parts[0]),
				Float.parseFloat(parts[1])
			));
		} catch (NumberFormatException e) {
			Iris.logger.error("Failed to process " + directive, e);
		}
	}
}
