package com.example.happyjumping.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun HomeScreen(
  onStart: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(LocalContext.current)),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    Text("🪢 HappyJumping", fontSize = 36.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
    Text("Let's count your jumps!", fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)

    Button(
      onClick = onStart,
      modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) {
      Text("▶ START JUMPING", fontSize = 26.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(8.dp))
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      StatCard("Today", state.today, Modifier.weight(1f))
      StatCard("Best", state.best, Modifier.weight(1f))
      StatCard("Total", state.total, Modifier.weight(1f))
    }

    Card(modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(16.dp)) {
        Text("Daily goal: ${state.goal}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
          if (state.today >= state.goal) "Done for today! ⭐" else "${state.goal - state.today} to go",
          fontSize = 16.sp,
        )
      }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("🏆 Achievements", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (state.achievements.isEmpty()) {
          Text("Start jumping to earn your first badge!", fontSize = 15.sp)
        } else {
          state.achievements.forEach { Text("⭐ ${it.title} (${it.threshold})", fontSize = 16.sp) }
        }
      }
    }
  }
}

@Composable
private fun StatCard(label: String, value: Int, modifier: Modifier = Modifier) {
  Card(modifier = modifier) {
    Column(
      Modifier.fillMaxWidth().padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text("$value", fontSize = 32.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
      Text(label, fontSize = 14.sp)
    }
  }
}
