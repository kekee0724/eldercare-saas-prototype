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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eldercare.robot.data.HealthRecordDto
import com.eldercare.robot.data.UserFacingError
import com.eldercare.robot.ui.theme.ElderCareTokens
import com.eldercare.robot.viewmodel.HealthViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthScreen(
    onBack: () -> Unit,
    elderName: String = "演示长辈",
    viewModel: HealthViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val tokens = ElderCareTokens

    Scaffold(
        containerColor = tokens.Bg,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("${elderName}的健康记录", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回首页", modifier = Modifier.size(30.dp))
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.load() }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新", modifier = Modifier.size(28.dp))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = tokens.Card,
                    titleContentColor = tokens.BrandDark,
                    navigationIconContentColor = tokens.Brand,
                    actionIconContentColor = tokens.Brand,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
        ) {
            if (state.loading) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    colors = CardDefaults.cardColors(containerColor = tokens.Card),
                ) {
                    Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = tokens.Brand, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(16.dp))
                        Text("正在读取健康记录…", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            val latest = state.latest
            if (latest != null && latest.recordType == "BLOOD_PRESSURE") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    colors = CardDefaults.cardColors(containerColor = tokens.Soft),
                ) {
                    Column(Modifier.padding(tokens.CardPadding)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.MonitorHeart, contentDescription = null, tint = tokens.Brand, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("${elderName}的最近一次血压", style = MaterialTheme.typography.titleMedium, color = tokens.BrandDark)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "${latest.systolic ?: "-"} / ${latest.diastolic ?: "-"}",
                                fontSize = 44.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.BrandDark,
                                lineHeight = 50.sp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("mmHg", fontSize = 20.sp, color = tokens.BrandDark, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("测量时间：${UserFacingError.friendlyTime(latest.measuredAt)}", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                        Text("来源：${UserFacingError.friendlySource(latest.source, latest.recordType)}", style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
                        Spacer(Modifier.height(6.dp))
                        Text("非医疗诊断", style = MaterialTheme.typography.labelMedium, color = tokens.Warn)
                    }
                }
            }

            val banner = state.message
            if (!state.loading && banner != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    colors = CardDefaults.cardColors(containerColor = tokens.WarnSoft),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(banner, style = MaterialTheme.typography.bodyMedium, color = tokens.Warn, modifier = Modifier.weight(1f))
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 4.dp, height = 22.dp).background(tokens.Brand2, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(10.dp))
                Text("${elderName}的历史记录", style = MaterialTheme.typography.titleMedium, color = tokens.Ink)
            }

            if (!state.loading && state.records.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    colors = CardDefaults.cardColors(containerColor = tokens.Card),
                ) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("暂时没有可显示的健康记录", style = MaterialTheme.typography.bodyLarge, color = tokens.Ink)
                        Spacer(Modifier.height(12.dp))
                        androidx.compose.material3.Button(onClick = { viewModel.load() }) {
                            Text("再试一次", fontSize = 20.sp)
                        }
                    }
                }
            }

            state.records.filter { UserFacingError.hasDisplayValue(it) }.distinctBy { listOf(it.recordType, it.measuredAt, it.systolic, it.diastolic, it.heartRate, it.glucoseValue, it.spo2, it.temperature) }.forEach { item -> RecordCard(item) }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun RecordCard(record: HealthRecordDto) {
    val tokens = ElderCareTokens
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.CardRadius),
        border = BorderStroke(1.dp, tokens.Line),
        colors = CardDefaults.cardColors(containerColor = tokens.Card),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(tokens.Soft, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Favorite, contentDescription = null, tint = tokens.Brand, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(UserFacingError.friendlyRecordTitle(record.recordType), style = MaterialTheme.typography.titleMedium, color = tokens.Ink)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${UserFacingError.friendlyTime(record.measuredAt)} · ${UserFacingError.friendlySource(record.source, record.recordType)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.Muted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                UserFacingError.friendlyRecordValue(record),
                style = MaterialTheme.typography.titleMedium,
                color = tokens.BrandDark,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
        Text(
            "非医疗诊断",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.Warn,
        )
    }
}
