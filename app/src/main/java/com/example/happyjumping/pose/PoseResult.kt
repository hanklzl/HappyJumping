package com.example.happyjumping.pose

import com.example.happyjumping.core.LandmarkPoint
import com.example.happyjumping.core.PoseFrame

/**
 * One pose-detection result. [landmarks] are all detected body landmarks in
 * normalized image coordinates (0..1); empty when no person is detected.
 */
data class PoseResult(
  val landmarks: List<LandmarkPoint>,
  val timestampMs: Long,
) {
  /** The hip/shoulder subset the counter needs, or null if unavailable. */
  val poseFrame: PoseFrame?
    get() {
      if (landmarks.size <= RIGHT_HIP) return null
      return PoseFrame(
        leftShoulder = landmarks[LEFT_SHOULDER],
        rightShoulder = landmarks[RIGHT_SHOULDER],
        leftHip = landmarks[LEFT_HIP],
        rightHip = landmarks[RIGHT_HIP],
      )
    }

  companion object {
    // MediaPipe Pose landmark indices.
    const val LEFT_SHOULDER = 11
    const val RIGHT_SHOULDER = 12
    const val LEFT_HIP = 23
    const val RIGHT_HIP = 24

    val EMPTY = PoseResult(emptyList(), 0L)
  }
}
