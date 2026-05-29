package com.example.happyjumping.ui.jump

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.happyjumping.camera.CameraPreview

@Composable
fun JumpScreen(
  modifier: Modifier = Modifier,
  viewModel: JumpSessionViewModel = viewModel(factory = JumpSessionViewModel.factory(LocalContext.current)),
) {
  val context = LocalContext.current
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  var hasCameraPermission by remember {
    mutableStateOf(
      context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
    )
  }
  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted -> hasCameraPermission = granted }

  var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }

  if (!hasCameraPermission) {
    PermissionRequest(onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) }, modifier = modifier)
    return
  }

  Box(modifier = modifier.fillMaxSize()) {
    CameraPreview(
      lensFacing = lensFacing,
      onFrame = viewModel::analyze,
      modifier = Modifier.fillMaxSize(),
    )
    SkeletonOverlay(landmarks = state.landmarks, modifier = Modifier.fillMaxSize())

    // Big jump counter at the top.
    Column(
      modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = "${state.count}",
        fontSize = 120.sp,
        fontWeight = FontWeight.Black,
        color = Color.White,
      )
      Text(
        text = "JUMPS",
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFFFFEB3B),
      )
      StarsRow(stars = state.stars)
      if (state.isRunning) {
        Text(
          text = "${state.jumpsPerMinute.toInt()} / min",
          fontSize = 18.sp,
          color = Color.White,
        )
      }
      if (state.goalReached) {
        Text(
          text = "🎉 Goal reached! 🎉",
          fontSize = 24.sp,
          fontWeight = FontWeight.Bold,
          color = Color(0xFF69F0AE),
        )
      }
    }

    // Out-of-frame coaching prompt.
    if (state.isRunning && !state.inFrame) {
      Text(
        text = "👀 Step back so I can see you!",
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        modifier = Modifier
          .align(Alignment.Center)
          .background(Color(0xCC000000))
          .padding(16.dp),
      )
    }

    // Controls.
    Row(
      modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(24.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    ) {
      Button(onClick = { if (state.isRunning) viewModel.stop() else viewModel.start() }) {
        Text(if (state.isRunning) "Stop" else "Start", fontSize = 22.sp, fontWeight = FontWeight.Bold)
      }
      Button(onClick = {
        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
          CameraSelector.LENS_FACING_FRONT
        } else {
          CameraSelector.LENS_FACING_BACK
        }
      }) {
        Text("Flip", fontSize = 22.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun StarsRow(stars: Int, modifier: Modifier = Modifier) {
  Row(modifier = modifier) {
    repeat(3) { i ->
      Text(text = if (i < stars) "⭐" else "☆", fontSize = 32.sp)
    }
  }
}

@Composable
private fun PermissionRequest(onRequest: () -> Unit, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = "HappyJumping needs the camera to count your jumps.",
      fontSize = 20.sp,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Button(onClick = onRequest, modifier = Modifier.padding(top = 16.dp)) {
      Text("Allow camera", fontSize = 20.sp)
    }
  }
}
