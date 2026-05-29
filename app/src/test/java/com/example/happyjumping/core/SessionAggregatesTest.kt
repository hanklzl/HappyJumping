package com.example.happyjumping.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionAggregatesTest {
  private fun session(count: Int, startMs: Long) =
    JumpSession(id = "s$startMs", startEpochMs = startMs, durationMs = 30_000L, count = count)

  private val day = 86_400_000L

  @Test
  fun `total jumps sums all sessions`() {
    val sessions = listOf(session(10, 0), session(20, day), session(5, 2 * day))
    assertEquals(35, SessionAggregates.totalJumps(sessions))
  }

  @Test
  fun `total jumps of empty list is zero`() {
    assertEquals(0, SessionAggregates.totalJumps(emptyList()))
  }

  @Test
  fun `best count returns the maximum session count`() {
    val sessions = listOf(session(10, 0), session(42, day), session(7, 2 * day))
    assertEquals(42, SessionAggregates.bestCount(sessions))
  }

  @Test
  fun `best count of empty list is zero`() {
    assertEquals(0, SessionAggregates.bestCount(emptyList()))
  }

  @Test
  fun `today count sums only sessions within today`() {
    val todayStart = 10 * day
    val sessions = listOf(
      session(10, todayStart + 1_000),
      session(20, todayStart + 5_000),
      session(99, todayStart - 1_000), // yesterday
      session(99, todayStart + day + 1), // tomorrow
    )
    assertEquals(30, SessionAggregates.todayCount(sessions, todayStart, day))
  }
}
