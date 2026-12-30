package com.eldercare.bpsimulator.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eldercare.bpsimulator.R

/**
 * 安伴健康公开浏览主页（先浏览后登录）：公开介绍、服务、健康科普与下载说明。
 * 未登录不拉取目录、不上报、不展示任何个人数据；点击关键功能时提示登录。
 */
@Composable
fun BpBrowseScreen(
    onRequestLogin: (String) -> Unit,
    onCheckUpdate: () -> Unit,
) {
    var prompt by remember { mutableStateOf<String?>(null) }
    val actionOf: (String) -> String = {
        when (it) {
            "一键测量并上报" -> "measure"
            "AI 语音查血压" -> "voice"
            else -> "auto"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AnbanColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(R.drawable.anban_brand_mark),
                contentDescription = "安伴图标",
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("安伴健康", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = AnbanColors.PrimaryDark)
                Text("智慧养老服务 · 公开浏览", fontSize = 13.sp, color = AnbanColors.Muted)
            }
            OutlinedButton(
                onClick = onCheckUpdate,
                modifier = Modifier.height(34.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            ) { Text("检查更新", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = AnbanColors.PrimaryDark),
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("先浏览，再登录", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "可先了解测量服务与健康科普；需要上报或查询个人数据时再登录，登录后直达原功能。",
                    fontSize = 14.sp, color = Color.White.copy(alpha = 0.92f), lineHeight = 20.sp,
                )
            }
        }

        BpBrowseCard("关于安伴健康", "血压计模拟与指标上报") {
            Text(
                "安伴健康用于配合社区养老服务站模拟血压、血糖、血氧、体温与心率测量，经公网真实接口上报入库，并支持回读与语音问答。未登录时不访问任何个人数据。",
                fontSize = 14.sp, color = AnbanColors.Text, lineHeight = 20.sp,
            )
        }

        BpBrowseCard("服务内容", "五指标测量与上报") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("· 血压、血糖、血氧、体温、心率模拟测量", fontSize = 14.sp, color = AnbanColors.Text)
                Text("· 先心跳再上报，支持网关与直连两种投递路径", fontSize = 14.sp, color = AnbanColors.Text)
                Text("· 阈值提醒仅落家属站内通知记录，非真实推送", fontSize = 14.sp, color = AnbanColors.Text)
            }
        }

        BpBrowseCard("健康科普", "日常监测参考阈值") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("血压 140/90 mmHg、空腹血糖 7.0 mmol/L、餐后血糖 10.0 mmol/L", fontSize = 13.sp, color = AnbanColors.Text)
                Text("血氧 95%、体温 37.5℃、心率 100 次/分", fontSize = 13.sp, color = AnbanColors.Text)
                Text("非医疗诊断，不作为诊疗依据；异常请及时联系医护人员。", fontSize = 12.sp, color = AnbanColors.Muted)
            }
        }

        BpBrowseCard("下载说明", "四个应用各司其职") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("安伴：长辈本人使用，查健康、亲情通话与语音问答", fontSize = 13.sp, color = AnbanColors.Text)
                Text("安伴健康：血压计模拟测量与指标上报", fontSize = 13.sp, color = AnbanColors.Text)
                Text("安伴服务：家属与护理员预约下单、任务处理", fontSize = 13.sp, color = AnbanColors.Text)
                Text("安伴管家：服务站后台管理", fontSize = 13.sp, color = AnbanColors.Text)
                Text("请从官网下载页获取对应安装包与版本记录。", fontSize = 12.sp, color = AnbanColors.Muted)
            }
        }

        Text("关键功能 · 登录后使用", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AnbanColors.PrimaryDark)

        BpBrowseEntry(Icons.Default.MonitorHeart, "一键测量并上报", "登录后选择指标、设备并上报") { prompt = "一键测量并上报" }
        BpBrowseEntry(Icons.Default.Mic, "AI 语音查血压", "登录后查询绑定长辈的健康数据") { prompt = "AI 语音查血压" }
        BpBrowseEntry(Icons.Default.Schedule, "定时自动上报", "登录后开启并配置自动上报间隔") { prompt = "定时自动上报" }

        Button(
            onClick = { prompt = "手机号登录" },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AnbanColors.Primary),
        ) { Text("手机号登录", fontSize = 18.sp, fontWeight = FontWeight.Bold) }

        Text(
            "未登录不展示个人数据 · 登录后直达原功能",
            fontSize = 12.sp, color = AnbanColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
    }

    val target = prompt
    if (target != null) {
        AlertDialog(
            onDismissRequest = { prompt = null },
            title = { Text("登录后继续使用", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    if (target == "手机号登录") {
                        "登录顺序统一为先输入手机号与验证码完成身份验证，再选择机构；完成后可使用一键测量并上报、定时自动上报与 AI 语音查血压。"
                } else {
                    "「$target」需要登录后关联绑定长辈与设备。请先输入手机号与验证码完成身份验证，再选择机构；完成后将自动直达该功能，不会丢失当前选择。"
                    },
                    fontSize = 16.sp, lineHeight = 23.sp, color = AnbanColors.Text,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val action = if (target == "手机号登录") null else actionOf(target)
                        prompt = null
                        onRequestLogin(action ?: "home")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AnbanColors.Primary),
                ) { Text("去登录", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { prompt = null }) { Text("先浏览", fontSize = 18.sp) } },
        )
    }
}

/** 统一登录顺序：第 1 步手机号+验证码身份验证，第 2 步再选机构（默认最近机构、显示距离、可切换）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BpPhoneLoginScreen(
    viewModel: BpViewModel,
    onBack: () -> Unit,
    onSuccess: (String?) -> Unit,
    pendingAction: String?,
) {
    val state by viewModel.login.collectAsState()
    var code by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AnbanColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回公开浏览")
            }
            Text("安伴健康 · 手机号登录", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = AnbanColors.PrimaryDark)
        }

        state.error?.let { message ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
            ) {
                Text(message, fontSize = 14.sp, color = AnbanColors.Critical, modifier = Modifier.padding(12.dp))
            }
        }

        if (state.step == 1) {
            BpBrowseCard("第 1 步：手机号身份验证", "先输入手机号并验证验证码；未验证前不展示机构列表") {
                OutlinedTextField(
                    value = state.phone,
                    onValueChange = viewModel::setLoginPhone,
                    label = { Text("11 位手机号", fontSize = 15.sp) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    textStyle = MaterialTheme.typography.titleLarge,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = viewModel::sendLoginCode,
                    enabled = !state.loading && state.phone.length == 11,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AnbanColors.Primary),
                ) { Text("获取验证码", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            }

            if (state.smsSent) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7E6)),
                ) {
                    Text(
                        "演示验证码：${state.demoCodeHint ?: "246810"}（由真实发码接口返回并写入服务端校验）",
                        fontSize = 14.sp, color = Color(0xFF8A5A00), modifier = Modifier.padding(12.dp),
                    )
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text("请输入 6 位验证码", fontSize = 15.sp) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    textStyle = MaterialTheme.typography.titleLarge,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Button(
                    onClick = { viewModel.verifyLoginPhone(code) },
                    enabled = !state.loading && code.length >= 4,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AnbanColors.Primary),
                ) { Text("验证手机号并进入选机构", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        } else {
            BpBrowseCard(
                "第 2 步：选择机构",
                "手机号已验证${state.maskedPhone?.let { " · $it" } ?: ""} · 默认最近机构（最近使用优先、距离兜底），可切换",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("已绑定长辈：${state.elderName.orEmpty()} · 演示", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AnbanColors.Text)
                    Text("已绑定 ${state.tenants.size} 家机构 · 点选本次登录机构", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AnbanColors.Text)
                    state.tenants.forEach { item ->
                        val active = item.tenantId == state.selectedTenantId
                        OutlinedButton(
                            onClick = { viewModel.selectLoginTenant(item.tenantId.orEmpty()) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) AnbanColors.Primary else Color(0xFFCBD5E1)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (active) Color(0xFFE6F4F1) else Color.White,
                                contentColor = AnbanColors.Text,
                            ),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${item.tenantName.orEmpty()}${if (item.lastUsed) " · 上次机构" else ""}"
                                        + "${if (item.nearestTenant) " · 距离最近" else ""}",
                                    fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    item.selectionHint ?: item.distanceKm?.let { "距您 $it km" } ?: "距离待补充",
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AnbanColors.PrimaryDark,
                                )
                                Text("${item.communityLabel.orEmpty()} · ${item.tenantTypeName.orEmpty()}", fontSize = 12.sp, color = AnbanColors.Muted)
                            }
                        }
                    }
                    Button(
                        onClick = {
                            if (submitting) return@Button
                            submitting = true
                            viewModel.submitLogin { ok ->
                                submitting = false
                                if (ok) onSuccess(pendingAction)
                            }
                        },
                        enabled = !state.loading && !submitting && state.selectedTenantId != null,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AnbanColors.Primary),
                    ) { Text("进入所选机构", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { code = ""; viewModel.backToPhoneStep() },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) { Text("返回重输手机号", fontSize = 15.sp) }
                }
            }
        }
        Text(
            "正式短信通道尚未接通，当前仅演示机构使用真实发码接口返回的演示验证码；不保存账号密码。",
            fontSize = 12.sp, color = AnbanColors.Muted, lineHeight = 18.sp,
        )
    }
}

@Composable
private fun BpBrowseCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = AnbanColors.Card),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = AnbanColors.PrimaryDark)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 12.sp, color = AnbanColors.Muted)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BpBrowseEntry(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        colors = CardDefaults.cardColors(containerColor = AnbanColors.Card),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).background(Color(0xFFE6F4F1), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = AnbanColors.Primary, modifier = Modifier.size(26.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = AnbanColors.Text)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, fontSize = 12.sp, color = AnbanColors.Muted)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = AnbanColors.Muted, modifier = Modifier.size(22.dp))
        }
    }
}
