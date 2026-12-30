package com.eldercare.robot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.eldercare.robot.data.UserSession

@Composable
fun AppNavigation(
    largeText: Boolean,
    onToggleLargeText: (Boolean) -> Unit,
    session: UserSession?,
    onClearSession: () -> Unit,
) {
    val navController = rememberNavController()

    LaunchedEffect(session?.tenantId) {
        val target = if (session != null) "home" else "tenant-type"
        navController.navigate(target) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    NavHost(navController = navController, startDestination = "tenant-type") {
        composable("tenant-type") {
            TenantTypeScreen(
                onSelectType = { code, name ->
                    navController.navigate("tenant-org/$code/$name")
                },
            )
        }
        composable(
            "tenant-org/{typeCode}/{typeName}",
            arguments = listOf(navArgument("typeCode") { type = NavType.StringType },
                navArgument("typeName") { type = NavType.StringType }),
        ) { backStack ->
            val typeCode = backStack.arguments?.getString("typeCode").orEmpty()
            val typeName = backStack.arguments?.getString("typeName").orEmpty()
            TenantOrgScreen(
                typeCode = typeCode,
                typeName = typeName,
                onBack = { navController.popBackStack() },
                onSelectOrg = { org -> navController.navigate("phone-login/${org.tenantId}") },
                onDisabledOrg = { navController.navigate("disabled") },
            )
        }
        composable("phone-login/{tenantId}") { backStack ->
            val tenantId = backStack.arguments?.getString("tenantId").orEmpty()
            PhoneLoginScreen(
                tenantId = tenantId,
                onBack = { navController.popBackStack() },
                onCodeSent = { navController.navigate("sms-code/$tenantId") },
                onOpenWechat = { navController.navigate("wechat-demo/$tenantId") },
            )
        }
        composable("sms-code/{tenantId}") { backStack ->
            val tenantId = backStack.arguments?.getString("tenantId").orEmpty()
            SmsCodeScreen(
                tenantId = tenantId,
                onBack = { navController.popBackStack() },
                onSignedIn = { /* MainViewModel 观察到会话后自动导航到 home */ },
                onDisabled = { navController.navigate("disabled") },
            )
        }
        composable("wechat-demo/{tenantId}") { backStack ->
            val tenantId = backStack.arguments?.getString("tenantId").orEmpty()
            WechatDemoScreen(
                tenantId = tenantId,
                onBack = { navController.popBackStack() },
                onGoPhoneLogin = { navController.popBackStack() },
            )
        }
        composable("disabled") {
            DisabledTenantScreen(
                tenantName = "已停用的演示机构",
                onChooseAgain = onClearSession,
            )
        }
        composable("home") {
            HomeScreen(
                largeText = largeText,
                onToggleLargeText = onToggleLargeText,
                onOpenHealth = { navController.navigate("health") },
                onOpenVoice = { navController.navigate("voice") },
                onSwitchTenant = onClearSession,
                onLogout = onClearSession,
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
