package com.felipenews.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.felipenews.app.data.FootballMatch
import com.felipenews.app.data.GoalAlert
import com.felipenews.app.ui.theme.*

@Composable
fun GoalAlertBanner(
    alert: GoalAlert,
    onDismiss: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "goalAlertAnim")
    val blinkAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blink"
    )
    val ballOffsetY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -8f,
        animationSpec = infiniteRepeatable(
            animation = tween(380, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bounce"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF2A121C))
            .border(1.5.dp, AccentRed, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.alpha(blinkAlpha)
            ) {
                // Regra: escrever só "Gol do <nome do time>" + emoji de bola ⚽ pulando e piscando juntos
                Text(
                    text = "Gol do ${alert.scoringTeam} ",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "⚽",
                    fontSize = 18.sp,
                    modifier = Modifier.offset(y = ballOffsetY.dp)
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Fechar", tint = TextSecondary)
            }
        }

        val tag = when {
            alert.isPenalty -> " (P)"
            alert.isOwnGoal -> " (C)"
            else -> ""
        }
        if (alert.playerName.isNotBlank()) {
            Text(
                text = "${alert.playerName} ${alert.minute}'$tag",
                color = AccentRed,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${alert.scoreLine} · ${alert.competition}",
            color = TextSecondary,
            fontSize = 13.sp
        )
    }
}

@Composable
fun LiveMatchesBlock(
    matches: List<FootballMatch>,
    goalAlert: GoalAlert?,
    highlightedMatchId: String?,
    onDismissGoalAlert: () -> Unit
) {
    val context = LocalContext.current

    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        if (goalAlert != null) {
            GoalAlertBanner(alert = goalAlert, onDismiss = onDismissGoalAlert)
        }

        Text(
            text = "Jogos ao vivo e próximos",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)) {
            Text("Fonte dos placares ao vivo: ", color = TextSecondary, fontSize = 12.sp)
            Text(
                text = "ESPN",
                color = AccentRed,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { openExternalUrl(context, "https://www.espn.com.br/") }
            )
        }

        if (matches.isEmpty()) {
            Text(
                text = "Nenhum jogo em destaque encontrado neste momento.",
                color = TextMuted,
                fontSize = 13.sp
            )
        } else {
            matches.take(15).forEach { m ->
                val isHighlighted = m.id == highlightedMatchId
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isHighlighted) Color(0xFF281620) else SurfaceDark)
                        .border(1.dp, if (isHighlighted || m.isLive) AccentRed.copy(alpha = 0.7f) else BorderDark, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(m.competition.uppercase(), color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = m.statusText,
                            color = if (m.isLive) AccentRed else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = m.homeTeam,
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        val scoreText = if (m.homeScore != null && m.awayScore != null) {
                            "${m.homeScore}  ×  ${m.awayScore}"
                        } else "×"
                        Text(
                            text = scoreText,
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                        Text(
                            text = m.awayTeam,
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Autores dos gols alinhados sob mandante e visitante
                    val homeGoals = m.goals.filter { it.forHomeTeam }
                    val awayGoals = m.goals.filter { !it.forHomeTeam }
                    if (homeGoals.isNotEmpty() || awayGoals.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                homeGoals.forEach { g ->
                                    Text(g.formatted(), color = TextSecondary, fontSize = 11.sp)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                awayGoals.forEach { g ->
                                    Text(g.formatted(), color = TextSecondary, fontSize = 11.sp, textAlign = TextAlign.End)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
