package dev.visus.util;

import net.irisshaders.iris.Iris;

/**
 * The arguments of a value such as {@code vec2(1.0, 0.5)} in a pack's {@code const} directive. Visus 0.15.0: the three
 * places that read one logged a wrong value but then went on with it, so {@code vec2(1.0)} stopped the pack from loading
 * with an index error.
 */
public final class ConstructorArguments {
	private ConstructorArguments() {
	}

	/** @return at least {@code count} trimmed arguments, or null if the value has none to use; what is wrong is logged */
	public static String[] of(Object directive, String value, String type, int count) {
		if (!value.startsWith(type)) {
			// Another type with enough arguments, such as uvec3 for ivec3, was used so far, and still is.
			Iris.logger.error("Failed to process " + directive + ": value was not a valid " + type + " constructor");
		}

		String arguments = value.length() < type.length() ? "" : value.substring(type.length()).trim();
		if (arguments.length() < 2 || !arguments.startsWith("(") || !arguments.endsWith(")")) {
			Iris.logger.error("Failed to process " + directive + ": value was not a valid " + type + " constructor; ignoring it");
			return null;
		}

		String[] parts = arguments.substring(1, arguments.length() - 1).split(",");
		for (int i = 0; i < parts.length; i++) {
			parts[i] = parts[i].trim();
		}
		if (parts.length != count) {
			Iris.logger.error("Failed to process " + directive + ": expected " + count + " arguments to a " + type + " constructor, got " + parts.length);
		}
		return parts.length < count ? null : parts;
	}
}
