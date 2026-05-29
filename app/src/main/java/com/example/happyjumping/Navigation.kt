package com.example.happyjumping

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.happyjumping.ui.home.HomeScreen
import com.example.happyjumping.ui.jump.JumpScreen

@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(Home)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Home> {
          HomeScreen(
            onStart = { backStack.add(Jump) },
            modifier = Modifier.safeDrawingPadding(),
          )
        }
        entry<Jump> {
          // Full-bleed camera screen; it handles its own control insets.
          JumpScreen(modifier = Modifier)
        }
      },
  )
}
