package com.eldercare.robot

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eldercare.robot.data.ApiConstants
import com.eldercare.robot.ui.AppNavigation
import com.eldercare.robot.ui.SimpleInfoDialog
import com.eldercare.robot.ui.UpdateAvailableDialog
import com.eldercare.robot.ui.VersionHistoryDialog
import com.eldercare.robot.ui.theme.ElderCareTheme
import com.eldercare.robot.viewmodel.MainViewModel
import com.eldercare.robot.viewmodel.SettingsViewModel
import com.eldercare.robot.viewmodel.UpdateViewModel
import dagger.hilt.android.AndroidEntryPoint

/** 全应用唯一 Activity 宿主：承载手机号登录、业务页面与版本更新提醒。 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val settings: SettingsViewModel = viewModel()
            val main: MainViewModel = viewModel()
            val update: UpdateViewModel = viewModel()
            val largeText by settings.largeText.collectAsStateWithLifecycle()
            val session by main.session.collectAsStateWithLifecycle()
            val updateState by update.ui.collectAsStateWithLifecycle()
            androidx.compose.runtime.LaunchedEffect(Unit) { update.startupCheck() }
            ElderCareTheme(largeText = largeText) {
                AppNavigation(
                    largeText = largeText,
                    onToggleLargeText = settings::setLargeText,
                    session = session,
                    onClearSession = { main.clearSession {} },
                    onCheckUpdate = { update.check(manual = true) },
                    onOpenHistory = { update.openHistory() },
                )
                updateState.update?.let { info ->
                    UpdateAvailableDialog(
                        info = info,
                        onLater = update::dismissLater,
                        onDownload = {
                            val url = ApiConstants.BASE_URL.trimEnd('/') + info.downloadUrl
                            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            update.dismissAll()
                        },
                    )
                }
                updateState.message?.let { SimpleInfoDialog("版本检查", it, update::dismissAll) }
                if (updateState.history.isNotEmpty()) {
                    VersionHistoryDialog(updateState.history, update::dismissAll)
                }
            }
        }
    }
}
