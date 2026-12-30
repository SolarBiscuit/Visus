package net.irisshaders.iris.gl.shader;

public class ShaderCompileException extends RuntimeException {
	private final String filename;
	private final String error;

	public ShaderCompileException(String filename, String error) {
		super(filename + ": " + error);

		this.filename = filename;
		this.error = error;
	}

	public ShaderCompileException(String filename, Exception error) {
		super(error);

		this.filename = filename;
		this.error = error.getMessage();
	}

	@Override
	public String getMessage() {
		return filename + ": " + super.getMessage();
	}

	private String visus$text;
	private boolean visus$sentToDriver;

	/**
	 * Visus 0.17.0: the text the error is about, for {@link dev.visus.debug.PackErrors}.
	 *
	 * @param sentToDriver true for the rewritten program, false for the pack's preprocessed one
	 */
	public ShaderCompileException visus$about(String text, boolean sentToDriver) {
		visus$text = text;
		visus$sentToDriver = sentToDriver;
		return this;
	}

	public String visus$text() {
		return visus$text;
	}

	public boolean visus$sentToDriver() {
		return visus$sentToDriver;
	}

	public String getError() {
		return error;
	}

	public String getFilename() {
		return filename;
	}
}
