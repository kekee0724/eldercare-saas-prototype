package com.eldercare.robot.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 仅附加当前真实登录会话的 Bearer 令牌与一致的 X-Tenant-Id 头。
 * 不再静默 demo-login：切换租户必须清缓存后重新选择机构登录，避免跨租户串号。
 */
@Singleton
class AuthInterceptor @Inject constructor(
    private val tokenStore: TokenStore,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val session = runBlocking { tokenStore.session.first() }
        val builder = original.newBuilder()
        if (session != null) {
            builder.header("Authorization", "Bearer " + session.accessToken)
            builder.header("X-Tenant-Id", session.tenantId)
        }
        return chain.proceed(builder.build())
    }
}
