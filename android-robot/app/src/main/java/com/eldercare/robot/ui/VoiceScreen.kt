package com.eldercare.robot.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eldercare.robot.ui.theme.ElderCareTokens
import com.eldercare.robot.viewmodel.VoiceViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

private const val MAX_RECORD_SECONDS = 30

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceScreen(
    onBack: () -> Unit,
    elderName: String = "演示长辈",
    viewModel: VoiceViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val tokens = ElderCareTokens

    var input by remember { mutableStateOf("帮我查一下上次量的血压") }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    var usingSystemSpeech by remember { mutableStateOf(false) }
    var listeningStartAt by remember { mutableStateOf(0L) }
    var permissionRequested by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.setLanguage(Locale.CHINA)
        }
        onDispose {
            try { recorder?.stop() } catch (_: Exception) {}
            try { recorder?.release() } catch (_: Exception) {}
            audioFile?.delete()
            try { recognizer?.destroy() } catch (_: Exception) {}
            tts?.shutdown()
        }
    }

    // 从系统设置返回后自动复核麦克风权限，避免回到页面仍显示过期提示
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (granted && viewModel.ui.value.permissionHint != null) {
                    viewModel.setHint("麦克风权限已开启，请点「点我说话」开始")
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val stopRecorder = {
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
    }

    val runQuery: (String) -> Unit = { text ->
        viewModel.ask(text) { answer -> tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "eldercare-voice") }
    }

    val finishAudioCapture: () -> Unit = {
        if (state.phase == VoiceViewModel.VoicePhase.RECORDING && !usingSystemSpeech) {
            viewModel.setProcessing("正在上传录音并尝试转写…")
            stopRecorder()
            val file = audioFile
            audioFile = null
            if (file != null && file.length() > 0) {
                scope.launch {
                    try {
                        val asr = viewModel.uploadAudio(file)
                        val transcript = asr.transcript
                        if (!transcript.isNullOrBlank()) {
                            input = transcript
                            runQuery(transcript)
                        } else {
                            viewModel.setAsrUnavailable(
                                asr.message ?: "语音转写未成功，可打字输入")
                        }
                    } finally {
                        file.delete()
                    }
                }
            } else {
                file?.delete()
                viewModel.setAsrUnavailable("没有录到声音，请再说一次，或打字输入")
            }
        }
    }

    val cancelVoice: () -> Unit = {
        if (usingSystemSpeech) {
            try { recognizer?.stopListening() } catch (_: Exception) {}
            try { recognizer?.cancel() } catch (_: Exception) {}
        }
        stopRecorder()
        val stale = audioFile
        audioFile = null
        stale?.delete()
        usingSystemSpeech = false
        viewModel.cancelRecording()
    }

    val startSystemSpeech = {
        usingSystemSpeech = true
        listeningStartAt = SystemClock.elapsedRealtime()
        viewModel.startVoiceCapture("system")
        if (recognizer == null) recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listeningStartAt = SystemClock.elapsedRealtime()
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1f)
                val elapsed = ((SystemClock.elapsedRealtime() - listeningStartAt) / 1000).toInt()
                viewModel.updateRecording(elapsed, normalized)
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onResults(results: Bundle?) {
                usingSystemSpeech = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    input = spoken
                    runQuery(spoken)
                } else {
                    viewModel.setHint("没听清楚，请再说一次，或用下方文字查询")
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onError(error: Int) {
                usingSystemSpeech = false
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    viewModel.setPermissionDenied(false)
                } else {
                    val message = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "没听清楚，请再说一次，或用下方文字查询"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "系统语音识别网络不可用，可打字输入"
                        else -> "当前设备不支持语音识别，可打字输入"
                    }
                    viewModel.setAsrUnavailable(message)
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        val started = try {
            recognizer?.startListening(intent)
            true
        } catch (_: Exception) {
            false
        }
        if (!started) {
            usingSystemSpeech = false
            viewModel.setAsrUnavailable("当前设备不支持语音识别，可打字输入")
        }
    }

    // 无系统语音识别时：录 m4a 上传服务端本地 whisper 转写（音频转写后服务端即删）
    val startRecorder = {
        usingSystemSpeech = false
        val file = File(context.cacheDir, "voice-${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        val started = try {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(16000)
            rec.setAudioChannels(1)
            rec.setAudioEncodingBitRate(64000)
            rec.setMaxDuration(MAX_RECORD_SECONDS * 1000)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            true
        } catch (_: Exception) {
            try { rec.release() } catch (_: Exception) {}
            file.delete()
            false
        }
        if (started) {
            recorder = rec
            audioFile = file
            listeningStartAt = SystemClock.elapsedRealtime()
            viewModel.startVoiceCapture("server")
        } else {
            viewModel.setAsrUnavailable("录音启动失败，请在下方打字查询")
        }
    }

    var startVoice: () -> Unit = {}
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.setHint("麦克风权限已开启，请点「点我说话」开始")
        } else {
            val activity = context as? Activity
            val permanent = permissionRequested && activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
            viewModel.setPermissionDenied(permanent)
        }
    }
    startVoice = {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            permissionRequested = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else if (SpeechRecognizer.isRecognitionAvailable(context)) {
            startSystemSpeech()
        } else {
            // 无系统识别：录音上传服务端本地 whisper 转写；失败时再诚实降级打字
            startRecorder()
        }
    }

    // 录音波形与计时：系统识别用 onRmsChanged 振幅，录音上传用 MediaRecorder 实时振幅
    LaunchedEffect(state.phase, usingSystemSpeech) {
        if (state.phase != VoiceViewModel.VoicePhase.RECORDING) return@LaunchedEffect
        while (true) {
            val elapsed = ((SystemClock.elapsedRealtime() - listeningStartAt) / 1000).toInt()
            val amplitude = if (usingSystemSpeech) {
                viewModel.ui.value.amplitude
            } else {
                val max = try { recorder?.maxAmplitude ?: 0 } catch (_: Exception) { 0 }
                (max / 32768f).coerceIn(0.06f, 1f)
            }
            viewModel.updateRecording(elapsed, amplitude)
            if (!usingSystemSpeech && elapsed >= MAX_RECORD_SECONDS) {
                finishAudioCapture()
                break
            }
            delay(120)
        }
    }

    val recording = state.phase == VoiceViewModel.VoicePhase.RECORDING
    val statusLabel = when (state.phase) {
        VoiceViewModel.VoicePhase.RECORDING -> if (usingSystemSpeech) "系统语音识别中" else "正在录音"
        VoiceViewModel.VoicePhase.PROCESSING -> "正在处理"
        VoiceViewModel.VoicePhase.PERMISSION_DENIED -> "麦克风权限未开启"
        VoiceViewModel.VoicePhase.ASR_UNAVAILABLE -> "语音识别不可用"
        VoiceViewModel.VoicePhase.IDLE -> "准备就绪"
    }
    val fallbackActive = state.phase == VoiceViewModel.VoicePhase.PERMISSION_DENIED ||
        state.phase == VoiceViewModel.VoicePhase.ASR_UNAVAILABLE

    Scaffold(
        containerColor = tokens.Bg,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("AI 语音助手 · 查$elderName", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回首页", modifier = Modifier.size(30.dp))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = tokens.Card,
                    titleContentColor = tokens.BrandDark,
                    navigationIconContentColor = tokens.Brand,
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
            Text(
                "这里查的是${elderName}的健康数据：说出「帮我查一下上次量的血压」或「健康摘要」，也可以直接打字查询",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.Muted,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.CardRadius),
                colors = CardDefaults.cardColors(containerColor = tokens.Soft),
            ) {
                Text(
                    "AI 生成说明：DeepSeek 负责意图理解与回答组织，数值来自${elderName}的真实演示健康档案，非医疗诊断，不可用时降级规则引擎",
                    modifier = Modifier.padding(tokens.CardPadding),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.BrandDark,
                )
            }

            // 录音交互卡：状态明确 + 波形动画 + 计时 + 取消/完成
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.CardRadius),
                colors = CardDefaults.cardColors(containerColor = tokens.Card),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(tokens.CardPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        statusLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (recording) tokens.Brand2 else tokens.BrandDark,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .background(
                                if (recording) tokens.Brand2 else tokens.Brand,
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (recording) Icons.Default.GraphicEq else Icons.Default.Mic,
                            contentDescription = if (recording) "正在录音" else "点我说话",
                            tint = Color.White,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    VoiceWaveform(
                        amplitude = state.amplitude,
                        active = recording,
                        color = if (recording) tokens.Brand2 else tokens.Brand,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (recording) {
                            "%02d:%02d / 00:%02d".format(
                                state.elapsedSeconds / 60, state.elapsedSeconds % 60, MAX_RECORD_SECONDS)
                        } else {
                            "点按开始 · 最长 ${MAX_RECORD_SECONDS} 秒"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.BrandDark,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(14.dp))
                    if (recording) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = cancelVoice,
                                modifier = Modifier.weight(1f).height(62.dp),
                                shape = RoundedCornerShape(tokens.ButtonRadius),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.Warn),
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("取消", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                            if (!usingSystemSpeech) {
                                Button(
                                    onClick = finishAudioCapture,
                                    modifier = Modifier.weight(1f).height(62.dp),
                                    shape = RoundedCornerShape(tokens.ButtonRadius),
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.Brand),
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(24.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("完成", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (usingSystemSpeech) {
                            Text("系统识别中，说完自动出结果；也可点「取消」", style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
                        }
                    } else {
                        Button(
                            onClick = startVoice,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                            shape = RoundedCornerShape(tokens.ButtonRadius),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.Brand),
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("点我说话", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 权限拒绝：诚实说明 + 去系统设置引导
            if (state.phase == VoiceViewModel.VoicePhase.PERMISSION_DENIED) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    colors = CardDefaults.cardColors(containerColor = tokens.WarnSoft),
                ) {
                    Column(Modifier.fillMaxWidth().padding(tokens.CardPadding)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = tokens.Warn, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("麦克风权限未开启", style = MaterialTheme.typography.titleMedium, color = tokens.Warn)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            state.permissionHint ?: "未开启麦克风权限，录音无法启动。可去系统设置开启，或直接用文字查询",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.Ink,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(tokens.ButtonRadius),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.Warn),
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("去系统设置", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 无识别服务：诚实提示，不假装识别成功
            if (state.asrFallback != null && state.phase == VoiceViewModel.VoicePhase.ASR_UNAVAILABLE) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    colors = CardDefaults.cardColors(containerColor = tokens.WarnSoft),
                ) {
                    Column(Modifier.fillMaxWidth().padding(tokens.CardPadding)) {
                        Text("语音识别提示", style = MaterialTheme.typography.titleMedium, color = tokens.Warn)
                        Spacer(Modifier.height(6.dp))
                        Text(state.asrFallback ?: "", style = MaterialTheme.typography.bodyLarge, color = tokens.Ink)
                        Spacer(Modifier.height(6.dp))
                        Text("请在下方输入问题后点「查询并播报」，同样会得到 AI 回答与 AI 生成说明。", style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
                    }
                }
            }

            // 文字输入兜底（始终可用，权限/识别不可用时高亮）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (fallbackActive) Modifier.border(2.dp, tokens.Warn, RoundedCornerShape(tokens.CardRadius))
                        else Modifier
                    )
                    .padding(if (fallbackActive) 8.dp else 0.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("也可以直接输入查询内容", fontSize = 16.sp) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    shape = RoundedCornerShape(tokens.CardRadius),
                    singleLine = false,
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { runQuery(input) },
                    modifier = Modifier.fillMaxWidth().height(68.dp),
                    enabled = !state.busy,
                    shape = RoundedCornerShape(tokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.BrandDark),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(if (state.busy) "正在查询…" else "查询并播报", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text(state.hint, style = MaterialTheme.typography.labelMedium, color = tokens.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.CardRadius),
                colors = CardDefaults.cardColors(
                    containerColor = if (state.offline && state.answer.isNotBlank()) tokens.WarnSoft else tokens.Soft,
                ),
            ) {
                Column(Modifier.padding(tokens.CardPadding)) {
                    Text("${elderName}的 AI 回答", style = MaterialTheme.typography.titleMedium, color = tokens.BrandDark)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        state.answer.ifBlank { "AI 回答会显示在这里，并为您读出声音" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = tokens.Ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("AI 生成说明：DeepSeek 负责意图理解与回答组织，数值来自${elderName}的真实演示档案，非医疗诊断，不可用时降级规则引擎", style = MaterialTheme.typography.labelMedium, color = tokens.BrandDark)
                    Spacer(Modifier.height(4.dp))
                    Text("非医疗诊断", style = MaterialTheme.typography.labelMedium, color = tokens.Warn)
                }
            }
        }
    }
}

@Composable
private fun VoiceWaveform(amplitude: Float, active: Boolean, color: Color) {
    Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
        val bars = 28
        val step = size.width / bars
        val barWidth = step * 0.52f
        for (i in 0 until bars) {
            val idx = i.toFloat()
            val center = 1f - abs(idx - bars / 2f) / (bars / 2f)
            val wave = 0.35f + 0.65f * abs(sin(idx * 0.85f + amplitude * 10f))
            val height = if (active) size.height * (0.1f + 0.78f * amplitude * center * wave)
            else size.height * 0.07f
            val x = idx * step + (step - barWidth) / 2f
            drawLine(
                color = color,
                start = Offset(x, (size.height - height) / 2f),
                end = Offset(x, (size.height + height) / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}
