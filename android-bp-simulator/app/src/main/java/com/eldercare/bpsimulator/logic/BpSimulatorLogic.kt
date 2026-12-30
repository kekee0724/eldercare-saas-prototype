package com.eldercare.bpsimulator.logic

/** 纯 JVM 逻辑层：演示目录、预设、阈值分级、测量状态机与老人可读文案。 */
object BpSimulatorLogic {

    const val HIGH_SYSTOLIC = 140
    const val HIGH_DIASTOLIC = 90
    const val LOW_SYSTOLIC = 90
    const val LOW_DIASTOLIC = 60
    const val CRITICAL_SYSTOLIC = 180
    const val CRITICAL_DIASTOLIC = 110

    const val MEASURE_DURATION_MS = 5_000L
    const val INFLATE_RATIO = 0.6f

    data class Elder(val id: Long, val name: String, val contactCode: String)
    data class Device(val id: String, val elderUserId: Long, val model: String)
    data class Preset(val key: String, val label: String, val systolic: Int, val diastolic: Int, val heartRate: Int)

    enum class BpLevel(val label: String) {
        NORMAL("正常范围"), HIGH("高于演示阈值"), LOW("低于演示阈值"), CRITICAL("显著高于演示阈值")
    }

    enum class MeasurementPhase(val label: String) {
        IDLE("待测量"), INFLATING("袖带充气中"), DEFLATING("放气测量中"), COMPLETE("测量完成")
    }

    val elders: List<Elder> = listOf(
        Elder(1L, "演示老人甲", "DEMO-E-001"),
        Elder(4L, "演示老人丁", "DEMO-E-002"),
    )

    val devices: List<Device> = listOf(
        Device("BP-DEMO-001", 1L, "DEMO-BP-100"),
        Device("BP-DEMO-002", 4L, "DEMO-BP-200"),
    )

    val presets: List<Preset> = listOf(
        Preset("normal", "正常", 128, 82, 72),
        Preset("high", "偏高", 152, 96, 88),
        Preset("critical", "危急", 182, 112, 112),
        Preset("low", "偏低", 85, 55, 60),
    )

    fun deviceForElder(elderId: Long): Device =
        devices.firstOrNull { it.elderUserId == elderId } ?: devices.first()

    /** 与后端 IotService 的演示阈值保持一致；危急仅用于本地界面提示，不改变后端告警类型。 */
    fun classify(systolic: Int, diastolic: Int): BpLevel = when {
        systolic >= CRITICAL_SYSTOLIC || diastolic >= CRITICAL_DIASTOLIC -> BpLevel.CRITICAL
        systolic >= HIGH_SYSTOLIC || diastolic >= HIGH_DIASTOLIC -> BpLevel.HIGH
        systolic < LOW_SYSTOLIC || diastolic < LOW_DIASTOLIC -> BpLevel.LOW
        else -> BpLevel.NORMAL
    }

    /** 返回老人可读的错误说明；返回 null 表示参数合法。 */
    fun validateReading(systolic: Int, diastolic: Int, heartRate: Int): String? = when {
        systolic !in 60..250 -> "收缩压请填 60 到 250 之间的数字"
        diastolic !in 40..180 -> "舒张压请填 40 到 180 之间的数字"
        heartRate !in 30..220 -> "心率请填 30 到 220 之间的数字"
        systolic <= diastolic -> "收缩压要大于舒张压，请重新调整"
        else -> null
    }

    fun phaseOf(progress: Float): MeasurementPhase = when {
        progress <= 0f -> MeasurementPhase.IDLE
        progress < INFLATE_RATIO -> MeasurementPhase.INFLATING
        progress < 1f -> MeasurementPhase.DEFLATING
        else -> MeasurementPhase.COMPLETE
    }

    fun speechText(systolic: Int, diastolic: Int, heartRate: Int, level: BpLevel): String =
        "本次模拟测量为 $systolic 比 $diastolic 毫米汞柱，心率 $heartRate 次每分，${level.label}。" +
            "演示数据全虚构，非医疗诊断依据。"

    /** 统一老人可读文案：不暴露 IP、端口、状态码、异常堆栈或技术栈名称。 */
    fun friendlyError(error: Throwable): String {
        val message = error.message.orEmpty()
        return when {
            message.contains("timeout", ignoreCase = true) || message.contains("SocketTimeout", ignoreCase = true) ->
                "服务响应有点慢，请稍等一下再点重试。"
            message.contains("Unable to resolve host", ignoreCase = true) ||
                message.contains("Failed to connect", ignoreCase = true) ||
                message.contains("Network is unreachable", ignoreCase = true) ||
                message.contains("EOFException", ignoreCase = true) ||
                message.contains("SSL", ignoreCase = true) ->
                "暂时连不上服务，请检查手机网络后稍后再试。"
            message.contains("空洞") || message.contains("收缩压") || message.contains("舒张压") || message.contains("心率") ->
                message
            message.contains("服务异常") || message.contains("演示") ->
                message
            else -> "这次没能完成操作，请稍后再试一次。"
        }
    }
}
