package net.irisshaders.iris.pipeline.transform.parameter;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.helpers.Tri;
import net.irisshaders.iris.pipeline.transform.Patch;
import net.irisshaders.iris.shaderpack.texture.TextureStage;

public abstract class GeometryInfoParameters extends Parameters {
	public final boolean hasGeometry;
	public final boolean hasTesselation;
	// WARNING: adding new fields requires updating hashCode and equals methods!

	public GeometryInfoParameters(Patch patch,
								  Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap, boolean hasGeometry, boolean hasTesselation) {
		super(patch, textureMap);
		this.hasGeometry = hasGeometry;
		this.hasTesselation = hasTesselation;
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = super.hashCode();
		result = prime * result + (hasGeometry ? 1231 : 1237);
		result = prime * result + (hasTesselation ? 1231 : 1237);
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
		GeometryInfoParameters other = (GeometryInfoParameters) obj;
		// Visus 0.9.7: hasTesselation too. The transform reads it (EntityPatcher renames), so a stage of a program
		// without tessellation could take the cached output of the same text in a program with it, and the reverse.
		return hasGeometry == other.hasGeometry && hasTesselation == other.hasTesselation;
	}
}
