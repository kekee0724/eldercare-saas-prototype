package com.eldercare.robot

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * 轻量 HTTP 客户端：直接调用后端 Spring Boot REST API。
 * 默认 10.0.2.2 为 Android 模拟器访问宿主机地址，真机请改为电脑局域网 IP。
 */
object ApiClient {
    @Volatile
    var baseUrl: String = "http://10.0.2.2:8081/api"

    fun get(path: String): JSONObject = raw("GET", path, null).getJSONObject("data")

    fun getArray(path: String): JSONArray = raw("GET", path, null).getJSONArray("data")

    fun post(path: String, body: JSONObject): JSONObject = raw("POST", path, body).getJSONObject("data")

    private fun raw(method: String, path: String, body: JSONObject?): JSONObject {
        val url = URL(baseUrl.trimEnd('/') + path)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("Accept", "application/json")
        if (body != null) {
            conn.doOutput = true
            val out: OutputStream = conn.outputStream
            out.write(body.toString().toByteArray(StandardCharsets.UTF_8))
            out.flush()
            out.close()
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
            val envelope = JSONObject(text)
            if (code !in 200..299 || envelope.optInt("code", -1) != 0) {
                throw IllegalStateException(envelope.optString("message", "后端返回异常：$code"))
            }
            envelope
        } finally {
            conn.disconnect()
        }
    }
}
