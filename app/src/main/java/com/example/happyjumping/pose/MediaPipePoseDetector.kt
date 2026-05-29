package com.example.happyjumping.pose

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.example.happyjumping.core.LandmarkPoint
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * [PoseDetector] backed by MediaPipe Pose Landmarker (Tasks API), running fully
 * on-device in LIVE_STREAM mode. Tries the GPU delegate and falls back to CPU.
 */
/**
 * @param preferGpu try the GPU delegate first. Default false: the CPU delegate
 *   runs the Lite model in real time and works reliably across devices and
 *   emulators, whereas the GPU (GL) delegate fails inference on some GL stacks
 *   (e.g. emulators), and that failure only surfaces per-frame, not at creation.
 */
class MediaPipePoseDetector(
  context: Context,
  modelAsset: String = "pose_landmarker_lite.task",
  preferGpu: Boolean = false,
) : PoseDetector {

  private val _results = MutableSharedFlow<PoseResult>(extraBufferCapacity = 1)
  override val results: SharedFlow<PoseResult> = _results

  private val landmarker: PoseLandmarker = createLandmarker(context, modelAsset, preferGpu)

  private fun createLandmarker(
    context: Context,
    modelAsset: String,
    preferGpu: Boolean,
  ): PoseLandmarker {
    fun build(delegate: Delegate): PoseLandmarker {
      val base = BaseOptions.builder()
        .setModelAssetPath(modelAsset)
        .setDelegate(delegate)
        .build()
      val options = PoseLandmarker.PoseLandmarkerOptions.builder()
        .setBaseOptions(base)
        .setRunningMode(RunningMode.LIVE_STREAM)
        .setNumPoses(1)
        .setMinPoseDetectionConfidence(0.5f)
        .setMinPosePresenceConfidence(0.5f)
        .setMinTrackingConfidence(0.5f)
        .setResultListener { result, _ -> onResult(result) }
        .setErrorListener { e -> Log.e(TAG, "Pose detection error", e) }
        .build()
      return PoseLandmarker.createFromOptions(context, options)
    }
    if (!preferGpu) return build(Delegate.CPU)
    return try {
      build(Delegate.GPU)
    } catch (e: RuntimeException) {
      Log.w(TAG, "GPU delegate unavailable, falling back to CPU", e)
      build(Delegate.CPU)
    }
  }

  override fun analyze(imageProxy: ImageProxy) {
    try {
      val bitmap = imageProxy.toBitmap()
      val rotation = imageProxy.imageInfo.rotationDegrees
      val mpImage = BitmapImageBuilder(bitmap).build()
      val processing = ImageProcessingOptions.builder()
        .setRotationDegrees(rotation)
        .build()
      landmarker.detectAsync(mpImage, processing, SystemClock.uptimeMillis())
    } catch (e: RuntimeException) {
      Log.e(TAG, "Failed to analyze frame", e)
    } finally {
      imageProxy.close()
    }
  }

  private fun onResult(result: PoseLandmarkerResult) {
    val people = result.landmarks()
    val points = if (people.isEmpty()) {
      emptyList()
    } else {
      people[0].map { lm ->
        LandmarkPoint(
          x = lm.x(),
          y = lm.y(),
          visibility = lm.visibility().orElse(0f),
        )
      }
    }
    _results.tryEmit(PoseResult(points, SystemClock.uptimeMillis()))
  }

  override fun close() {
    landmarker.close()
  }

  private companion object {
    const val TAG = "MediaPipePoseDetector"
  }
}
