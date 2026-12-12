package com.felipenews.app.data

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class NewsRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val spZone = ZoneId.of("America/Sao_Paulo")
    private val ptBr = Locale("pt", "BR")

    fun nowUpdatedLabel(): String {
        val now = ZonedDateTime.now(spZone)
        val dm = now.format(DateTimeFormatter.ofPattern("dd/MM"))
        val hm = now.format(DateTimeFormatter.ofPattern("HH:mm"))
        return "Última atualização: hoje · $dm às $hm"
    }

    /**
     * Busca coordenadas automaticamente para a cidade escolhida pelo usuário via Open-Meteo Geocoding.
     */
    suspend fun searchCityCoordinates(cityName: String): List<GeoCityResult> =
        withContext(Dispatchers.IO) {
            if (cityName.isBlank()) return@withContext emptyList()
            val encoded = URLEncoder.encode(cityName.trim(), "UTF-8")
            val url =
                "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=pt&format=json"
            val req = Request.Builder().url(url).build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val body = resp.body?.string() ?: return@use emptyList()
                    val root = JsonParser.parseString(body).asJsonObject
                    val arr = root.getAsJsonArray("results") ?: return@use emptyList()
                    arr.mapNotNull { el ->
                        val o = el.asJsonObject
                        val country = o.get("country_code")?.asString ?: ""
                        if (country != "BR") return@mapNotNull null
                        GeoCityResult(
                            name = o.get("name")?.asString ?: cityName,
                            admin1 = stateToUf(o.get("admin1")?.asString ?: ""),
                            latitude = o.get("latitude")?.asDouble ?: return@mapNotNull null,
                            longitude = o.get("longitude")?.asDouble ?: return@mapNotNull null
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

    /**
     * Busca a edição de uma aba no backend Node.js (e faz fallback direto para Clima, Painel de Economia e Placares ESPN).
     */
    suspend fun fetchSection(
        tab: NewsTab,
        prefs: UserPreferences,
        forceRefresh: Boolean = false
    ): SectionEdition = withContext(Dispatchers.IO) {
        if (tab == NewsTab.CLIMA) {
            val weather = fetchOpenMeteoWeather(prefs)
            return@withContext SectionEdition(
                tab = tab,
                updatedLabel = nowUpdatedLabel(),
                weather = weather,
                errorMessage = if (weather == null) {
                    "Não foi possível atualizar esta aba agora. Mostrando o que já estava aqui."
                } else null
            )
        }

        // Tenta buscar do backend Felipe News primeiro
        val backendResult = fetchFromBackend(tab, prefs, forceRefresh)
        if (backendResult != null) {
            // Garante dados ao vivo frescos de economia e ESPN mesmo se backend não tiver preenchido
            val economy = if (tab == NewsTab.ECONOMIA) {
                backendResult.economyPanel ?: fetchEconomyPanelDirect()
            } else null
            val matches = if (tab == NewsTab.FUTEBOL) {
                if (backendResult.matches.isNotEmpty()) backendResult.matches else fetchEspnMatchesDirect()
            } else emptyList()
            return@withContext backendResult.copy(
                economyPanel = economy,
                matches = matches
            )
        }

        // Fallback direto no aparelho para Painel de Economia e Placares ESPN
        val fallbackEconomy = if (tab == NewsTab.ECONOMIA) fetchEconomyPanelDirect() else null
        val fallbackMatches = if (tab == NewsTab.FUTEBOL) fetchEspnMatchesDirect() else emptyList()

        SectionEdition(
            tab = tab,
            updatedLabel = nowUpdatedLabel(),
            economyPanel = fallbackEconomy,
            matches = fallbackMatches,
            errorMessage = "Servidor de notícias (${prefs.backendUrl}) indisponível no momento. " +
                "Configure o endereço do backend em Configurações para carregar as matérias resumidas e os áudios."
        )
    }

    private fun fetchFromBackend(
        tab: NewsTab,
        prefs: UserPreferences,
        forceRefresh: Boolean
    ): SectionEdition? {
        if (prefs.backendUrl.isBlank()) return null
        val endpoint = if (forceRefresh) {
            "${prefs.backendUrl}/api/sections/${tab.key}/refresh"
        } else {
            "${prefs.backendUrl}/api/sections/${tab.key}"
        }
        val payload = gson.toJson(
            mapOf(
                "favoriteTeam" to prefs.favoriteTeam,
                "city" to prefs.city,
                "stateCode" to prefs.stateCode,
                "region" to prefs.region,
                "latitude" to prefs.latitude,
                "longitude" to prefs.longitude,
                "teamSites" to prefs.teamSites,
                "localSites" to prefs.localSites,
                "extraSitesByTab" to prefs.extraSitesByTab,
                "ttsVoice" to prefs.ttsVoice
            )
        )
        val req = Request.Builder()
            .url(endpoint)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                parseBackendEdition(tab, body)
            }
        }.getOrNull()
    }

    private fun parseBackendEdition(tab: NewsTab, jsonStr: String): SectionEdition {
        val obj = JsonParser.parseString(jsonStr).asJsonObject
        val updated = obj.get("updatedLabel")?.asString ?: nowUpdatedLabel()

        fun parseArticles(arr: JsonArray?): List<NewsArticle> {
            if (arr == null) return emptyList()
            return arr.mapNotNull { el ->
                val a = el.asJsonObject
                NewsArticle(
                    slug = a.get("slug")?.asString ?: return@mapNotNull null,
                    title = a.get("title")?.asString ?: return@mapNotNull null,
                    summary = a.get("summary")?.asString ?: "",
                    sourceName = a.get("sourceName")?.asString ?: "FONTE",
                    sourceUrl = a.get("sourceUrl")?.asString ?: "",
                    dateLabel = a.get("dateLabel")?.asString ?: "",
                    originBadge = a.get("originBadge")?.takeIf { !it.isJsonNull }?.asString,
                    isFavoriteTeam = a.get("isFavoriteTeam")?.asBoolean ?: false,
                    audioUrl = a.get("audioUrl")?.takeIf { !it.isJsonNull }?.asString,
                    audioStatus = a.get("audioStatus")?.asString ?: "ready",
                    publishedAtIso = a.get("publishedAtIso")?.asString ?: ""
                )
            }
        }

        fun parseVideos(arr: JsonArray?, isShort: Boolean): List<VideoItem> {
            if (arr == null) return emptyList()
            return arr.mapNotNull { el ->
                val v = el.asJsonObject
                VideoItem(
                    id = v.get("id")?.asString ?: return@mapNotNull null,
                    title = v.get("title")?.asString ?: "",
                    channelName = v.get("channelName")?.asString ?: "",
                    thumbnailUrl = v.get("thumbnailUrl")?.asString ?: "",
                    youtubeUrl = v.get("youtubeUrl")?.asString ?: "",
                    isShort = isShort,
                    publishedAtIso = v.get("publishedAtIso")?.asString ?: ""
                )
            }
        }

        return SectionEdition(
            tab = tab,
            updatedLabel = updated,
            articles = parseArticles(obj.getAsJsonArray("articles")),
            teamArticles = parseArticles(obj.getAsJsonArray("teamArticles")),
            videos = parseVideos(obj.getAsJsonArray("videos"), false),
            shorts = parseVideos(obj.getAsJsonArray("shorts"), true)
        )
    }

    /**
     * CLIMA VIA OPEN-METEO (portátil, sem chave, usando latitude/longitude + America/Sao_Paulo).
     * Retorna temperatura atual, sensação, umidade, chuva, vento, próximas 12h e próximos 3 dias (SEM incluir hoje).
     */
    suspend fun fetchOpenMeteoWeather(prefs: UserPreferences): WeatherData? =
        withContext(Dispatchers.IO) {
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${prefs.latitude}&longitude=${prefs.longitude}" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                "&hourly=temperature_2m,precipitation_probability,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=America%2FSao_Paulo&forecast_days=5"

            val req = Request.Builder().url(url).build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val root = JsonParser.parseString(resp.body?.string() ?: return@use null).asJsonObject
                    val current = root.getAsJsonObject("current") ?: return@use null
                    val hourly = root.getAsJsonObject("hourly")
                    val daily = root.getAsJsonObject("daily")

                    val currentTemp = current.get("temperature_2m")?.asDouble?.roundToInt()
                        ?: return@use null
                    val feelsLike = current.get("apparent_temperature")?.asDouble?.roundToInt()
                    val humidity = current.get("relative_humidity_2m")?.asDouble?.roundToInt()
                    val windKmh = current.get("wind_speed_10m")?.asDouble?.roundToInt()
                    val currentCode = current.get("weather_code")?.asInt ?: 0

                    // Máx/Mín/Chuva de hoje
                    val todayMax = daily?.getAsJsonArray("temperature_2m_max")?.get(0)?.asDouble?.roundToInt()
                    val todayMin = daily?.getAsJsonArray("temperature_2m_min")?.get(0)?.asDouble?.roundToInt()
                    val todayRain = daily?.getAsJsonArray("precipitation_probability_max")?.get(0)?.asInt

                    // Próximas 12 horas em America/Sao_Paulo
                    val nowSp = ZonedDateTime.now(spZone).toLocalDateTime()
                    val hourlyList = mutableListOf<HourlyForecast>()
                    if (hourly != null) {
                        val times = hourly.getAsJsonArray("time")
                        val temps = hourly.getAsJsonArray("temperature_2m")
                        val rains = hourly.getAsJsonArray("precipitation_probability")
                        val codes = hourly.getAsJsonArray("weather_code")
                        for (i in 0 until times.size()) {
                            val dt = LocalDateTime.parse(times[i].asString)
                            if (dt.isAfter(nowSp) && hourlyList.size < 12) {
                                hourlyList.add(
                                    HourlyForecast(
                                        hourLabel = dt.format(DateTimeFormatter.ofPattern("HH:mm")),
                                        tempC = temps[i]?.takeIf { !it.isJsonNull }?.asDouble?.roundToInt(),
                                        conditionPt = translateWmoCodePtBr(codes[i].asInt),
                                        rainChancePct = rains[i]?.takeIf { !it.isJsonNull }?.asInt
                                    )
                                )
                            }
                        }
                    }

                    // Próximos 3 dias — NUNCA incluir o dia de hoje
                    val todayDate = LocalDate.now(spZone)
                    val next3Days = mutableListOf<DailyForecast>()
                    if (daily != null) {
                        val dTimes = daily.getAsJsonArray("time")
                        val dMax = daily.getAsJsonArray("temperature_2m_max")
                        val dMin = daily.getAsJsonArray("temperature_2m_min")
                        val dRain = daily.getAsJsonArray("precipitation_probability_max")
                        val dCodes = daily.getAsJsonArray("weather_code")
                        for (i in 0 until dTimes.size()) {
                            val date = LocalDate.parse(dTimes[i].asString)
                            if (date.isAfter(todayDate) && next3Days.size < 3) {
                                val dow = date.dayOfWeek.getDisplayName(TextStyle.FULL, ptBr)
                                    .replaceFirstChar { it.uppercase(ptBr) }
                                val mon = date.month.getDisplayName(TextStyle.SHORT, ptBr)
                                    .trimEnd('.')
                                val label = "$dow, ${date.dayOfMonth} de $mon"
                                next3Days.add(
                                    DailyForecast(
                                        dayLabel = label,
                                        conditionPt = translateWmoCodePtBr(dCodes[i].asInt),
                                        maxTempC = dMax[i]?.takeIf { !it.isJsonNull }?.asDouble?.roundToInt(),
                                        minTempC = dMin[i]?.takeIf { !it.isJsonNull }?.asDouble?.roundToInt(),
                                        rainChancePct = dRain[i]?.takeIf { !it.isJsonNull }?.asInt
                                    )
                                )
                            }
                        }
                    }

                    WeatherData(
                        city = prefs.city,
                        stateCode = prefs.stateCode,
                        currentTempC = currentTemp,
                        conditionPt = translateWmoCodePtBr(currentCode),
                        feelsLikeC = feelsLike,
                        maxTempC = todayMax,
                        minTempC = todayMin,
                        rainChancePct = todayRain,
                        humidityPct = humidity,
                        windText = windKmh?.let { "$it km/h" },
                        hourly = hourlyList,
                        nextThreeDays = next3Days,
                        updatedLabel = nowUpdatedLabel()
                    )
                }
            }.getOrNull()
        }

    /**
     * PAINEL DE ECONOMIA DIRETO: AwesomeAPI (USD/EUR/GBP) + Yahoo Finance (^BVSP e US movers) + Brapi (B3).
     */
    suspend fun fetchEconomyPanelDirect(): EconomyPanel = withContext(Dispatchers.IO) {
        val currencies = mutableListOf<CurrencyQuote>()
        var currenciesTs = ""

        // 1. Moedas numa só chamada AwesomeAPI
        runCatching {
            val req = Request.Builder()
                .url("https://economia.awesomeapi.com.br/json/last/USD-BRL,EUR-BRL,GBP-BRL")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JsonParser.parseString(resp.body?.string() ?: "{}").asJsonObject
                    val defs = listOf(
                        Triple("USDBRL", "USD/BRL", "Dólar · USD/BRL"),
                        Triple("EURBRL", "EUR/BRL", "Euro · EUR/BRL"),
                        Triple("GBPBRL", "GBP/BRL", "Libra · GBP/BRL")
                    )
                    defs.forEach { (key, code, label) ->
                        val item = root.getAsJsonObject(key) ?: return@forEach
                        val createDate = item.get("create_date")?.asString ?: ""
                        if (key == "USDBRL" && createDate.length >= 16) {
                            val parts = createDate.split(" ")
                            val ymd = parts[0].split("-")
                            val hm = parts[1].substring(0, 5)
                            currenciesTs = "Cotações de ${ymd[2]}/${ymd[1]} · $hm"
                        }
                        currencies.add(
                            CurrencyQuote(
                                code = code,
                                label = label,
                                bid = item.get("bid")?.asString?.toDoubleOrNull() ?: 0.0,
                                pctChange = item.get("pctChange")?.asString?.toDoubleOrNull() ?: 0.0,
                                high = item.get("high")?.asString?.toDoubleOrNull() ?: 0.0,
                                low = item.get("low")?.asString?.toDoubleOrNull() ?: 0.0,
                                updatedLabel = createDate
                            )
                        )
                    }
                }
            }
        }

        // 2. Ibovespa via Yahoo Finance ^BVSP
        var ibovPoints: Long? = null
        var ibovPct: Double? = null
        val browserUa = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"
        runCatching {
            val req = Request.Builder()
                .url("https://query1.finance.yahoo.com/v8/finance/chart/%5EBVSP?interval=1d&range=1d")
                .header("User-Agent", browserUa)
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JsonParser.parseString(resp.body?.string() ?: "{}").asJsonObject
                    val meta = root.getAsJsonObject("chart")
                        ?.getAsJsonArray("result")?.get(0)?.asJsonObject
                        ?.getAsJsonObject("meta")
                    val price = meta?.get("regularMarketPrice")?.asDouble
                    val prev = meta?.get("chartPreviousClose")?.asDouble
                    if (price != null && prev != null && prev > 0) {
                        ibovPoints = price.toLong()
                        ibovPct = ((price - prev) / prev) * 100.0
                    }
                }
            }
        }

        // 3. Movers EUA via Yahoo Finance screeners
        fun fetchYahooScreener(scrId: String): List<StockMover> = runCatching {
            val req = Request.Builder()
                .url("https://query1.finance.yahoo.com/v1/finance/screener/predefined/saved?scrIds=$scrId&count=5")
                .header("User-Agent", browserUa)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val root = JsonParser.parseString(resp.body?.string() ?: "{}").asJsonObject
                val quotes = root.getAsJsonObject("finance")
                    ?.getAsJsonArray("result")?.get(0)?.asJsonObject
                    ?.getAsJsonArray("quotes") ?: return@use emptyList()
                quotes.take(5).mapNotNull { el ->
                    val q = el.asJsonObject
                    StockMover(
                        symbol = q.get("symbol")?.asString ?: return@mapNotNull null,
                        name = q.get("longName")?.asString ?: q.get("shortName")?.asString ?: "",
                        price = q.get("regularMarketPrice")?.asDouble ?: 0.0,
                        currencyPrefix = "US$ ",
                        pctChange = q.get("regularMarketChangePercent")?.asDouble ?: 0.0
                    )
                }
            }
        }.getOrDefault(emptyList())

        val usGainers = fetchYahooScreener("day_gainers")
        val usLosers = fetchYahooScreener("day_losers")

        // 4. Movers Brasil (B3) via Brapi (sem sufixo F, volume >= 200k, preço >= R$ 1)
        fun fetchBrapiMovers(sortOrder: String): List<StockMover> = runCatching {
            val req = Request.Builder()
                .url("https://brapi.dev/api/quote/list?sortBy=change&sortOrder=$sortOrder&limit=40")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val root = JsonParser.parseString(resp.body?.string() ?: "{}").asJsonObject
                val stocks = root.getAsJsonArray("stocks") ?: return@use emptyList()
                stocks.mapNotNull { el ->
                    val s = el.asJsonObject
                    val symbol = s.get("stock")?.asString ?: return@mapNotNull null
                    if (symbol.endsWith("F")) return@mapNotNull null
                    val close = s.get("close")?.asDouble ?: 0.0
                    val volume = s.get("volume")?.asLong ?: 0L
                    if (close < 1.0 || volume < 200_000L) return@mapNotNull null
                    StockMover(
                        symbol = symbol,
                        name = s.get("name")?.asString ?: symbol,
                        price = close,
                        currencyPrefix = "R$ ",
                        pctChange = s.get("change")?.asDouble ?: 0.0
                    )
                }.take(5)
            }
        }.getOrDefault(emptyList())

        EconomyPanel(
            currencies = currencies,
            currenciesTimestamp = currenciesTs,
            ibovespaPoints = ibovPoints,
            ibovespaPctChange = ibovPct,
            brGainers = fetchBrapiMovers("desc"),
            usGainers = usGainers,
            brLosers = fetchBrapiMovers("asc"),
            usLosers = usLosers
        )
    }

    /**
     * PLACARES AO VIVO VIA ESPN (site.api.espn.com) — grandes ligas e copas, com autores/minutos e (P)/(C).
     */
    suspend fun fetchEspnMatchesDirect(): List<FootballMatch> = withContext(Dispatchers.IO) {
        val leagues = listOf(
            "bra.1" to "Brasileirão Série A",
            "bra.2" to "Brasileirão Série B",
            "bra.copa_do_brazil" to "Copa do Brasil",
            "conmebol.libertadores" to "Libertadores",
            "conmebol.sudamericana" to "Sul-Americana",
            "eng.1" to "Premier League",
            "esp.1" to "La Liga",
            "ita.1" to "Serie A",
            "ger.1" to "Bundesliga",
            "fra.1" to "Ligue 1",
            "por.1" to "Primeira Liga",
            "uefa.champions" to "Liga dos Campeões",
            "usa.1" to "MLS",
            "ksa.1" to "Campeonato Saudita",
            "fifa.world" to "Copa do Mundo",
            "uefa.nations" to "Nations League",
            "conmebol.america" to "Copa América"
        )
        val allMatches = mutableListOf<FootballMatch>()

        leagues.forEach { (leagueSlug, compName) ->
            runCatching {
                val req = Request.Builder()
                    .url("https://site.api.espn.com/apis/site/v2/sports/soccer/$leagueSlug/scoreboard")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val root = JsonParser.parseString(resp.body?.string() ?: "{}").asJsonObject
                    val events = root.getAsJsonArray("events") ?: return@use
                    events.forEach { evEl ->
                        val ev = evEl.asJsonObject
                        val id = ev.get("id")?.asString ?: return@forEach
                        val comp = ev.getAsJsonArray("competitions")?.get(0)?.asJsonObject
                            ?: return@forEach
                        val competitors = comp.getAsJsonArray("competitors") ?: return@forEach
                        var homeObj: JsonObject? = null
                        var awayObj: JsonObject? = null
                        competitors.forEach { cEl ->
                            val c = cEl.asJsonObject
                            if (c.get("homeAway")?.asString == "home") homeObj = c else awayObj = c
                        }
                        if (homeObj == null || awayObj == null) return@forEach

                        val homeId = homeObj!!.getAsJsonObject("team")?.get("id")?.asString ?: ""
                        val homeName = homeObj!!.getAsJsonObject("team")?.get("shortDisplayName")?.asString ?: "Mandante"
                        val awayName = awayObj!!.getAsJsonObject("team")?.get("shortDisplayName")?.asString ?: "Visitante"

                        val statusType = ev.getAsJsonObject("status")?.getAsJsonObject("type")
                        val state = statusType?.get("state")?.asString ?: "pre"
                        val clock = ev.getAsJsonObject("status")?.get("displayClock")?.asString ?: ""
                        val isLive = state == "in"
                        val isFinished = state == "post"

                        val homeScore = if (state == "pre") null else homeObj!!.get("score")?.asString?.toIntOrNull()
                        val awayScore = if (state == "pre") null else awayObj!!.get("score")?.asString?.toIntOrNull()

                        val statusText = when (state) {
                            "in" -> "AO VIVO · $clock"
                            "post" -> "ENCERRADO"
                            else -> {
                                val iso = ev.get("date")?.asString
                                formatEspnPreTime(iso)
                            }
                        }

                        // Gols (excluindo disputa de pênaltis)
                        val goals = mutableListOf<GoalEvent>()
                        val details = comp.getAsJsonArray("details")
                        details?.forEach { dEl ->
                            val d = dEl.asJsonObject
                            val isScoring = d.get("scoringPlay")?.asBoolean ?: false
                            val isShootout = d.get("shootout")?.asBoolean ?: false
                            if (isScoring && !isShootout) {
                                val teamId = d.getAsJsonObject("team")?.get("id")?.asString ?: ""
                                val isPenalty = d.get("penaltyKick")?.asBoolean ?: false
                                val isOwnGoal = d.get("ownGoal")?.asBoolean ?: false
                                val min = d.getAsJsonObject("clock")?.get("displayValue")?.asString
                                    ?.replace("'", "") ?: ""
                                val scorer = d.getAsJsonArray("athletesInvolved")
                                    ?.firstOrNull()?.asJsonObject?.get("shortName")?.asString
                                    ?: "Jogador"
                                goals.add(
                                    GoalEvent(
                                        playerName = scorer,
                                        minute = min,
                                        isPenalty = isPenalty,
                                        isOwnGoal = isOwnGoal,
                                        forHomeTeam = (teamId == homeId)
                                    )
                                )
                            }
                        }

                        allMatches.add(
                            FootballMatch(
                                id = id,
                                competition = compName,
                                homeTeam = homeName,
                                awayTeam = awayName,
                                homeScore = homeScore,
                                awayScore = awayScore,
                                statusText = statusText,
                                isLive = isLive,
                                isFinished = isFinished,
                                goals = goals
                            )
                        )
                    }
                }
            }
        }

        // Ao vivo primeiro, depois próximos, depois encerrados
        allMatches.sortedWith(
            compareByDescending<FootballMatch> { it.isLive }
                .thenBy { it.isFinished }
        )
    }

    private fun formatEspnPreTime(iso: String?): String {
        if (iso.isNullOrBlank()) return "EM BREVE"
        return runCatching {
            val zdt = ZonedDateTime.parse(iso).withZoneSameInstant(spZone)
            val today = LocalDate.now(spZone)
            val prefix = when (zdt.toLocalDate()) {
                today -> "HOJE"
                today.plusDays(1) -> "AMANHÃ"
                else -> zdt.format(DateTimeFormatter.ofPattern("dd/MM"))
            }
            "$prefix · ${zdt.format(DateTimeFormatter.ofPattern("HH:mm"))}"
        }.getOrDefault("EM BREVE")
    }

    private fun translateWmoCodePtBr(code: Int): String = when (code) {
        0 -> "Céu limpo"
        1 -> "Predominantemente limpo"
        2 -> "Parcialmente nublado"
        3 -> "Nublado"
        45, 48 -> "Nevoeiro"
        51 -> "Garoa fraca"
        53 -> "Garoa moderada"
        55 -> "Garoa intensa"
        61 -> "Chuva fraca"
        63 -> "Chuva moderada"
        65 -> "Chuva forte"
        80, 81, 82 -> "Pancadas de chuva"
        95 -> "Tempestades"
        96, 99 -> "Tempestades com granizo"
        else -> "Muito nublado"
    }

    private fun stateToUf(stateName: String): String = when (stateName.lowercase()) {
        "acre" -> "AC"
        "alagoas" -> "AL"
        "amapá", "amapa" -> "AP"
        "amazonas" -> "AM"
        "bahia" -> "BA"
        "ceará", "ceara" -> "CE"
        "distrito federal" -> "DF"
        "espírito santo", "espirito santo" -> "ES"
        "goiás", "goias" -> "GO"
        "maranhão", "maranhao" -> "MA"
        "mato grosso" -> "MT"
        "mato grosso do sul" -> "MS"
        "minas gerais" -> "MG"
        "pará", "para" -> "PA"
        "paraíba", "paraiba" -> "PB"
        "paraná", "parana" -> "PR"
        "pernambuco" -> "PE"
        "piauí", "piaui" -> "PI"
        "rio de janeiro" -> "RJ"
        "rio grande do norte" -> "RN"
        "rio grande do sul" -> "RS"
        "rondônia", "rondonia" -> "RO"
        "roraima" -> "RR"
        "santa catarina" -> "SC"
        "são paulo", "sao paulo" -> "SP"
        "sergipe" -> "SE"
        "tocantins" -> "TO"
        else -> stateName.take(2).uppercase()
    }
}
