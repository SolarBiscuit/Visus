package net.irisshaders.iris.pipeline.transform.parameter;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.helpers.Tri;
import net.irisshaders.iris.pipeline.transform.Patch;
import net.irisshaders.iris.shaderpack.texture.TextureStage;

public class SodiumParameters extends Parameters {
	public final ShaderAttributeInputs inputs;
	// Visus (bridge API): only terrain vertex programs get vertex snippets and uniform blocks, so only their keys hold
	// what those add (0.12.0; it was a registration counter in the key of every program).
	private final String bridgeGlsl;
	// Visus 0.12.0: only SodiumTransformer reads this. In every program's key it held the previous pack's value, because
	// IrisRenderingPipeline sets it after the composite and gbuffer programs; the first load after a change missed them all.
	private final boolean separateAo;
	// WARNING: adding new fields requires updating hashCode and equals methods!

	// DO NOT include this field in hashCode or equals, it's mutable!
	// (See use of setAlphaFor in TransformPatcher)
	public AlphaTest alpha;

	public SodiumParameters(Patch patch,
							Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap,
							AlphaTest alpha,
							ShaderAttributeInputs inputs) {
		super(patch, textureMap);
		this.bridgeGlsl = dev.visus.api.impl.bridge.BridgeHooks.glslFingerprint();
		this.separateAo = net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings.INSTANCE.shouldUseSeparateAo();
		this.inputs = inputs;

		this.alpha = alpha;
	}

	/** Visus: for the transform disk cache key. */
	public boolean visus$separateAo() {
		return separateAo;
	}

	/** Visus: for the transform disk cache key. */
	public String visus$bridgeGlsl() {
		return bridgeGlsl;
	}

	@Override
	public AlphaTest getAlphaTest() {
		return alpha;
	}

	@Override
	public TextureStage getTextureStage() {
		return TextureStage.GBUFFERS_AND_SHADOW;
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = super.hashCode();
		result = prime * result + ((inputs == null) ? 0 : inputs.hashCode());
		result = prime * result + ((alpha == null) ? 0 : alpha.hashCode());
		result = prime * result + bridgeGlsl.hashCode();
		result = prime * result + Boolean.hashCode(separateAo);
		return result;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (!super.equals(obj))
			return false;
		if (getClass() != obj.getClass())
			return false;
		SodiumParameters other = (SodiumParameters) obj;
		if (separateAo != other.separateAo || !bridgeGlsl.equals(other.bridgeGlsl))
			return false;
		if (inputs == null) {
			if (other.inputs != null)
				return false;
		} else if (!inputs.equals(other.inputs))
			return false;
		if (alpha == null) {
			return other.alpha == null;
		} else return alpha.equals(other.alpha);
	}
}
