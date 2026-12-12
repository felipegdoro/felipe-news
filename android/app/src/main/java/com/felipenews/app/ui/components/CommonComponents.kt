package com.felipenews.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.felipenews.app.audio.AudioUiState
import com.felipenews.app.audio.PlaybackMode
import com.felipenews.app.data.NewsArticle
import com.felipenews.app.data.NewsTab
import com.felipenews.app.data.VideoItem
import com.felipenews.app.ui.theme.*

fun openExternalUrl(context: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }
}

@Composable
fun SectionHeaderBlock(
    title: String,
    phrase: String,
    updatedLabel: String,
    isLoading: Boolean,
    hasPodcast: Boolean,
    isPodcastPlayingHere: Boolean,
    onRefresh: () -> Unit,
    onTogglePodcast: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 32.sp
        )
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onRefresh,
                colors = ButtonDefaults.buttonColors(containerColor = AccentRed),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Atualizar",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                // Regra: escrito somente "Atualizar", sem o nome da aba junto
                Text("Atualizar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            Column(Modifier.weight(1f)) {
                Text(phrase, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                if (updatedLabel.isNotBlank()) {
                    Text(updatedLabel, color = TextMuted, fontSize = 11.sp)
                }
            }
        }

        if (hasPodcast) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceDark)
                    .border(1.dp, if (isPodcastPlayingHere) AccentRed else BorderDark, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onTogglePodcast,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPodcastPlayingHere) Color(0xFF331520) else AccentRed
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (isPodcastPlayingHere) Icons.Default.Stop else Icons.Default.Headphones,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isPodcastPlayingHere) "Parar o podcast" else "Iniciar podcast",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                Text(
                    text = "Clique para ouvir todas as notícias desta aba, uma atrás da outra. Ao mudar de aba, o podcast para — na nova aba ele aparece de novo para você iniciar.",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun NewsArticleCard(
    article: NewsArticle,
    isExpanded: Boolean,
    isPlayingInPodcast: Boolean,
    isPlayingSingle: Boolean,
    isSingleAudioActive: Boolean,
    onToggleOpen: () -> Unit,
    onPlaySingleAudio: () -> Unit,
    onToggleSinglePause: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CardDark)
            .border(
                width = if (isPlayingInPodcast) 1.5.dp else 1.dp,
                color = if (isPlayingInPodcast) AccentRed else BorderDark,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(16.dp)
    ) {
        // Selo "Tocando agora no podcast" + selo da aba na Top 20
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (article.originBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF281822))
                        .border(1.dp, AccentRed.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = article.originBadge,
                        color = AccentRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (isPlayingInPodcast) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AccentRed)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Tocando agora no podcast",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (article.originBadge != null || isPlayingInPodcast) {
            Spacer(Modifier.height(8.dp))
        }

        // Fonte em vermelho maiúsculo + data clara
        Text(
            text = "${article.sourceName.uppercase()} · ${article.dateLabel.uppercase()}",
            color = AccentRed,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )

        Spacer(Modifier.height(6.dp))

        // Título grande branco
        Text(
            text = article.title,
            color = TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 25.sp,
            modifier = Modifier.clickable { onToggleOpen() }
        )

        Spacer(Modifier.height(8.dp))

        if (!isExpanded) {
            // Começo do resumo próprio em cinza
            Text(
                text = article.summary,
                color = TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onToggleOpen() }
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = AccentRed,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Ler o resumo e ouvir",
                    color = AccentRed,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            // Resumo expandido com selo "Resumo próprio"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("Resumo próprio", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onToggleOpen) {
                    Text("Fechar", color = AccentRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = article.summary,
                color = Color(0xFFE5E7EB),
                fontSize = 15.sp,
                lineHeight = 23.sp
            )

            Spacer(Modifier.height(14.dp))

            // Regra (5a): Enquanto a matéria está no podcast, NÃO mostra player próprio no cartão
            if (isPlayingInPodcast) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF241620))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = AccentRed, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Esta matéria está tocando no podcast — use os controles na barrinha de baixo.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            } else if (!article.audioUrl.isNullOrBlank()) {
                Button(
                    onClick = {
                        if (isSingleAudioActive) onToggleSinglePause() else onPlaySingleAudio()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentRed),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = if (isPlayingSingle) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isPlayingSingle) "Pausar áudio" else "Ouvir",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Link mantido em todo cartão (aberto ou fechado)
        Text(
            text = "Ler a matéria completa em ${article.sourceName} ↗",
            color = TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.clickable { openExternalUrl(context, article.sourceUrl) }
        )
    }
}

@Composable
fun VideosSectionGrid(
    title: String,
    items: List<VideoItem>,
    onVideoClick: (VideoItem) -> Unit
) {
    if (items.isEmpty()) return
    val context = LocalContext.current

    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))

        val rows = items.chunked(2)
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { video ->
                    VideoThumbnailCard(
                        video = video,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onVideoClick(video)
                            openExternalUrl(context, video.youtubeUrl)
                        }
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun VideoThumbnailCard(
    video: VideoItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CardDark)
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (video.isShort) 0.72f else 1.77f)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(AccentRed.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Abrir no YouTube", tint = Color.White)
            }
        }
        Column(Modifier.padding(10.dp)) {
            Text(
                text = video.channelName.uppercase(),
                color = AccentRed,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = video.title,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
fun PodcastMiniPlayerBar(
    audioState: AudioUiState,
    onTogglePause: () -> Unit,
    onSkipNext: () -> Unit,
    onStop: () -> Unit
) {
    if (audioState.mode != PlaybackMode.PODCAST) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF141B26))
            .border(1.dp, AccentRed.copy(alpha = 0.5f))
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "MODO PODCAST · ${audioState.currentIndex + 1}/${audioState.totalInQueue}",
                    color = AccentRed,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = audioState.currentArticle?.title ?: "",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (audioState.pendingRefreshNotice) {
                    Text(
                        text = "A página atualiza quando terminar de ouvir todas as notícias.",
                        color = TextMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Pausar / Continuar
            IconButton(
                onClick = onTogglePause,
                modifier = Modifier.size(38.dp).clip(CircleShape).background(AccentRed)
            ) {
                Icon(
                    imageVector = if (audioState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Pausar ou continuar",
                    tint = Color.White
                )
            }

            // Pular estilo Spotify (entre Pause e Stop)
            IconButton(
                onClick = onSkipNext,
                modifier = Modifier.size(38.dp).clip(CircleShape).background(SurfaceDark)
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Pular para a próxima notícia",
                    tint = TextPrimary
                )
            }

            // Parar
            IconButton(
                onClick = onStop,
                modifier = Modifier.size(38.dp).clip(CircleShape).background(SurfaceDark)
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = "Parar podcast",
                    tint = TextSecondary
                )
            }
        }
    }
}
