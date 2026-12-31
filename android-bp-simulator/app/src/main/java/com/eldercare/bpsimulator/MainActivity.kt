package com.eldercare.bpsimulator

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Menu
import android.view.MenuItem
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.eldercare.bpsimulator.data.BpRepository
import com.eldercare.bpsimulator.data.ThemeManager
import com.eldercare.bpsimulator.ui.AnbanBpTheme
import com.eldercare.bpsimulator.ui.BpBrowseScreen
import com.eldercare.bpsimulator.ui.BpPhoneLoginScreen
import com.eldercare.bpsimulator.ui.BpSimulatorScreen
import com.eldercare.bpsimulator.ui.BpViewModel
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private lateinit var updateManager: AppUpdateManager
    private val network = Executors.newSingleThreadExecutor()
    private var darkTheme = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager.applySystemUi(this)
        darkTheme.value = ThemeManager.isDark(this)
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.setLanguage(Locale.CHINA)
            }
        }
        updateManager = AppUpdateManager(this)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BpViewModel(BpRepository.create()) { text -> speak(text) } as T
            }
        }
        val viewModel = ViewModelProvider(this, factory)[BpViewModel::class.java]
        setContent {
            val authenticated by viewModel.authenticated.collectAsState()
            var stage by remember { mutableStateOf(if (authenticated) "work" else "browse") }
            var pendingAction by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(authenticated) {
                if (!authenticated) {
                    stage = "browse"
                    pendingAction = null
                }
            }
            AnbanBpTheme(dark = darkTheme.value) {
                when (stage) {
                    "browse" -> BpBrowseScreen(
                        onRequestLogin = { action ->
                            pendingAction = action
                            stage = "login"
                        },
                        onCheckUpdate = { checkUpdate(manual = true) },
                    )
                    "login" -> BpPhoneLoginScreen(
                        viewModel = viewModel,
                        onBack = { stage = "browse" },
                        onSuccess = { action ->
                            if (action == "voice") viewModel.queryVoice()
                            pendingAction = null
                            stage = "work"
                        },
                        pendingAction = pendingAction,
                    )
                    else -> BpSimulatorScreen(
                        viewModel = viewModel,
                        onCheckUpdate = { checkUpdate(manual = true) },
                        onLogout = { viewModel.logout() },
                    )
                }
            }
        }
        // 始终读取版本公告再决定是否提示：强制更新（低于最低支持版）不受 24h「稍后再说」抑制
        checkUpdate(manual = false)
    }

    /** 启动检查离线静默；手动检查在离线时给出人话提示。 */
    private fun checkUpdate(manual: Boolean) {
        network.execute {
            val info = runCatching { updateManager.fetchLatest() }.getOrNull()
            runOnUiThread {
                if (info == null) {
                    if (manual) {
                        AlertDialog.Builder(this)
                            .setTitle("检查更新")
                            .setMessage("暂时连不上更新服务，请检查网络后重试。")
                            .setPositiveButton("知道了", null)
                            .show()
                    }
                    return@runOnUiThread
                }
                if (info.updateEligible && info.hasUpdate && (info.forceUpdate || manual || updateManager.shouldPromptOnStartup())) {
                    val msg = buildString {
                        append("当前版本 ").append(updateManager.currentVersion())
                        append("，最新版本 ").append(info.latestVersion).append('\n')
                        append(info.releaseDate).append('\n')
                        if (info.changelog.isNotBlank()) append('\n').append(info.changelog)
                        if (info.forceUpdate) append("\n\n此版本需要更新后继续使用。")
                    }
                    val builder = AlertDialog.Builder(this)
                        .setTitle("安伴健康有新版本")
                        .setMessage(msg)
                        .setPositiveButton("去下载") { _, _ -> openDownload(info.downloadUrl) }
                    if (!info.forceUpdate) {
                        builder.setNegativeButton("稍后再说") { _, _ -> updateManager.dismissLater() }
                        builder.setNeutralButton("版本记录") { _, _ -> showHistory() }
                    }
                    builder.setCancelable(!info.forceUpdate)
                    builder.show()
                } else if (manual) {
                    AlertDialog.Builder(this)
                        .setTitle("检查更新")
                        .setMessage("当前已是最新版本（${updateManager.currentVersion()}）。")
                        .setPositiveButton("版本记录") { _, _ -> showHistory() }
                        .setNegativeButton("关闭", null)
                        .show()
                }
            }
        }
    }

    private fun showHistory() {
        network.execute {
            val list = runCatching { updateManager.fetchHistory() }.getOrDefault(emptyList())
            runOnUiThread {
                val text = if (list.isEmpty()) {
                    "暂无法读取版本记录，请稍后重试。"
                } else {
                    list.joinToString("\n\n") { v ->
                        "${v.latestVersion} · ${v.releaseDate}${if (v.forceUpdate) " · 强制更新" else ""}\n${v.changelog}"
                    }
                }
                AlertDialog.Builder(this)
                    .setTitle("版本记录")
                    .setMessage(text)
                    .setPositiveButton("关闭", null)
                    .show()
            }
        }
    }

    private fun openDownload(url: String) {
        val full = if (url.startsWith("http")) url else "https://eldercare.0520888.xyz${url}"
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(full)))
        }
    }

    private fun speak(text: String) {
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "anban-bp-demo")
        }
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applySystemUi(this)
        darkTheme.value = ThemeManager.isDark(this)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.theme_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.menu_theme -> {
            ThemeManager.showChooser(this) { darkTheme.value = ThemeManager.isDark(this) }
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    override fun onDestroy() {
        tts?.shutdown()
        network.shutdownNow()
        super.onDestroy()
    }
}
