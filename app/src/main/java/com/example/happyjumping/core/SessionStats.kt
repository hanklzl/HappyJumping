package com.example.happyjumping.core

/** Pure session statistics. */
object SessionStats {
  private const val MS_PER_MINUTE = 60_000f

  /** Jumps per minute for [count] jumps over [elapsedMs]; 0 if elapsed is non-positive. */
  fun jumpsPerMinute(count: Int, elapsedMs: Long): Float {
    if (elapsedMs <= 0L) return 0f
    return count * MS_PER_MINUTE / elapsedMs
  }
}
