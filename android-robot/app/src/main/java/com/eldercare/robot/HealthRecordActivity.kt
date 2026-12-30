package com.eldercare.robot

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import java.util.concurrent.Executors

class HealthRecordActivity : AppCompatActivity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_health)

        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnRefresh).setOnClickListener { load() }
        load()
    }

    private fun load() {
        val latestText = findViewById<TextView>(R.id.latestBpText)
        val container = findViewById<LinearLayout>(R.id.recordContainer)
        latestText.text = "正在读取最近血压..."
        container.removeAllViews()

        executor.execute {
            try {
                val latest = ApiClient.get("/health/elder/1/latest-blood-pressure")
                val list = ApiClient.getArray("/health/records?elderUserId=1&limit=8")
                HealthCacheStore.saveLatestBpFromJson(this@HealthRecordActivity, latest)
                mainHandler.post {
                    latestText.text = "最近一次血压：${latest.optInt("systolic")} / ${latest.optInt("diastolic")} mmHg\n" +
                        "测量时间：${latest.optString("measuredAt")}"
                    for (i in 0 until list.length()) {
                        val item = list.getJSONObject(i)
                        val type = when (item.optString("recordType")) {
                            "BLOOD_PRESSURE" -> "血压"
                            "HEART_RATE" -> "心率"
                            else -> "血糖"
                        }
                        val value = when (item.optString("recordType")) {
                            "BLOOD_PRESSURE" -> "${item.optInt("systolic")} / ${item.optInt("diastolic")} mmHg"
                            "HEART_RATE" -> "${item.optInt("heartRate")} 次/分"
                            else -> "${item.optDouble("glucoseValue")} mmol/L"
                        }
                        val tv = TextView(this).apply {
                            text = "$type：$value\n${item.optString("measuredAt")} · ${item.optString("source")}"
                            textSize = 24f
                            setTextColor(0xFF142422.toInt())
                            setBackgroundColor(0xFFF5F9F8.toInt())
                            gravity = Gravity.START
                            setPadding(24, 24, 24, 24)
                        }
                        container.addView(tv, LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = 16 })
                    }
                }
            } catch (e: Exception) {
                val cached = HealthCacheStore.loadLatestBp(this@HealthRecordActivity)
                mainHandler.post {
                    if (cached != null) {
                        latestText.text = "【离线缓存】最近一次血压：${cached.systolic} / ${cached.diastolic} mmHg\n" +
                            "测量时间：${cached.measuredAt}\n本机缓存时间：${cached.cachedAt}\n" +
                            "（后端暂不可用，展示最近一次真实缓存，非实时数据、未使用假数据）"
                        Toast.makeText(this@HealthRecordActivity, "后端不可用，已显示离线缓存", Toast.LENGTH_LONG).show()
                    } else {
                        latestText.text = "读取失败：${e.message}（无离线缓存，未使用假数据替代）"
                        Toast.makeText(this@HealthRecordActivity, "后端连接失败，请检查服务", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
