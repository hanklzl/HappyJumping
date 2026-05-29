package com.example.happyjumping.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseSignalTest {

  private fun pt(x: Float, y: Float, vis: Float = 1f) = LandmarkPoint(x, y, vis)

  private fun frame(
    shoulderY: Float,
    hipY: Float,
    vis: Float = 1f,
  ) = PoseFrame(
    leftShoulder = pt(0.4f, shoulderY, vis),
    rightShoulder = pt(0.6f, shoulderY, vis),
    leftHip = pt(0.45f, hipY, vis),
    rightHip = pt(0.55f, hipY, vis),
  )

  @Test
  fun `returns null when hip visibility below threshold`() {
    val f = frame(shoulderY = 0.3f, hipY = 0.6f, vis = 0.2f)
    assertNull(PoseSignal.extract(f, minVisibility = 0.5f))
  }

  @Test
  fun `returns null when torso length is degenerate`() {
    // shoulders and hips at the same y -> torso length ~ 0
    val f = frame(shoulderY = 0.5f, hipY = 0.5f)
    assertNull(PoseSignal.extract(f))
  }

  @Test
  fun `returns a value for a valid visible pose`() {
    val f = frame(shoulderY = 0.3f, hipY = 0.6f)
    assertNotNull(PoseSignal.extract(f))
  }

  @Test
  fun `higher body produces smaller signal than lower body`() {
    // y grows downward: smaller hipY == body higher == jumping up.
    val high = PoseSignal.extract(frame(shoulderY = 0.20f, hipY = 0.50f))!!
    val low = PoseSignal.extract(frame(shoulderY = 0.30f, hipY = 0.60f))!!
    assertTrue("expected high($high) < low($low)", high < low)
  }

  @Test
  fun `signal is scale invariant under uniform torso scaling`() {
    // Doubling both hip position and torso length keeps the normalized ratio.
    val small = PoseSignal.extract(frame(shoulderY = 0.30f, hipY = 0.40f))!!
    val big = PoseSignal.extract(frame(shoulderY = 0.60f, hipY = 0.80f))!!
    assertEquals(small, big, 1e-4f)
  }
}
