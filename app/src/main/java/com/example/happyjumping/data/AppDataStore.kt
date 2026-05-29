package com.example.happyjumping.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/** Single app-wide Preferences DataStore for sessions and goals. */
val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "happyjumping")
