package com.felipenews.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "felipe_news_prefs")

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val FAVORITE_TEAM = stringPreferencesKey("favorite_team")
        val CITY = stringPreferencesKey("city")
        val STATE_CODE = stringPreferencesKey("state_code")
        val REGION = stringPreferencesKey("region")
        val LATITUDE = doublePreferencesKey("latitude")
        val LONGITUDE = doublePreferencesKey("longitude")
        val TEAM_SITES = stringPreferencesKey("team_sites")
        val LOCAL_SITES = stringPreferencesKey("local_sites")
        val EXTRA_SITES = stringPreferencesKey("extra_sites")
        val RADIO_NAME = stringPreferencesKey("radio_name")
        val RADIO_PAGE_URL = stringPreferencesKey("radio_page_url")
        val RADIO_STREAM_URL = stringPreferencesKey("radio_stream_url")
        val TTS_VOICE = stringPreferencesKey("tts_voice")
        val BACKEND_URL = stringPreferencesKey("backend_url")
        val CONSUMED_ARTICLES = stringSetPreferencesKey("consumed_articles")
        val WATCHED_VIDEOS = stringSetPreferencesKey("watched_videos")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { p ->
        UserPreferences(
            onboardingDone = p[Keys.ONBOARDING_DONE] ?: false,
            favoriteTeam = p[Keys.FAVORITE_TEAM] ?: "Flamengo",
            city = p[Keys.CITY] ?: "Juiz de Fora",
            stateCode = p[Keys.STATE_CODE] ?: "MG",
            region = p[Keys.REGION] ?: "Zona da Mata Mineira, Matias Barbosa, Bicas, Santos Dumont",
            latitude = p[Keys.LATITUDE] ?: -21.7642,
            longitude = p[Keys.LONGITUDE] ?: -43.3496,
            teamSites = p[Keys.TEAM_SITES] ?: "",
            localSites = p[Keys.LOCAL_SITES] ?: "",
            extraSitesByTab = p[Keys.EXTRA_SITES] ?: "",
            radioName = p[Keys.RADIO_NAME] ?: "Rádio Jovem Pan 100.9 FM",
            radioPageUrl = p[Keys.RADIO_PAGE_URL]
                ?: "https://www.radios.com.br/aovivo/radio-jovem-pan-1009-fm/8829",
            radioStreamUrl = p[Keys.RADIO_STREAM_URL] ?: "https://r6.ciclano.io:15035/stream",
            ttsVoice = p[Keys.TTS_VOICE] ?: "pt-BR-Neural2-B",
            backendUrl = p[Keys.BACKEND_URL] ?: "http://10.0.2.2:3001"
        )
    }

    val consumedArticlesFlow: Flow<Set<String>> = context.dataStore.data.map {
        it[Keys.CONSUMED_ARTICLES] ?: emptySet()
    }

    val watchedVideosFlow: Flow<Set<String>> = context.dataStore.data.map {
        it[Keys.WATCHED_VIDEOS] ?: emptySet()
    }

    suspend fun savePreferences(prefs: UserPreferences) {
        context.dataStore.edit { p ->
            p[Keys.ONBOARDING_DONE] = prefs.onboardingDone
            p[Keys.FAVORITE_TEAM] = prefs.favoriteTeam.trim()
            p[Keys.CITY] = prefs.city.trim()
            p[Keys.STATE_CODE] = prefs.stateCode.trim().uppercase()
            p[Keys.REGION] = prefs.region.trim()
            p[Keys.LATITUDE] = prefs.latitude
            p[Keys.LONGITUDE] = prefs.longitude
            p[Keys.TEAM_SITES] = prefs.teamSites.trim()
            p[Keys.LOCAL_SITES] = prefs.localSites.trim()
            p[Keys.EXTRA_SITES] = prefs.extraSitesByTab.trim()
            p[Keys.RADIO_NAME] = prefs.radioName.trim()
            p[Keys.RADIO_PAGE_URL] = prefs.radioPageUrl.trim()
            p[Keys.RADIO_STREAM_URL] = prefs.radioStreamUrl.trim()
            p[Keys.TTS_VOICE] = prefs.ttsVoice.trim()
            p[Keys.BACKEND_URL] = prefs.backendUrl.trim().trimEnd('/')
        }
    }

    suspend fun markArticleConsumed(slug: String, url: String, title: String) {
        context.dataStore.edit { p ->
            val current = (p[Keys.CONSUMED_ARTICLES] ?: emptySet()).toMutableSet()
            current.add("slug:$slug")
            if (url.isNotBlank()) current.add("url:${url.lowercase().trim()}")
            if (title.isNotBlank()) current.add("title:${title.lowercase().trim()}")
            p[Keys.CONSUMED_ARTICLES] = current
        }
    }

    suspend fun markVideoWatched(videoId: String) {
        context.dataStore.edit { p ->
            val current = (p[Keys.WATCHED_VIDEOS] ?: emptySet()).toMutableSet()
            current.add(videoId)
            p[Keys.WATCHED_VIDEOS] = current
        }
    }
}
