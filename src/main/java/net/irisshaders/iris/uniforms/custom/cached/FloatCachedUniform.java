package net.irisshaders.iris.uniforms.custom.cached;

import kroppeb.stareval.function.FunctionReturn;
import kroppeb.stareval.function.Type;
import net.irisshaders.iris.gl.uniform.FloatSupplier;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import org.lwjgl.opengl.GL21;

public class FloatCachedUniform extends CachedUniform {

	final private FloatSupplier supplier;
	private float cached;

	public FloatCachedUniform(String name, UniformUpdateFrequency updateFrequency, FloatSupplier supplier) {
		super(name, updateFrequency);
		this.supplier = supplier;
	}

	@Override
	protected boolean doUpdate() {
		float prev = this.cached;
		this.cached = this.supplier.getAsFloat();
		// Visus 0.10.0: compare bits, so 0.0 -> -0.0 counts as a change and a steady NaN does not.
		return Float.floatToRawIntBits(prev) != Float.floatToRawIntBits(cached);
	}

	@Override
	public void push(int location) {
		GL21.glUniform1f(location, this.cached);
	}

	@Override
	public void writeTo(FunctionReturn functionReturn) {
		functionReturn.floatReturn = this.cached;
	}

	/** Visus 0.14.0: the current value, for compiled expressions. */
	public float value() {
		return this.cached;
	}

	@Override
	public Type getType() {
		return Type.Float;
	}
}
