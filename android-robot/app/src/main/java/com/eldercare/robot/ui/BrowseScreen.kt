package com.eldercare.robot.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Mic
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eldercare.robot.R
import com.eldercare.robot.ui.theme.ElderCareTokens

/**
 * 安伴公开浏览主页（先浏览后登录）：打开应用即可浏览公开介绍、服务、健康科普与下载说明。
 * 未登录不请求、不展示任何个人数据；点击关键功能时提示登录，登录成功后按原目标直达。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    largeText: Boolean,
    onToggleLargeText: (Boolean) -> Unit,
    onOpenLogin: (String?) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val tokens = ElderCareTokens
    var pendingLabel by remember { mutableStateOf<String?>(null) }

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
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "安伴",
                                color = Color.White,
                                fontSize = (26 * if (largeText) 1.12f else 1f).sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text("智慧养老服务 · 公开浏览", color = Color.White.copy(alpha = 0.92f), fontSize = 15.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "先看看服务与科普，需要查个人数据时再登录。",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(12.dp))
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
                BrowseSectionCard(title = "关于安伴", subtitle = "面向长辈与家属的智慧养老服务") {
                    Text(
                        "安伴连接社区养老服务站、长辈、家属与护理人员，提供服务预约、健康记录、亲情通话与语音问答。" +
                            "未登录时仅展示公开介绍，不涉及任何个人健康或订单信息。",
                        style = MaterialTheme.typography.bodyLarge,
                        color = tokens.Ink,
                        lineHeight = 25.sp,
                    )
                }

                BrowseSectionCard(title = "服务内容", subtitle = "由所属服务站提供") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("· 上门服务预约与订单查询（助浴、康复按摩、上门测血压）", style = MaterialTheme.typography.bodyLarge, color = tokens.Ink)
                        Text("· 血压、血糖、血氧、体温、心率健康记录", style = MaterialTheme.typography.bodyLarge, color = tokens.Ink)
                        Text("· 亲情通话入口与家属联系", style = MaterialTheme.typography.bodyLarge, color = tokens.Ink)
                        Text("· AI 语音查健康数据", style = MaterialTheme.typography.bodyLarge, color = tokens.Ink)
                    }
                }

                BrowseSectionCard(title = "健康科普", subtitle = "日常监测参考阈值") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("血压 140/90 mmHg、空腹血糖 7.0 mmol/L、餐后血糖 10.0 mmol/L", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                        Text("血氧 95%、体温 37.5℃、心率 100 次/分", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                        Text("非医疗诊断，不作为诊疗依据；异常请及时联系医护人员。", style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
                    }
                }

                BrowseSectionCard(title = "下载说明", subtitle = "四个应用各司其职") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("安伴：长辈本人使用，查健康、亲情通话与语音问答", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                        Text("安伴健康：血压计模拟测量与指标上报", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                        Text("安伴服务：家属与护理员预约下单、任务处理", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                        Text("安伴管家：服务站后台管理", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                        Text("请从官网下载页获取对应安装包与版本记录。", style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(width = 4.dp, height = 22.dp).background(tokens.Brand2, RoundedCornerShape(2.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("关键功能 · 登录后使用", style = MaterialTheme.typography.titleMedium, color = tokens.Ink)
                }

                BrowseEntryCard(
                    icon = Icons.Default.FavoriteBorder,
                    title = "健康记录",
                    subtitle = "登录后查看绑定长辈的健康记录",
                    iconTint = tokens.Brand,
                    iconBackground = tokens.Soft,
                ) { pendingLabel = "健康记录" }

                BrowseEntryCard(
                    icon = Icons.Default.Mic,
                    title = "AI 语音查数据",
                    subtitle = "登录后语音查询绑定长辈的健康数据",
                    iconTint = tokens.Brand,
                    iconBackground = tokens.Soft,
                ) { pendingLabel = "AI 语音查数据" }

                BrowseEntryCard(
                    icon = Icons.Filled.Call,
                    title = "亲情通话",
                    subtitle = "登录后点选家属并发起通话入口",
                    iconTint = tokens.Warn,
                    iconBackground = tokens.WarnSoft,
                ) { pendingLabel = "亲情通话" }

                PrimaryButton("手机号登录", onClick = { pendingLabel = "手机号登录" })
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
                    "未登录不展示个人数据 · 登录后直达原功能",
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                    textAlign = TextAlign.Center,
                    color = tokens.Muted,
                    fontSize = 15.sp,
                )
            }
        }
    }

    val target = pendingLabel
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingLabel = null },
            title = { Text("登录后继续使用", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    if (target == "手机号登录") {
                        "登录顺序统一为先输入手机号与验证码完成身份验证，再选择机构；完成后可使用健康记录、亲情通话、AI 语音查数据等个人功能。"
                    } else {
                        "「$target」需要登录后查看个人数据。请先输入手机号与验证码完成身份验证，再选择机构；完成后将自动直达该功能，不会丢失当前选择。"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 24.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val action = when (target) {
                            "健康记录" -> "health"
                            "AI 语音查数据" -> "voice"
                            "亲情通话" -> "call"
                            else -> null
                        }
                        pendingLabel = null
                        onOpenLogin(action)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.Brand),
                ) { Text("去登录", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLabel = null }) { Text("先浏览", fontSize = 20.sp) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseSectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    val tokens = ElderCareTokens
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.CardRadius),
        border = BorderStroke(1.dp, tokens.Line),
        colors = CardDefaults.cardColors(containerColor = tokens.Card),
    ) {
        Column(Modifier.padding(tokens.CardPadding)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = tokens.BrandDark, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseEntryCard(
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
        modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp),
        shape = RoundedCornerShape(tokens.CardRadius),
        border = BorderStroke(1.dp, tokens.Line),
        colors = CardDefaults.cardColors(containerColor = tokens.Card),
    ) {
        Row(
            modifier = Modifier.padding(tokens.CardPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(52.dp).background(iconBackground, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = tokens.Ink)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = tokens.Muted)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = tokens.Muted, modifier = Modifier.size(26.dp))
        }
    }
}
