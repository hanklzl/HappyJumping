package com.example.happyjumping.ui.jump

import android.content.Context
import androidx.camera.core.ImageProxy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.happyjumping.core.Gamification
import com.example.happyjumping.data.DataStoreSessionRepository
import com.example.happyjumping.data.sessionDataStore
import com.example.happyjumping.pose.MediaPipePoseDetector
import com.example.happyjumping.pose.PoseResult
import com.example.happyjumping.core.JumpCounter
import com.example.happyjumping.core.JumpSession
import com.example.happyjumping.core.LandmarkPoint
import com.example.happyjumping.core.PoseSignal
import com.example.happyjumping.core.SessionStats
import com.example.happyjumping.data.DEFAULT_DAILY_GOAL
import com.example.happyjumping.data.SessionRepository
import com.example.happyjumping.pose.PoseDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** UI state for the live jumping screen. */
data class JumpSessionUiState(
  val count: Int = 0,
  val elapsedMs: Long = 0L,
  val jumpsPerMinute: Float = 0f,
  val inFrame: Boolean = true,
  val isRunning: Boolean = false,
  val landmarks: List<LandmarkPoint> = emptyList(),
  val goal: Int = DEFAULT_DAILY_GOAL,
  val stars: Int = 0,
  val goalReached: Boolean = false,
)

/**
 * Drives a live jumping session: collects pose results, runs the (pure)
 * [JumpCounter], and exposes [uiState]. Depends only on the [PoseDetector]
 * interface and [SessionRepository] so it is unit-testable with fakes.
 */
class JumpSessionViewModel(
  private val detector: PoseDetector,
  private val repository: SessionRepository,
  private val now: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

  private val counter = JumpCounter()
  private val _uiState = MutableStateFlow(JumpSessionUiState())
  val uiState: StateFlow<JumpSessionUiState> = _uiState.asStateFlow()

  private var startEpochMs = 0L

  init {
    viewModelScope.launch {
      repository.dailyGoal.collect { goal ->
        _uiState.value = _uiState.value.copy(
          goal = goal,
          stars = Gamification.starsForSession(_uiState.value.count, goal),
          goalReached = Gamification.goalReached(_uiState.value.count, goal),
        )
      }
    }
    viewModelScope.launch {
      detector.results.collect { result -> onPoseResult(result) }
    }
  }

  fun start() {
    counter.reset()
    startEpochMs = now()
    _uiState.value = _uiState.value.copy(
      count = 0,
      elapsedMs = 0L,
      jumpsPerMinute = 0f,
      isRunning = true,
      stars = 0,
      goalReached = false,
    )
  }

  /** Feed a camera frame to the detector. */
  fun analyze(imageProxy: ImageProxy) = detector.analyze(imageProxy)

  fun stop() {
    val state = _uiState.value
    if (!state.isRunning) return
    val elapsed = now() - startEpochMs
    _uiState.value = state.copy(isRunning = false, elapsedMs = elapsed)
    if (state.count > 0) {
      viewModelScope.launch {
        repository.addSession(
          JumpSession(
            id = startEpochMs.toString(),
            startEpochMs = startEpochMs,
            durationMs = elapsed,
            count = state.count,
          ),
        )
      }
    }
  }

  private fun onPoseResult(result: PoseResult) {
    if (!_uiState.value.isRunning) {
      _uiState.value = _uiState.value.copy(landmarks = result.landmarks)
      return
    }
    val signal = result.poseFrame?.let { PoseSignal.extract(it) }
    counter.process(signal, result.timestampMs)
    val s = counter.state
    val elapsed = now() - startEpochMs
    val goal = _uiState.value.goal
    _uiState.value = _uiState.value.copy(
      count = s.count,
      elapsedMs = elapsed,
      jumpsPerMinute = SessionStats.jumpsPerMinute(s.count, elapsed),
      inFrame = s.inFrame,
      landmarks = result.landmarks,
      stars = Gamification.starsForSession(s.count, goal),
      goalReached = Gamification.goalReached(s.count, goal),
    )
  }

  override fun onCleared() {
    detector.close()
  }

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        val app = context.applicationContext
        JumpSessionViewModel(
          detector = MediaPipePoseDetector(app),
          repository = DataStoreSessionRepository(app.sessionDataStore),
        )
      }
    }
  }
}
