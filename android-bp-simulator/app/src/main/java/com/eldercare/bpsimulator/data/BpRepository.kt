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

    suspend fun reportReading(request: IotReadingRequest): IotReadingResult =
        withSession { auth, tenant -> unwrap(api.reportReading(request, auth, tenant)) }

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
