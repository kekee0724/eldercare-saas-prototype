package com.eldercare.robot.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 仅附加当前真实登录会话的 Bearer 令牌与一致的 X-Tenant-Id 头。
 * 登录过期自动恢复：401 时先用 refreshToken 轮换并重放；刷新令牌失效则用预绑定手机号
 * 自动完成演示验证码重新登录并重放；全部失败才清会话回到登录页。绝不打印令牌/验证码。
 */
@Singleton
class AuthInterceptor @Inject constructor(
    private val tokenStore: TokenStore,
) : Interceptor {
    private val recoveryLock = Any()
    private val plainClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val session = runBlocking { tokenStore.session.first() }
        val builder = original.newBuilder()
        if (session != null) {
            builder.header("Authorization", "Bearer " + session.accessToken)
            builder.header("X-Tenant-Id", session.tenantId)
        }
        val first = chain.proceed(builder.build())
        if (first.code != 401 || session == null || isAuthEndpoint(original)) return first
        first.close()

        // 并发请求只触发一次令牌轮换；锁内重新读取最新会话，避免旧 refreshToken 重放
        val recovered = synchronized(recoveryLock) {
            val current = runBlocking { tokenStore.session.first() } ?: return@synchronized null
            if (current.accessToken != session.accessToken) return@synchronized current.accessToken
            val rotated = tryRefresh(current)
            if (rotated != null) return@synchronized rotated
            tryRelogin(current)
        }
        if (recovered == null) {
            runBlocking { tokenStore.clearSession() }
            return chain.proceed(original.newBuilder().removeHeader("Authorization").removeHeader("X-Tenant-Id").build())
        }
        return chain.proceed(
            original.newBuilder()
                .header("Authorization", "Bearer " + recovered)
                .header("X-Tenant-Id", runBlocking { tokenStore.session.first() }?.tenantId ?: session.tenantId)
                .build()
        )
    }

    private fun isAuthEndpoint(request: Request): Boolean {
        val path = request.url.encodedPath
        return path.endsWith("/api/auth/refresh")
                || path.endsWith("/api/auth/sms-code")
                || path.endsWith("/api/auth/elder-login")
                || path.endsWith("/api/auth/phone-login")
                || path.startsWith("/api/app-versions/")
    }

    private fun postJson(path: String, body: JSONObject): JSONObject? {
        val req = Request.Builder()
            .url(ApiConstants.BASE_URL + path)
            .post(body.toString().toRequestBody(JSON))
            .build()
        return runCatching {
            plainClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                if (root.optInt("code", -1) != 0) null else root.optJSONObject("data")
            }
        }.getOrNull()
    }

    private fun getJson(path: String): JSONObject? {
        val req = Request.Builder().url(ApiConstants.BASE_URL + path).get().build()
        return runCatching {
            plainClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                if (root.optInt("code", -1) != 0) null else root.optJSONObject("data")
            }
        }.getOrNull()
    }

    /** 使用 refreshToken 轮换；仅更新令牌，不打印任何凭据。 */
    private fun tryRefresh(session: UserSession): String? {
        val refresh = session.refreshToken ?: return null
        val data = postJson("api/auth/refresh", JSONObject().put("refreshToken", refresh)) ?: return null
        val access = data.optString("accessToken").ifBlank { return null }
        val nextRefresh = data.optString("refreshToken").ifBlank { null }
        runBlocking { tokenStore.updateTokens(access, nextRefresh) }
        return access
    }

    /** refresh 失效时：用后台预绑定手机号自动完成演示验证码登录，实现「失效自动重新登录」。 */
    private fun tryRelogin(session: UserSession): String? {
        val phone = session.loginPhone ?: return null
        val binding = getJson("api/public/phone-binding?phone=$phone") ?: return null
        if (!binding.optBoolean("bound")) return null
        val tenantId = binding.optString("tenantId").ifBlank { session.tenantId }
        val codeData = postJson("api/auth/sms-code",
            JSONObject().put("tenantId", tenantId).put("phone", phone)) ?: return null
        val code = codeData.optString("demoCode").ifBlank { return null }
        val loginData = postJson("api/auth/elder-login",
            JSONObject().put("tenantId", tenantId).put("phone", phone).put("code", code)) ?: return null
        val access = loginData.optString("accessToken").ifBlank { return null }
        val nextSession = UserSession(
            tenantId = loginData.optString("tenantId").ifBlank { tenantId },
            tenantName = loginData.optString("tenantName").ifBlank { session.tenantName },
            tenantType = loginData.optString("tenantType").ifBlank { session.tenantType },
            tenantTypeName = loginData.optString("tenantTypeName").ifBlank { session.tenantTypeName },
            communityLabel = loginData.optString("communityLabel").ifBlank { session.communityLabel },
            role = loginData.optString("role").ifBlank { "ELDER" },
            username = loginData.optString("username"),
            accessToken = access,
            refreshToken = loginData.optString("refreshToken").ifBlank { null },
            elderUserId = if (loginData.isNull("elderUserId")) session.elderUserId else loginData.optLong("elderUserId"),
            elderName = loginData.optString("elderName").ifBlank { session.elderName },
            familyUserId = if (loginData.isNull("familyUserId")) session.familyUserId else loginData.optLong("familyUserId"),
            familyName = loginData.optString("familyName").ifBlank { session.familyName },
            identity = loginData.optString("identity").ifBlank { session.identity },
            loginPhone = phone,
        )
        runBlocking { tokenStore.saveSession(nextSession) }
        return access
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
