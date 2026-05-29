package com.example.happyjumping.core

/**
 * Pure-Kotlin pose data types. These intentionally have **no Android or
 * MediaPipe dependency** so the counting pipeline can be unit-tested on the JVM.
 * The pose layer maps framework landmarks into these types.
 */

/** A single body landmark in normalized image coordinates (0..1), y grows downward. */
data class LandmarkPoint(val x: Float, val y: Float, val visibility: Float)

/**
 * The subset of landmarks the counter needs: hips and shoulders. Using both
 * gives a stable vertical signal (hip center) and a scale reference (torso
 * length = shoulder-center to hip-center distance).
 *
 * MediaPipe Pose indices: leftShoulder 11, rightShoulder 12, leftHip 23, rightHip 24.
 */
data class PoseFrame(
  val leftShoulder: LandmarkPoint,
  val rightShoulder: LandmarkPoint,
  val leftHip: LandmarkPoint,
  val rightHip: LandmarkPoint,
)
