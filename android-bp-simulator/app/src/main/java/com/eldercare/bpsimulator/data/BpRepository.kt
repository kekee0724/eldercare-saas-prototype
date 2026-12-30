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
                    systolic = request.systolic,
                    diastolic = request.diastolic,
                    heartRate = request.heartRate,
                    protocol = BpApiConstants.MODE_MQTT,
                    model = request.model,
                )
            )
        )
        val record = response.latestBloodPressure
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

    /** 上报成功后回读最新血压与语音查询，验证读到刚上报的数值。 */
    suspend fun verifyReadback(elderId: Long, systolic: Int, diastolic: Int): ReadbackResult {
        val latest = runCatching { latestBloodPressure(elderId) }.getOrNull()
        val voice = runCatching { queryVoice(elderId) }.getOrNull()
        val latestOk = latest?.systolic == systolic && latest?.diastolic == diastolic
        val voiceOk = voice?.answer?.contains("$systolic 比 $diastolic") == true
        val text = when {
            latestOk && voiceOk -> "回读一致：最新血压 ${latest!!.systolic}/${latest.diastolic}，语音查询读到「$systolic 比 $diastolic」"
            latestOk -> "回读：最新血压已一致，语音查询暂未同步，可稍后再试"
            else -> "上报已提交，但回读暂未一致，请稍后点「AI 语音查血压」确认"
        }
        return ReadbackResult(latest = latest, voiceAnswer = voice?.answer, consistent = latestOk && voiceOk, text = text)
    }

    suspend fun latestBloodPressure(elderId: Long): HealthRecordDto =
        withSession { auth, tenant -> unwrap(api.latestBloodPressure(elderId, auth, tenant)) }

    suspend fun queryVoice(elderId: Long): VoiceQueryData =
        withSession { auth, tenant ->
            unwrap(api.voiceQuery(VoiceQueryRequest(BpApiConstants.VOICE_QUERY_TEXT, elderId), auth, tenant))
        }

    companion object {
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
