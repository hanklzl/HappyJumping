package com.example.happyjumping.ui.jump

import com.example.happyjumping.core.JumpSession
import com.example.happyjumping.core.LandmarkPoint
import com.example.happyjumping.data.SessionRepository
import com.example.happyjumping.pose.PoseDetector
import com.example.happyjumping.pose.PoseResult
import kotlin.math.cos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JumpSessionViewModelTest {

  private val dispatcher = StandardTestDispatcher()

  /** Fake detector whose results we drive manually. */
  private class FakeDetector : PoseDetector {
    val flow = MutableSharedFlow<PoseResult>(extraBufferCapacity = 64)
    override val results: Flow<PoseResult> = flow
    var closed = false
    override fun analyze(imageProxy: androidx.camera.core.ImageProxy) = Unit
    override fun close() { closed = true }
  }

  /** In-memory repository. */
  private class FakeRepository : SessionRepository {
    val stored = mutableListOf<JumpSession>()
    private val sessionsState = MutableStateFlow<List<JumpSession>>(emptyList())
    private val goalState = MutableStateFlow(100)
    override val sessions = sessionsState.asStateFlow()
    override val dailyGoal = goalState.asStateFlow()
    override suspend fun addSession(session: JumpSession) {
      stored += session
      sessionsState.value = stored.toList()
    }
    override suspend fun setDailyGoal(goal: Int) { goalState.value = goal }
  }

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  /** Build a 33-landmark result with hips/shoulders at the given vertical center. */
  private fun result(hipY: Float, t: Long): PoseResult {
    val lms = MutableList(33) { LandmarkPoint(0.5f, 0.5f, 1f) }
    lms[PoseResult.LEFT_SHOULDER] = LandmarkPoint(0.4f, hipY - 0.3f, 1f)
    lms[PoseResult.RIGHT_SHOULDER] = LandmarkPoint(0.6f, hipY - 0.3f, 1f)
    lms[PoseResult.LEFT_HIP] = LandmarkPoint(0.45f, hipY, 1f)
    lms[PoseResult.RIGHT_HIP] = LandmarkPoint(0.55f, hipY, 1f)
    return PoseResult(lms, t)
  }

  @Test
  fun `start then jump cycles increments the count`() = runTest(dispatcher) {
    val detector = FakeDetector()
    val repo = FakeRepository()
    val vm = JumpSessionViewModel(detector, repo) { 0L }
    vm.start()
    testScheduler.advanceUntilIdle() // let the collector subscribe

    var t = 0L
    val fpp = 15
    repeat(10 * fpp) { i ->
      val hipY = 0.6f + 0.05f * cos(2.0 * Math.PI * i / fpp).toFloat()
      detector.flow.emit(result(hipY, t))
      t += 33L
      testScheduler.advanceUntilIdle()
    }

    assertTrue("expected counts to accrue, got ${vm.uiState.value.count}", vm.uiState.value.count in 8..10)
    assertTrue(vm.uiState.value.isRunning)
    assertTrue(vm.uiState.value.inFrame)
  }

  @Test
  fun `stop persists a session with the final count`() = runTest(dispatcher) {
    val detector = FakeDetector()
    val repo = FakeRepository()
    val vm = JumpSessionViewModel(detector, repo) { 1_000L }
    vm.start()
    testScheduler.advanceUntilIdle()
    var t = 0L
    repeat(5 * 15) { i ->
      val hipY = 0.6f + 0.05f * cos(2.0 * Math.PI * i / 15).toFloat()
      detector.flow.emit(result(hipY, t)); t += 33L
      testScheduler.advanceUntilIdle()
    }
    val counted = vm.uiState.value.count
    vm.stop()
    testScheduler.advanceUntilIdle()

    assertEquals(1, repo.stored.size)
    assertEquals(counted, repo.stored.first().count)
    assertFalse(vm.uiState.value.isRunning)
  }
}
