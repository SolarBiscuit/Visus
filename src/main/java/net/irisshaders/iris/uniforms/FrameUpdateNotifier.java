package net.irisshaders.iris.uniforms;

import java.util.ArrayList;
import java.util.List;

public class FrameUpdateNotifier {
	private final List<Runnable> listeners;
	private final dev.visus.uniforms.FrameState frameState = new dev.visus.uniforms.FrameState();

	public FrameUpdateNotifier() {
		listeners = new ArrayList<>();
	}

	public void addListener(Runnable onNewFrame) {
		listeners.add(onNewFrame);
	}

	/** Visus 0.14.0: what the programs updated by this notifier share. */
	public dev.visus.uniforms.FrameState visus$frameState() {
		return frameState;
	}

	public void onNewFrame() {
		listeners.forEach(Runnable::run);
	}
}
