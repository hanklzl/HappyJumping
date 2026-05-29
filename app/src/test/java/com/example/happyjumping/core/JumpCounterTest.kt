package com.example.happyjumping.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlin.math.cos
import org.junit.Test

class JumpCounterTest {

  /**
   * Feed [periods] full jump cycles through the counter and return the final count.
   * Body "up" == smaller signal, so a cycle is low -> high -> low using cosine:
   * cos=+1 (low body), cos=-1 (high body).
   */
  private fun runSine(
    counter: JumpCounter,
    periods: Int,
    framesPerPeriod: Int = 15,
    amplitude: Float = 0.15f,
    baseline: Float = 1.0f,
    frameMs: Long = 33L,
  ): Int {
    val totalFrames = periods * framesPerPeriod
    var t = 0L
    for (i in 0 until totalFrames) {
      val theta = 2.0 * Math.PI * i / framesPerPeriod
      val s = baseline + amplitude * cos(theta).toFloat()
      counter.process(s, t)
      t += frameMs
    }
    return counter.state.count
  }

  @Test
  fun `standing still produces no count`() {
    val counter = JumpCounter()
    repeat(100) { i -> counter.process(1.0f, i * 33L) }
    assertEquals(0, counter.state.count)
    assertFalse(counter.state.armed)
  }

  @Test
  fun `tiny noise below amplitude threshold produces no count`() {
    val counter = JumpCounter()
    var t = 0L
    repeat(200) { i ->
      // deterministic +/- 0.01 jitter, well below minAmplitude
      val jitter = if (i % 2 == 0) 0.01f else -0.01f
      counter.process(1.0f + jitter, t)
      t += 33L
    }
    assertEquals(0, counter.state.count)
  }

  @Test
  fun `counts one rep per clean jump cycle`() {
    val counter = JumpCounter()
    val count = runSine(counter, periods = 10)
    // Allow up to one cycle of warm-up while the adaptive band establishes.
    assertTrue("expected ~10 counts, got $count", count in 9..10)
  }

  @Test
  fun `counts scale with number of cycles`() {
    val count20 = runSine(JumpCounter(), periods = 20)
    assertTrue("expected ~20 counts, got $count20", count20 in 18..20)
  }

  @Test
  fun `hysteresis prevents double counting on jitter near the peak`() {
    val counter = JumpCounter()
    var t = 0L
    // One big rise to HIGH, then jitter around the high threshold, then back down.
    val seq = buildList {
      // establish a band: a couple of cycles
      repeat(2) {
        for (i in 0 until 15) add(1.0f + 0.15f * cos(2.0 * Math.PI * i / 15).toFloat())
      }
    }
    seq.forEach { counter.process(it, t); t += 33L }
    // Rise to the top once (one legitimate count) and settle in the HIGH phase.
    repeat(5) { counter.process(0.86f, t); t += 33L }
    val afterRise = counter.state.count
    assertEquals(JumpPhase.HIGH, counter.state.phase)
    // Now jitter around the top: phase is already HIGH, so no further counts.
    repeat(10) { i ->
      counter.process(0.86f + if (i % 2 == 0) 0.005f else -0.005f, t)
      t += 33L
    }
    assertEquals("jitter near peak must not add counts", afterRise, counter.state.count)
  }

  @Test
  fun `out of frame stops counting then resumes`() {
    val counter = JumpCounter()
    runSine(counter, periods = 3)
    val before = counter.state.count
    assertTrue(before >= 1)
    // body leaves the frame
    var t = 100_000L
    repeat(20) { counter.process(null, t); t += 33L }
    assertFalse("should report out of frame", counter.state.inFrame)
    assertEquals("no counting while out of frame", before, counter.state.count)
    // body returns and jumps again
    counter.process(1.0f, t); t += 33L
    assertTrue("should report back in frame", counter.state.inFrame)
  }

  @Test
  fun `reset clears the count and state`() {
    val counter = JumpCounter()
    runSine(counter, periods = 5)
    assertTrue(counter.state.count > 0)
    counter.reset()
    assertEquals(0, counter.state.count)
    assertFalse(counter.state.armed)
    assertTrue(counter.state.inFrame)
  }
}
