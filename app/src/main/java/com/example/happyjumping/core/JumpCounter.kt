package com.example.happyjumping.core

import kotlin.math.max
import kotlin.math.min

/** Tuning parameters for [JumpCounter]. Defaults target ~1-4 Hz jumping. */
data class JumpCounterConfig(
  /** EMA smoothing factor for the raw signal (higher = less smoothing). */
  val emaAlpha: Float = 0.4f,
  /** Minimum peak-to-peak amplitude (torso-length units) before counting arms. */
  val minAmplitude: Float = 0.04f,
  /** Upper-threshold position within the band (fraction above the min). */
  val upFraction: Float = 0.35f,
  /** Lower-threshold position within the band (fraction below the max). */
  val downFraction: Float = 0.35f,
  /** Per-frame relaxation of the adaptive min/max band toward the smoothed value. */
  val bandDecay: Float = 0.02f,
  /** Minimum time between counted jumps (kills high-frequency noise). */
  val refractoryMs: Long = 180L,
  /** Consecutive missing frames before the body is considered out of frame. */
  val missFramesForOutOfFrame: Int = 8,
)

enum class JumpPhase { LOW, HIGH }

data class CounterState(
  val count: Int = 0,
  val phase: JumpPhase = JumpPhase.LOW,
  val inFrame: Boolean = true,
  val armed: Boolean = false,
)

/**
 * Counts jump-rope reps from a stream of normalized vertical signals using an
 * EMA + adaptive-band hysteresis state machine with a refractory period. Pure.
 *
 * Body "up" == smaller signal (image y grows downward). A rep is counted on the
 * LOW -> HIGH transition (the upward part of a jump), once per cycle.
 */
class JumpCounter(private val config: JumpCounterConfig = JumpCounterConfig()) {
  var state: CounterState = CounterState()
    private set

  private var initialized = false
  private var smoothed = 0f
  private var recentMin = 0f
  private var recentMax = 0f
  private var lastCountMs = NEVER
  private var missCount = 0

  private companion object {
    const val NEVER = Long.MIN_VALUE
  }

  /** @return true if a jump was counted on this frame. signal=null == body not detected. */
  fun process(signal: Float?, timestampMs: Long): Boolean {
    if (signal == null) {
      missCount++
      if (missCount >= config.missFramesForOutOfFrame) {
        state = state.copy(inFrame = false)
      }
      return false
    }
    missCount = 0

    if (!initialized) {
      smoothed = signal
      recentMin = signal
      recentMax = signal
      initialized = true
      state = state.copy(inFrame = true)
      return false
    }

    smoothed = config.emaAlpha * signal + (1f - config.emaAlpha) * smoothed

    // Adaptive band: relax slowly toward the smoothed value, but expand
    // instantly to capture any new extreme.
    recentMin = min(smoothed, recentMin + config.bandDecay * (smoothed - recentMin))
    recentMax = max(smoothed, recentMax + config.bandDecay * (smoothed - recentMax))

    val amplitude = recentMax - recentMin
    val armed = amplitude >= config.minAmplitude

    if (!armed) {
      state = state.copy(inFrame = true, armed = false)
      return false
    }

    val highThreshold = recentMin + config.upFraction * amplitude
    val lowThreshold = recentMax - config.downFraction * amplitude

    var counted = false
    var phase = state.phase
    when (phase) {
      JumpPhase.LOW ->
        if (smoothed <= highThreshold) {
          phase = JumpPhase.HIGH
          val eligible = lastCountMs == NEVER || timestampMs - lastCountMs >= config.refractoryMs
          if (eligible) {
            lastCountMs = timestampMs
            counted = true
          }
        }
      JumpPhase.HIGH ->
        if (smoothed >= lowThreshold) {
          phase = JumpPhase.LOW
        }
    }

    state = CounterState(
      count = state.count + if (counted) 1 else 0,
      phase = phase,
      inFrame = true,
      armed = true,
    )
    return counted
  }

  fun reset() {
    state = CounterState()
    initialized = false
    smoothed = 0f
    recentMin = 0f
    recentMax = 0f
    lastCountMs = NEVER
    missCount = 0
  }
}
