package com.felipenews.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.felipenews.app.audio.AudioPlaybackManager
import com.felipenews.app.audio.AudioUiState
import com.felipenews.app.audio.PlaybackMode
import com.felipenews.app.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AppUiState(
    val prefs: UserPreferences = UserPreferences(),
    val showSettings: Boolean = false,
    val activeTab: NewsTab = NewsTab.TOP20,
    val editions: Map<NewsTab, SectionEdition> = emptyMap(),
    val loadingTabs: Set<NewsTab> = emptySet(),
    val consumedKeys: Set<String> = emptySet(),
    val watchedVideoIds: Set<String> = emptySet(),
    // Controle de notícia expandida (auto-aberta vs manual)
    val autoOpenedSlug: String? = null,
    val manuallyOpenedSlug: String? = null,
    val manuallyClosedAutoSlug: String? = null,
    val scrollToSlugTrigger: Pair<String, Long>? = null,
    // Aviso de gol ao vivo na aba Futebol
    val activeGoalAlert: GoalAlert? = null,
    val highlightedMatchId: String? = null
) {
    val effectiveOpenedSlug: String?
        get() = manuallyOpenedSlug ?: autoOpenedSlug?.takeIf { it != manuallyClosedAutoSlug }
}

class FelipeNewsViewModel(application: Application) : AndroidViewModel(application) {

    private val store = UserPreferencesStore(application)
    private val repo = NewsRepository()

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    val audioManager = AudioPlaybackManager(
        context = application,
        scope = viewModelScope,
        onArticleFinished = { article ->
            viewModelScope.launch {
                store.markArticleConsumed(article.slug, article.sourceUrl, article.title)
            }
        },
        onPodcastAutoOpen = { article ->
            handlePodcastAutoAdvance(article)
        },
        onPodcastQueueFinished = { tab ->
            // Fecha a última notícia auto-aberta e atualiza a aba
            _uiState.update { it.copy(autoOpenedSlug = null, manuallyClosedAutoSlug = null) }
            refreshTab(tab, forceRefresh = true, continuePodcastIfNew = true)
        }
    )

    val audioState: StateFlow<AudioUiState> = audioManager.state

    private var footballPollJob: Job? = null
    private var previousScores: Map<String, Pair<Int, Int>>? = null
    private var pendingRefreshAfterPodcast: NewsTab? = null

    init {
        audioManager.connect()

        viewModelScope.launch {
            store.preferencesFlow.collect { prefs ->
                val wasDone = _uiState.value.prefs.onboardingDone
                _uiState.update { it.copy(prefs = prefs) }
                if (prefs.onboardingDone && !wasDone) {
                    loadInitialTab()
                }
            }
        }
        viewModelScope.launch {
            store.consumedArticlesFlow.collect { set ->
                _uiState.update { it.copy(consumedKeys = set) }
            }
        }
        viewModelScope.launch {
            store.watchedVideosFlow.collect { set ->
                _uiState.update { it.copy(watchedVideoIds = set) }
            }
        }
    }

    override fun onCleared() {
        footballPollJob?.cancel()
        audioManager.release()
        super.onCleared()
    }

    private fun loadInitialTab() {
        refreshTab(NewsTab.TOP20, forceRefresh = false)
    }

    fun saveUserPreferences(newPrefs: UserPreferences) {
        viewModelScope.launch {
            store.savePreferences(newPrefs.copy(onboardingDone = true))
            _uiState.update { it.copy(showSettings = false) }
            refreshTab(_uiState.value.activeTab, forceRefresh = true)
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false) }
    }

    suspend fun searchCity(query: String): List<GeoCityResult> = repo.searchCityCoordinates(query)

    fun selectTab(tab: NewsTab) {
        val current = _uiState.value.activeTab
        if (current == tab) return

        // Mudar de aba sempre para o podcast e desarma o modo
        audioManager.stopPodcastOnly()

        // Sair da aba Futebol zera a base de comparação de gols (regra do prompt)
        if (current == NewsTab.FUTEBOL) {
            stopFootballPolling()
            previousScores = null
            _uiState.update { it.copy(activeGoalAlert = null, highlightedMatchId = null) }
        }

        _uiState.update {
            it.copy(
                activeTab = tab,
                autoOpenedSlug = null,
                manuallyOpenedSlug = null,
                manuallyClosedAutoSlug = null
            )
        }

        if (_uiState.value.editions[tab] == null) {
            refreshTab(tab, forceRefresh = false)
        }

        if (tab == NewsTab.FUTEBOL) {
            startFootballPolling()
        }
    }

    fun refreshTab(
        tab: NewsTab,
        forceRefresh: Boolean = true,
        continuePodcastIfNew: Boolean = false
    ) {
        // Se o podcast está tocando nesta aba, adiar a atualização para o fim da fila
        val aState = audioState.value
        if (aState.mode == PlaybackMode.PODCAST && aState.podcastTab == tab && !continuePodcastIfNew) {
            pendingRefreshAfterPodcast = tab
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(loadingTabs = it.loadingTabs + tab) }
            val edition = repo.fetchSection(tab, _uiState.value.prefs, forceRefresh)
            _uiState.update { state ->
                val existing = state.editions[tab]
                // Regra: botão Atualizar só atualiza notícias (e painel em Economia); preserva vídeos/shorts e último clima válido em falha
                val merged = if (tab == NewsTab.CLIMA && edition.weather == null && existing?.weather != null) {
                    existing.copy(errorMessage = edition.errorMessage)
                } else if (forceRefresh && existing != null && tab != NewsTab.CLIMA) {
                    edition.copy(
                        videos = if (existing.videos.isNotEmpty()) existing.videos else edition.videos,
                        shorts = if (existing.shorts.isNotEmpty()) existing.shorts else edition.shorts
                    )
                } else {
                    edition
                }
                state.copy(
                    editions = state.editions + (tab to merged),
                    loadingTabs = state.loadingTabs - tab
                )
            }

            if (continuePodcastIfNew) {
                val freshArticles = getVisibleArticles(tab)
                if (freshArticles.isNotEmpty()) {
                    audioManager.startPodcast(tab, freshArticles)
                }
            }
        }
    }

    fun getVisibleArticles(tab: NewsTab): List<NewsArticle> {
        val state = _uiState.value
        val edition = state.editions[tab] ?: return emptyList()
        val combined = if (tab == NewsTab.FUTEBOL) {
            edition.teamArticles + edition.articles
        } else {
            edition.articles
        }
        val playing = audioState.value.currentArticle
        val filtered = combined.filter { art ->
            val isPlayingNow = playing?.slug == art.slug && audioState.value.podcastTab == tab
            isPlayingNow || !isArticleConsumed(art, state.consumedKeys)
        }.toMutableList()

        // Regra Top 20 / lista viva: se a matéria tocando saiu da seleção, recoloca enquanto toca
        if (playing != null && audioState.value.mode == PlaybackMode.PODCAST &&
            audioState.value.podcastTab == tab && filtered.none { it.slug == playing.slug }
        ) {
            val insertIdx = audioState.value.currentIndex.coerceIn(0, filtered.size)
            filtered.add(insertIdx, playing)
        }
        return filtered
    }

    fun isArticleConsumed(article: NewsArticle, consumed: Set<String>): Boolean {
        return "slug:${article.slug}" in consumed ||
            "url:${article.sourceUrl.lowercase().trim()}" in consumed ||
            "title:${article.title.lowercase().trim()}" in consumed
    }

    fun startOrStopPodcast(tab: NewsTab) {
        val aState = audioState.value
        if (aState.mode == PlaybackMode.PODCAST && aState.podcastTab == tab) {
            // Parar o podcast deixa a notícia aberta para leitura manual se a pessoa quiser
            val openSlug = _uiState.value.effectiveOpenedSlug
            audioManager.stopPodcastOnly()
            _uiState.update {
                it.copy(
                    autoOpenedSlug = null,
                    manuallyOpenedSlug = openSlug,
                    manuallyClosedAutoSlug = null
                )
            }
            pendingRefreshAfterPodcast?.let { pendingTab ->
                pendingRefreshAfterPodcast = null
                refreshTab(pendingTab, forceRefresh = true)
            }
        } else {
            val list = getVisibleArticles(tab)
            audioManager.startPodcast(tab, list)
        }
    }

    private fun handlePodcastAutoAdvance(article: NewsArticle) {
        _uiState.update { state ->
            // Se a pessoa abriu OUTRA notícia na mão, não tira da leitura nem abre por cima
            val manual = state.manuallyOpenedSlug
            if (manual != null && manual != article.slug) {
                state.copy(autoOpenedSlug = article.slug)
            } else {
                // Alcançou a notícia em leitura manual ou não há leitura manual ativa: adota e abre
                state.copy(
                    autoOpenedSlug = article.slug,
                    manuallyOpenedSlug = null,
                    manuallyClosedAutoSlug = null,
                    scrollToSlugTrigger = article.slug to System.currentTimeMillis()
                )
            }
        }
    }

    /**
     * Abertura/fechamento manual de uma notícia na tela (NÃO para o podcast na mesma aba).
     */
    fun toggleArticleOpenManual(article: NewsArticle) {
        val state = _uiState.value
        val currentlyOpen = state.effectiveOpenedSlug == article.slug

        if (currentlyOpen) {
            // Fechar na mão: se era a auto-aberta do podcast, suprime reabertura nesta faixa
            val isAuto = state.autoOpenedSlug == article.slug
            _uiState.update {
                it.copy(
                    manuallyOpenedSlug = null,
                    manuallyClosedAutoSlug = if (isAuto) article.slug else it.manuallyClosedAutoSlug
                )
            }
        } else {
            // Abrir na mão: marca como lida e mantém podcast tocando
            viewModelScope.launch {
                store.markArticleConsumed(article.slug, article.sourceUrl, article.title)
            }
            _uiState.update {
                it.copy(
                    manuallyOpenedSlug = article.slug,
                    manuallyClosedAutoSlug = null
                )
            }
        }
    }

    fun onVideoOrShortClicked(video: VideoItem) {
        // Abrir vídeo/short para o podcast
        audioManager.stopPodcastOnly()
        viewModelScope.launch {
            store.markVideoWatched(video.id)
        }
    }

    fun dismissGoalAlert() {
        _uiState.update { it.copy(activeGoalAlert = null) }
    }

    private fun startFootballPolling() {
        footballPollJob?.cancel()
        footballPollJob = viewModelScope.launch {
            while (true) {
                val matches = repo.fetchEspnMatchesDirect()
                if (matches.isNotEmpty()) {
                    detectNewGoals(matches)
                    _uiState.update { state ->
                        val cur = state.editions[NewsTab.FUTEBOL] ?: SectionEdition(NewsTab.FUTEBOL)
                        state.copy(
                            editions = state.editions + (NewsTab.FUTEBOL to cur.copy(matches = matches))
                        )
                    }
                }
                delay(60_000L) // A cada 1 minuto enquanto a aba Futebol estiver aberta
            }
        }
    }

    private fun stopFootballPolling() {
        footballPollJob?.cancel()
        footballPollJob = null
    }

    private fun detectNewGoals(matches: List<FootballMatch>) {
        val currentMap = matches.mapNotNull { m ->
            if (m.homeScore != null && m.awayScore != null) {
                m.id to (m.homeScore to m.awayScore)
            } else null
        }.toMap()

        val prev = previousScores
        if (prev != null) {
            for (m in matches) {
                val old = prev[m.id] ?: continue
                val hs = m.homeScore ?: continue
                val ascore = m.awayScore ?: continue
                if (hs > old.first || ascore > old.second) {
                    val scoredHome = hs > old.first
                    val teamName = if (scoredHome) m.homeTeam else m.awayTeam
                    val lastGoal = m.goals.lastOrNull { it.forHomeTeam == scoredHome }
                    val alert = GoalAlert(
                        matchId = m.id,
                        scoringTeam = teamName,
                        playerName = lastGoal?.playerName ?: "",
                        minute = lastGoal?.minute ?: "",
                        isPenalty = lastGoal?.isPenalty ?: false,
                        isOwnGoal = lastGoal?.isOwnGoal ?: false,
                        scoreLine = "${m.homeTeam} $hs x $ascore ${m.awayTeam}",
                        competition = m.competition
                    )
                    _uiState.update {
                        it.copy(activeGoalAlert = alert, highlightedMatchId = m.id)
                    }
                    // Some sozinho depois de 45 segundos
                    viewModelScope.launch {
                        delay(45_000L)
                        if (_uiState.value.activeGoalAlert?.createdAtMs == alert.createdAtMs) {
                            _uiState.update { it.copy(activeGoalAlert = null) }
                        }
                    }
                    break
                }
            }
        }
        // Primeira leitura ao entrar é só base de comparação
        previousScores = currentMap
    }
}
