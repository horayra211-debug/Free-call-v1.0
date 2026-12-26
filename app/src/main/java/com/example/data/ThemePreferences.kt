package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.feeCallPrefs by preferencesDataStore(name = "feecall_prefs")

class ThemePreferences(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val seenWelcomeKey = booleanPreferencesKey("seen_welcome")
    private val fcmTokenKey = stringPreferencesKey("fcm_token")

    private val safeData: Flow<Preferences> = context.feeCallPrefs.data.catch { error ->
        if (error is IOException) {
            emit(emptyPreferences())
        } else {
            throw error
        }
    }

    val themeMode: Flow<String> = safeData.map { prefs ->
        prefs[themeKey] ?: "DARK"
    }

    val hasSeenWelcome: Flow<Boolean> = safeData.map { prefs ->
        prefs[seenWelcomeKey] ?: false
    }

    val fcmToken: Flow<String> = safeData.map { prefs ->
        prefs[fcmTokenKey] ?: ""
    }

    suspend fun setThemeMode(mode: String) {
        try {
            context.feeCallPrefs.edit { it[themeKey] = mode }
        } catch (_: IOException) {
            // Keep app responsive if storage is temporarily unavailable
        }
    }

    suspend fun markWelcomeSeen() {
        try {
            context.feeCallPrefs.edit { it[seenWelcomeKey] = true }
        } catch (_: IOException) {
        }
    }

    suspend fun saveFcmToken(token: String) {
        try {
            context.feeCallPrefs.edit { it[fcmTokenKey] = token.trim().take(512) }
        } catch (_: IOException) {
        }
    }
}
