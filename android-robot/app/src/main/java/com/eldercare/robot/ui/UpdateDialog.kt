package com.eldercare.robot.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.eldercare.robot.data.AppVersionData
import com.eldercare.robot.ui.theme.ElderCareTokens

/** 版本更新与版本记录弹窗：适老大字、人话文案、不展示技术字段。 */
@Composable
fun UpdateAvailableDialog(
    info: AppVersionData,
    onLater: () -> Unit,
    onDownload: () -> Unit,
) {
    val tokens = ElderCareTokens
    AlertDialog(
        onDismissRequest = { if (!info.forceUpdate) onLater() },
        title = { Text("有新版本可用", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = tokens.BrandDark) },
        text = {
            Text(
                "新版本：${info.latestVersion}\n\n${info.changelog}\n\n" +
                    if (info.forceUpdate) "这个版本需要更新后才能继续使用。" else "现在更新，或稍后再说（24 小时内不再提醒）。",
                fontSize = 18.sp, color = tokens.Ink,
            )
        },
        confirmButton = {
            TextButton(onClick = onDownload) { Text("去下载", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = tokens.Brand) }
        },
        dismissButton = if (info.forceUpdate) null else {
            { TextButton(onClick = onLater) { Text("稍后再说", fontSize = 18.sp, color = tokens.Muted) } }
        },
    )
}

@Composable
fun SimpleInfoDialog(title: String, body: String, onClose: () -> Unit) {
    val tokens = ElderCareTokens
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.BrandDark) },
        text = { Text(body, fontSize = 17.sp, color = tokens.Ink) },
        confirmButton = { TextButton(onClick = onClose) { Text("知道了", fontSize = 18.sp, color = tokens.Brand) } },
    )
}

@Composable
fun VersionHistoryDialog(history: List<AppVersionData>, onClose: () -> Unit) {
    val tokens = ElderCareTokens
    val body = if (history.isEmpty()) "暂时没有查到版本记录，请检查网络后重试。"
    else history.joinToString("\n\n") { "${it.latestVersion}（${it.releaseDate}）\n${it.changelog}" }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("版本记录", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.BrandDark) },
        text = { Text(body, fontSize = 16.sp, color = tokens.Ink) },
        confirmButton = { TextButton(onClick = onClose) { Text("关闭", fontSize = 18.sp, color = tokens.Brand) } },
    )
}
