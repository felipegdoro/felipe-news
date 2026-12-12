package com.felipenews.app.data

enum class NewsTab(val key: String) {
    TOP20("top20"),
    BRASIL("brasil"),
    MUNDO("mundo"),
    FUTEBOL("futebol"),
    LOCAL("local"),
    ECONOMIA("economia"),
    TECNOLOGIA("tecnologia"),
    CLIMA("clima"),
    FAMOSOS("famosos");

    fun displayTitle(prefs: UserPreferences): String = when (this) {
        TOP20 -> "Top 20 do Dia"
        BRASIL -> "Brasil"
        MUNDO -> "Mundo"
        FUTEBOL -> "Futebol"
        LOCAL -> prefs.city.ifBlank { "Local" }
        ECONOMIA -> "Economia"
        TECNOLOGIA -> "Tecnologia"
        CLIMA -> "Clima de ${prefs.city.ifBlank { "sua cidade" }}"
        FAMOSOS -> "Famosos"
    }

    fun sectionHeaderTitle(prefs: UserPreferences): String = when (this) {
        LOCAL -> "${prefs.city.ifBlank { "Sua cidade" }} e região"
        else -> displayTitle(prefs)
    }

    fun subtitlePhrase(): String = when (this) {
        TOP20 -> "As melhores notícias das últimas 24 horas."
        CLIMA -> "Atualize para verificar a temperatura atual."
        else -> "Só as notícias desta aba — vídeos e shorts só mudam quando você abre um deles."
    }

    fun hasPodcast(): Boolean = this != CLIMA
}

data class UserPreferences(
    val onboardingDone: Boolean = false,
    val favoriteTeam: String = "Flamengo",
    val city: String = "Juiz de Fora",
    val stateCode: String = "MG",
    val region: String = "Zona da Mata Mineira, Matias Barbosa, Bicas, Santos Dumont",
    val latitude: Double = -21.7642,
    val longitude: Double = -43.3496,
    val teamSites: String = "",
    val localSites: String = "",
    val extraSitesByTab: String = "",
    val radioName: String = "Rádio Jovem Pan 100.9 FM",
    val radioPageUrl: String = "https://www.radios.com.br/aovivo/radio-jovem-pan-1009-fm/8829",
    val radioStreamUrl: String = "https://r6.ciclano.io:15035/stream",
    val ttsVoice: String = "pt-BR-Neural2-B",
    val backendUrl: String = "http://10.0.2.2:3001"
)

data class NewsArticle(
    val slug: String,
    val title: String,
    val summary: String,
    val sourceName: String,
    val sourceUrl: String,
    val dateLabel: String, // ex: "HOJE · 12/12"
    val originBadge: String? = null, // usado na Top 20 (ex: "Brasil", "Flamengo")
    val isFavoriteTeam: Boolean = false,
    val audioUrl: String? = null,
    val audioStatus: String = "ready", // ready | generating | failed
    val publishedAtIso: String = ""
)

data class VideoItem(
    val id: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val youtubeUrl: String,
    val isShort: Boolean = false,
    val publishedAtIso: String = ""
)

data class CurrencyQuote(
    val code: String,      // USD/BRL
    val label: String,     // Dólar · USD/BRL
    val bid: Double,
    val pctChange: Double,
    val high: Double,
    val low: Double,
    val updatedLabel: String
)

data class StockMover(
    val symbol: String,
    val name: String,
    val price: Double,
    val currencyPrefix: String, // "R$ " ou "US$ "
    val pctChange: Double
)

data class EconomyPanel(
    val currencies: List<CurrencyQuote> = emptyList(),
    val currenciesTimestamp: String = "",
    val ibovespaPoints: Long? = null,
    val ibovespaPctChange: Double? = null,
    val brGainers: List<StockMover> = emptyList(),
    val usGainers: List<StockMover> = emptyList(),
    val brLosers: List<StockMover> = emptyList(),
    val usLosers: List<StockMover> = emptyList()
)

data class GoalEvent(
    val playerName: String,
    val minute: String,
    val isPenalty: Boolean = false,
    val isOwnGoal: Boolean = false,
    val forHomeTeam: Boolean = true
) {
    fun formatted(): String {
        val tag = when {
            isPenalty -> " (P)"
            isOwnGoal -> " (C)"
            else -> ""
        }
        return "$playerName $minute'$tag"
    }
}

data class FootballMatch(
    val id: String,
    val competition: String,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val statusText: String, // "AO VIVO · 67'", "ENCERRADO", "HOJE · 19:30"
    val isLive: Boolean,
    val isFinished: Boolean,
    val goals: List<GoalEvent> = emptyList()
)

data class GoalAlert(
    val matchId: String,
    val scoringTeam: String,
    val playerName: String,
    val minute: String,
    val isPenalty: Boolean,
    val isOwnGoal: Boolean,
    val scoreLine: String,
    val competition: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class HourlyForecast(
    val hourLabel: String, // "14:00"
    val tempC: Int?,
    val conditionPt: String,
    val rainChancePct: Int?
)

data class DailyForecast(
    val dayLabel: String, // "Domingo, 13 de dez"
    val conditionPt: String,
    val maxTempC: Int?,
    val minTempC: Int?,
    val rainChancePct: Int?
)

data class WeatherData(
    val city: String,
    val stateCode: String,
    val currentTempC: Int?,
    val conditionPt: String,
    val feelsLikeC: Int?,
    val maxTempC: Int?,
    val minTempC: Int?,
    val rainChancePct: Int?,
    val humidityPct: Int?,
    val windText: String?,
    val alertText: String? = null,
    val hourly: List<HourlyForecast> = emptyList(),
    val nextThreeDays: List<DailyForecast> = emptyList(),
    val updatedLabel: String = ""
)

data class SectionEdition(
    val tab: NewsTab,
    val updatedLabel: String = "",
    val articles: List<NewsArticle> = emptyList(),
    val teamArticles: List<NewsArticle> = emptyList(), // Bloco do time na aba Futebol
    val videos: List<VideoItem> = emptyList(),         // Reserva 2x enviada pelo backend
    val shorts: List<VideoItem> = emptyList(),         // Reserva 2x enviada pelo backend
    val economyPanel: EconomyPanel? = null,
    val matches: List<FootballMatch> = emptyList(),
    val weather: WeatherData? = null,
    val errorMessage: String? = null
)

data class GeoCityResult(
    val name: String,
    val admin1: String,
    val latitude: Double,
    val longitude: Double
)
