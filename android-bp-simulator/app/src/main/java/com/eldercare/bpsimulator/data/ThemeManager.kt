package com.eldercare.bpsimulator.data

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.view.WindowInsetsController

/** 自动日夜模式：默认跟随系统，可手动浅色/深色/跟随系统并记住；状态栏与顶栏同色衔接。 */
object ThemeManager {
    enum class Mode { SYSTEM, LIGHT, DARK }

    private const val PREFS = "eldercare_theme"
    private const val KEY_MODE = "mode"

    fun mode(context: Context): Mode = runCatching {
        Mode.valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, "SYSTEM") ?: "SYSTEM")
    }.getOrDefault(Mode.SYSTEM)

    fun saveMode(context: Context, mode: Mode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, mode.name).apply()
    }

    fun isDark(context: Context): Boolean = when (mode(context)) {
        Mode.LIGHT -> false
        Mode.DARK -> true
        Mode.SYSTEM -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    /** 浅色深字、深色浅字，状态栏/导航条与页面顶栏同色，无白条/黑条断层。 */
    fun applySystemUi(activity: Activity) {
        val dark = isDark(activity)
        val status = if (dark) 0xFF0B2E2C.toInt() else 0xFF0F766E.toInt()
        val nav = if (dark) 0xFF0A1C1B.toInt() else 0xFFE7F5F2.toInt()
        activity.window.statusBarColor = status
        activity.window.navigationBarColor = nav
        val lightIcons = !dark
        @Suppress("DEPRECATION")
        activity.window.decorView.systemUiVisibility = if (lightIcons) {
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            activity.window.insetsController?.setSystemBarsAppearance(if (lightIcons) flags else 0, flags)
        }
    }
    /** 三选一主题弹窗：默认跟随系统，手动选择后持久化并立即刷新状态栏与顶栏。 */
    fun showChooser(activity: Activity, onChanged: () -> Unit) {
        val labels = arrayOf("跟随系统（默认）", "浅色模式", "深色模式")
        val values = arrayOf(Mode.SYSTEM, Mode.LIGHT, Mode.DARK)
        AlertDialog.Builder(activity)
            .setTitle("外观主题")
            .setSingleChoiceItems(labels, values.indexOf(mode(activity))) { dialog, which ->
                saveMode(activity, values[which])
                applySystemUi(activity)
                dialog.dismiss()
                onChanged()
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
