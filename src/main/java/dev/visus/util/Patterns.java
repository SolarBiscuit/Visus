package dev.visus.util;

import java.util.regex.Pattern;

/** Compiled patterns shared by several classes, so each is compiled once. */
public final class Patterns {
	/** The {@code #version} directive; group 1 is the number. DOTALL so a leading comment block is skipped. */
	public static final Pattern GLSL_VERSION = Pattern.compile("^.*#version\\s+(\\d+)", Pattern.DOTALL);
	/** A GL/driver version string: named groups major, minor and bugfix (bugfix may be empty). */
	public static final Pattern SEMVER = Pattern.compile("(?<major>\\d+)\\.(?<minor>\\d+)\\.*(?<bugfix>\\d*)(.*)");

	private Patterns() {
	}
}
