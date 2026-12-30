package com.eldercare.robot.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore("eldercare_session")

data class UserSession(
    val tenantId: String,
    val tenantName: String,
    val tenantType: String,
    val tenantTypeName: String,
    val communityLabel: String,
    val role: String,
    val username: String,
    val accessToken: String,
    val refreshToken: String? = null,
    val elderUserId: Long? = null,
    val elderName: String? = null,
    val familyUserId: Long? = null,
    val familyName: String? = null,
    val identity: String? = null,
    val loginPhone: String? = null,
)

@Singleton
class TokenStore @Inject constructor(@ApplicationContext private val context: Context) {
    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val SESSION = stringPreferencesKey("session_json")
        val LARGE_TEXT = booleanPreferencesKey("large_text")
    }

    val accessToken: Flow<String?> = context.sessionDataStore.data.map { it[Keys.ACCESS_TOKEN] }
    val largeText: Flow<Boolean> = context.sessionDataStore.data.map { it[Keys.LARGE_TEXT] ?: true }

    val session: Flow<UserSession?> = context.sessionDataStore.data.map { prefs ->
        val raw = prefs[Keys.SESSION] ?: return@map null
        try {
            val json = JSONObject(raw)
            UserSession(
                tenantId = json.optString("tenantId"),
                tenantName = json.optString("tenantName"),
                tenantType = json.optString("tenantType"),
                tenantTypeName = json.optString("tenantTypeName"),
                communityLabel = json.optString("communityLabel"),
                role = json.optString("role"),
                username = json.optString("username"),
                accessToken = json.optString("accessToken"),
                refreshToken = json.optString("refreshToken").ifBlank { null },
                elderUserId = if (json.isNull("elderUserId")) null else json.optLong("elderUserId"),
                elderName = json.optString("elderName").ifBlank { null },
                familyUserId = if (json.isNull("familyUserId")) null else json.optLong("familyUserId"),
                familyName = json.optString("familyName").ifBlank { null },
                identity = json.optString("identity").ifBlank { null },
                loginPhone = json.optString("loginPhone").ifBlank { null },
            ).takeIf { it.tenantId.isNotBlank() && it.accessToken.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveSession(value: UserSession) {
        val json = JSONObject().apply {
            put("tenantId", value.tenantId)
            put("tenantName", value.tenantName)
            put("tenantType", value.tenantType)
            put("tenantTypeName", value.tenantTypeName)
            put("communityLabel", value.communityLabel)
            put("role", value.role)
            put("username", value.username)
            put("accessToken", value.accessToken)
            put("refreshToken", value.refreshToken.orEmpty())
            if (value.elderUserId != null) put("elderUserId", value.elderUserId) else put("elderUserId", JSONObject.NULL)
            if (value.elderName != null) put("elderName", value.elderName) else put("elderName", JSONObject.NULL)
            if (value.familyUserId != null) put("familyUserId", value.familyUserId) else put("familyUserId", JSONObject.NULL)
            if (value.familyName != null) put("familyName", value.familyName) else put("familyName", JSONObject.NULL)
            if (value.identity != null) put("identity", value.identity) else put("identity", JSONObject.NULL)
            if (value.loginPhone != null) put("loginPhone", value.loginPhone) else put("loginPhone", JSONObject.NULL)
        }
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = value.accessToken
            if (!value.refreshToken.isNullOrBlank()) prefs[Keys.REFRESH_TOKEN] = value.refreshToken
            prefs[Keys.SESSION] = json.toString()
        }
    }

    /** 登录过期自动恢复：仅更新令牌对，保留老人档案、机构与登录手机号，不打印令牌。 */
    suspend fun updateTokens(accessToken: String, refreshToken: String?) {
        context.sessionDataStore.edit { prefs ->
            val raw = prefs[Keys.SESSION]
            val json = raw?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (json != null) {
                json.put("accessToken", accessToken)
                json.put("refreshToken", refreshToken.orEmpty())
                prefs[Keys.SESSION] = json.toString()
            }
            prefs[Keys.ACCESS_TOKEN] = accessToken
            if (!refreshToken.isNullOrBlank()) prefs[Keys.REFRESH_TOKEN] = refreshToken
        }
    }

    /** 切换租户时清空令牌与会话，保留大字开关；Room 缓存由 SessionManager 一并清理。 */
    suspend fun clearSession() {
        context.sessionDataStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.SESSION)
        }
    }

    suspend fun setLargeText(enabled: Boolean) {
        context.sessionDataStore.edit { prefs -> prefs[Keys.LARGE_TEXT] = enabled }
    }
}
