package com.example.happyjumping.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.happyjumping.core.Achievement
import com.example.happyjumping.core.Gamification
import com.example.happyjumping.core.SessionAggregates
import com.example.happyjumping.data.DEFAULT_DAILY_GOAL
import com.example.happyjumping.data.DataStoreSessionRepository
import com.example.happyjumping.data.SessionRepository
import com.example.happyjumping.data.sessionDataStore
import java.util.Calendar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
  val total: Int = 0,
  val best: Int = 0,
  val today: Int = 0,
  val goal: Int = DEFAULT_DAILY_GOAL,
  val achievements: List<Achievement> = emptyList(),
)

class HomeViewModel(
  private val repository: SessionRepository,
  private val now: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

  val uiState: StateFlow<HomeUiState> =
    combine(repository.sessions, repository.dailyGoal) { sessions, goal ->
      val total = SessionAggregates.totalJumps(sessions)
      HomeUiState(
        total = total,
        best = SessionAggregates.bestCount(sessions),
        today = SessionAggregates.todayCount(sessions, startOfToday()),
        goal = goal,
        achievements = Gamification.unlockedAchievements(total),
      )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

  fun setGoal(goal: Int) {
    viewModelScope.launch { repository.setDailyGoal(goal) }
  }

  private fun startOfToday(): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = now()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        val app = context.applicationContext
        HomeViewModel(DataStoreSessionRepository(app.sessionDataStore))
      }
    }
  }
}
