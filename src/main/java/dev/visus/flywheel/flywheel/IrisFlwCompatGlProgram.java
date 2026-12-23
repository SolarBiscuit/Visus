// Adapted from Iris Flywheel Compat (irisflw) 2.0.5, https://github.com/leon-o/iris-flw-compat (branch 1.20.1-2.0,
// commit 6894e01a3). Copyright (c) 2022 Red Face. MIT License: META-INF/visus/irisflw-LICENSE.
// Visus changes are listed in docs/CHANGES-FROM-OCULUS.md.
package dev.visus.flywheel.flywheel;

import com.mojang.blaze3d.shaders.Uniform;
import dev.engine_room.flywheel.backend.gl.shader.ShaderType;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL20;
import dev.visus.flywheel.iris.GlUniformMcMatrix3f;
import dev.visus.flywheel.iris.GlUniformMcMatrix4f;

public class IrisFlwCompatGlProgram extends IrisFlwCompatGlProgramBase {
    public ShaderInstance shader;
    protected GlUniformMcMatrix4f uniformIrisProjMat;
    protected GlUniformMcMatrix4f iris_uniformModelViewMat;
    //protected GlUniformMcMatrix4f uniformModelViewMat;
    protected GlUniformMcMatrix3f uniformNormalMatrix;
    protected GlUniformMcMatrix4f uniformModelViewProjMat;
    private final GlUniformMcMatrix4f uniformInvMvp;
    private static final InverseMvp MAIN_INVERSE = new InverseMvp(), SHADOW_INVERSE = new InverseMvp();
    private final Matrix4f scratchNormal4 = new Matrix4f();
    private final Matrix3f scratchNormal3 = new Matrix3f();

    public IrisFlwCompatGlProgram(ShaderInstance shader, ShaderType type, String name) {
        super(shader.getId());
        this.shader = shader;
        int progId = shader.getId();

        //ModelViewMat may be removed if the shader doesn't use it.
        //If the MODEL_VIEW_MATRIX is null, the game will crash when we call ExtendedShader::apply().
        if (shader.MODEL_VIEW_MATRIX == null) {
            shader.MODEL_VIEW_MATRIX = new Uniform("ModelViewMat", 10, 16, shader);
            shader.MODEL_VIEW_MATRIX.set(new Matrix4f());
        }

        uniformIrisProjMat = new GlUniformMcMatrix4f(GL20.glGetUniformLocation(progId, "iris_ProjMat"));
        iris_uniformModelViewMat = new GlUniformMcMatrix4f(GL20.glGetUniformLocation(progId, "iris_ModelViewMat"));
        uniformNormalMatrix = new GlUniformMcMatrix3f(GL20.glGetUniformLocation(progId, "iris_NormalMat"));
        int invMvp = GL20.glGetUniformLocation(progId, "visus_InvMVP");
        uniformInvMvp = invMvp == -1 ? null : new GlUniformMcMatrix4f(invMvp);
        uniformModelViewProjMat = new GlUniformMcMatrix4f(GL20.glGetUniformLocation(progId, "flw_ModelViewProjMat"));
    }

    public void bind() {
        shader.apply();
        if (RenderLayerEventStateManager.isRenderingShadow()) {
            setMatrices(ShadowRenderer.PROJECTION, ShadowRenderer.MODELVIEW, SHADOW_INVERSE);
        } else {
            setMatrices((Matrix4f) CapturedRenderingState.INSTANCE.getGbufferProjection(),
                (Matrix4f) CapturedRenderingState.INSTANCE.getGbufferModelView(), MAIN_INVERSE);
        }
    }

    private void setMatrices(Matrix4f projection, Matrix4f modelView, InverseMvp inverse) {
        setProjectionMatrix(projection);
        setModelViewMatrix(modelView);
        if (uniformInvMvp != null) {
            uniformInvMvp.set(inverse.of(projection, modelView)); // Visus V-38
        }
    }

    public void clear() {
        shader.clear();
    }

    public int getProgramHandle() {
        return shader.getId();
    }

    public void setProjectionMatrix(Matrix4f projectionMatrix) {
        uniformIrisProjMat.set(projectionMatrix);
    }

    public void setModelViewMatrix(Matrix4f modelView) {
        iris_uniformModelViewMat.set(modelView);

        if (this.uniformNormalMatrix != null) {
            // Visus (M7): scratch matrices instead of two allocations per bind (render thread only; set() uploads
            // immediately and keeps no reference).
            Matrix4f normalMatrix = scratchNormal4.set(modelView);
            normalMatrix.invert();
            normalMatrix.transpose();
            this.uniformNormalMatrix.set(scratchNormal3.set(normalMatrix));
        }
    }
}
