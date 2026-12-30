package com.eldercare.robot

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.Executors

class VoiceAssistantActivity : AppCompatActivity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_voice)

        val input = findViewById<EditText>(R.id.voiceInput)
        val resultText = findViewById<TextView>(R.id.voiceResultText)
        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnTextQuery).setOnClickListener { query(input.text.toString()) }
        findViewById<Button>(R.id.btnSpeak).setOnClickListener { startListening(resultText) }

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setLanguage(Locale.CHINA)
            }
        }
    }

    private fun startListening(resultText: TextView) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1001)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            resultText.text = "设备不支持语音识别，请使用下方文本查询兜底。"
            return
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        }
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                resultText.text = "正在聆听，请说「帮我查一下上次量的血压」..."
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) {
                    findViewById<EditText>(R.id.voiceInput).setText(text)
                    query(text)
                }
            }
            override fun onError(error: Int) {
                resultText.text = "语音识别失败（$error），请使用文本输入兜底查询。"
            }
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

    private fun query(text: String) {
        val resultText = findViewById<TextView>(R.id.voiceResultText)
        if (text.isBlank()) {
            resultText.text = "请输入或说出查询内容"
            return
        }
        resultText.text = "正在查询后端..."
        executor.execute {
            try {
                val body = JSONObject().apply {
                    put("text", text)
                    put("elderUserId", 1)
                }
                val data = ApiClient.post("/voice/query", body)
                if (data.optString("intent") == "LATEST_BLOOD_PRESSURE") {
                    HealthCacheStore.saveLatestBpFromJson(this@VoiceAssistantActivity, data)
                }
                val answer = data.optString("answer")
                mainHandler.post {
                    resultText.text = "【播报】$answer\n【意图】${data.optString("intent")}"
                    tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "eldercare-voice")
                }
            } catch (e: Exception) {
                val cached = HealthCacheStore.loadLatestBp(this@VoiceAssistantActivity)
                val wantsBp = text.contains("血压") || text.contains("高压") || text.contains("低压")
                val offlineAnswer = if (wantsBp && cached != null) HealthCacheStore.formatOfflineAnswer(cached) else null
                mainHandler.post {
                    if (offlineAnswer != null) {
                        resultText.text = "【离线播报】$offlineAnswer\n【说明】后端连接失败：${e.message}"
                        tts?.speak(offlineAnswer, TextToSpeech.QUEUE_FLUSH, null, "eldercare-voice")
                        Toast.makeText(this@VoiceAssistantActivity, "后端不可用，已播报本机离线缓存", Toast.LENGTH_LONG).show()
                    } else {
                        resultText.text = "查询失败：${e.message}（无可用离线缓存，未使用假数据替代）"
                        Toast.makeText(this@VoiceAssistantActivity, "无法连接后端 API", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        executor.shutdownNow()
        super.onDestroy()
    }
}
