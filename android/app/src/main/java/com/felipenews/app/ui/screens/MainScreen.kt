package com.felipenews.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.felipenews.app.audio.PlaybackMode
import com.felipenews.app.data.NewsTab
import com.felipenews.app.ui.FelipeNewsViewModel
import com.felipenews.app.ui.components.*
import com.felipenews.app.ui.theme.*

@Composable
fun MainScreen(viewModel: FelipeNewsViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val audioState by viewModel.audioState.collectAsState()
    val context = LocalContext.current

    if (!uiState.prefs.onboardingDone || uiState.showSettings) {
        OnboardingScreen(
            initialPrefs = uiState.prefs,
            isEditingExisting = uiState.prefs.onboardingDone,
            onSearchCity = { viewModel.searchCity(it) },
            onSave = { viewModel.saveUserPreferences(it) },
            onCancel = if (uiState.prefs.onboardingDone) { { viewModel.closeSettings() } } else null
        )
        return
    }

    val listState = rememberLazyListState()
    val activeTab = uiState.activeTab
    val edition = uiState.editions[activeTab]
    val visibleArticles = remember(uiState, audioState) { viewModel.getVisibleArticles(activeTab) }

    // Toda troca de aba zera a rolagem do contêiner para o topo
    LaunchedEffect(activeTab) {
        listState.scrollToItem(0)
    }

    // Acompanhamento automático do podcast: rola até a notícia que está tocando
    LaunchedEffect(uiState.scrollToSlugTrigger) {
        val targetSlug = uiState.scrollToSlugTrigger?.first ?: return@LaunchedEffect
        val idx = visibleArticles.indexOfFirst { it.slug == targetSlug }
        if (idx >= 0) {
            // +2 compensa cabeçalho/blocos acima da lista
            listState.animateScrollToItem(idx + 1)
        }
    }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgDark)
                    .statusBarsPadding()
            ) {
                // Topo: Rádio com botão play redondo vermelho à esquerda + Título Felipe News + Configurações
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = {
                            val stream = uiState.prefs.radioStreamUrl
                            if (stream.isNotBlank()) {
                                viewModel.audioManager.toggleRadio(uiState.prefs.radioName, stream)
                            } else {
                                openExternalUrl(context, uiState.prefs.radioPageUrl)
                            }
                        },
                        modifier = Modifier.size(42.dp).clip(CircleShape).background(AccentRed)
                    ) {
                        Icon(
                            imageVector = if (audioState.radioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Rádio ao vivo",
                            tint = Color.White
                        )
                    }

                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Felipe News",
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${uiState.prefs.radioName} · ${if (audioState.radioPlaying) "Ao vivo" else "Pausada"}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                openExternalUrl(context, uiState.prefs.radioPageUrl)
                            }
                        )
                    }

                    IconButton(onClick = { viewModel.openSettings() }) {
                        Icon(Icons.Default.Settings, contentDescription = "Configurações", tint = TextSecondary)
                    }
                }

                // Barra de Abas rolável com aba ativa em vermelho e sublinhada
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    NewsTab.entries.forEach { tab ->
                        val isActive = tab == activeTab
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { viewModel.selectTab(tab) }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = tab.displayTitle(uiState.prefs),
                                color = if (isActive) AccentRed else TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (isActive) 32.dp else 0.dp)
                                    .height(2.5.dp)
                                    .background(if (isActive) AccentRed else Color.Transparent)
                            )
                        }
                    }
                }
                HorizontalDivider(color = BorderDark)
            }
        },
        bottomBar = {
            PodcastMiniPlayerBar(
                audioState = audioState,
                onTogglePause = { viewModel.audioManager.togglePodcastPauseResume() },
                onSkipNext = { viewModel.audioManager.skipPodcastNext() },
                onStop = { viewModel.startOrStopPodcast(audioState.podcastTab ?: activeTab) }
            )
        }
    ) { innerPadding ->
        val isPodcastHere = audioState.mode == PlaybackMode.PODCAST && audioState.podcastTab == activeTab

        // Filtragem de vídeos/shorts assistidos ANTES do corte de exibição (4 vídeos, 6 shorts)
        val displayVideos = (edition?.videos ?: emptyList())
            .filter { it.id !in uiState.watchedVideoIds }
            .take(4)
        val displayShorts = (edition?.shorts ?: emptyList())
            .filter { it.id !in uiState.watchedVideoIds }
            .take(6)

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Cabeçalho da aba (Título branco, Atualizar, frase, podcast)
            item(key = "header_${activeTab.key}") {
                SectionHeaderBlock(
                    title = activeTab.sectionHeaderTitle(uiState.prefs),
                    phrase = activeTab.subtitlePhrase(),
                    updatedLabel = edition?.updatedLabel ?: "",
                    isLoading = activeTab in uiState.loadingTabs,
                    hasPodcast = activeTab.hasPodcast(),
                    isPodcastPlayingHere = isPodcastHere,
                    onRefresh = { viewModel.refreshTab(activeTab, forceRefresh = true) },
                    onTogglePodcast = { viewModel.startOrStopPodcast(activeTab) }
                )
            }

            // Aba Clima (somente o layout do clima, nada mais)
            if (activeTab == NewsTab.CLIMA) {
                item(key = "weather_body") {
                    WeatherTabBody(
                        cityName = uiState.prefs.city,
                        weather = edition?.weather,
                        errorMessage = edition?.errorMessage
                    )
                }
                return@LazyColumn
            }

            // Painel no topo de Economia
            if (activeTab == NewsTab.ECONOMIA) {
                item(key = "economy_panel") {
                    EconomyDashboardPanel(panel = edition?.economyPanel)
                }
            }

            // Jogos ao vivo no topo de Futebol
            if (activeTab == NewsTab.FUTEBOL) {
                item(key = "football_matches") {
                    LiveMatchesBlock(
                        matches = edition?.matches ?: emptyList(),
                        goalAlert = uiState.activeGoalAlert,
                        highlightedMatchId = uiState.highlightedMatchId,
                        onDismissGoalAlert = { viewModel.dismissGoalAlert() }
                    )
                }
            }

            // Mensagem informativa se o backend ainda não foi conectado
            if (!edition?.errorMessage.isNullOrBlank() && visibleArticles.isEmpty()) {
                item(key = "error_box") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceDark)
                            .padding(16.dp)
                    ) {
                        Text(edition!!.errorMessage!!, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }

            // Bloco do time do coração destacado em Futebol
            if (activeTab == NewsTab.FUTEBOL) {
                val teamList = visibleArticles.filter { it.isFavoriteTeam }
                val generalList = visibleArticles.filter { !it.isFavoriteTeam }

                if (teamList.isNotEmpty()) {
                    item(key = "team_header") {
                        Text(
                            text = uiState.prefs.favoriteTeam,
                            color = AccentRed,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    items(teamList, key = { "team_${it.slug}" }) { article ->
                        ArticleCardWrapper(article, uiState, audioState, isPodcastHere, viewModel)
                    }
                }
                if (generalList.isNotEmpty()) {
                    item(key = "general_fut_header") {
                        Text(
                            text = "Brasil e Mundo",
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(generalList, key = { "gen_${it.slug}" }) { article ->
                        ArticleCardWrapper(article, uiState, audioState, isPodcastHere, viewModel)
                    }
                }
            } else {
                // Demais abas de notícias
                items(visibleArticles, key = { it.slug }) { article ->
                    ArticleCardWrapper(article, uiState, audioState, isPodcastHere, viewModel)
                }
            }

            // Vídeos do dia (nunca na Top 20)
            if (activeTab != NewsTab.TOP20 && displayVideos.isNotEmpty()) {
                item(key = "videos_${activeTab.key}") {
                    VideosSectionGrid(
                        title = "Vídeos do dia",
                        items = displayVideos,
                        onVideoClick = { viewModel.onVideoOrShortClicked(it) }
                    )
                }
            }

            // shorts por último, fechando a página (s minúsculo conforme regra)
            if (activeTab != NewsTab.TOP20 && displayShorts.isNotEmpty()) {
                item(key = "shorts_${activeTab.key}") {
                    val shortsTitle = if (activeTab == NewsTab.ECONOMIA) {
                        "shorts — economia em vídeo"
                    } else {
                        "shorts"
                    }
                    VideosSectionGrid(
                        title = shortsTitle,
                        items = displayShorts,
                        onVideoClick = { viewModel.onVideoOrShortClicked(it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ArticleCardWrapper(
    article: com.felipenews.app.data.NewsArticle,
    uiState: com.felipenews.app.ui.AppUiState,
    audioState: com.felipenews.app.audio.AudioUiState,
    isPodcastHere: Boolean,
    viewModel: FelipeNewsViewModel
) {
    val isPlayingInPodcast = isPodcastHere && audioState.currentArticle?.slug == article.slug
    val isSingleActive = audioState.mode == PlaybackMode.SINGLE_ARTICLE && audioState.singleArticleSlug == article.slug
    val isSinglePlaying = isSingleActive && audioState.isPlaying

    NewsArticleCard(
        article = article,
        isExpanded = uiState.effectiveOpenedSlug == article.slug,
        isPlayingInPodcast = isPlayingInPodcast,
        isPlayingSingle = isSinglePlaying,
        isSingleAudioActive = isSingleActive,
        onToggleOpen = { viewModel.toggleArticleOpenManual(article) },
        onPlaySingleAudio = { viewModel.audioManager.playSingleArticle(article) },
        onToggleSinglePause = { viewModel.audioManager.toggleSingleArticlePause() }
    )
}
