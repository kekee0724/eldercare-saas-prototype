package com.eldercare.robot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eldercare.robot.ui.AppNavigation
import com.eldercare.robot.ui.theme.ElderCareTheme
import com.eldercare.robot.viewmodel.MainViewModel
import com.eldercare.robot.viewmodel.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint

/**
 * 全应用唯一 Activity 宿主：以 Jetpack Compose + Navigation Compose 承载选租户登录与业务页面，
 * 不再使用 XML 布局与 Fragment。会话切换统一清空 DataStore 令牌/会话与 Room 缓存。
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val settings: SettingsViewModel = viewModel()
            val main: MainViewModel = viewModel()
            val largeText by settings.largeText.collectAsStateWithLifecycle()
            val session by main.session.collectAsStateWithLifecycle()
            ElderCareTheme(largeText = largeText) {
                AppNavigation(
                    largeText = largeText,
                    onToggleLargeText = settings::setLargeText,
                    session = session,
                    onClearSession = { main.clearSession {} },
                )
            }
        }
    }
}
