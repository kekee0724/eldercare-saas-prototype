package com.eldercare.robot.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eldercare.robot.ui.theme.ElderCareTokens
import com.eldercare.robot.viewmodel.VoiceViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceScreen(
    onBack: () -> Unit,
    viewModel: VoiceViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.ui.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("帮我查一下上次量的血压") }
    val tokens = ElderCareTokens

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    DisposableEffect(Unit) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.setLanguage(Locale.CHINA)
        }
        onDispose {
            recognizer?.destroy()
            tts?.shutdown()
        }
    }

    val runQuery: (String) -> Unit = { text ->
        viewModel.ask(text) { answer -> tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "eldercare-voice") }
    }

    val startListening = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            viewModel.setHint("请先允许使用麦克风，再点说话按钮")
        } else if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            viewModel.setHint("这台设备暂不支持语音识别，请直接用下方文字查询")
        } else {
            if (recognizer == null) recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = viewModel.setListening(true)
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    viewModel.setListening(false)
                    if (!spoken.isNullOrBlank()) {
                        input = spoken
                        runQuery(spoken)
                    } else {
                        viewModel.setHint("没听清楚，请再说一次，或用下方文字查询")
                    }
                }
                override fun onError(error: Int) = viewModel.setHint("没听清楚，请再说一次，或用下方文字查询")
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer?.startListening(intent)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else viewModel.setHint("未开启麦克风，请直接用下方文字查询")
    }

    Scaffold(
        containerColor = tokens.Bg,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("AI 语音助手", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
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
                "说出「帮我查一下上次量的血压」或「健康摘要」，也可以直接打字查询",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.Muted,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.CardRadius),
                colors = CardDefaults.cardColors(containerColor = tokens.Soft),
            ) {
                Text(
                    "AI 生成说明：回答由规则与关键词解析生成，数值来自真实演示健康档案，非医疗诊断",
                    modifier = Modifier.padding(tokens.CardPadding),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.BrandDark,
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .background(
                            if (state.listening) tokens.Brand2 else tokens.Brand,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (state.listening) Icons.Default.GraphicEq else Icons.Default.Mic,
                        contentDescription = "点击说话",
                        tint = Color.White,
                        modifier = Modifier.size(52.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    enabled = !state.busy,
                    shape = RoundedCornerShape(tokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.Brand),
                ) {
                    Text(if (state.listening) "正在聆听…" else "点我说话", fontSize = 22.sp)
                }
            }

            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("也可以直接输入查询内容", fontSize = 16.sp) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = RoundedCornerShape(tokens.CardRadius),
                singleLine = false,
            )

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

            Text(state.hint, style = MaterialTheme.typography.labelMedium, color = tokens.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.CardRadius),
                colors = CardDefaults.cardColors(
                    containerColor = if (state.offline && state.answer.isNotBlank()) tokens.WarnSoft else tokens.Soft,
                ),
            ) {
                Column(Modifier.padding(tokens.CardPadding)) {
                    Text("AI 回答", style = MaterialTheme.typography.titleMedium, color = tokens.BrandDark)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        state.answer.ifBlank { "AI 回答会显示在这里，并为您读出声音" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = tokens.Ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("AI 生成说明：规则与关键词解析，数值来自真实演示档案，非医疗诊断", style = MaterialTheme.typography.labelMedium, color = tokens.BrandDark)
                    Spacer(Modifier.height(4.dp))
                    Text("模拟测量·演示数据·非医疗诊断", style = MaterialTheme.typography.labelMedium, color = tokens.Warn)
                }
            }
        }
    }
}
