package com.example.happyjumping.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionStatsTest {
  @Test
  fun `jumps per minute is zero for non-positive elapsed`() {
    assertEquals(0f, SessionStats.jumpsPerMinute(10, 0L), 1e-4f)
    assertEquals(0f, SessionStats.jumpsPerMinute(10, -5L), 1e-4f)
  }

  @Test
  fun `jumps per minute scales with rate`() {
    // 60 jumps in 60s == 60 jpm
    assertEquals(60f, SessionStats.jumpsPerMinute(60, 60_000L), 1e-3f)
    // 30 jumps in 30s == 60 jpm
    assertEquals(60f, SessionStats.jumpsPerMinute(30, 30_000L), 1e-3f)
    // 120 jumps in 60s == 120 jpm
    assertEquals(120f, SessionStats.jumpsPerMinute(120, 60_000L), 1e-3f)
  }
}
