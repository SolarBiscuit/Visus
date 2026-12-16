package net.irisshaders.iris.gl;

public abstract class GlResource {
	// Visus (V-19): live GlResource objects, for the leak line PipelineManager logs after each destroy. Render thread.
	private static int live;

	private final int id;
	private boolean isValid;
	// Visus 0.9.8 (V-41): true only while destroy() runs destroyInternal(), which reads the id through getGlId().
	private boolean destroying;

	protected GlResource(int id) {
		this.id = id;
		isValid = true;
		live++;
	}

	/**
	 * Releases the GL object. Visus: idempotent. A second call used to delete the name again, and GL names are
	 * recycled, so it could delete an object created since. The resource counts as released before
	 * {@link #destroyInternal()} runs, so a failed delete is not retried on top of a recycled name either.
	 */
	public final void destroy() {
		if (!isValid) {
			return;
		}

		isValid = false;
		live--;
		destroying = true;
		try {
			destroyInternal();
		} finally {
			destroying = false;
		}
	}

	/** Visus (V-19): how many GlResource objects have been created and not yet destroyed. */
	public static int liveCount() {
		return live;
	}

	protected abstract void destroyInternal();

	protected void assertValid() {
		if (!isValid) {
			throw new IllegalStateException("Tried to use a destroyed GlResource");
		}
	}

	/**
	 * The GL name. Throws once the resource is destroyed, except inside {@link #destroyInternal()}: every
	 * implementation deletes {@code getGlId()}, and the resource is already marked released at that point (V-41).
	 */
	protected int getGlId() {
		if (!destroying) {
			assertValid();
		}

		return id;
	}
}
