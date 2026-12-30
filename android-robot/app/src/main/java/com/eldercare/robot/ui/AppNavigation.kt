package com.eldercare.robot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.eldercare.robot.data.UserSession

@Composable
fun AppNavigation(
    largeText: Boolean,
    onToggleLargeText: (Boolean) -> Unit,
    session: UserSession?,
    onClearSession: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val navController = rememberNavController()

    LaunchedEffect(session?.tenantId) {
        val target = if (session != null) "home" else "phone-login"
        navController.navigate(target) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    NavHost(navController = navController, startDestination = "phone-login") {
        composable("phone-login") {
            PhoneLoginScreen()
        }
        composable("home") {
            HomeScreen(
                largeText = largeText,
                onToggleLargeText = onToggleLargeText,
                onOpenHealth = { navController.navigate("health") },
                onOpenVoice = { navController.navigate("voice") },
                onSwitchTenant = onClearSession,
                onLogout = onClearSession,
                onCheckUpdate = onCheckUpdate,
                onOpenHistory = onOpenHistory,
                session = session,
            )
        }
        composable("health") {
            HealthScreen(
                onBack = { navController.popBackStack() },
                elderName = session?.elderName.orEmpty().ifBlank { "演示长辈" },
            )
        }
        composable("voice") {
            VoiceScreen(
                onBack = { navController.popBackStack() },
                elderName = session?.elderName.orEmpty().ifBlank { "演示长辈" },
            )
        }
    }
}
