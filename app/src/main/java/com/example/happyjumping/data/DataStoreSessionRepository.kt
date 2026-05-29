package com.example.happyjumping.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.happyjumping.core.JumpSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * [SessionRepository] backed by Preferences DataStore. Sessions are stored as a
 * JSON array via kotlinx.serialization — no Room/KSP needed, fully offline.
 */
class DataStoreSessionRepository(
  private val dataStore: DataStore<Preferences>,
  private val json: Json = Json { ignoreUnknownKeys = true },
) : SessionRepository {

  override val sessions: Flow<List<JumpSession>> =
    dataStore.data.map { prefs ->
      prefs[SESSIONS_KEY]?.let { raw ->
        runCatching { json.decodeFromString<List<JumpSession>>(raw) }.getOrDefault(emptyList())
      } ?: emptyList()
    }

  override val dailyGoal: Flow<Int> =
    dataStore.data.map { it[GOAL_KEY] ?: DEFAULT_DAILY_GOAL }

  override suspend fun addSession(session: JumpSession) {
    dataStore.edit { prefs ->
      val current = prefs[SESSIONS_KEY]?.let {
        runCatching { json.decodeFromString<List<JumpSession>>(it) }.getOrDefault(emptyList())
      } ?: emptyList()
      prefs[SESSIONS_KEY] = json.encodeToString(current + session)
    }
  }

  override suspend fun setDailyGoal(goal: Int) {
    dataStore.edit { it[GOAL_KEY] = goal }
  }

  private companion object {
    val SESSIONS_KEY = stringPreferencesKey("sessions")
    val GOAL_KEY = intPreferencesKey("daily_goal")
  }
}
