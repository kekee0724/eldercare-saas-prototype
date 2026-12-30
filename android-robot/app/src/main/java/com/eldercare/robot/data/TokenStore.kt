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
import javax.inject.Inject
import javax.inject.Singleton

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore("eldercare_session")

@Singleton
class TokenStore @Inject constructor(@ApplicationContext private val context: Context) {
    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val LARGE_TEXT = booleanPreferencesKey("large_text")
    }

    val accessToken: Flow<String?> = context.sessionDataStore.data.map { it[Keys.ACCESS_TOKEN] }
    val largeText: Flow<Boolean> = context.sessionDataStore.data.map { it[Keys.LARGE_TEXT] ?: true }

    suspend fun saveTokens(access: String, refresh: String?) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = access
            if (!refresh.isNullOrBlank()) prefs[Keys.REFRESH_TOKEN] = refresh
        }
    }

    suspend fun setLargeText(enabled: Boolean) {
        context.sessionDataStore.edit { prefs -> prefs[Keys.LARGE_TEXT] = enabled }
    }
}
