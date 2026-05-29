package com.example.happyjumping.core

import kotlinx.serialization.Serializable

/** A completed jump-rope session. Pure + serializable for DataStore persistence. */
@Serializable
data class JumpSession(
  val id: String,
  val startEpochMs: Long,
  val durationMs: Long,
  val count: Int,
)
