package com.example.happyjumping.data

import com.example.happyjumping.core.JumpSession
import kotlinx.coroutines.flow.Flow

/** Persists jump sessions and the child's daily goal. Interface for testability. */
interface SessionRepository {
  val sessions: Flow<List<JumpSession>>
  val dailyGoal: Flow<Int>

  suspend fun addSession(session: JumpSession)
  suspend fun setDailyGoal(goal: Int)
}

const val DEFAULT_DAILY_GOAL = 100
