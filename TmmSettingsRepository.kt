package com.tmmdroid.ultimate.core.database.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tmmdroid.ultimate.core.model.NfoStandard
import com.tmmdroid.ultimate.core.model.RenamerTemplateConfig
import com.tmmdroid.ultimate.core.model.ScraperMixConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.tmmDataStore by preferencesDataStore(name = "tmm_droid_settings")

data class AppPreferencesState(
    val isRtl: Boolean = true,
    val nfoStandard: NfoStandard = NfoStandard.KODI_V21,
    val scraperConfig: ScraperMixConfig = ScraperMixConfig(),
    val renamerConfig: RenamerTemplateConfig = RenamerTemplateConfig()
)

@Singleton
class TmmSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val IS_RTL = booleanPreferencesKey("is_rtl")
        val NFO_STANDARD = stringPreferencesKey("nfo_standard")
        val SCRAPER_CONFIG = stringPreferencesKey("scraper_config_json")
        val RENAMER_CONFIG = stringPreferencesKey("renamer_config_json")
    }

    val preferences: Flow<AppPreferencesState> = context.tmmDataStore.data.map { prefs ->
        val isRtl = prefs[Keys.IS_RTL] ?: true
        val nfo = prefs[Keys.NFO_STANDARD]?.let { runCatching { NfoStandard.valueOf(it) }.getOrNull() }
            ?: NfoStandard.KODI_V21
        val scraper = prefs[Keys.SCRAPER_CONFIG]?.let {
            runCatching { json.decodeFromString<ScraperMixConfig>(it) }.getOrNull()
        } ?: ScraperMixConfig()
        val renamer = prefs[Keys.RENAMER_CONFIG]?.let {
            runCatching { json.decodeFromString<RenamerTemplateConfig>(it) }.getOrNull()
        } ?: RenamerTemplateConfig()
        AppPreferencesState(isRtl = isRtl, nfoStandard = nfo, scraperConfig = scraper, renamerConfig = renamer)
    }

    suspend fun setRtl(isRtl: Boolean) {
        context.tmmDataStore.edit { it[Keys.IS_RTL] = isRtl }
    }

    suspend fun setNfoStandard(standard: NfoStandard) {
        context.tmmDataStore.edit { it[Keys.NFO_STANDARD] = standard.name }
    }

    suspend fun saveScraperConfig(config: ScraperMixConfig) {
        context.tmmDataStore.edit { it[Keys.SCRAPER_CONFIG] = json.encodeToString(config) }
    }

    suspend fun saveRenamerConfig(config: RenamerTemplateConfig) {
        context.tmmDataStore.edit { it[Keys.RENAMER_CONFIG] = json.encodeToString(config) }
    }
}
