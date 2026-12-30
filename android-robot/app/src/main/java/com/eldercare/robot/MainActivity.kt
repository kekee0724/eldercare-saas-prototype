package com.eldercare.robot

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val statusText = findViewById<TextView>(R.id.statusText)
        val btnCall = findViewById<Button>(R.id.btnCall)
        val btnHealth = findViewById<Button>(R.id.btnHealth)
        val btnVoice = findViewById<Button>(R.id.btnVoice)

        // 防误触 1：关键操作点击后弹出二次确认大按钮对话框
        fun confirmCall() {
            AlertDialog.Builder(this)
                .setTitle(R.string.call_confirm_title)
                .setMessage(R.string.call_confirm_msg)
                .setPositiveButton(R.string.confirm) { _, _ ->
                    statusText.text = "亲情通话为演示入口占位：未接通真实通话（防误触确认已生效）。"
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }

        // 防误触 2：长按 2 秒同样触发二次确认，并抑制随后的一次点击
        var holdRunnable: Runnable? = null
        var longPressed = false
        btnCall.setOnTouchListener { v, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    longPressed = false
                    holdRunnable = Runnable {
                        longPressed = true
                        confirmCall()
                    }
                    v.postDelayed(holdRunnable, 2000)
                    false
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    holdRunnable?.let { v.removeCallbacks(it) }
                    longPressed
                }
                else -> false
            }
        }
        btnCall.setOnClickListener { if (!longPressed) confirmCall() }

        btnHealth.setOnClickListener { startActivity(Intent(this, HealthRecordActivity::class.java)) }
        btnVoice.setOnClickListener { startActivity(Intent(this, VoiceAssistantActivity::class.java)) }

        executor.execute {
            try {
                val ping = ApiClient.get("/system/ping")
                mainHandler.post {
                    statusText.text = "后端已连接 · ${ping.optString("mysql")} · ${ping.optString("redis")}"
                }
            } catch (e: Exception) {
                mainHandler.post {
                    statusText.text = "后端未连接：${e.message}。请启动 Spring Boot + MySQL/Redis。"
                }
            }
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
