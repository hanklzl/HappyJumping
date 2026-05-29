package com.example.happyjumping.ui.jump

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.example.happyjumping.core.LandmarkPoint

/** A few skeleton bones to draw (MediaPipe Pose indices). */
private val BONES = listOf(
  11 to 12, 11 to 23, 12 to 24, 23 to 24, // torso
  11 to 13, 13 to 15, 12 to 14, 14 to 16, // arms
  23 to 25, 25 to 27, 24 to 26, 26 to 28, // legs
)

/**
 * Draws a playful skeleton overlay from normalized [landmarks]. Coordinates are
 * approximate (no rotation/aspect correction) — this is decorative feedback for
 * kids, not a measurement; counting uses the precise signal instead.
 */
@Composable
fun SkeletonOverlay(
  landmarks: List<LandmarkPoint>,
  modifier: Modifier = Modifier,
  color: Color = Color(0xFFFFEB3B),
  minVisibility: Float = 0.5f,
) {
  Canvas(modifier = modifier) {
    if (landmarks.isEmpty()) return@Canvas
    val w = size.width
    val h = size.height
    fun pt(i: Int): Offset? {
      val lm = landmarks.getOrNull(i) ?: return null
      if (lm.visibility < minVisibility) return null
      return Offset(lm.x * w, lm.y * h)
    }
    BONES.forEach { (a, b) ->
      val pa = pt(a)
      val pb = pt(b)
      if (pa != null && pb != null) {
        drawLine(color = color, start = pa, end = pb, strokeWidth = 8f)
      }
    }
    landmarks.forEachIndexed { i, lm ->
      pt(i)?.let { drawCircle(color = color, radius = 8f, center = it) }
    }
  }
}
