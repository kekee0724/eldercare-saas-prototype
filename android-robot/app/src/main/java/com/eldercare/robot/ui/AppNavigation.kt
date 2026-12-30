package com.eldercare.robot.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun AppNavigation(
    largeText: Boolean,
    onToggleLargeText: (Boolean) -> Unit,
) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                largeText = largeText,
                onToggleLargeText = onToggleLargeText,
                onOpenHealth = { navController.navigate("health") },
                onOpenVoice = { navController.navigate("voice") },
            )
        }
        composable("health") {
            HealthScreen(onBack = { navController.popBackStack() })
        }
        composable("voice") {
            VoiceScreen(onBack = { navController.popBackStack() })
        }
    }
}
