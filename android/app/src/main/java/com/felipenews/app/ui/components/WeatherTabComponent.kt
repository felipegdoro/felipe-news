package com.felipenews.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.felipenews.app.data.WeatherData
import com.felipenews.app.ui.theme.*

/**
 * Layout exato especificado para a aba Clima:
 * - Cartão principal azul-escuro #1d2733, borda 12dp, padding 20dp
 * - Rótulo "TEMPERATURA · CIDADE (UF)" 12sp negrito #f43f5e
 * - Esquerda: temperatura 60sp negrito, descrição, sensação (se existir)
 * - Direita: grade 2 colunas (Máx, Mín, Chuva, Umidade) e Vento ocupando 2 colunas
 * - "Próximas horas": grade 4 colunas com 12 cartões
 * - "Próximos 3 dias": lista vertical com divisórias (sem incluir hoje)
 * - Sem ícones de clima, nascer/pôr do sol, pressão, UV ou visibilidade
 */
@Composable
fun WeatherTabBody(
    cityName: String,
    weather: WeatherData?,
    errorMessage: String?
) {
    if (!errorMessage.isNullOrBlank() && weather != null) {
        Text(
            text = errorMessage,
            color = AccentRed,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )
    }

    if (weather == null || weather.currentTempC == null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(WeatherCardDark)
                .padding(20.dp)
        ) {
            Text("Clima indisponível no momento", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Não foi possível buscar o tempo de $cityName nesta edição. Toque em “Atualizar” para tentar de novo.",
                color = TextSecondary,
                fontSize = 14.sp
            )
        }
        return
    }

    // Cartão principal
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WeatherCardDark)
            .padding(20.dp)
    ) {
        Text(
            text = "TEMPERATURA · ${weather.city.uppercase()} (${weather.stateCode.uppercase()})",
            color = AccentRed,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Esquerda
            Column(Modifier.weight(1f)) {
                Text(
                    text = "${weather.currentTempC}°C",
                    color = TextPrimary,
                    fontSize = 60.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 64.sp
                )
                Text(
                    text = weather.conditionPt,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                if (weather.feelsLikeC != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Sensação de ${weather.feelsLikeC}°C",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                }
            }

            // Direita: grade 2 colunas (Máx, Mín, Chuva, Umidade) + Vento ocupando 2 colunas
            Column(Modifier.width(150.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    weather.maxTempC?.let { WeatherMetric("Máx", "${it}°C", Modifier.weight(1f)) }
                    weather.minTempC?.let { WeatherMetric("Mín", "${it}°C", Modifier.weight(1f)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    weather.rainChancePct?.let { WeatherMetric("Chuva", "${it}%", Modifier.weight(1f)) }
                    weather.humidityPct?.let { WeatherMetric("Umidade", "${it}%", Modifier.weight(1f)) }
                }
                weather.windText?.let {
                    WeatherMetric("Vento", it, Modifier.fillMaxWidth())
                }
            }
        }

        if (!weather.alertText.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Text("⚠ ${weather.alertText}", color = AccentRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    // Próximas horas (4 colunas no celular, 12 cartões)
    if (weather.hourly.isNotEmpty()) {
        Spacer(Modifier.height(22.dp))
        Text("Próximas horas", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        weather.hourly.take(12).chunked(4).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { h ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceDark)
                            .padding(8.dp)
                    ) {
                        Text(h.hourLabel, color = TextSecondary, fontSize = 11.sp)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = h.tempC?.let { "${it}°C" } ?: "—",
                            color = TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = h.conditionPt,
                            color = TextSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (h.rainChancePct != null) {
                            Text("${h.rainChancePct}% chuva", color = AccentRed, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

    // Próximos 3 dias (sem incluir hoje)
    if (weather.nextThreeDays.isNotEmpty()) {
        Spacer(Modifier.height(18.dp))
        Text("Próximos 3 dias", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark)
                .padding(horizontal = 14.dp)
        ) {
            weather.nextThreeDays.forEachIndexed { idx, d ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(d.dayLabel, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = d.conditionPt,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val maxStr = d.maxTempC?.let { "${it}°C" } ?: "—"
                        val minStr = d.minTempC?.let { "${it}°C" } ?: "—"
                        Text("$maxStr / $minStr", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        if (d.rainChancePct != null) {
                            Text("${d.rainChancePct}% de chuva", color = AccentRed, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (idx < weather.nextThreeDays.lastIndex) {
                    HorizontalDivider(color = BorderDark)
                }
            }
        }
    }
}

@Composable
private fun WeatherMetric(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = TextSecondary, fontSize = 11.sp)
        Text(value, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
