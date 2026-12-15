package net.irisshaders.iris.gl.program;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.ProgramManager;
import net.irisshaders.iris.gl.GlResource;
import net.irisshaders.iris.gl.IrisRenderSystem;
import org.lwjgl.opengl.GL43C;

public final class Program extends GlResource {
	private final ProgramUniforms uniforms;
	private final ProgramSamplers samplers;
	private final ProgramImages images;
	private final boolean writesMemory;

	Program(int program, ProgramUniforms uniforms, ProgramSamplers samplers, ProgramImages images) {
		super(program);

		this.uniforms = uniforms;
		this.samplers = samplers;
		this.images = images;
		this.writesMemory = mayWriteMemory(program, images);
	}

	// Visus 0.10.0: whether this program can write anything a later pass reads through a memory barrier: bound images,
	// storage blocks or atomic counters. Asked once, at link. Unknown counts as yes.
	private static boolean mayWriteMemory(int program, ProgramImages images) {
		if (images.getActiveImages() > 0) {
			return true;
		}

		try {
			org.lwjgl.opengl.GLCapabilities caps = org.lwjgl.opengl.GL.getCapabilities();
			if (caps.OpenGL43 || caps.GL_ARB_program_interface_query) {
				if (GL43C.glGetProgramInterfacei(program, GL43C.GL_SHADER_STORAGE_BLOCK, GL43C.GL_ACTIVE_RESOURCES) > 0) {
					return true;
				}
			}
			if (caps.OpenGL42 || caps.GL_ARB_shader_atomic_counters) {
				return GL43C.glGetProgrami(program, org.lwjgl.opengl.GL42C.GL_ACTIVE_ATOMIC_COUNTER_BUFFERS) > 0;
			}
			return false;
		} catch (RuntimeException e) {
			return true;
		}
	}

	public static void unbind() {
		ProgramUniforms.clearActiveUniforms();
		ProgramSamplers.clearActiveSamplers();
		ProgramManager.glUseProgram(0);
	}

	public void use() {
		// Visus 0.10.0: the barrier only when something may have written since the last one (it was issued on every
		// pass). Pass batches mark writes pending on entry and exit; see IrisRenderSystem.passBarrierIfPending.
		IrisRenderSystem.passBarrierIfPending();
		ProgramManager.glUseProgram(getGlId());

		uniforms.update();
		samplers.update();
		images.update();

		if (writesMemory) {
			IrisRenderSystem.markMemoryWritesPending();
		}
	}

	public void destroyInternal() {
		GlStateManager.glDeleteProgram(getGlId());
	}

	/**
	 * @return the OpenGL ID of this program.
	 * @deprecated this should be encapsulated eventually
	 */
	@Deprecated
	public int getProgramId() {
		return getGlId();
	}

	public int getActiveImages() {
		return images.getActiveImages();
	}
}
