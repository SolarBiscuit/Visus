// Adapted from Iris Flywheel Compat (irisflw) 2.0.5, https://github.com/leon-o/iris-flw-compat (branch 1.20.1-2.0,
// commit 6894e01a3). Copyright (c) 2022 Red Face. MIT License: META-INF/visus/irisflw-LICENSE.
// Visus changes are listed in docs/CHANGES-FROM-OCULUS.md.
package dev.visus.flywheel.backend;

import dev.engine_room.flywheel.backend.InternalVertex;
import dev.engine_room.flywheel.backend.engine.IndexPool;
import dev.engine_room.flywheel.backend.engine.MeshPool;
import dev.engine_room.flywheel.backend.gl.array.GlVertexArray;
import dev.engine_room.flywheel.backend.gl.buffer.GlBuffer;
import dev.visus.flywheel.IrisFlw;

import java.lang.reflect.Field;

public class IrisMeshPool extends MeshPool {
    // Visus (L2): the private MeshPool fields are looked up once. Deep reflection works on Java 17, 21 and 25 because
    // FML loads Flywheel as an automatic (open) module. If a Flywheel update renames a field, the backend reports
    // itself unsupported (IrisFlwBackends) and Flywheel falls back, instead of throwing out of a constructor after the
    // pool's buffers were created.
    private static final Field INDEX_POOL = field("indexPool");
    private static final Field VBO = field("vbo");
    private static final Field VERTEX_VIEW = field("vertexView");

    private final GlBuffer vbo;
    private final IndexPool indexPool;

    public IrisMeshPool() {
        try {
            this.indexPool = (IndexPool) INDEX_POOL.get(this);
            this.vbo = (GlBuffer) VBO.get(this);

            if(IrisFlw.isUsingExtendedVertexFormat())
            {
                VERTEX_VIEW.set(this, IrisInternalVertex.createVertexView());
            }
        } catch (IllegalAccessException | RuntimeException e) {
            throw new IllegalStateException("Visus: Flywheel's MeshPool fields are not accessible", e);
        }
    }

    /** True when the Flywheel build in use has every field this pool needs. */
    public static boolean isSupported() {
        return INDEX_POOL != null && VBO != null && VERTEX_VIEW != null;
    }

    private static Field field(String name) {
        try {
            Field field = MeshPool.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            IrisFlw.LOGGER.error("Visus Flywheel backend disabled: MeshPool.{} is not accessible ({})", name, e.toString());
            return null;
        }
    }

    @Override
    public void bind(GlVertexArray vertexArray) {
        this.indexPool.bind(vertexArray);
        if (IrisFlw.isUsingExtendedVertexFormat()) {
            vertexArray.bindVertexBuffer(0, this.vbo.handle(), 0L, IrisInternalVertex.EXT_STRIDE);
            vertexArray.bindAttributes(0, 0, IrisInternalVertex.EXT_ATTRIBUTES);
        }else{
            vertexArray.bindVertexBuffer(0, this.vbo.handle(), 0L, InternalVertex.STRIDE);
            vertexArray.bindAttributes(0, 0, InternalVertex.ATTRIBUTES);
        }
    }
}
