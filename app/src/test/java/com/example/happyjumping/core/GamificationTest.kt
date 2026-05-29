package com.example.happyjumping.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamificationTest {
  @Test
  fun `goal reached when count meets or exceeds goal`() {
    assertTrue(Gamification.goalReached(count = 50, goal = 50))
    assertTrue(Gamification.goalReached(count = 80, goal = 50))
    assertFalse(Gamification.goalReached(count = 49, goal = 50))
  }

  @Test
  fun `stars scale from zero to three with progress toward goal`() {
    assertEquals(0, Gamification.starsForSession(count = 5, goal = 100))
    assertEquals(1, Gamification.starsForSession(count = 40, goal = 100))
    assertEquals(2, Gamification.starsForSession(count = 70, goal = 100))
    assertEquals(3, Gamification.starsForSession(count = 100, goal = 100))
    assertEquals(3, Gamification.starsForSession(count = 150, goal = 100))
  }

  @Test
  fun `stars are zero when goal is non-positive`() {
    assertEquals(0, Gamification.starsForSession(count = 10, goal = 0))
  }

  @Test
  fun `unlocked achievements grow with total jumps`() {
    assertTrue(Gamification.unlockedAchievements(0).isEmpty())
    val at100 = Gamification.unlockedAchievements(100).map { it.threshold }
    assertTrue(at100.contains(10))
    assertTrue(at100.contains(50))
    assertTrue(at100.contains(100))
    assertFalse(at100.contains(500))
    // higher total unlocks strictly more
    assertTrue(
      Gamification.unlockedAchievements(1000).size >
        Gamification.unlockedAchievements(100).size,
    )
  }
}
