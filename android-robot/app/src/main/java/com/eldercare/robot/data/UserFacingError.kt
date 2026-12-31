package com.eldercare.robot.data

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** 面向老人的错误文案：只表达「连不上 / 稍后再试 / 服务站停用」，绝不暴露地址、端口、状态码或技术栈。 */
object UserFacingError {
    const val NETWORK_MESSAGE = "暂时连不上服务，请检查手机网络后稍后再试。"
    const val SLOW_MESSAGE = "服务响应有点慢，请稍等一下再点重试。"
    const val BUSY_MESSAGE = "现在查询的人有点多，请稍后再试。"
    const val GENERIC_MESSAGE = "刚才没查成功，请稍后再试。"
    const val OFFLINE_BANNER = "暂时连不上服务，下面显示上次看到的记录，不是最新结果。"
    const val SOURCE_REAL = "此提示来自真实服务校验"
    const val SOURCE_PREVIEW = "这是演示绑定流程预览"

    fun message(error: Throwable): String = when (error) {
        is SocketTimeoutException -> SLOW_MESSAGE
        is UnknownHostException -> NETWORK_MESSAGE
        is SSLException -> NETWORK_MESSAGE
        is IOException -> NETWORK_MESSAGE
        else -> GENERIC_MESSAGE
    }

    fun httpMessage(code: Int): String = when (code) {
        429 -> BUSY_MESSAGE
        in 500..599 -> "服务正在整理数据，请稍后再试。"
        401, 403 -> "登录状态已变化，请重新选择机构登录。"
        else -> GENERIC_MESSAGE
    }

    /** 后端友好文案直接透传；含技术细节的拒绝统一改写为老人能懂的话。 */
    fun friendlyApiError(code: Int?, message: String?): String {
        val raw = message.orEmpty()
        return when {
            raw.contains("暂时停止服务") -> ApiConstants.TENANT_DISABLED_MESSAGE
            raw.contains("验证码") || raw.contains("手机号") -> raw
            raw.contains("找不到这个机构") -> "找不到这个机构，请重新选择。"
            code == 429 -> BUSY_MESSAGE
            code == 403 -> "这个机构暂时不能进入，请重新选择机构登录。"
            code == 401 -> "登录已过期，请重新选择机构登录。"
            else -> GENERIC_MESSAGE
        }
    }

    fun requireSuccess(code: Int) {
        if (code != 0) throw IllegalStateException("服务返回异常")
    }

    fun friendlySource(source: String?, recordType: String? = null): String = when {
        source == null -> "健康设备"
        source.startsWith("IOT:") -> when (recordType) {
            "BLOOD_PRESSURE" -> "血压计"
            "HEART_RATE" -> "心率监测"
            "BLOOD_GLUCOSE" -> "血糖仪"
            "BLOOD_OXYGEN" -> "血氧仪"
            "BODY_TEMPERATURE" -> "体温计"
            else -> "健康设备"
        }
        source == "DEMO" -> "演示记录"
        source == "VOICE" -> "语音记录"
        source == "MANUAL" -> "手动录入"
        else -> "健康设备"
    }

    fun friendlyTime(raw: String?): String =
        raw?.trim()?.replace('T', ' ')?.take(16) ?: "时间未记录"

    fun friendlyRecordTitle(type: String?): String = when (type) {
        "BLOOD_PRESSURE" -> "血压"
        "HEART_RATE" -> "心率"
        "BLOOD_GLUCOSE" -> "血糖"
        "BLOOD_OXYGEN" -> "血氧"
        "BODY_TEMPERATURE" -> "体温"
        else -> "健康记录"
    }

    fun hasDisplayValue(dto: HealthRecordDto): Boolean = when (dto.recordType) {
        "BLOOD_PRESSURE" -> dto.systolic != null && dto.diastolic != null
        "HEART_RATE" -> dto.heartRate != null
        "BLOOD_GLUCOSE" -> dto.glucoseValue != null
        "BLOOD_OXYGEN" -> dto.spo2 != null
        "BODY_TEMPERATURE" -> dto.temperature != null
        else -> false
    }

    fun friendlyRecordValue(dto: HealthRecordDto): String = when (dto.recordType) {
        "BLOOD_PRESSURE" -> "${dto.systolic ?: "-"} / ${dto.diastolic ?: "-"} mmHg"
        "HEART_RATE" -> "${dto.heartRate ?: "-"} 次/分"
        "BLOOD_GLUCOSE" -> "${dto.glucoseValue ?: "-"} mmol/L"
        "BLOOD_OXYGEN" -> "${dto.spo2 ?: "-"} %"
        "BODY_TEMPERATURE" -> "${dto.temperature ?: "-"} ℃"
        else -> "暂无数值"
    }
}
