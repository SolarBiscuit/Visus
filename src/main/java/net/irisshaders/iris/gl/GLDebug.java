/*
 * Copyright LWJGL. All rights reserved. Modified by IMS for use in Iris (net.coderbot.iris.gl).
 * License terms: https://www.lwjgl.org/license
 */

package net.irisshaders.iris.gl;

import dev.visus.gl.DebugMessageLimiter;
import net.irisshaders.iris.Iris;
import org.lwjgl.opengl.AMDDebugOutput;
import org.lwjgl.opengl.ARBDebugOutput;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.GLDebugMessageAMDCallback;
import org.lwjgl.opengl.GLDebugMessageARBCallback;
import org.lwjgl.opengl.GLDebugMessageCallback;
import org.lwjgl.opengl.KHRDebug;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.Callback;

import java.io.PrintStream;
import java.util.function.Consumer;
import java.util.Locale;

public final class GLDebug {
	// Visus L8: the first few copies of each (source, id) message are printed in full, later ones are counted and
	// summarised once a minute, so a GL error repeated every frame cannot flood the log and stall the render thread.
	private static final DebugMessageLimiter LIMITER = new DebugMessageLimiter();

	/**
	 * Visus L8: LWJGL's debug stream is stderr, which many launchers do not save, so the first reports of each message
	 * also go to the game log as one line. The first copy of each message carries a stack trace, so the GL call
	 * that raised it can be found even when the driver gives no detail (a non-debug context).
	 */
	private static void logToGameLog(boolean withTrace, int id, String source, String type, String severity, String message) {
		String hexId = Integer.toHexString(id).toUpperCase(java.util.Locale.ROOT);

		if (withTrace) {
			Iris.logger.warn("[GL] Debug message 0x{} ({}, {}, {}): {}", hexId, source, type, severity, message,
				new Throwable("GL debug message 0x" + hexId + " raised here"));
		} else {
			Iris.logger.warn("[GL] Debug message 0x{} ({}, {}, {}): {}", hexId, source, type, severity, message);
		}
	}

	private static void logSuppressedSummary() {
		String summary = LIMITER.pollSummary();

		if (summary != null) {
			Iris.logger.warn(summary);
		}
	}

	private static DebugState debugState;

	/** Visus: GL_DEBUG_OUTPUT_SYNCHRONOUS (same value for KHR and ARB). */
	private static final int DEBUG_OUTPUT_SYNCHRONOUS = 0x8242;
	/** Visus: the native callback currently installed; freed when it is replaced or removed. */
	private static Callback installed;

	/**
	 * Visus: callbacks run on the thread that made the GL call, so the (unsynchronised) limiter and the stack trace
	 * belong to the render thread, and the old LWJGL callback (a native upcall stub) is freed instead of leaked each
	 * time debug output is toggled.
	 */
	private static void installed(Callback proc, boolean synchronous) {
		if (synchronous) {
			GL43C.glEnable(DEBUG_OUTPUT_SYNCHRONOUS);
		} else {
			// Visus 0.9.3: removing the callback also turns synchronous output back off (it stalls the driver).
			// AMD_debug_output has no such switch, so only where the enum exists.
			GLCapabilities caps = GL.getCapabilities();
			if (caps.OpenGL43 || caps.GL_KHR_debug || caps.GL_ARB_debug_output) {
				GL43C.glDisable(DEBUG_OUTPUT_SYNCHRONOUS);
			}
		}
		Callback old = installed;
		installed = proc;
		if (old != null && old != proc) {
			old.free();
		}
	}

	/**
	 * Sets up debug callbacks
	 *
	 * @return 0 for failure, 1 for success, 2 for restart required.
	 */
	public static int setupDebugMessageCallback() {
		reloadDebugState();

		return setupDebugMessageCallback(APIUtil.DEBUG_STREAM);
	}

	private static void trace(Consumer<String> output) {
		/*
		 * We can not just use a fixed stacktrace element offset, because some methods
		 * are intercepted and some are not. So, check the package name.
		 */
		StackTraceElement[] elems = filterStackTrace(new Throwable(), 4).getStackTrace();
		for (StackTraceElement ste : elems) {
			output.accept(ste.toString());
		}
	}

	public static Throwable filterStackTrace(Throwable throwable, int offset) {
		StackTraceElement[] elems = throwable.getStackTrace();
		StackTraceElement[] filtered = new StackTraceElement[elems.length];
		int j = 0;
		for (int i = offset; i < elems.length; i++) {
			filtered[j++] = elems[i];
		}
		StackTraceElement[] newElems = new StackTraceElement[j];
		System.arraycopy(filtered, 0, newElems, 0, j);
		throwable.setStackTrace(newElems);
		return throwable;
	}

	private static void printTrace(PrintStream stream) {
		trace(new Consumer<>() {
			boolean first = true;

			public void accept(String str) {
				if (first) {
					printDetail(stream, "Stacktrace", str);
					first = false;
				} else {
					printDetailLine(stream, "Stacktrace", str);
				}
			}
		});
	}

	public static int setupDebugMessageCallback(PrintStream stream) {
		GLCapabilities caps = GL.getCapabilities();
		if (caps.OpenGL43) {
			Iris.logger.info("[GL] Using OpenGL 4.3 for error logging.");
			GLDebugMessageCallback proc = GLDebugMessageCallback.create((source, type, id, severity, length, message, userParam) -> {
				if (!LIMITER.shouldPrint(source, id)) {
					logSuppressedSummary();
					return;
				}
				logToGameLog(LIMITER.timesSeen(source, id) == 1, id, getDebugSource(source), getDebugType(type), getDebugSeverity(severity), GLDebugMessageCallback.getMessage(length, message));
				stream.println("[LWJGL] OpenGL debug message");
				printDetail(stream, "ID", String.format(Locale.ROOT, "0x%X", id));
				printDetail(stream, "Source", getDebugSource(source));
				printDetail(stream, "Type", getDebugType(type));
				printDetail(stream, "Severity", getDebugSeverity(severity));
				printDetail(stream, "Message", GLDebugMessageCallback.getMessage(length, message));
				printTrace(stream);
			});
			GL43C.glDebugMessageControl(4352, 4352, GL43C.GL_DEBUG_SEVERITY_HIGH, (int[]) null, true);
			GL43C.glDebugMessageControl(4352, 4352, GL43C.GL_DEBUG_SEVERITY_MEDIUM, (int[]) null, false);
			GL43C.glDebugMessageControl(4352, 4352, GL43C.GL_DEBUG_SEVERITY_LOW, (int[]) null, false);
			GL43C.glDebugMessageControl(4352, 4352, GL43C.GL_DEBUG_SEVERITY_NOTIFICATION, (int[]) null, false);
			GL43C.glDebugMessageCallback(proc, 0L);
			installed(proc, true);
			if ((GL43C.glGetInteger(33310) & 2) == 0) {
				Iris.logger.warn("[GL] Warning: A non-debug context may not produce any debug output.");
				GL43C.glEnable(37600);
				return 2;
			}
			return 1;
		} else if (caps.GL_KHR_debug) {
			Iris.logger.info("[GL] Using KHR_debug for error logging.");
			GLDebugMessageCallback proc = GLDebugMessageCallback.create((source, type, id, severity, length, message, userParam) -> {
				if (!LIMITER.shouldPrint(source, id)) {
					logSuppressedSummary();
					return;
				}
				logToGameLog(LIMITER.timesSeen(source, id) == 1, id, getDebugSource(source), getDebugType(type), getDebugSeverity(severity), GLDebugMessageCallback.getMessage(length, message));
				stream.println("[LWJGL] OpenGL debug message");
				printDetail(stream, "ID", String.format(Locale.ROOT, "0x%X", id));
				printDetail(stream, "Source", getDebugSource(source));
				printDetail(stream, "Type", getDebugType(type));
				printDetail(stream, "Severity", getDebugSeverity(severity));
				printDetail(stream, "Message", GLDebugMessageCallback.getMessage(length, message));
				printTrace(stream);
			});
			KHRDebug.glDebugMessageControl(4352, 4352, GL43C.GL_DEBUG_SEVERITY_HIGH, (int[]) null, true);
			KHRDebug.glDebugMessageControl(4352, 4352, GL43C.GL_DEBUG_SEVERITY_MEDIUM, (int[]) null, false);
			KHRDebug.glDebugMessageControl(4352, 4352, GL43C.GL_DEBUG_SEVERITY_LOW, (int[]) null, false);
			KHRDebug.glDebugMessageControl(4352, 4352, GL43C.GL_DEBUG_SEVERITY_NOTIFICATION, (int[]) null, false);
			KHRDebug.glDebugMessageCallback(proc, 0L);
			installed(proc, true);
			if (caps.OpenGL30 && (GL43C.glGetInteger(33310) & 2) == 0) {
				Iris.logger.warn("[GL] Warning: A non-debug context may not produce any debug output.");
				GL43C.glEnable(37600);
				return 2;
			}
			return 1;
		} else if (caps.GL_ARB_debug_output) {
			Iris.logger.info("[GL] Using ARB_debug_output for error logging.");
			GLDebugMessageARBCallback proc = GLDebugMessageARBCallback.create((source, type, id, severity, length, message, userParam) -> {
				if (!LIMITER.shouldPrint(source, id)) {
					logSuppressedSummary();
					return;
				}
				logToGameLog(LIMITER.timesSeen(source, id) == 1, id, getSourceARB(source), getTypeARB(type), getSeverityARB(severity), GLDebugMessageARBCallback.getMessage(length, message));
				stream.println("[LWJGL] ARB_debug_output message");
				printDetail(stream, "ID", String.format(Locale.ROOT, "0x%X", id));
				printDetail(stream, "Source", getSourceARB(source));
				printDetail(stream, "Type", getTypeARB(type));
				printDetail(stream, "Severity", getSeverityARB(severity));
				printDetail(stream, "Message", GLDebugMessageARBCallback.getMessage(length, message));
				printTrace(stream);
			});
			ARBDebugOutput.glDebugMessageControlARB(4352, 4352, GL43C.GL_DEBUG_SEVERITY_HIGH, (int[]) null, true);
			ARBDebugOutput.glDebugMessageControlARB(4352, 4352, GL43C.GL_DEBUG_SEVERITY_MEDIUM, (int[]) null, false);
			ARBDebugOutput.glDebugMessageControlARB(4352, 4352, GL43C.GL_DEBUG_SEVERITY_LOW, (int[]) null, false);
			ARBDebugOutput.glDebugMessageControlARB(4352, 4352, GL43C.GL_DEBUG_SEVERITY_NOTIFICATION, (int[]) null, false);
			ARBDebugOutput.glDebugMessageCallbackARB(proc, 0L);
			installed(proc, true);
			return 1;
		} else if (caps.GL_AMD_debug_output) {
			Iris.logger.info("[GL] Using AMD_debug_output for error logging.");
			GLDebugMessageAMDCallback proc = GLDebugMessageAMDCallback.create((id, category, severity, length, message, userParam) -> {
				if (!LIMITER.shouldPrint(category, id)) {
					logSuppressedSummary();
					return;
				}
				logToGameLog(LIMITER.timesSeen(category, id) == 1, id, getCategoryAMD(category), "", getSeverityAMD(severity), GLDebugMessageAMDCallback.getMessage(length, message));
				stream.println("[LWJGL] AMD_debug_output message");
				printDetail(stream, "ID", String.format(Locale.ROOT, "0x%X", id));
				printDetail(stream, "Category", getCategoryAMD(category));
				printDetail(stream, "Severity", getSeverityAMD(severity));
				printDetail(stream, "Message", GLDebugMessageAMDCallback.getMessage(length, message));
				printTrace(stream);
			});
			AMDDebugOutput.glDebugMessageEnableAMD(0, GL43C.GL_DEBUG_SEVERITY_HIGH, (int[]) null, true);
			AMDDebugOutput.glDebugMessageEnableAMD(0, GL43C.GL_DEBUG_SEVERITY_MEDIUM, (int[]) null, false);
			AMDDebugOutput.glDebugMessageEnableAMD(0, GL43C.GL_DEBUG_SEVERITY_LOW, (int[]) null, false);
			AMDDebugOutput.glDebugMessageEnableAMD(0, GL43C.GL_DEBUG_SEVERITY_NOTIFICATION, (int[]) null, false);
			AMDDebugOutput.glDebugMessageCallbackAMD(proc, 0L);
			installed(proc, false);
			return 1;
		} else {
			Iris.logger.info("[GL] No debug output implementation is available, cannot return debug info.");
			return 0;
		}
	}

	public static int disableDebugMessages() {
		GLCapabilities caps = GL.getCapabilities();
		if (caps.OpenGL43) {
			GL43C.glDebugMessageCallback(null, 0L);
			installed(null, false);
			return 1;
		} else if (caps.GL_KHR_debug) {
			KHRDebug.glDebugMessageCallback(null, 0L);
			installed(null, false);
			if (caps.OpenGL30 && (GL43C.glGetInteger(33310) & 2) == 0) {
				GL43C.glDisable(37600);
			}
			return 1;
		} else if (caps.GL_ARB_debug_output) {
			ARBDebugOutput.glDebugMessageCallbackARB(null, 0L);
			installed(null, false);
			return 1;
		} else if (caps.GL_AMD_debug_output) {
			AMDDebugOutput.glDebugMessageCallbackAMD(null, 0L);
			installed(null, false);
			return 1;
		} else {
			Iris.logger.info("[GL] No debug output implementation is available, cannot disable debug info.");
			return 0;
		}
	}

	private static void printDetail(PrintStream stream, String type, String message) {
		stream.printf("\t%s: %s\n", type, message);
	}

	private static void printDetailLine(PrintStream stream, String type, String message) {
		stream.append("    ");
		for (int i = 0; i < type.length(); i++) {
			stream.append(" ");
		}
		stream.append(message).append("\n");
	}

	private static String getDebugSource(int source) {
		switch (source) {
			case 33350 -> {
				return "API";
			}
			case 33351 -> {
				return "WINDOW SYSTEM";
			}
			case 33352 -> {
				return "SHADER COMPILER";
			}
			case 33353 -> {
				return "THIRD PARTY";
			}
			case 33354 -> {
				return "APPLICATION";
			}
			case 33355 -> {
				return "OTHER";
			}
			default -> {
				return APIUtil.apiUnknownToken(source);
			}
		}
	}

	private static String getDebugType(int type) {
		return switch (type) {
			case 33356 -> "ERROR";
			case 33357 -> "DEPRECATED BEHAVIOR";
			case 33358 -> "UNDEFINED BEHAVIOR";
			case 33359 -> "PORTABILITY";
			case 33360 -> "PERFORMANCE";
			case 33361 -> "OTHER";
			case 33384 -> "MARKER";
			default -> APIUtil.apiUnknownToken(type);
		};
	}

	private static String getDebugSeverity(int severity) {
		return switch (severity) {
			case 33387 -> "NOTIFICATION";
			case 37190 -> "HIGH";
			case 37191 -> "MEDIUM";
			case 37192 -> "LOW";
			default -> APIUtil.apiUnknownToken(severity);
		};
	}

	private static String getSourceARB(int source) {
		return switch (source) {
			case 33350 -> "API";
			case 33351 -> "WINDOW SYSTEM";
			case 33352 -> "SHADER COMPILER";
			case 33353 -> "THIRD PARTY";
			case 33354 -> "APPLICATION";
			case 33355 -> "OTHER";
			default -> APIUtil.apiUnknownToken(source);
		};
	}

	private static String getTypeARB(int type) {
		return switch (type) {
			case 33356 -> "ERROR";
			case 33357 -> "DEPRECATED BEHAVIOR";
			case 33358 -> "UNDEFINED BEHAVIOR";
			case 33359 -> "PORTABILITY";
			case 33360 -> "PERFORMANCE";
			case 33361 -> "OTHER";
			default -> APIUtil.apiUnknownToken(type);
		};
	}

	private static String getSeverityARB(int severity) {
		return switch (severity) {
			case 37190 -> "HIGH";
			case 37191 -> "MEDIUM";
			case 37192 -> "LOW";
			default -> APIUtil.apiUnknownToken(severity);
		};
	}

	private static String getCategoryAMD(int category) {
		return switch (category) {
			case 37193 -> "API ERROR";
			case 37194 -> "WINDOW SYSTEM";
			case 37195 -> "DEPRECATION";
			case 37196 -> "UNDEFINED BEHAVIOR";
			case 37197 -> "PERFORMANCE";
			case 37198 -> "SHADER COMPILER";
			case 37199 -> "APPLICATION";
			case 37200 -> "OTHER";
			default -> APIUtil.apiUnknownToken(category);
		};
	}

	private static String getSeverityAMD(int severity) {
		return switch (severity) {
			case 37190 -> "HIGH";
			case 37191 -> "MEDIUM";
			case 37192 -> "LOW";
			default -> APIUtil.apiUnknownToken(severity);
		};
	}

	public static void reloadDebugState() {
		LIMITER.reset();
		boolean named = Iris.getIrisConfig().areDebugOptionsEnabled() && (GL.getCapabilities().GL_KHR_debug || GL.getCapabilities().OpenGL43);
		dev.visus.debug.Passes.labels(named);
		if (named) {
			debugState = new KHRDebugState();
		} else {
			debugState = new UnsupportedDebugState();
		}
	}

	public static void nameObject(int id, int object, String name) {
		debugState.nameObject(id, object, name);
	}

	public static void pushGroup(int id, String name) {
		debugState.pushGroup(id, name);
	}

	public static void popGroup() {
		debugState.popGroup();
	}

	private interface DebugState {
		void nameObject(int id, int object, String name);

		void pushGroup(int id, String name);

		void popGroup();
	}

	private static class KHRDebugState implements DebugState {
		private int stackSize;

		@Override
		public void nameObject(int id, int object, String name) {
			KHRDebug.glObjectLabel(id, object, name);
		}

		@Override
		public void pushGroup(int id, String name) {
			KHRDebug.glPushDebugGroup(KHRDebug.GL_DEBUG_SOURCE_APPLICATION, id, name);
			stackSize += 1;
		}

		@Override
		public void popGroup() {
			if (stackSize != 0) {
				KHRDebug.glPopDebugGroup();
				stackSize -= 1;
			}
		}
	}

	private static class UnsupportedDebugState implements DebugState {
		@Override
		public void nameObject(int id, int object, String name) {
		}

		@Override
		public void pushGroup(int id, String name) {
		}

		@Override
		public void popGroup() {
		}
	}
}
