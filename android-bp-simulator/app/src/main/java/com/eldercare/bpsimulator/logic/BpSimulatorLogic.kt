package com.eldercare.bpsimulator.logic

/** 纯 JVM 逻辑层：演示目录、预设、阈值分级、范围校验、测量状态机与老人可读文案。 */
object BpSimulatorLogic {

    const val HIGH_SYSTOLIC = 140
    const val HIGH_DIASTOLIC = 90
    const val LOW_SYSTOLIC = 90
    const val LOW_DIASTOLIC = 60
    const val CRITICAL_SYSTOLIC = 180
    const val CRITICAL_DIASTOLIC = 110

    const val SYSTOLIC_MIN = 60
    const val SYSTOLIC_MAX = 260
    const val DIASTOLIC_MIN = 40
    const val DIASTOLIC_MAX = 160
    const val HEART_RATE_MIN = 40
    const val HEART_RATE_MAX = 180

    val SYSTOLIC_RANGE = SYSTOLIC_MIN..SYSTOLIC_MAX
    val DIASTOLIC_RANGE = DIASTOLIC_MIN..DIASTOLIC_MAX
    val HEART_RATE_RANGE = HEART_RATE_MIN..HEART_RATE_MAX

    /** 数字输入为空时使用的哨兵值；界面据此显示空白并给出诚实提示。 */
    const val INVALID_INPUT = Int.MIN_VALUE
    const val STEP = 2

    const val INFLATE_DURATION_MS = 3_000L
    const val DEFLATE_DURATION_MS = 2_000L
    const val MEASURE_DURATION_MS = INFLATE_DURATION_MS + DEFLATE_DURATION_MS
    const val INFLATE_RATIO = 0.6f
    const val MEASURE_STEPS = 50

    val AUTO_REPORT_INTERVALS_MINUTES = listOf(1L, 5L, 15L)
    const val DEFAULT_AUTO_REPORT_INTERVAL_MINUTES = 5L
    const val DEFAULT_REPORT_MODE = "MQTT"

    /** 诚实说明两种上报模式的真实路径，不假装手机直连 MQTT TCP。 */
    fun deliveryExplanation(mode: String): String = if (mode == "MQTT") {
        "MQTT 模式：手机先发设备心跳，再由网关接口把读数交给服务端发布到 MQTT 主题并入库；" +
            "公网 MQTT Broker 只绑回环，手机不直连 MQTT TCP。"
    } else {
        "HTTP 模式：手机先发设备心跳，再直连后端 HTTP 上报接口入库；与 MQTT 模式最终写入同一演示库，" +
            "区别仅在是否经服务端 MQTT 主题。"
    }

    data class Elder(val id: Long, val name: String, val contactCode: String)
    data class Device(val id: String, val elderUserId: Long, val model: String)
    data class Preset(val key: String, val label: String, val systolic: Int, val diastolic: Int, val heartRate: Int)

    enum class CatalogSource(val label: String) {
        LIVE("公网目录"),
        FALLBACK("内置演示目录兜底（未连上公网目录）"),
    }

    enum class BpLevel(val label: String) {
        NORMAL("正常范围"), HIGH("高于演示阈值"), LOW("低于演示阈值"), CRITICAL("显著高于演示阈值")
    }

    enum class MeasurementPhase(val label: String) {
        IDLE("待测量"), INFLATING("充气加压中"), DEFLATING("放气测量中"), COMPLETE("测量完成")
    }

    /** 公网目录不可用时的内置演示目录，与演示库角色/设备编号一致。 */
    val elders: List<Elder> = listOf(
        Elder(1L, "梁秀兰", "DEMO-E-001"),
        Elder(4L, "郑瑞昌", "DEMO-E-002"),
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

    fun deviceForElder(elderId: Long, catalog: List<Device> = devices): Device =
        catalog.firstOrNull { it.elderUserId == elderId } ?: catalog.firstOrNull() ?: devices.first()

    /** 与后端 IotService 的演示阈值保持一致；危急仅用于本地界面提示，不改变后端告警类型。 */
    fun classify(systolic: Int, diastolic: Int): BpLevel = when {
        systolic >= CRITICAL_SYSTOLIC || diastolic >= CRITICAL_DIASTOLIC -> BpLevel.CRITICAL
        systolic >= HIGH_SYSTOLIC || diastolic >= HIGH_DIASTOLIC -> BpLevel.HIGH
        systolic < LOW_SYSTOLIC || diastolic < LOW_DIASTOLIC -> BpLevel.LOW
        else -> BpLevel.NORMAL
    }

    /** 返回老人可读的错误说明；返回 null 表示参数合法。 */
    fun validateReading(systolic: Int, diastolic: Int, heartRate: Int): String? = when {
        systolic !in SYSTOLIC_RANGE -> "收缩压请填 60 到 260 之间的数字"
        diastolic !in DIASTOLIC_RANGE -> "舒张压请填 40 到 160 之间的数字"
        heartRate !in HEART_RATE_RANGE -> "心率请填 40 到 180 之间的数字"
        systolic <= diastolic -> "收缩压要大于舒张压，请重新调整"
        else -> null
    }

    /** 滑块/步进按钮把数值限制在合法区间；数字输入框允许越界以触发诚实提示。 */
    fun clamp(field: String, value: Int): Int = when (field) {
        "systolic" -> value.coerceIn(SYSTOLIC_RANGE)
        "diastolic" -> value.coerceIn(DIASTOLIC_RANGE)
        "heartRate" -> value.coerceIn(HEART_RATE_RANGE)
        else -> value
    }

    fun displayOf(value: Int): String = if (value == INVALID_INPUT) "" else value.toString()

    fun sliderValueOf(value: Int, range: IntRange): Float =
        (if (value == INVALID_INPUT) range.first else value).toFloat().coerceIn(range.first.toFloat(), range.last.toFloat())

    fun phaseOf(progress: Float): MeasurementPhase = when {
        progress <= 0f -> MeasurementPhase.IDLE
        progress < INFLATE_RATIO -> MeasurementPhase.INFLATING
        progress < 1f -> MeasurementPhase.DEFLATING
        else -> MeasurementPhase.COMPLETE
    }

    /** 剩余总秒数，向上取整，避免未完成前显示 0 秒。 */
    fun remainingSeconds(progress: Float): Int {
        val clamped = progress.coerceIn(0f, 1f)
        return kotlin.math.ceil(MEASURE_DURATION_MS * (1f - clamped) / 1000.0).toInt()
    }

    /** 当前阶段内的进度百分比（0..100）。 */
    fun phasePercent(progress: Float): Int {
        val p = progress.coerceIn(0f, 1f)
        return when {
            p < INFLATE_RATIO -> (p / INFLATE_RATIO * 100f).toInt()
            p < 1f -> ((p - INFLATE_RATIO) / (1f - INFLATE_RATIO) * 100f).toInt()
            else -> 100
        }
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
            message.contains("HTTP 50") || message.contains("服务暂时没有返回数据") || message.contains("上报已提交") ->
                "演示服务暂时忙或没有回应，填写的数值已保留，请稍后点「重试上报」。"
            message.contains("空洞") || message.contains("收缩压") || message.contains("舒张压") || message.contains("心率") ->
                message
            message.contains("服务异常") || message.contains("演示") ->
                message
            else -> "这次没能完成操作，请稍后再试一次。"
        }
    }
}
