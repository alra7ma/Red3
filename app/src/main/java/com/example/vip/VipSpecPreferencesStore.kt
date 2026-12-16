package com.example.vip

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.MonitorTarget
import kotlinx.coroutines.flow.first

private val Context.specPreferencesDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "spec_preferences")

data class VipSpecPreferences(
    val targetUrl: String = MonitorTarget.RED_URL,
    val extractionMode: ExtractionMode = ExtractionMode.BATCH28_UPWARD_SCROLL,
    val liteExtractionMode: Boolean = false,
)

class VipSpecPreferencesStore(private val context: Context) {

    private object Keys {
        val TARGET_URL = stringPreferencesKey("target_url")
        val EXTRACTION_MODE = stringPreferencesKey("extraction_mode")
        val LITE_EXTRACTION_MODE = booleanPreferencesKey("lite_extraction_mode")
    }

    private val dataStore = context.applicationContext.specPreferencesDataStore

    suspend fun readOnce(): VipSpecPreferences {
        val prefs = dataStore.data.first()
        val savedUrl = prefs[Keys.TARGET_URL]?.takeIf { it.isNotBlank() } ?: MonitorTarget.RED_URL
        val savedMode = prefs[Keys.EXTRACTION_MODE]?.let { raw ->
            runCatching { ExtractionMode.valueOf(raw) }.getOrNull()
        } ?: ExtractionMode.BATCH28_UPWARD_SCROLL
        val liteEnabled = prefs[Keys.LITE_EXTRACTION_MODE] ?: false
        return VipSpecPreferences(
            targetUrl = savedUrl,
            extractionMode = savedMode,
            liteExtractionMode = liteEnabled,
        )
    }

    suspend fun saveTargetAndMode(targetUrl: String, extractionMode: ExtractionMode) {
        dataStore.edit { prefs ->
            prefs[Keys.TARGET_URL] = targetUrl
            prefs[Keys.EXTRACTION_MODE] = extractionMode.name
        }
    }

    suspend fun saveLiteExtractionMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.LITE_EXTRACTION_MODE] = enabled
        }
    }

    suspend fun replaceAll(specPrefs: VipSpecPreferences) {
        dataStore.edit { prefs ->
            prefs[Keys.TARGET_URL] = specPrefs.targetUrl.ifBlank { MonitorTarget.RED_URL }
            prefs[Keys.EXTRACTION_MODE] = specPrefs.extractionMode.name
            prefs[Keys.LITE_EXTRACTION_MODE] = specPrefs.liteExtractionMode
        }
    }
}
