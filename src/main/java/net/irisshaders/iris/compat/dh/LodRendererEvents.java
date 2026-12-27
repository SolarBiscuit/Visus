package net.irisshaders.iris.compat.dh;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiFogDrawMode;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.api.interfaces.override.IDhApiOverrideable;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiFramebuffer;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiGenericObjectShaderProgram;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShadowCullingFrustum;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiAfterDhInitEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeApplyShaderRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeBufferRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeDeferredRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeGenericObjectRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeGenericRenderSetupEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderCleanupEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderPassEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderSetupEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeTextureClearEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiColorDepthTextureCreatedEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3f;
import com.seibel.distanthorizons.coreapi.DependencyInjection.OverrideInjector;
import dev.visus.render.FrameProbe;
import dev.visus.render.FrameProbeHooks;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL43C;

public class LodRendererEvents {
	private static boolean eventHandlersBound = false;

	private static boolean atTranslucent = false;
	private static boolean cullDisabled = false;
	private static int textureWidth;
	private static int textureHeight;

	/**
	 * Visus 0.15.7 (PM-25): looked up once per DH pass, not for each LOD section. Null outside a pass, so no pipeline is
	 * kept after a reload.
	 */
	private static DHCompatInternal pass;
	/** The program whose blend state is set in this pass. */
	private static IrisLodRenderProgram passProgram;
	private static boolean probed;
	private static final Matrix4f PROJECTION = new Matrix4f();


	// constructor //

	public static void setupEventHandlers() {
		if (!eventHandlersBound) {
			eventHandlersBound = true;
			Iris.logger.info("Queuing DH event binding...");

			DhApiAfterDhInitEvent beforeCleanupEvent = new DhApiAfterDhInitEvent() {
				@Override
				public void afterDistantHorizonsInit(DhApiEventParam<Void> event) {
					Iris.logger.info("DH Ready, binding Iris event handlers...");

					Iris.loadShaderpackWhenPossible();

					setupSetDeferredBeforeRenderingEvent();
					setupReconnectDepthTextureEvent();
					setupGenericEvent();
					setupCreateDepthTextureEvent();
					setupTransparentRendererEventCancling();
					setupBeforeBufferClearEvent();
					setupBeforeRenderCleanupEvent();
					beforeBufferRenderEvent();
					setupBeforeRenderFrameBufferBinding();
					setupBeforeRenderPassEvent();
					setupBeforeApplyShaderEvent();
					DHCompatInternal.dhEnabled = DhApi.Delayed.configs.graphics().renderingEnabled().getValue();
					Iris.logger.info("DH Iris events bound.");
				}
			};
			DhApi.events.bind(DhApiAfterDhInitEvent.class, beforeCleanupEvent);
		}
	}


	// setup event handlers //


	private static void setupSetDeferredBeforeRenderingEvent() {
		DhApiBeforeRenderEvent beforeRenderEvent = new DhApiBeforeRenderEvent() {
			// this event is called before DH starts any rendering prep
			// canceling it will prevent DH from rendering for that frame
			@Override
			public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {

				DhApi.Delayed.renderProxy.setDeferTransparentRendering(Iris.isPackInUseQuick() && getInstance().shouldOverride);
				// Visus 0.15.7: without a pack this forced fog on until the first pass gave the setting back, twice a frame.
				DhPassRules.override(DhApi.Delayed.configs.graphics().fog().drawMode(), getInstance().shouldOverride ? EDhApiFogDrawMode.FOG_DISABLED : null);
			}
		};

		DhApi.events.bind(DhApiBeforeRenderEvent.class, beforeRenderEvent);
	}

	private static void setupReconnectDepthTextureEvent() {
		DhApiBeforeTextureClearEvent beforeRenderEvent = new DhApiBeforeTextureClearEvent() {
			@Override
			public void beforeClear(DhApiCancelableEventParam<DhApiRenderParam> event) {
				var getResult = DhApi.Delayed.renderProxy.getDhDepthTextureId();
				if (getResult.success) {
					int depthTextureId = getResult.payload;
					getInstance().reconnectDHTextures(depthTextureId);
				}
			}
		};

		DhApi.events.bind(DhApiBeforeTextureClearEvent.class, beforeRenderEvent);
	}

	private static void setupGenericEvent() {
		DhApiBeforeGenericRenderSetupEvent beforeRenderEvent = new DhApiBeforeGenericRenderSetupEvent() {
			@Override
			public void beforeSetup(DhApiEventParam<DhApiRenderParam> dhApiEventParam) {
				// V-90: in the shadow pass this was the main picture's framebuffer.
				if (!ShadowRenderingState.areShadowsCurrentlyBeingRendered() && getInstance().getGenericFB() != null) {
					getInstance().getGenericFB().bind();
				}
			}
		};

		DhApiBeforeGenericObjectRenderEvent beforeDrawEvent = new DhApiBeforeGenericObjectRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<EventParam> dhApiCancelableEventParam) {
				if (!DhPassRules.drawsGeneric(ShadowRenderingState.areShadowsCurrentlyBeingRendered(),
					dhApiCancelableEventParam.value.resourceLocationPath.equalsIgnoreCase("Clouds"), getInstance().avoidRenderingClouds())) {
					dhApiCancelableEventParam.cancelEvent();
				}
			}
		};

		DhApi.events.bind(DhApiBeforeGenericRenderSetupEvent.class, beforeRenderEvent);
		DhApi.events.bind(DhApiBeforeGenericObjectRenderEvent.class, beforeDrawEvent);
	}

	private static DHCompatInternal getInstance() {
		return (DHCompatInternal) Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::getDHCompat).map(DHCompat::getInstance).orElse(DHCompatInternal.SHADERLESS);
	}

	private static void setupCreateDepthTextureEvent() {
		DhApiColorDepthTextureCreatedEvent beforeRenderEvent = new DhApiColorDepthTextureCreatedEvent() {
			@Override
			public void onResize(DhApiEventParam<EventParam> input) {
				textureWidth = input.value.newWidth;
				textureHeight = input.value.newHeight;
				getInstance().visus$onTexturesRecreated();
			}
		};

		DhApi.events.bind(DhApiColorDepthTextureCreatedEvent.class, beforeRenderEvent);
	}

	private static void setupTransparentRendererEventCancling() {
		DhApiBeforeRenderEvent beforeRenderEvent = new DhApiBeforeRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
				if (ShadowRenderingState.areShadowsCurrentlyBeingRendered() && (!getInstance().shouldOverrideShadow)) {
					event.cancelEvent();
				}
			}
		};
		DhApiBeforeDeferredRenderEvent beforeRenderEvent2 = new DhApiBeforeDeferredRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
				if (ShadowRenderingState.areShadowsCurrentlyBeingRendered() && (!getInstance().shouldOverrideShadow)) {
					event.cancelEvent();
				}
			}
		};

		DhApi.events.bind(DhApiBeforeRenderEvent.class, beforeRenderEvent);
		DhApi.events.bind(DhApiBeforeDeferredRenderEvent.class, beforeRenderEvent2);
	}

	private static void setupBeforeRenderCleanupEvent() {
		DhApiBeforeRenderCleanupEvent beforeCleanupEvent = new DhApiBeforeRenderCleanupEvent() {
			@Override
			public void beforeCleanup(DhApiEventParam<DhApiRenderParam> event) {
				forgetPass();
				if (probed) {
					probed = false;
					FrameProbeHooks.finish();
				}
				// Visus 0.12.0 (V-60): the translucent pass turned culling off and nothing turned it on again.
				if (cullDisabled) {
					cullDisabled = false;
					RenderSystem.enableCull();
				}
				if (getInstance().shouldOverride) {
					if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
						if (getInstance().getShadowShader() != null) getInstance().getShadowShader().unbind();
					} else {
						getInstance().getSolidShader().unbind();
					}
				}
			}
		};

		DhApi.events.bind(DhApiBeforeRenderCleanupEvent.class, beforeCleanupEvent);
	}

	private static void setupBeforeBufferClearEvent() {
		DhApiBeforeTextureClearEvent beforeCleanupEvent = new DhApiBeforeTextureClearEvent() {
			@Override
			public void beforeClear(DhApiCancelableEventParam<DhApiRenderParam> event) {
				if (event.value.renderPass == EDhApiRenderPass.OPAQUE) {
					if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
						event.cancelEvent();
					} else if (getInstance().shouldOverride) {
						GL43C.glClear(GL43C.GL_DEPTH_BUFFER_BIT);
						event.cancelEvent();
					}
				}
			}
		};

		DhApi.events.bind(DhApiBeforeTextureClearEvent.class, beforeCleanupEvent);
	}

	private static void beforeBufferRenderEvent() {
		DhApiBeforeBufferRenderEvent beforeCleanupEvent = new DhApiBeforeBufferRenderEvent() {
			@Override
			public void beforeRender(DhApiEventParam<EventParam> input) {
				DHCompatInternal instance = pass != null && FrameProbe.Feature.DH_PASS.on ? pass : getInstance();
				if (instance.shouldOverride) {
					DhApiVec3f modelPos = input.value.modelPos;
					if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
						if (!instance.shouldOverrideShadow) return;
						bindForSection(instance.getShadowShader(), modelPos);
					} else {
						bindForSection(atTranslucent ? instance.getTranslucentShader() : instance.getSolidShader(), modelPos);
					}
				}
			}
		};

		DhApi.events.bind(DhApiBeforeBufferRenderEvent.class, beforeCleanupEvent);
	}

	/**
	 * DH binds its own program right before each section, so the pack's program must be bound again. DH does not touch the
	 * blend state between two sections, so that is set for the first one of a pass only.
	 */
	private static void bindForSection(IrisLodRenderProgram program, DhApiVec3f modelPos) {
		if (program == passProgram && FrameProbe.Feature.DH_PASS.on) {
			program.bindProgramOnly();
		} else {
			program.bind();
			passProgram = program;
		}
		program.setModelPos(modelPos);
	}

	static void forgetPass() {
		pass = null;
		passProgram = null;
	}

	private static void setupBeforeRenderFrameBufferBinding() {
		DhApiBeforeRenderSetupEvent beforeRenderPassEvent = new DhApiBeforeRenderSetupEvent() {
			@Override
			public void beforeSetup(DhApiEventParam<DhApiRenderParam> event) {
				DHCompatInternal instance = getInstance();

				OverrideInjector.INSTANCE.unbind(IDhApiShadowCullingFrustum.class, (IDhApiOverrideable) ShadowRenderer.FRUSTUM);
				OverrideInjector.INSTANCE.unbind(IDhApiFramebuffer.class, instance.getShadowFBWrapper());
				OverrideInjector.INSTANCE.unbind(IDhApiFramebuffer.class, instance.getSolidFBWrapper());
				OverrideInjector.INSTANCE.unbind(IDhApiGenericObjectShaderProgram.class, instance.getGenericShader());

				if (instance.shouldOverride) {
					if (instance.getGenericShader() != null) {
						OverrideInjector.INSTANCE.bind(IDhApiGenericObjectShaderProgram.class, instance.getGenericShader());
					}

					if (ShadowRenderingState.areShadowsCurrentlyBeingRendered() && instance.shouldOverrideShadow) {
						OverrideInjector.INSTANCE.bind(IDhApiFramebuffer.class, instance.getShadowFBWrapper());
						OverrideInjector.INSTANCE.bind(IDhApiShadowCullingFrustum.class, (IDhApiOverrideable) ShadowRenderer.FRUSTUM);
					} else {
						OverrideInjector.INSTANCE.bind(IDhApiFramebuffer.class, instance.getSolidFBWrapper());
					}
				}
			}
		};
		DhApi.events.bind(DhApiBeforeRenderSetupEvent.class, beforeRenderPassEvent);

	}

	private static void setupBeforeRenderPassEvent() {
		DhApiBeforeRenderPassEvent beforeCleanupEvent = new DhApiBeforeRenderPassEvent() {
			@Override
			public void beforeRender(DhApiEventParam<DhApiRenderParam> event) {
				DHCompatInternal instance = getInstance();
				pass = instance;
				passProgram = null;
				if (FrameProbe.ENABLED && !probed && !ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
					probed = FrameProbeHooks.begin(event.value.renderPass == EDhApiRenderPass.TRANSPARENT ? FrameProbe.Part.LOD_WATER : FrameProbe.Part.LOD);
				}

				// config overrides
				if (instance.shouldOverride) {
					DhPassRules.override(DhApi.Delayed.configs.graphics().ambientOcclusion().enabled(), false);
					DhPassRules.override(DhApi.Delayed.configs.graphics().fog().drawMode(), EDhApiFogDrawMode.FOG_DISABLED);

					if (event.value.renderPass == EDhApiRenderPass.OPAQUE_AND_TRANSPARENT) {
						Iris.logger.error("Unexpected; somehow the Opaque + Translucent pass ran with shaders on.");
					}
				} else {
					DhPassRules.override(DhApi.Delayed.configs.graphics().ambientOcclusion().enabled(), null);
					DhPassRules.override(DhApi.Delayed.configs.graphics().fog().drawMode(), null);
				}


				// cleanup
				if (event.value.renderPass == EDhApiRenderPass.OPAQUE) {
					if (instance.shouldOverride) {
						if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
							if (instance.getShadowShader() != null) instance.getShadowShader().bind();
						} else {
							instance.getSolidShader().bind();
						}
						atTranslucent = false;
					}
				}


				// opaque
				if (event.value.renderPass == EDhApiRenderPass.OPAQUE) {
					float partialTicks = event.value.partialTicks;

					if (instance.shouldOverride) {
						if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
							if (instance.getShadowShader() != null) instance.getShadowShader().fillUniformData(
								ShadowRenderer.PROJECTION, ShadowRenderer.MODELVIEW,
								-1000, //MC.getWrappedClientLevel().getMinHeight(),
								partialTicks);
						} else {
							Matrix4fc projection = CapturedRenderingState.INSTANCE.getGbufferProjection();
							//float nearClip = DhApi.Delayed.renderProxy.getNearClipPlaneDistanceInBlocks(partialTicks);
							//float farClip = (float) ((double) (DHCompatInternal.getDhBlockRenderDistance() + 512) * Math.sqrt(2.0));

							//Iris.logger.info("event near clip: "+event.value.nearClipPlane+" event far clip: "+event.value.farClipPlane+
							//	" \niris near clip: "+nearClip+" iris far clip: "+farClip);

							instance.getSolidShader().fillUniformData(
								PROJECTION.setPerspective(projection.perspectiveFov(), projection.m11() / projection.m00(), event.value.nearClipPlane, event.value.farClipPlane),
								CapturedRenderingState.INSTANCE.getGbufferModelView(),
								-1000, //MC.getWrappedClientLevel().getMinHeight(),
								partialTicks);
						}
					}
				}


				// transparent
				if (event.value.renderPass == EDhApiRenderPass.TRANSPARENT) {
					float partialTicks = event.value.partialTicks;

					if (instance.shouldOverrideShadow && ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
						instance.getShadowShader().bind();
						instance.getShadowFB().bind();
						atTranslucent = true;

						return;
					}

					if (instance.shouldOverride && instance.getTranslucentFB() != null) {
						instance.copyTranslucents(textureWidth, textureHeight);
						instance.getTranslucentShader().bind();
						Matrix4fc projection = CapturedRenderingState.INSTANCE.getGbufferProjection();
						//float nearClip = DhApi.Delayed.renderProxy.getNearClipPlaneDistanceInBlocks(partialTicks);
						//float farClip = (float) ((double) (DHCompatInternal.getDhBlockRenderDistance() + 512) * Math.sqrt(2.0));
						RenderSystem.disableCull(); // V-60: raw GL left Minecraft's cached state wrong
						cullDisabled = true;
						//Iris.logger.info("event near clip: "+event.value.nearClipPlane+" event far clip: "+event.value.farClipPlane+
						//	" \niris near clip: "+nearClip+" iris far clip: "+farClip);

						instance.getTranslucentShader().fillUniformData(
							PROJECTION.setPerspective(projection.perspectiveFov(), projection.m11() / projection.m00(), event.value.nearClipPlane, event.value.farClipPlane),
							CapturedRenderingState.INSTANCE.getGbufferModelView(),
							-1000, //MC.getWrappedClientLevel().getMinHeight(),
							partialTicks);

						instance.getTranslucentFB().bind();
					}

					atTranslucent = true;
				}

			}
		};

		DhApi.events.bind(DhApiBeforeRenderPassEvent.class, beforeCleanupEvent);
	}

	private static void setupBeforeApplyShaderEvent() {
		DhApiBeforeApplyShaderRenderEvent beforeApplyShaderEvent = new DhApiBeforeApplyShaderRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
				if (Iris.isPackInUseQuick()) {
					DHCompatInternal instance = getInstance();

					OverrideInjector.INSTANCE.unbind(IDhApiShadowCullingFrustum.class, (IDhApiOverrideable) ShadowRenderer.FRUSTUM);
					OverrideInjector.INSTANCE.unbind(IDhApiFramebuffer.class, instance.getShadowFBWrapper());
					OverrideInjector.INSTANCE.unbind(IDhApiFramebuffer.class, instance.getSolidFBWrapper());

					event.cancelEvent();
				}
			}
		};

		DhApi.events.bind(DhApiBeforeApplyShaderRenderEvent.class, beforeApplyShaderEvent);
	}


}
