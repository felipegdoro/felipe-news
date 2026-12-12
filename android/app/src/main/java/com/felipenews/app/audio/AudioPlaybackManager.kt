package com.felipenews.app.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.felipenews.app.data.NewsArticle
import com.felipenews.app.data.NewsTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

enum class PlaybackMode {
    IDLE,
    RADIO,
    SINGLE_ARTICLE,
    PODCAST
}

data class AudioUiState(
    val mode: PlaybackMode = PlaybackMode.IDLE,
    val isPlaying: Boolean = false,
    val podcastTab: NewsTab? = null,
    val currentArticle: NewsArticle? = null,
    val currentIndex: Int = -1,
    val totalInQueue: Int = 0,
    val singleArticleSlug: String? = null,
    val radioPlaying: Boolean = false,
    val pendingRefreshNotice: Boolean = false
)

/**
 * Controla Rádio, áudio individual de cartão e Modo Podcast sobre o Media3 nativo.
 * Implementa rigorosamente as regras do Felipe News:
 * - Sempre inicia parado (nunca restaura sessão antiga ao abrir o app)
 * - Fila congelada durante o podcast
 * - Pular (estilo Spotify) silencia a atual na hora, avança sem marcar como ouvida
 * - Só marca como ouvida ao terminar naturalmente até o fim
 * - Trocar de aba, tocar cartão na mão ou abrir vídeo/short para o podcast
 * - Abrir/fechar outra notícia na mesma aba ou rolar a tela NÃO para o podcast
 */
class AudioPlaybackManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onArticleFinished: (NewsArticle) -> Unit,
    private val onPodcastAutoOpen: (NewsArticle) -> Unit,
    private val onPodcastQueueFinished: (NewsTab) -> Unit
) {
    private var controller: MediaController? = null
    private var frozenQueue: List<NewsArticle> = emptyList()
    private val attemptedSlugs = mutableSetOf<String>()

    private val _state = MutableStateFlow(AudioUiState())
    val state: StateFlow<AudioUiState> = _state.asStateFlow()

    fun connect() {
        scope.launch {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val mc = MediaController.Builder(context, token).buildAsync().await()
            controller = mc
            mc.addListener(playerListener)
        }
    }

    fun release() {
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val cur = _state.value
            _state.value = cur.copy(
                isPlaying = isPlaying,
                radioPlaying = (cur.mode == PlaybackMode.RADIO && isPlaying)
            )
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val cur = _state.value
            if (cur.mode != PlaybackMode.PODCAST) return
            val mc = controller ?: return
            val newIdx = mc.currentMediaItemIndex
            if (newIdx in frozenQueue.indices) {
                // Se avançou naturalmente porque a anterior terminou, marca a anterior como consumida
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    val prev = cur.currentArticle
                    if (prev != null) onArticleFinished(prev)
                }
                val nextArticle = frozenQueue[newIdx]
                attemptedSlugs.add(nextArticle.slug)
                _state.value = cur.copy(
                    currentArticle = nextArticle,
                    currentIndex = newIdx
                )
                onPodcastAutoOpen(nextArticle)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val cur = _state.value
            if (playbackState == Player.STATE_ENDED) {
                when (cur.mode) {
                    PlaybackMode.PODCAST -> {
                        cur.currentArticle?.let { onArticleFinished(it) }
                        val tab = cur.podcastTab
                        stopAll()
                        if (tab != null) onPodcastQueueFinished(tab)
                    }
                    PlaybackMode.SINGLE_ARTICLE -> {
                        cur.currentArticle?.let { onArticleFinished(it) }
                        _state.value = AudioUiState()
                    }
                    else -> Unit
                }
            }
        }
    }

    fun toggleRadio(radioName: String, streamUrl: String) {
        val mc = controller ?: return
        val cur = _state.value
        if (cur.mode == PlaybackMode.RADIO && cur.isPlaying) {
            mc.pause()
            _state.value = cur.copy(isPlaying = false, radioPlaying = false)
            return
        }
        val item = MediaItem.Builder()
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(radioName)
                    .setArtist("Felipe News · Ao vivo")
                    .build()
            )
            .build()
        frozenQueue = emptyList()
        mc.setMediaItem(item)
        mc.prepare()
        mc.play()
        _state.value = AudioUiState(
            mode = PlaybackMode.RADIO,
            isPlaying = true,
            radioPlaying = true
        )
    }

    fun playSingleArticle(article: NewsArticle) {
        val mc = controller ?: return
        val url = article.audioUrl ?: return
        // Tocar um cartão na mão para o podcast, sem pausar o cartão tocado
        frozenQueue = emptyList()
        val item = buildArticleMediaItem(article, url)
        mc.setMediaItem(item)
        mc.prepare()
        mc.play()
        _state.value = AudioUiState(
            mode = PlaybackMode.SINGLE_ARTICLE,
            isPlaying = true,
            currentArticle = article,
            singleArticleSlug = article.slug
        )
    }

    fun toggleSingleArticlePause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun startPodcast(tab: NewsTab, articles: List<NewsArticle>) {
        val mc = controller ?: return
        val playable = articles.filter { !it.audioUrl.isNullOrBlank() && it.slug !in attemptedSlugs }
        if (playable.isEmpty()) return

        frozenQueue = playable
        val items = playable.map { buildArticleMediaItem(it, it.audioUrl!!) }
        mc.setMediaItems(items, 0, 0L)
        mc.prepare()
        mc.play()

        val first = playable.first()
        attemptedSlugs.add(first.slug)
        _state.value = AudioUiState(
            mode = PlaybackMode.PODCAST,
            isPlaying = true,
            podcastTab = tab,
            currentArticle = first,
            currentIndex = 0,
            totalInQueue = playable.size,
            pendingRefreshNotice = true
        )
        onPodcastAutoOpen(first)
    }

    fun togglePodcastPauseResume() {
        val mc = controller ?: return
        if (_state.value.mode != PlaybackMode.PODCAST) return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    /**
     * Pular estilo Spotify: silencia a atual na hora, avança imediatamente sem marcar a pulada como ouvida.
     * Se estava pausado, a próxima começa tocando.
     */
    fun skipPodcastNext() {
        val mc = controller ?: return
        val cur = _state.value
        if (cur.mode != PlaybackMode.PODCAST) return

        val nextIdx = cur.currentIndex + 1
        if (nextIdx in frozenQueue.indices) {
            val nextArt = frozenQueue[nextIdx]
            attemptedSlugs.add(nextArt.slug)
            mc.seekTo(nextIdx, 0L)
            mc.play()
            _state.value = cur.copy(
                isPlaying = true,
                currentArticle = nextArt,
                currentIndex = nextIdx
            )
            onPodcastAutoOpen(nextArt)
        } else {
            // Pular a última matéria dispara a atualização de fim de fila
            val tab = cur.podcastTab
            stopAll()
            if (tab != null) onPodcastQueueFinished(tab)
        }
    }

    fun stopPodcastOnly() {
        if (_state.value.mode == PlaybackMode.PODCAST) {
            stopAll()
        }
    }

    fun stopAll() {
        controller?.stop()
        controller?.clearMediaItems()
        frozenQueue = emptyList()
        attemptedSlugs.clear()
        _state.value = AudioUiState()
    }

    private fun buildArticleMediaItem(article: NewsArticle, url: String): MediaItem {
        return MediaItem.Builder()
            .setMediaId(article.slug)
            .setUri(Uri.parse(url))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(article.title)
                    .setArtist("${article.sourceName} · Felipe News")
                    .build()
            )
            .build()
    }
}
