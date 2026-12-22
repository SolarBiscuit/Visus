package net.irisshaders.iris.parsing;

import dev.visus.math.SafeSmoothing;
import net.irisshaders.iris.uniforms.SystemTimeUniforms;

/**
 * An implementation of basic exponential smoothing that converts a sequence of unsmoothed values into a sequence of
 * smoothed values.
 *
 * @see <a href="https://en.wikipedia.org/wiki/Exponential_smoothing#Basic_(simple)_exponential_smoothing_(Holt_linear)">
 * Wikipedia: Basic (simple) exponential smoothing (Holt linear)</a>
 */
public class SmoothFloat {
	/**
	 * Natural logarithm of 2, ie. {@code ln(2)}
	 */
	private static final double LN_OF_2 = Math.log(2.0);

	/**
	 * An accumulator for smoothed values.
	 */
	private float accumulator;

	/**
	 * Tracks whether an initial value has already been generated, because otherwise there will be nothing to smooth
	 * with.
	 */
	private boolean hasInitialValue;
	private float cachedHalfLifeUp;
	private float cachedDecayUp;
	private float cachedHalfLifeDown;
	private float cachedDecayDown;

	/**
	 * Takes one value from the unsmoothed value sequence, and smooths it into our accumulator
	 */
	public float updateAndGet(float value, float halfLifeUp, float halfLifeDown) {
		return updateAndGet(value, halfLifeUp, halfLifeDown, SystemTimeUniforms.TIMER.getLastFrameTime());
	}

	float updateAndGet(float value, float halfLifeUp, float halfLifeDown, float lastFrameTime) {
		if (halfLifeUp != cachedHalfLifeUp) {
			cachedHalfLifeUp = halfLifeUp;
			if (halfLifeUp <= 0.0f) { // Visus 0.12.0: a negative half-life grew without limit; now no smoothing, like 0
				cachedDecayUp = 0;
			} else {
				cachedDecayUp = computeDecay(halfLifeUp * 0.1F);
			}
		}

		if (halfLifeDown != cachedHalfLifeDown) {
			cachedHalfLifeDown = halfLifeDown;
			if (halfLifeDown <= 0.0f) {
				cachedDecayDown = 0;
			} else {
				cachedDecayDown = computeDecay(halfLifeDown * 0.1F);
			}
		}

		if (!hasInitialValue) {
			// There is no smoothing on the first value.
			// This is not an optimal approach to choosing the initial value:
			// https://en.wikipedia.org/wiki/Exponential_smoothing#Choosing_the_initial_smoothed_value
			//
			// However, it works well enough for now.
			accumulator = value;
			hasInitialValue = true;

			return accumulator;
		}

		// Implements the basic variant of exponential smoothing
		// https://en.wikipedia.org/wiki/Exponential_smoothing#Basic_(simple)_exponential_smoothing_(Holt_linear)

		float decay = value > this.accumulator ? cachedDecayUp : cachedDecayDown;

		// Visus 0.12.0 (V-54): one NaN or Inf sample stayed in the accumulator for the rest of the session.
		if (decay == 0.0f) {
			// No smoothing (half-life 0). Not through SafeSmoothing, where a decay constant of 0 means "never changes".
			if (Float.isFinite(value) || !Float.isFinite(accumulator)) {
				accumulator = value;
			}
			return accumulator;
		}

		// sₜ = αxₜ + (1 - α)sₜ₋₁ with α = 1 - e^(-k𝚫t), bit for bit as before for finite input
		accumulator = SafeSmoothing.step(accumulator, value, decay, lastFrameTime);

		return accumulator;
	}

	private float computeDecay(float halfLife) {
		// Compute the decay constant from the half life
		// https://en.wikipedia.org/wiki/Exponential_decay#Measuring_rates_of_decay
		// https://en.wikipedia.org/wiki/Exponential_smoothing#Time_constant
		// k = 1 / τ
		return (float) (1.0f / (halfLife / LN_OF_2));
	}
}
