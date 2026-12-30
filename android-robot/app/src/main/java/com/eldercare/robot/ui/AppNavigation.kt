package com.eldercare.robot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.eldercare.robot.data.UserSession

/** 先浏览后登录：启动进入公开浏览主页；登录成功后按待直达功能跳转，不丢上下文。 */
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
    var pendingAction by remember { mutableStateOf<String?>(null) }
    var autoOpenCall by remember { mutableStateOf(false) }

    LaunchedEffect(session?.tenantId, session?.accessToken) {
        if (session == null) {
            pendingAction = null
            autoOpenCall = false
            if (navController.currentDestination?.route != "browse") {
                navController.navigate("browse") {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            }
        } else {
            val action = pendingAction
            pendingAction = null
            autoOpenCall = action == "call"
            val target = when (action) {
                "health" -> "health"
                "voice" -> "voice"
                else -> "home"
            }
            navController.navigate(target) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    NavHost(navController = navController, startDestination = "browse") {
        composable("browse") {
            BrowseScreen(
                largeText = largeText,
                onToggleLargeText = onToggleLargeText,
                onOpenLogin = { action ->
                    pendingAction = action
                    navController.navigate("phone-login")
                },
                onCheckUpdate = onCheckUpdate,
                onOpenHistory = onOpenHistory,
            )
        }
        composable("phone-login") {
            PhoneLoginScreen(onBack = { navController.popBackStack() })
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
                autoOpenCall = autoOpenCall,
                onAutoCallConsumed = { autoOpenCall = false },
            )
        }
        composable("health") {
            HealthScreen(
                onBack = { navController.popBackStack() },
                elderName = session?.elderName.orEmpty().ifBlank { "长辈" },
            )
        }
        composable("voice") {
            VoiceScreen(
                onBack = { navController.popBackStack() },
                elderName = session?.elderName.orEmpty().ifBlank { "长辈" },
            )
        }
    }
}
