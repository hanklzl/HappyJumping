package com.example.happyjumping.core

import kotlin.math.abs

/** Extracts the normalized vertical body signal used by [JumpCounter]. Pure. */
object PoseSignal {
  private const val MIN_TORSO_LENGTH = 1e-3f

  /**
   * @return hip-center vertical position normalized by torso length, or null if
   *   the relevant landmarks are not confidently visible or the torso length is
   *   degenerate. Smaller value == body higher (y grows downward).
   */
  fun extract(frame: PoseFrame, minVisibility: Float = 0.5f): Float? {
    val points = listOf(frame.leftShoulder, frame.rightShoulder, frame.leftHip, frame.rightHip)
    if (points.any { it.visibility < minVisibility }) return null

    val shoulderCenterY = (frame.leftShoulder.y + frame.rightShoulder.y) / 2f
    val hipCenterY = (frame.leftHip.y + frame.rightHip.y) / 2f

    val torsoLength = abs(hipCenterY - shoulderCenterY)
    if (torsoLength < MIN_TORSO_LENGTH) return null

    return hipCenterY / torsoLength
  }
}
