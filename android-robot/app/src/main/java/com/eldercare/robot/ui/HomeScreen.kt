package com.eldercare.robot.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eldercare.robot.data.UserFacingError
import com.eldercare.robot.data.UserSession
import com.eldercare.robot.ui.theme.ElderCareTokens
import com.eldercare.robot.viewmodel.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    largeText: Boolean,
    onToggleLargeText: (Boolean) -> Unit,
    onOpenHealth: () -> Unit,
    onOpenVoice: () -> Unit,
    onSwitchTenant: () -> Unit,
    onLogout: () -> Unit,
    session: UserSession? = null,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val activeSession = session ?: state.session
    var showCallDialog by remember { mutableStateOf(false) }
    var callFeedback by remember { mutableStateOf<String?>(null) }
    val tokens = ElderCareTokens

    Scaffold(containerColor = tokens.Bg) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(tokens.Brand, Color(0xFF0D9488), tokens.Brand2)))
                    .padding(horizontal = tokens.ScreenPadding, vertical = 22.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.White.copy(alpha = 0.18f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.HealthAndSafety,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "智慧养老助老机器人",
                                color = Color.White,
                                fontSize = (24 * if (largeText) 1.12f else 1f).sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text("大字适老 · 一键查健康 · 防误触", color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("大字模式", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(if (largeText) "已开启" else "已关闭", color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp)
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = largeText,
                            onCheckedChange = onToggleLargeText,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = tokens.Brand,
                                checkedTrackColor = Color.White,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.35f),
                            ),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    colors = CardDefaults.cardColors(
                        containerColor = if (state.connected == true) tokens.Soft else tokens.WarnSoft,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (state.connected == true) Icons.Default.CheckCircle else Icons.Default.WifiOff,
                            contentDescription = null,
                            tint = if (state.connected == true) tokens.Brand else tokens.Warn,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            state.message,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.Ink,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (state.connected != true) {
                            TextButton(onClick = { viewModel.checkService() }) {
                                Text("重试", color = tokens.Brand, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (state.disabledMessage != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(tokens.CardRadius),
                        colors = CardDefaults.cardColors(containerColor = tokens.WarnSoft),
                    ) {
                        Column(Modifier.padding(tokens.CardPadding)) {
                            Text(
                                state.disabledMessage!!,
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.Warn,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(UserFacingError.SOURCE_REAL, style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = onSwitchTenant, colors = ButtonDefaults.buttonColors(containerColor = tokens.Warn)) {
                                Text("重新选择机构", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (activeSession != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(tokens.CardRadius),
                        border = BorderStroke(1.dp, tokens.Line),
                        colors = CardDefaults.cardColors(containerColor = tokens.Card),
                    ) {
                        Column(Modifier.padding(tokens.CardPadding)) {
                            Text("所属机构与身份", style = MaterialTheme.typography.titleMedium, color = tokens.BrandDark)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                activeSession.tenantName,
                                style = MaterialTheme.typography.headlineMedium,
                                color = tokens.Ink,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("所属社区/院区：${activeSession.communityLabel}", style = MaterialTheme.typography.bodyLarge, color = tokens.Ink)
                            Spacer(Modifier.height(4.dp))
                            Text("租户类型：${activeSession.tenantTypeName}", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                            Spacer(Modifier.height(4.dp))
                            Text("当前角色：${roleLabel(activeSession.role)}", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                            Spacer(Modifier.height(4.dp))
                            Text("租户标识：${activeSession.tenantId}", style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
                            Spacer(Modifier.height(6.dp))
                            Text("以上信息来自真实登录返回", style = MaterialTheme.typography.labelMedium, color = tokens.Brand)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(width = 4.dp, height = 22.dp)
                            .background(tokens.Brand2, RoundedCornerShape(2.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("常用功能", style = MaterialTheme.typography.titleMedium, color = tokens.Ink)
                }

                EntryCard(
                    icon = Icons.Filled.Call,
                    title = "亲情通话",
                    subtitle = "点击后需再确认一次，防止误触",
                    iconTint = tokens.Warn,
                    iconBackground = tokens.WarnSoft,
                ) { showCallDialog = true }

                EntryCard(
                    icon = Icons.Default.FavoriteBorder,
                    title = "健康记录",
                    subtitle = "查看最近血压与健康记录",
                    iconTint = tokens.Brand,
                    iconBackground = tokens.Soft,
                    onClick = onOpenHealth,
                )

                EntryCard(
                    icon = Icons.Default.Mic,
                    title = "语音助手",
                    subtitle = "说出来或打字，查最近血压",
                    iconTint = tokens.Brand,
                    iconBackground = tokens.Soft,
                    onClick = onOpenVoice,
                )

                if (callFeedback != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(tokens.CardRadius),
                        colors = CardDefaults.cardColors(containerColor = tokens.Soft),
                    ) {
                        Text(
                            callFeedback!!,
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.BrandDark,
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onSwitchTenant,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                    shape = RoundedCornerShape(tokens.ButtonRadius),
                ) {
                    Text("切换机构（清缓存重登）", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.BrandDark)
                }
                TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("退出登录", fontSize = 19.sp, color = tokens.Muted)
                }
                Text(
                    "演示数据全虚构 · 关键操作防误触",
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                    textAlign = TextAlign.Center,
                    color = tokens.Muted,
                    fontSize = 15.sp,
                )
            }
        }
    }

    if (showCallDialog) {
        AlertDialog(
            onDismissRequest = { showCallDialog = false },
            title = { Text("要给家人打电话吗？", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "这是演示入口，不会真的拨通电话。确认后仅展示防误触提示。",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCallDialog = false
                        callFeedback = "已确认：亲情通话为演示入口，未接通真实通话。"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.Warn),
                ) { Text("确认拨打", fontSize = 20.sp) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showCallDialog = false }) {
                    Text("先不打了", fontSize = 20.sp)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    iconBackground: Color,
    onClick: () -> Unit,
) {
    val tokens = ElderCareTokens
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 112.dp),
        shape = RoundedCornerShape(tokens.CardRadius),
        border = BorderStroke(1.dp, tokens.Line),
        colors = CardDefaults.cardColors(containerColor = tokens.Card),
    ) {
        Row(
            modifier = Modifier.padding(tokens.CardPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(iconBackground, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = tokens.Ink)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = tokens.Muted)
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = tokens.Muted,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

private fun roleLabel(role: String): String = when (role) {
    "STAFF" -> "服务站工作人员"
    "TENANT_ADMIN" -> "机构管理员"
    "PLATFORM_ADMIN" -> "平台管理员"
    "VIEWER" -> "只读演示角色"
    else -> "演示角色"
}
