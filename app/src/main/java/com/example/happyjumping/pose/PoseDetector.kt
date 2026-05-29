package com.example.happyjumping.pose

import androidx.camera.core.ImageProxy
import kotlinx.coroutines.flow.Flow

/**
 * Abstraction over an on-device pose detector. Kept as an interface so the
 * jump-session logic can be driven by a fake detector in tests without any
 * camera or MediaPipe dependency.
 */
interface PoseDetector {
  /** Stream of detection results, one per analyzed camera frame. */
  val results: Flow<PoseResult>

  /** Feed a CameraX frame for analysis. Implementations must close the proxy. */
  fun analyze(imageProxy: ImageProxy)

  /** Release native resources. */
  fun close()
}
