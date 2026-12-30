package com.eldercare.bpsimulator

import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.eldercare.bpsimulator.data.BpRepository
import com.eldercare.bpsimulator.ui.AnbanBpTheme
import com.eldercare.bpsimulator.ui.BpSimulatorScreen
import com.eldercare.bpsimulator.ui.BpViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.setLanguage(Locale.CHINA)
            }
        }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BpViewModel(BpRepository.create()) { text -> speak(text) } as T
            }
        }
        val viewModel = ViewModelProvider(this, factory)[BpViewModel::class.java]
        setContent {
            AnbanBpTheme {
                BpSimulatorScreen(viewModel)
            }
        }
    }

    private fun speak(text: String) {
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "anban-bp-demo")
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}
