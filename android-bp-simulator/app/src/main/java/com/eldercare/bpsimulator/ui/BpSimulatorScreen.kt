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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eldercare.bpsimulator.R
import com.eldercare.bpsimulator.logic.BpSimulatorLogic
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.BpLevel
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.MeasurementPhase

@Composable
fun BpSimulatorScreen(viewModel: BpViewModel) {
    val state by viewModel.state.collectAsState()
    val level = BpSimulatorLogic.classify(state.systolic, state.diastolic)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AnbanColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BrandHeader()

        LcdCard(state = state, level = level)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { viewModel.startMeasurement() },
                enabled = !state.busy,
                modifier = Modifier
                    .weight(1f)
                    .height(60.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AnbanColors.Primary),
            ) {
                Text("开始测量并上报", fontSize = 19.sp, fontWeight = FontWeight.Bold)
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

        state.error?.let { message ->
            ErrorCard(message = message, onDismiss = { viewModel.dismissError() })
        }
        state.statusMessage?.let { message ->
            InfoCard(message = message)
        }

        SectionCard(title = "演示对象与设备") {
            Text("测量老人", fontSize = 15.sp, color = AnbanColors.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BpSimulatorLogic.elders.forEach { elder ->
                    ChoiceButton(
                        label = elder.name,
                        selected = state.elderId == elder.id,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.selectElder(elder.id) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("演示血压计", fontSize = 15.sp, color = AnbanColors.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BpSimulatorLogic.devices.forEach { device ->
                    ChoiceButton(
                        label = device.id,
                        selected = state.deviceId == device.id,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.selectDevice(device.id) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("上报通道（演示标记）", fontSize = 15.sp, color = AnbanColors.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ChoiceButton(
                    label = "HTTP",
                    selected = state.protocol == "HTTP",
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.selectProtocol("HTTP") },
                )
                ChoiceButton(
                    label = "模拟 MQTT",
                    selected = state.protocol == "MQTT",
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.selectProtocol("MQTT") },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "通道仅影响演示记录标记，均经公网接口完成上报；本机不直连设备。",
                fontSize = 13.sp,
                color = AnbanColors.Muted,
            )
        }

        SectionCard(title = "测量数值（可预设或自定义）") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BpSimulatorLogic.presets.forEach { preset ->
                    ChoiceButton(
                        label = "${preset.label}\n${preset.systolic}/${preset.diastolic}",
                        selected = state.systolic == preset.systolic && state.diastolic == preset.diastolic && state.heartRate == preset.heartRate,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.applyPreset(preset) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            SliderRow(
                label = "收缩压（高压）",
                value = state.systolic,
                range = 60..250,
                unit = "毫米汞柱",
                onChange = viewModel::setSystolic,
            )
            SliderRow(
                label = "舒张压（低压）",
                value = state.diastolic,
                range = 40..180,
                unit = "毫米汞柱",
                onChange = viewModel::setDiastolic,
            )
            SliderRow(
                label = "心率",
                value = state.heartRate,
                range = 30..220,
                unit = "次/分",
                onChange = viewModel::setHeartRate,
            )
        }

        state.result?.let { result ->
            SectionCard(title = "本次上报结果") {
                val alert = result.alert
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (alert == null) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (alert == null) AnbanColors.Normal else AnbanColors.High,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = alert?.title ?: "已记录，未触发演示阈值提醒",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (alert == null) AnbanColors.Normal else AnbanColors.High,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "数据来源：血压计 · 上报数值 ${result.record?.systolic ?: state.systolic}/${
                        result.record?.diastolic ?: state.diastolic
                    } 毫米汞柱，心率 ${result.record?.heartRate ?: state.heartRate} 次/分",
                    fontSize = 15.sp,
                    color = AnbanColors.Text,
                )
                alert?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "家属站内通知记录 ${it.notificationIds?.size ?: 0} 条（仅站内记录，非真实推送）",
                        fontSize = 14.sp,
                        color = AnbanColors.Muted,
                    )
                }
            }
        }

        SectionCard(title = "AI 语音查血压") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("测量完成自动语音播报", fontSize = 15.sp, color = AnbanColors.Text)
                    Text("使用设备语音合成朗读演示结果", fontSize = 13.sp, color = AnbanColors.Muted)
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
                            state.voiceDisclaimer ?: "AI 生成说明：演示数据全虚构，非医疗诊断依据",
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
                "演示边界：老人、设备与数值全虚构；充气动画为手机端模拟，告警仅落家属站内通知记录，非真实推送，非医疗诊断依据。",
                fontSize = 13.sp,
                color = Color(0xFF8A5A00),
                modifier = Modifier.padding(14.dp),
                lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun BrandHeader() {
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
            Text("安伴 · 模拟血压计", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = AnbanColors.PrimaryDark)
            Text("智慧养老服务 · 演示设备", fontSize = 13.sp, color = AnbanColors.Muted)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFFE6F4F1))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text("演示模式", fontSize = 12.sp, color = AnbanColors.PrimaryDark, fontWeight = FontWeight.Bold)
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
                    "血压计读数",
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
                Text(
                    "${state.systolic}",
                    fontSize = 62.sp,
                    fontWeight = FontWeight.Bold,
                    color = AnbanColors.LcdText,
                    lineHeight = 68.sp,
                )
                Text("/", fontSize = 42.sp, color = AnbanColors.LcdText.copy(alpha = 0.65f), modifier = Modifier.padding(bottom = 8.dp))
                Text(
                    "${state.diastolic}",
                    fontSize = 62.sp,
                    fontWeight = FontWeight.Bold,
                    color = AnbanColors.LcdText,
                    lineHeight = 68.sp,
                )
                Text(" 毫米汞柱", fontSize = 14.sp, color = AnbanColors.LcdText.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 10.dp))
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("心率 ${state.heartRate} 次/分", fontSize = 16.sp, color = AnbanColors.LcdText)
                Text(level.label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = levelColor(level))
            }
            Spacer(Modifier.height(12.dp))
            CuffVisual(progress = state.progress, phase = state.phase)
            Spacer(Modifier.height(8.dp))
            Text(
                if (state.phase == MeasurementPhase.INFLATING || state.phase == MeasurementPhase.DEFLATING) {
                    "模拟 ${(BpSimulatorLogic.MEASURE_DURATION_MS * (1f - state.progress) / 1000).toInt()} 秒后完成并上报"
                } else if (state.phase == MeasurementPhase.COMPLETE) {
                    "测量已完成并上报，可再次测量"
                } else {
                    "选择预设或滑块数值后，点下方按钮开始模拟测量"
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
        // 袖带充气波纹：随进度向外扩展
        if (active) {
            val waveRadius = radius * (0.55f + 0.35f * ((fill * 4f) % 1f))
            drawCircle(
                color = Color(0xFF5EEAD4).copy(alpha = 0.25f),
                radius = waveRadius,
            )
        }
        drawCircle(
            color = ringColor,
            radius = 10.dp.toPx(),
        )
    }
    Spacer(Modifier.height(4.dp))
    Text(
        "袖带充气演示 · ${(fill * 100).toInt()}%",
        fontSize = 12.sp,
        color = AnbanColors.LcdText.copy(alpha = 0.7f),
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
private fun SliderRow(
    label: String,
    value: Int,
    range: IntRange,
    unit: String,
    onChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 15.sp, color = AnbanColors.Text)
            Text("$value $unit", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AnbanColors.PrimaryDark)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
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
private fun ErrorCard(message: String, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, fontSize = 15.sp, color = AnbanColors.Critical, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onDismiss, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
                Text("知道了", fontSize = 13.sp)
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
