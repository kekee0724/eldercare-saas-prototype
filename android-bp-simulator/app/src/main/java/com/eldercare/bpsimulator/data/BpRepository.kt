package com.eldercare.bpsimulator.data

import com.eldercare.bpsimulator.logic.BpSimulatorLogic
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.CatalogSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.util.concurrent.TimeUnit

data class CatalogResult(
    val elders: List<BpSimulatorLogic.Elder>,
    val devices: List<BpSimulatorLogic.Device>,
    val source: CatalogSource,
    val notice: String? = null,
)

data class ReadbackResult(
    val latest: HealthRecordDto?,
    val voiceAnswer: String?,
    val consistent: Boolean,
    val text: String,
)

/** 演示会话仅保存在内存中，不读取或写入任何本机凭证存储。 */
class BpRepository(private val api: BpApiService) {

    @Volatile
    private var session: DemoLoginData? = null
    private val sessionLock = Mutex()

    private suspend fun ensureSession(): DemoLoginData {
        session?.let { return it }
        return sessionLock.withLock {
            session?.let { return@withLock it }
            val response = api.demoLogin()
            val data = response.data
                ?: throw IllegalStateException(response.message ?: "暂时无法进入演示服务，请稍后再试。")
            if (data.accessToken.isNullOrBlank() || data.tenantId.isNullOrBlank()) {
                throw IllegalStateException("暂时无法进入演示服务，请稍后再试。")
            }
            session = data
            data
        }
    }

    private suspend fun <T> withSession(block: suspend (String, String) -> T): T {
        val current = ensureSession()
        val auth = "Bearer " + current.accessToken
        val tenant = current.tenantId.orEmpty()
        return try {
            block(auth, tenant)
        } catch (ex: HttpException) {
            if (ex.code() != 401) throw ex
            sessionLock.withLock { session = null }
            val refreshed = ensureSession()
            block("Bearer " + refreshed.accessToken, refreshed.tenantId.orEmpty())
        }
    }

    private fun <T> unwrap(envelope: ApiEnvelope<T>): T =
        envelope.data ?: throw IllegalStateException(envelope.message ?: "服务暂时没有返回数据，请稍后再试。")

    /** 从公网真实用户/设备目录拉取演示老人与血压计；失败或为空时内置目录兜底并标注。 */
    suspend fun loadCatalog(): CatalogResult {
        val fallbackNotice = "暂时连不上目录服务，已使用内置演示目录"
        return try {
            val remote = withSession { auth, tenant ->
                val users = unwrap(api.users(auth, tenant))
                    .filter { it.role == "ELDER" && it.id != null }
                    .map { BpSimulatorLogic.Elder(it.id!!, it.name ?: "演示老人 ${it.id}", it.contactCode.orEmpty()) }
                val devices = unwrap(api.devices(auth, tenant))
                    .filter { !it.deviceId.isNullOrBlank() }
                    .map { BpSimulatorLogic.Device(it.deviceId!!, it.elderUserId ?: 1L, it.model ?: "演示血压计") }
                users to devices
            }
            val elders = remote.first
            val devices = remote.second
            if (elders.isEmpty() || devices.isEmpty()) {
                CatalogResult(BpSimulatorLogic.elders, BpSimulatorLogic.devices, CatalogSource.FALLBACK, "公网目录暂未返回数据，已使用内置演示目录")
            } else {
                CatalogResult(elders, devices, CatalogSource.LIVE, null)
            }
        } catch (ex: Exception) {
            CatalogResult(BpSimulatorLogic.elders, BpSimulatorLogic.devices, CatalogSource.FALLBACK, fallbackNotice)
        }
    }

    /**
     * 先心跳再上报：
     * - MQTT：/iot-api/device/heartbeat → /iot-api/device/report，服务端发布到回环 MQTT 主题并由订阅端入库；
     *   手机不直连 MQTT TCP，Broker 只绑回环。
     * - HTTP：/api/iot/heartbeat → /api/iot/readings，直连后端 HTTP 接口入库。
     * 两者最终写入同一演示库，仅投递路径不同。
     */
    suspend fun reportReading(request: IotReadingRequest): IotReadingResult =
        if (request.protocol == BpApiConstants.MODE_MQTT) reportViaGateway(request) else reportViaDirectHttp(request)

    private suspend fun reportViaGateway(request: IotReadingRequest): IotReadingResult {
        unwrap(
            api.gatewayHeartbeat(
                GatewayHeartbeatRequest(request.deviceId, request.elderUserId, request.model)
            )
        )
        val response = unwrap(
            api.gatewayReport(
                GatewayReportRequest(
                    deviceId = request.deviceId,
                    elderUserId = request.elderUserId,
                    recordType = request.recordType,
                    systolic = request.systolic,
                    diastolic = request.diastolic,
                    heartRate = request.heartRate,
                    glucoseValue = request.glucoseValue,
                    glucoseContext = request.glucoseContext,
                    spo2 = request.spo2,
                    temperature = request.temperature,
                    protocol = BpApiConstants.MODE_MQTT,
                    model = request.model,
                )
            )
        )
        val record = response.latestMetric ?: response.latestBloodPressure
            ?: throw IllegalStateException("上报已提交，但暂时没有读到入库结果，请稍后重试。")
        return IotReadingResult(
            record = record,
            device = null,
            alert = response.alert,
            deliveryPath = "公网网关 → 服务端 MQTT 主题 → 服务端入库",
            mqttTopic = response.mqttTopic,
        )
    }

    private suspend fun reportViaDirectHttp(request: IotReadingRequest): IotReadingResult =
        withSession { auth, tenant ->
            unwrap(
                api.directHeartbeat(
                    DirectHeartbeatRequest(request.deviceId, request.elderUserId, model = request.model),
                    auth,
                    tenant,
                )
            )
            val result = unwrap(api.reportReading(request.copy(protocol = BpApiConstants.MODE_HTTP), auth, tenant))
            result.copy(deliveryPath = "公网 HTTPS 直连 HTTP 接口 → 服务端入库")
        }

    /** 上报成功后回读最新指标缓存与语音查询，验证三处读到刚上报的同一数值。 */
    suspend fun verifyReadback(elderId: Long, recordType: String, expectedText: String, voiceQuestion: String): ReadbackResult {
        val latest = runCatching { latestMetric(elderId, recordType) }.getOrNull()
        val voice = runCatching { queryVoice(elderId, voiceQuestion) }.getOrNull()
        val latestOk = latest?.let { metricText(it).contains(expectedText) } == true
        val voiceOk = voice?.answer?.contains(expectedText) == true
        val text = when {
            latestOk && voiceOk -> "回读一致：最新${metricLabel(recordType)} ${metricText(latest!!)}，语音查询也读到「$expectedText」"
            latestOk -> "回读：最新${metricLabel(recordType)}已一致，语音查询暂未同步，可稍后再试"
            else -> "上报已提交，但回读暂未一致，请稍后点「AI 语音查指标」确认"
        }
        return ReadbackResult(latest = latest, voiceAnswer = voice?.answer, consistent = latestOk && voiceOk, text = text)
    }

    suspend fun latestBloodPressure(elderId: Long): HealthRecordDto =
        withSession { auth, tenant -> unwrap(api.latestBloodPressure(elderId, auth, tenant)) }

    suspend fun latestMetric(elderId: Long, recordType: String): HealthRecordDto =
        withSession { auth, tenant -> unwrap(api.latestMetric(elderId, recordType, auth, tenant)) }

    suspend fun queryVoice(elderId: Long, question: String = BpApiConstants.VOICE_QUERY_TEXT): VoiceQueryData =
        withSession { auth, tenant ->
            unwrap(api.voiceQuery(VoiceQueryRequest(question, elderId), auth, tenant))
        }

    companion object {
        fun metricLabel(recordType: String): String = when (recordType) {
            "BLOOD_PRESSURE" -> "血压"
            "BLOOD_GLUCOSE" -> "血糖"
            "BLOOD_OXYGEN" -> "血氧"
            "BODY_TEMPERATURE" -> "体温"
            "HEART_RATE" -> "心率"
            else -> "健康指标"
        }

        fun metricText(record: HealthRecordDto): String = when (record.recordType) {
            "BLOOD_PRESSURE" -> "${record.systolic}/${record.diastolic} mmHg"
            "BLOOD_GLUCOSE" -> "${record.glucoseValue} mmol/L（${if (record.glucoseContext == "POSTPRANDIAL") "餐后" else "空腹"}）"
            "BLOOD_OXYGEN" -> "${record.spo2}%"
            "BODY_TEMPERATURE" -> "${record.temperature} ℃"
            "HEART_RATE" -> "${record.heartRate} 次/分"
            else -> "暂无数值"
        }

        fun create(): BpRepository {
            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
            val api = retrofit2.Retrofit.Builder()
                .baseUrl(BpApiConstants.BASE_URL)
                .client(client)
                .addConverterFactory(retrofit2.converter.gson.GsonConverterFactory.create())
                .build()
                .create(BpApiService::class.java)
            return BpRepository(api)
        }
    }
}
