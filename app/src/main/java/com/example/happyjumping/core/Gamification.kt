package com.example.happyjumping.core

/** A milestone the child can unlock by accumulating total jumps. */
data class Achievement(val id: String, val title: String, val threshold: Int)

/** Pure kid-friendly gamification rules: goals, stars, and achievements. */
object Gamification {
  /** Lifetime milestones, ascending by threshold. */
  val ACHIEVEMENTS: List<Achievement> = listOf(
    Achievement("first_steps", "First Jumps", 10),
    Achievement("warming_up", "Warming Up", 50),
    Achievement("century", "Century Jumper", 100),
    Achievement("high_flyer", "High Flyer", 500),
    Achievement("rope_master", "Rope Master", 1_000),
  )

  /** True once the session [count] reaches the daily [goal]. */
  fun goalReached(count: Int, goal: Int): Boolean = goal > 0 && count >= goal

  /**
   * 0-3 stars based on progress toward [goal]:
   * <1/3 → 0, ≥1/3 → 1, ≥2/3 → 2, ≥goal → 3. Returns 0 for a non-positive goal.
   */
  fun starsForSession(count: Int, goal: Int): Int {
    if (goal <= 0) return 0
    val fraction = count.toFloat() / goal
    return when {
      fraction >= 1f -> 3
      fraction >= 2f / 3f -> 2
      fraction >= 1f / 3f -> 1
      else -> 0
    }
  }

  /** Achievements unlocked given lifetime [totalJumps]. */
  fun unlockedAchievements(totalJumps: Int): List<Achievement> =
    ACHIEVEMENTS.filter { totalJumps >= it.threshold }
}
