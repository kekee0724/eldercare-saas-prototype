package com.eldercare.bpsimulator.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eldercare.bpsimulator.R
import com.eldercare.bpsimulator.logic.BpSimulatorLogic
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.BpLevel
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.CatalogSource
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.MeasurementPhase
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.Metric

@Composable
fun BpSimulatorScreen(
    viewModel: BpViewModel,
    onCheckUpdate: () -> Unit = {},
    onLogout: () -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    val level = if (state.metric == Metric.BLOOD_PRESSURE
        && state.systolic in BpSimulatorLogic.SYSTOLIC_RANGE
        && state.diastolic in BpSimulatorLogic.DIASTOLIC_RANGE) {
        BpSimulatorLogic.classify(state.systolic, state.diastolic)
    } else BpLevel.NORMAL

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AnbanColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BrandHeader(onCheckUpdate, onLogout)

        Text("选择测量指标", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AnbanColors.Text)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Metric.entries.forEach { metric ->
                ChoiceButton(
                    label = metric.label,
                    selected = state.metric == metric,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.selectMetric(metric) },
                )
            }
        }

        LcdCard(state = state, level = level)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { viewModel.startMeasurement() },
                enabled = !state.busy && state.validationError == null,
                modifier = Modifier
                    .weight(1f)
                    .height(60.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AnbanColors.Primary),
            ) {
                Text("一键测量并上报（${state.metric.label}）", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            if (state.busy && state.phase != MeasurementPhase.IDLE && state.phase != MeasurementPhase.COMPLETE) {
                OutlinedButton(
                    onClick = { viewModel.cancelMeasurement() },
                    modifier = Modifier
                        .weight(0.6f)
                        .height(60.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("取消", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        state.validationError?.let { message ->
            ErrorCard(message = message, onDismiss = null)
        }
        state.error?.let { message ->
            ErrorCard(
                message = message,
                onDismiss = { viewModel.dismissError() },
                onRetry = if (state.validationError == null) {
                    { viewModel.startMeasurement() }
                } else null,
            )
        }
        state.statusMessage?.let { message ->
            InfoCard(message = message)
        }

        SectionCard(title = "测量对象与设备") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (state.catalogSource == CatalogSource.LIVE) Color(0xFFE6F4F1) else Color(0xFFFFF7E6))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        state.catalogSource.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (state.catalogSource == CatalogSource.LIVE) AnbanColors.PrimaryDark else Color(0xFF8A5A00),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.catalogLoading) "正在读取目录…" else "来源：${state.catalogSource.label}",
                    fontSize = 12.sp,
                    color = AnbanColors.Muted,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { viewModel.refreshCatalog() },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text("刷新目录", fontSize = 12.sp)
                }
            }
            if (state.catalogNotice != null && state.catalogSource == CatalogSource.FALLBACK) {
                Spacer(Modifier.height(6.dp))
                Text(state.catalogNotice!!, fontSize = 12.sp, color = Color(0xFF8A5A00))
            }
            Spacer(Modifier.height(10.dp))
            Text("测量老人", fontSize = 15.sp, color = AnbanColors.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                state.elders.forEach { elder ->
                    ChoiceButton(
                        label = elder.name,
                        selected = state.elderId == elder.id,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.selectElder(elder.id) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("健康设备", fontSize = 15.sp, color = AnbanColors.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                state.devices.forEach { device ->
                    ChoiceButton(
                        label = "${device.id}\n${device.model}",
                        selected = state.deviceId == device.id,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.selectDevice(device.id) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("上报模式（先心跳，再上报）", fontSize = 15.sp, color = AnbanColors.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ChoiceButton(
                    label = "MQTT（默认·网关）",
                    selected = state.protocol == "MQTT",
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.selectProtocol("MQTT") },
                )
                ChoiceButton(
                    label = "HTTP（直连）",
                    selected = state.protocol == "HTTP",
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.selectProtocol("HTTP") },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                BpSimulatorLogic.deliveryExplanation(state.protocol),
                fontSize = 13.sp,
                color = AnbanColors.Muted,
                lineHeight = 18.sp,
            )
        }

        SectionCard(title = "${state.metric.label}数值（预设 / 滑块 / 步进 / 数字输入）") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BpSimulatorLogic.presetsOf(state.metric).forEach { preset ->
                    val selected = when (state.metric) {
                        Metric.BLOOD_PRESSURE -> state.systolic == preset.second && state.diastolic == preset.third
                        Metric.BLOOD_GLUCOSE -> state.glucose == preset.second
                        Metric.BLOOD_OXYGEN -> state.spo2 == preset.second
                        Metric.BODY_TEMPERATURE -> state.temperature == preset.second
                        Metric.HEART_RATE -> state.heartRate == preset.second
                    }
                    ChoiceButton(
                        label = "${preset.first}\n${BpSimulatorLogic.formatMetric(state.metric, preset.second)}",
                        selected = selected,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.applyPreset(preset.first) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            when (state.metric) {
                Metric.BLOOD_PRESSURE -> {
                    StepperSliderRow(
                        label = "收缩压（高压）", value = state.systolic, range = BpSimulatorLogic.SYSTOLIC_RANGE,
                        unit = "毫米汞柱", onTextChange = viewModel::setSystolicText,
                        onStep = { viewModel.step("systolic", it) },
                        onSliderChange = { viewModel.setValue("systolic", it) },
                    )
                    Spacer(Modifier.height(8.dp))
                    StepperSliderRow(
                        label = "舒张压（低压）", value = state.diastolic, range = BpSimulatorLogic.DIASTOLIC_RANGE,
                        unit = "毫米汞柱", onTextChange = viewModel::setDiastolicText,
                        onStep = { viewModel.step("diastolic", it) },
                        onSliderChange = { viewModel.setValue("diastolic", it) },
                    )
                    Spacer(Modifier.height(8.dp))
                    StepperSliderRow(
                        label = "心率", value = state.heartRate, range = BpSimulatorLogic.HEART_RATE_RANGE,
                        unit = "次/分", onTextChange = viewModel::setHeartRateText,
                        onStep = { viewModel.step("heartRate", it) },
                        onSliderChange = { viewModel.setValue("heartRate", it) },
                    )
                }
                Metric.BLOOD_GLUCOSE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ChoiceButton("空腹", state.glucoseContext == "FASTING", Modifier.weight(1f)) { viewModel.setGlucoseContext("FASTING") }
                        ChoiceButton("餐后", state.glucoseContext == "POSTPRANDIAL", Modifier.weight(1f)) { viewModel.setGlucoseContext("POSTPRANDIAL") }
                    }
                    Spacer(Modifier.height(8.dp))
                    StepperSliderRow(
                        label = "血糖（mmol/L）", value = state.glucose, range = BpSimulatorLogic.GLUCOSE_RANGE,
                        unit = "×0.1 mmol/L", onTextChange = { viewModel.setGlucoseText(it) },
                        onStep = { viewModel.step("glucose", it) },
                        onSliderChange = { viewModel.setValue("glucose", it) },
                    )
                }
                Metric.BLOOD_OXYGEN -> StepperSliderRow(
                    label = "血氧饱和度", value = state.spo2, range = BpSimulatorLogic.SPO2_RANGE,
                    unit = "%", onTextChange = viewModel::setSpo2Text,
                    onStep = { viewModel.step("spo2", it) },
                    onSliderChange = { viewModel.setValue("spo2", it) },
                )
                Metric.BODY_TEMPERATURE -> StepperSliderRow(
                    label = "体温（℃）", value = state.temperature, range = BpSimulatorLogic.TEMPERATURE_RANGE,
                    unit = "×0.1 ℃", onTextChange = { viewModel.setTemperatureText(it) },
                    onStep = { viewModel.step("temperature", it) },
                    onSliderChange = { viewModel.setValue("temperature", it) },
                )
                Metric.HEART_RATE -> StepperSliderRow(
                    label = "心率", value = state.heartRate, range = BpSimulatorLogic.HEART_RATE_RANGE,
                    unit = "次/分", onTextChange = viewModel::setHeartRateText,
                    onStep = { viewModel.step("heartRate", it) },
                    onSliderChange = { viewModel.setValue("heartRate", it) },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "非医疗诊断；各指标独立校验，越界或格式错误会提示且不能上报。",
                fontSize = 12.sp,
                color = AnbanColors.Muted,
            )
        }

        SectionCard(title = "定时自动上报（可选）") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("定时自动上报", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AnbanColors.Text)
                    Text(
                        if (state.autoReportEnabled) "已开启 · 每 ${state.autoReportIntervalMinutes} 分钟自动测量并上报一次"
                        else "已关闭 · 仅手动点击时上报",
                        fontSize = 13.sp,
                        color = if (state.autoReportEnabled) AnbanColors.PrimaryDark else AnbanColors.Muted,
                    )
                }
                Switch(checked = state.autoReportEnabled, onCheckedChange = viewModel::setAutoReportEnabled)
            }
            Spacer(Modifier.height(8.dp))
            Text("自动上报间隔", fontSize = 14.sp, color = AnbanColors.Muted)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BpSimulatorLogic.AUTO_REPORT_INTERVALS_MINUTES.forEach { minutes ->
                    ChoiceButton(
                        label = "$minutes 分钟",
                        selected = state.autoReportIntervalMinutes == minutes,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.setAutoReportInterval(minutes) },
                    )
                }
            }
            if (state.autoReportEnabled) {
                Spacer(Modifier.height(8.dp))
                val remain = state.nextAutoReportSeconds ?: 0
                Text(
                    "下次自动测量约 ${remain / 60} 分 ${remain % 60} 秒后；已自动上报 ${state.autoReportCount} 次。测量进行中会跳过本轮，关闭开关立即停止。",
                    fontSize = 13.sp,
                    color = AnbanColors.PrimaryDark,
                )
            }
        }

        state.result?.let { result ->
            SectionCard(title = "本次上报结果") {
                val alert = result.alert
                val notified = !alert?.notificationIds.isNullOrEmpty()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (alert == null) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (alert == null) AnbanColors.Normal else AnbanColors.High,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = alert?.title ?: "已记录，未触发阈值提醒",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (alert == null) AnbanColors.Normal else AnbanColors.High,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "数据来源：${com.eldercare.bpsimulator.data.BpRepository.metricLabel(state.metric.key)} · " +
                        "上报数值 ${result.record?.let { com.eldercare.bpsimulator.data.BpRepository.metricText(it) } ?: "暂无"}",
                    fontSize = 15.sp,
                    color = AnbanColors.Text,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "投递路径：${result.deliveryPath ?: "公网接口"}" +
                        (result.record?.source?.let { " · 记录标记 $it" } ?: ""),
                    fontSize = 13.sp,
                    color = AnbanColors.Muted,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (notified) {
                        val levelTip = if (level == BpLevel.CRITICAL) "显著高于阈值 · " else ""
                        "${levelTip}已通知家属：家属站内通知记录 ${alert!!.notificationIds!!.size} 条，仅站内记录，非真实推送"
                    } else {
                        "未触发家属通知（阈值规则：血压 140/90、血糖空腹 7.0/餐后 10.0、血氧 95%、体温 37.5℃、心率 100 次/分）"
                    },
                    fontSize = 14.sp,
                    color = if (notified) AnbanColors.High else AnbanColors.Muted,
                    lineHeight = 19.sp,
                )
                state.readback?.let { readback ->
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (readback.consistent) Color(0xFFE6F4F1) else Color(0xFFFFF7E6))
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "回读验证：${readback.text}",
                            fontSize = 14.sp,
                            color = if (readback.consistent) AnbanColors.PrimaryDark else Color(0xFF8A5A00),
                            lineHeight = 19.sp,
                        )
                    }
                }
            }
        }

        SectionCard(title = "AI 语音查血压") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("测量完成自动语音播报", fontSize = 15.sp, color = AnbanColors.Text)
                    Text("使用设备语音合成朗读测量结果", fontSize = 13.sp, color = AnbanColors.Muted)
                }
                Switch(checked = state.voiceEnabled, onCheckedChange = viewModel::setVoiceEnabled)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { viewModel.queryVoice() },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("AI 语音查血压", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            state.voiceAnswer?.let { answer ->
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFE6F4F1))
                        .padding(12.dp),
                ) {
                    Column {
                        Text("AI 回答", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AnbanColors.PrimaryDark)
                        Spacer(Modifier.height(4.dp))
                        Text(answer, fontSize = 16.sp, color = AnbanColors.Text)
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(color = Color(0xFFC7E3DE))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            state.voiceDisclaimer ?: "AI 生成说明：数值来自数据库查询，非医疗诊断依据",
                            fontSize = 13.sp,
                            color = AnbanColors.Muted,
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7E6)),
        ) {
            Text(
                "边界说明：充气加压与放气测量动画为手机端模拟；公网 MQTT Broker 只绑回环，手机不直连 MQTT TCP；告警仅落家属站内通知记录，非真实推送，非医疗诊断依据。",
                fontSize = 13.sp,
                color = Color(0xFF8A5A00),
                modifier = Modifier.padding(14.dp),
                lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun BrandHeader(onCheckUpdate: () -> Unit, onLogout: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Image(
            painter = painterResource(R.drawable.anban_brand_mark),
            contentDescription = "安伴图标",
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("安伴健康", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = AnbanColors.PrimaryDark)
            Text("智慧养老服务", fontSize = 13.sp, color = AnbanColors.Muted)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFFE6F4F1))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text("模拟模式", fontSize = 12.sp, color = AnbanColors.PrimaryDark, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            onClick = onCheckUpdate,
            modifier = Modifier.height(34.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text("检查更新", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.height(34.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text("退出", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LcdCard(state: BpUiState, level: BpLevel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = AnbanColors.Lcd),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "${state.metric.label}读数",
                    fontSize = 15.sp,
                    color = AnbanColors.LcdText.copy(alpha = 0.8f),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    state.phase.label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = levelColor(level),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.Bottom,
            ) {
                if (state.metric == Metric.BLOOD_PRESSURE) {
                    Text(
                        BpSimulatorLogic.displayOf(state.systolic).ifEmpty { "--" },
                        fontSize = 62.sp, fontWeight = FontWeight.Bold, color = AnbanColors.LcdText, lineHeight = 68.sp,
                    )
                    Text("/", fontSize = 42.sp, color = AnbanColors.LcdText.copy(alpha = 0.65f), modifier = Modifier.padding(bottom = 8.dp))
                    Text(
                        BpSimulatorLogic.displayOf(state.diastolic).ifEmpty { "--" },
                        fontSize = 62.sp, fontWeight = FontWeight.Bold, color = AnbanColors.LcdText, lineHeight = 68.sp,
                    )
                    Text(" ${state.metric.unit}", fontSize = 14.sp, color = AnbanColors.LcdText.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 10.dp))
                } else {
                    val raw = when (state.metric) {
                        Metric.BLOOD_GLUCOSE -> state.glucose
                        Metric.BLOOD_OXYGEN -> state.spo2
                        Metric.BODY_TEMPERATURE -> state.temperature
                        Metric.HEART_RATE -> state.heartRate
                        Metric.BLOOD_PRESSURE -> state.systolic
                    }
                    Text(
                        if (raw == BpSimulatorLogic.INVALID_INPUT) "--" else BpSimulatorLogic.formatMetric(state.metric, raw),
                        fontSize = 62.sp, fontWeight = FontWeight.Bold, color = AnbanColors.LcdText, lineHeight = 68.sp,
                    )
                    Text(" ${state.metric.unit}", fontSize = 16.sp, color = AnbanColors.LcdText.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 10.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (state.metric == Metric.BLOOD_PRESSURE)
                        "心率 ${BpSimulatorLogic.displayOf(state.heartRate).ifEmpty { "--" }} 次/分"
                    else "绑定长辈：${state.elders.firstOrNull { it.id == state.elderId }?.name ?: "长辈"}",
                    fontSize = 16.sp, color = AnbanColors.LcdText,
                )
                Text(if (state.metric == Metric.BLOOD_PRESSURE) level.label else "测量指标",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, color = levelColor(level))
            }
            Spacer(Modifier.height(12.dp))
            CuffVisual(progress = state.progress, phase = state.phase)
            Spacer(Modifier.height(8.dp))
            Text(
                when (state.phase) {
                    MeasurementPhase.INFLATING -> "充气加压中，约 ${BpSimulatorLogic.remainingSeconds(state.progress)} 秒后完成并上报"
                    MeasurementPhase.DEFLATING -> "放气测量中，约 ${BpSimulatorLogic.remainingSeconds(state.progress)} 秒后完成并上报"
                    MeasurementPhase.COMPLETE -> "测量已完成并上报，可再次测量"
                    MeasurementPhase.IDLE -> "选择预设或调整数值后，点「一键测量并上报」"
                },
                fontSize = 13.sp,
                color = AnbanColors.LcdText.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CuffVisual(progress: Float, phase: MeasurementPhase) {
    val active = phase == MeasurementPhase.INFLATING || phase == MeasurementPhase.DEFLATING
    val fill = if (phase == MeasurementPhase.COMPLETE) 1f else progress
    val ringColor = if (active) AnbanColors.Primary else if (phase == MeasurementPhase.COMPLETE) AnbanColors.Normal else AnbanColors.LcdText.copy(alpha = 0.25f)
    Canvas(modifier = Modifier.fillMaxWidth().height(104.dp)) {
        val radius = 38.dp.toPx()
        val stroke = 10.dp.toPx()
        drawArc(
            color = AnbanColors.LcdText.copy(alpha = 0.16f),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        if (fill > 0f) {
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * fill,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        if (active) {
            val waveRadius = radius * (0.55f + 0.35f * ((fill * 4f) % 1f))
            drawCircle(
                color = Color(0xFF5EEAD4).copy(alpha = 0.25f),
                radius = waveRadius,
            )
        }
        drawCircle(color = ringColor, radius = 10.dp.toPx())
    }
    val phaseLabel = when (phase) {
        MeasurementPhase.INFLATING -> "第一段 · 充气加压 3 秒"
        MeasurementPhase.DEFLATING -> "第二段 · 放气测量 2 秒"
        MeasurementPhase.COMPLETE -> "两段测量完成"
        MeasurementPhase.IDLE -> "充气加压 3 秒 → 放气测量 2 秒"
    }
    LinearProgressIndicator(
        progress = { fill },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
        color = ringColor,
        trackColor = AnbanColors.LcdText.copy(alpha = 0.16f),
    )
    Spacer(Modifier.height(4.dp))
    Text(
        "$phaseLabel · ${BpSimulatorLogic.phasePercent(progress)}%",
        fontSize = 12.sp,
        color = AnbanColors.LcdText.copy(alpha = 0.75f),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = AnbanColors.Card),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = AnbanColors.Text)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ChoiceButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) Color(0xFFE6F4F1) else Color.White,
            contentColor = if (selected) AnbanColors.PrimaryDark else AnbanColors.Text,
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) AnbanColors.Primary else Color(0xFFCBD5E1),
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 17.sp)
    }
}

@Composable
private fun StepperSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    unit: String,
    onTextChange: (String) -> Unit,
    onStep: (Int) -> Unit,
    onSliderChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 15.sp, color = AnbanColors.Text)
                Text("$unit · ${range.first}–${range.last}", fontSize = 12.sp, color = AnbanColors.Muted)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { onStep(-BpSimulatorLogic.STEP) },
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) {
                Text("−", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(4.dp))
            OutlinedTextField(
                value = BpSimulatorLogic.displayOf(value),
                onValueChange = onTextChange,
                modifier = Modifier.width(88.dp).height(48.dp),
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = AnbanColors.PrimaryDark,
                    textAlign = TextAlign.Center,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp),
            )
            Spacer(Modifier.width(4.dp))
            OutlinedButton(
                onClick = { onStep(BpSimulatorLogic.STEP) },
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) {
                Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
        Slider(
            value = BpSimulatorLogic.sliderValueOf(value, range),
            onValueChange = { onSliderChange(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / 2 - 1,
            colors = SliderDefaults.colors(
                thumbColor = AnbanColors.Primary,
                activeTrackColor = AnbanColors.Primary,
            ),
        )
    }
}

@Composable
private fun levelColor(level: BpLevel): Color = when (level) {
    BpLevel.NORMAL -> AnbanColors.Normal
    BpLevel.HIGH -> AnbanColors.High
    BpLevel.CRITICAL -> AnbanColors.Critical
    BpLevel.LOW -> AnbanColors.Low
}

@Composable
private fun ErrorCard(message: String, onDismiss: (() -> Unit)?, onRetry: (() -> Unit)? = null) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(message, fontSize = 15.sp, color = AnbanColors.Critical, lineHeight = 20.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onRetry != null) {
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.height(40.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    ) {
                        Text("重试上报", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (onDismiss != null) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.height(40.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    ) {
                        Text("知道了", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFE6F4F1))
            .padding(12.dp),
    ) {
        Text(message, fontSize = 15.sp, color = AnbanColors.PrimaryDark)
    }
}
