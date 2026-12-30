package com.eldercare.robot.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.eldercare.robot.R
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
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
import androidx.compose.runtime.LaunchedEffect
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
import com.eldercare.robot.data.FamilyContactDto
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
    onCheckUpdate: () -> Unit,
    onOpenHistory: () -> Unit,
    session: UserSession? = null,
    autoOpenCall: Boolean = false,
    onAutoCallConsumed: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val activeSession = session ?: state.session
    val elderName = activeSession?.elderName.orEmpty().ifBlank { "长辈" }
    var showCallList by remember { mutableStateOf(false) }
    var showTenantList by remember { mutableStateOf(false) }
    var selectedContact by remember { mutableStateOf<FamilyContactDto?>(null) }
    val tokens = ElderCareTokens

    LaunchedEffect(autoOpenCall) {
        if (autoOpenCall) {
            showCallList = true
            onAutoCallConsumed()
        }
    }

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
                        Image(
                            painter = painterResource(R.drawable.anban_brand_mark),
                            contentDescription = "安伴图标",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "安伴",
                                color = Color.White,
                                fontSize = (26 * if (largeText) 1.12f else 1f).sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text("智慧养老服务", color = Color.White.copy(alpha = 0.92f), fontSize = 15.sp)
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
                                Text("重新登录", fontSize = 20.sp, fontWeight = FontWeight.Bold)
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
                            Text("我的身份", style = MaterialTheme.typography.titleMedium, color = tokens.BrandDark)
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    elderName,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = tokens.Ink,
                                )
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .background(tokens.Brand, RoundedCornerShape(999.dp))
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text("演示", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("所属机构：${activeSession.tenantName}", style = MaterialTheme.typography.bodyLarge, color = tokens.Ink)
                            if (state.boundTenants.size > 1) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { showTenantList = true },
                                    enabled = !state.switching,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                ) {
                                    Text("切换已绑定机构（${state.boundTenants.size} 家）", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (state.switchFeedback != null) {
                                Spacer(Modifier.height(6.dp))
                                Text(state.switchFeedback!!, style = MaterialTheme.typography.bodyMedium, color = tokens.BrandDark)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("老人本人使用", style = MaterialTheme.typography.bodyMedium, color = tokens.BrandDark)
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
                    title = "亲情通话 · 选家属",
                    subtitle = "${elderName}的${state.familyContacts.size}位家属 · 点选后确认拨打，防止误触",
                    iconTint = tokens.Warn,
                    iconBackground = tokens.WarnSoft,
                ) { showCallList = true }

                EntryCard(
                    icon = Icons.Default.FavoriteBorder,
                    title = "${elderName}的健康记录",
                    subtitle = "查看${elderName}最近血压与健康记录",
                    iconTint = tokens.Brand,
                    iconBackground = tokens.Soft,
                    onClick = onOpenHealth,
                )

                EntryCard(
                    icon = Icons.Default.Mic,
                    title = "AI 语音助手 · 查$elderName",
                    subtitle = "查${elderName}的健康数据 · AI 生成回答",
                    iconTint = tokens.Brand,
                    iconBackground = tokens.Soft,
                    onClick = onOpenVoice,
                )

                if (state.callFeedback != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(tokens.CardRadius),
                        colors = CardDefaults.cardColors(containerColor = tokens.Soft),
                    ) {
                        Text(
                            state.callFeedback!!,
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.BrandDark,
                        )
                    }
                }

                if (state.callHistory.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(tokens.CardRadius),
                        border = BorderStroke(1.dp, tokens.Line),
                        colors = CardDefaults.cardColors(containerColor = tokens.Card),
                    ) {
                        Column(Modifier.padding(tokens.CardPadding)) {
                            Text("最近亲情通话记录", style = MaterialTheme.typography.titleMedium, color = tokens.BrandDark)
                            Spacer(Modifier.height(8.dp))
                            state.callHistory.take(3).forEach { record ->
                                Text(
                                    "${record.familyName}（${record.relation}）· ${UserFacingError.friendlyTime(record.createdAt)} · 通话入口占位",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.Ink,
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            Text(
                                "通话记录已落库可查 · RTC 未接通，未拨通真实电话",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.Muted,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onSwitchTenant,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                    shape = RoundedCornerShape(tokens.ButtonRadius),
                ) {
                    Text("重新登录", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.BrandDark)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onCheckUpdate,
                        modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                        shape = RoundedCornerShape(tokens.ButtonRadius),
                    ) { Text("检查更新", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tokens.BrandDark) }
                    OutlinedButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                        shape = RoundedCornerShape(tokens.ButtonRadius),
                    ) { Text("版本记录", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tokens.BrandDark) }
                }
                Text(
                    "非医疗诊断 · 关键操作防误触",
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                    textAlign = TextAlign.Center,
                    color = tokens.Muted,
                    fontSize = 15.sp,
                )
            }
        }
    }

    if (showCallList) {
        AlertDialog(
            onDismissRequest = { showCallList = false },
            title = {
                Text(
                    "${elderName}的家属列表（${state.familyContacts.size}位）",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "点选一位家属，再确认一次拨打，防止误触。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.Muted,
                    )
                    if (state.familyContacts.isEmpty()) {
                        Text(
                            "暂时没有可选择的家属，请稍后再试。",
                            style = MaterialTheme.typography.bodyLarge,
                            color = tokens.Warn,
                        )
                    } else {
                        state.familyContacts.forEach { contact ->
                            Card(
                                onClick = {
                                    showCallList = false
                                    selectedContact = contact
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 78.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, tokens.Line),
                                colors = CardDefaults.cardColors(containerColor = tokens.Card),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                contact.name,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = tokens.Ink,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .background(tokens.Brand, RoundedCornerShape(999.dp))
                                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                                            ) {
                                                Text(
                                                    contact.demoTag.ifBlank { "演示" },
                                                    color = Color.White,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "${contact.relation} · 点选拨打",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = tokens.Muted,
                                        )
                                    }
                                    Icon(
                                        Icons.Filled.ChevronRight,
                                        contentDescription = null,
                                        tint = tokens.Brand,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        "亲情通话为通话入口占位，RTC 未接通，不会真的拨通电话；确认后仅写入通话记录。",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.Warn,
                    )
                }
            },
            confirmButton = {
                OutlinedButton(onClick = { showCallList = false }) {
                    Text("返回", fontSize = 20.sp, color = tokens.BrandDark)
                }
            },
            dismissButton = null,
        )
    }

    val activeContact = selectedContact
    if (activeContact != null) {
        AlertDialog(
            onDismissRequest = { selectedContact = null },
            title = {
                Text(
                    "要打给${activeContact.name}（${activeContact.relation}）吗？",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    "这是打给${activeContact.name}的通话入口占位，RTC 未接通，不会真的拨通电话。确认后写入通话记录，可在首页查询。",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.confirmFamilyCall(activeContact)
                        selectedContact = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.Warn),
                ) { Text("确认拨打", fontSize = 20.sp) }
            },
            dismissButton = {
                OutlinedButton(onClick = { selectedContact = null }) {
                    Text("先不打了", fontSize = 20.sp)
                }
            },
        )
    }

    if (showTenantList) {
        AlertDialog(
            onDismissRequest = { showTenantList = false },
            title = { Text("切换已绑定机构", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("切换后身份、健康记录与亲情通话按所选机构隔离展示。", fontSize = 16.sp, color = tokens.Muted)
                    Text("${state.locationNote} · 机构距离按参考位置计算", fontSize = 15.sp, color = tokens.BrandDark)
                    state.boundTenants.forEach { item ->
                        val active = item.tenantId == activeSession?.tenantId
                        OutlinedButton(
                            onClick = {
                                showTenantList = false
                                if (!active) viewModel.switchTenant(item.tenantId)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 74.dp),
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) tokens.Brand else tokens.Line),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${item.tenantName}${if (active) " · 当前" else ""}"
                                        + "${if (item.nearestTenant) " · 距离最近" else ""}",
                                    fontSize = 18.sp,
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
                                )
                                Text("${item.communityLabel} · 长辈 ${item.elderName}", fontSize = 14.sp, color = tokens.Muted)
                                Text(
                                    item.selectionHint
                                        ?: item.distanceKm?.let { "距您 $it km" }
                                        ?: "距离待补充",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.Brand,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTenantList = false }) { Text("关闭", fontSize = 18.sp) } },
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
