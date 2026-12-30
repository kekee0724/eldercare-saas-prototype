package com.eldercare.robot.data

import com.eldercare.robot.data.db.HealthDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** 会话与租户切换：切换时清空 DataStore 令牌/会话 + Room 缓存，要求重新选机构登录。 */
@Singleton
class SessionManager @Inject constructor(
    private val tokenStore: TokenStore,
    private val database: HealthDatabase,
) {
    val session: Flow<UserSession?> = tokenStore.session

    suspend fun save(value: UserSession) = tokenStore.saveSession(value)

    /** 机构切换时只清 Room 缓存、保留新令牌与会话。 */
    suspend fun clearCache() {
        withContext(Dispatchers.IO) { database.clearAllTables() }
    }

    suspend fun clear() {
        tokenStore.clearSession()
        clearCache()
    }

    /** 演示租户真实老人编号映射；无数据租户返回 null，界面显示空状态，不编造隔离数据。 */
    fun elderUserIdFor(tenantId: String): Long? = when (tenantId) {
        "T-DEMO-001" -> 1L
        "T-DEMO-002" -> 101L
        else -> null
    }

    fun roleLabel(role: String): String = when (role) {
        "ELDER" -> "老人本人"
        "STAFF" -> "服务站工作人员"
        "TENANT_ADMIN" -> "机构管理员"
        "PLATFORM_ADMIN" -> "平台管理员"
        "VIEWER" -> "只读演示角色"
        else -> "演示角色"
    }
}
