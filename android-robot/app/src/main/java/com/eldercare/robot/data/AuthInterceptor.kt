package com.eldercare.robot.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** 自动附带演示令牌；令牌过期时静默重新登录并重试一次。 */
@Singleton
class AuthInterceptor @Inject constructor(
    private val tokenStore: TokenStore,
) : Interceptor {
    private val authClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (isLoginRequest(original)) return chain.proceed(original)

        val token = runBlocking { tokenStore.accessToken.first() }
        val authed = original.newBuilder()
            .header("Authorization", "Bearer ${token.orEmpty()}")
            .build()
        val response = chain.proceed(authed)
        if (response.code != 401) return response

        val errorBody = response.body?.string()
        response.close()
        val freshToken = refreshLogin()
        if (!freshToken.isNullOrBlank()) {
            return chain.proceed(original.newBuilder().header("Authorization", "Bearer $freshToken").build())
        }
        return Response.Builder()
            .request(original)
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("未登录")
            .body((errorBody ?: "").toResponseBody("application/json".toMediaType()))
            .build()
    }

    private fun refreshLogin(): String? = try {
        val request = Request.Builder()
            .url(ApiConstants.BASE_URL + "api/auth/demo-login")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        authClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val json = JSONObject(resp.body?.string().orEmpty())
            if (json.optInt("code", -1) != 0) return null
            val data = json.optJSONObject("data") ?: return null
            val access = data.optString("accessToken")
            val refresh = data.optString("refreshToken")
            if (access.isBlank()) return null
            runBlocking { tokenStore.saveTokens(access, refresh) }
            access
        }
    } catch (_: Exception) {
        null
    }

    private fun isLoginRequest(request: Request): Boolean =
        request.url.encodedPath.endsWith("api/auth/demo-login")
}
