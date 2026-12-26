package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.feeCallPrefs by preferencesDataStore(name = "feecall_prefs")

class ThemePreferences(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val seenWelcomeKey = booleanPreferencesKey("seen_welcome")
    private val fcmTokenKey = stringPreferencesKey("fcm_token")

    val themeMode: Flow<String> = context.feeCallPrefs.data.map { prefs ->
        prefs[themeKey] ?: "DARK"
    }

    val hasSeenWelcome: Flow<Boolean> = context.feeCallPrefs.data.map { prefs ->
        prefs[seenWelcomeKey] ?: false
    }

    val fcmToken: Flow<String> = context.feeCallPrefs.data.map { prefs ->
        prefs[fcmTokenKey] ?: ""
    }

    suspend fun setThemeMode(mode: String) {
        context.feeCallPrefs.edit { it[themeKey] = mode }
    }

    suspend fun markWelcomeSeen() {
        context.feeCallPrefs.edit { it[seenWelcomeKey] = true }
    }

    suspend fun saveFcmToken(token: String) {
        context.feeCallPrefs.edit { it[fcmTokenKey] = token.trim().take(512) }
    }
}
