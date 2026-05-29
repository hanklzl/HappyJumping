package com.example.happyjumping.core

/** Pure aggregations over a history of [JumpSession]s. */
object SessionAggregates {
  fun totalJumps(sessions: List<JumpSession>): Int = sessions.sumOf { it.count }

  fun bestCount(sessions: List<JumpSession>): Int = sessions.maxOfOrNull { it.count } ?: 0

  /** Sum of counts for sessions started within [todayStartMs, todayStartMs + dayMs). */
  fun todayCount(sessions: List<JumpSession>, todayStartMs: Long, dayMs: Long = 86_400_000L): Int =
    sessions
      .filter { it.startEpochMs >= todayStartMs && it.startEpochMs < todayStartMs + dayMs }
      .sumOf { it.count }
}
