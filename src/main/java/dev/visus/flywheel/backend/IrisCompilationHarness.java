// Adapted from Iris Flywheel Compat (irisflw) 2.0.5, https://github.com/leon-o/iris-flw-compat (branch 1.20.1-2.0,
// commit 6894e01a3). Copyright (c) 2022 Red Face. MIT License: META-INF/visus/irisflw-LICENSE.
// Visus changes are listed in docs/CHANGES-FROM-OCULUS.md.
package dev.visus.flywheel.backend;

import dev.engine_room.flywheel.backend.compile.ContextShader;
import dev.engine_room.flywheel.backend.compile.core.CompilationHarness;
import dev.engine_room.flywheel.backend.compile.core.ProgramLinker;
import dev.engine_room.flywheel.backend.compile.core.ShaderCache;
import dev.engine_room.flywheel.backend.gl.GlObject;
import dev.engine_room.flywheel.backend.gl.shader.GlProgram;
import dev.engine_room.flywheel.backend.glsl.ShaderSources;
import dev.engine_room.flywheel.lib.material.LightShaders;

import java.util.HashMap;
import java.util.Map;

public class IrisCompilationHarness<K> extends CompilationHarness<K> {

    private final ShaderSources sources;
    private final KeyCompiler<K> compiler;
    private final ShaderCache shaderCache;
    private final IrisProgramLinker programLinker;
    private final Map<K, GlProgram> programs = new HashMap<>();

    public IrisCompilationHarness(String marker, ShaderSources sources, KeyCompiler<K> compiler) {
        super(marker, sources, compiler);
        this.sources = sources;
        this.compiler = compiler;
        this.shaderCache = new IrisShaderCache();
        this.programLinker = new IrisProgramLinker();
    }

    public GlProgram get(K key) {
        GlProgram program = this.programs.get(key);
        if (program == null) {
            program = compile(key);
            if (program != null) {
                this.programs.put(key, program);
            }
        }
        return program;
    }

    /** Visus 0.11.0: the program for a key equal to {@code probe} (see IrisPipelineCompiler.KeyProbe), or null. */
    GlProgram getIfCompiled(Object probe) {
        return this.programs.get(probe);
    }

    private GlProgram compile(K key) {
        if(key instanceof IrisPipelineCompiler.PipelineProgramKey pipelineKey) {
            programLinker.contextShader = pipelineKey.contextShader();
            programLinker.lightShader = pipelineKey.light();
        }else{
            programLinker.contextShader = ContextShader.DEFAULT;
            programLinker.lightShader = LightShaders.SMOOTH_WHEN_EMBEDDED;
        }
        return this.compiler.compile(key, this.sources, this.shaderCache, this.programLinker);
    }

    public void delete() {
        super.delete();
        this.shaderCache.delete();
        this.programs.values().forEach(GlObject::delete);
        this.programs.clear();
    }
}
