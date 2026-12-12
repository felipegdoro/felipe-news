package com.felipenews.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.felipenews.app.data.EconomyPanel
import com.felipenews.app.data.StockMover
import com.felipenews.app.ui.theme.*
import java.text.NumberFormat
import java.util.Locale

@Composable
fun EconomyDashboardPanel(panel: EconomyPanel?) {
    if (panel == null) return
    val ptBr = Locale("pt", "BR")
    val nf2 = NumberFormat.getNumberInstance(ptBr).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    val nfInt = NumberFormat.getIntegerInstance(ptBr)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceDark)
            .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        // 1. Moedas hoje (cores invertidas: alta vermelha, queda verde)
        Text("Moedas hoje", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            panel.currencies.forEach { c ->
                val isUp = c.pctChange >= 0
                val varColor = if (isUp) RedNegative else GreenPositive // Invertido!
                val arrow = if (isUp) "▲" else "▼"
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CardDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(c.label, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Text("R$ ${nf2.format(c.bid)}", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        text = "$arrow ${nf2.format(kotlin.math.abs(c.pctChange))}% no dia",
                        color = varColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Máx R$ ${nf2.format(c.high)} · Mín R$ ${nf2.format(c.low)}",
                        color = TextMuted,
                        fontSize = 9.sp,
                        lineHeight = 12.sp
                    )
                }
            }
        }

        if (panel.currenciesTimestamp.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(panel.currenciesTimestamp, color = TextMuted, fontSize = 11.sp)
        }

        // 2. Ibovespa numa única linha
        if (panel.ibovespaPoints != null && panel.ibovespaPctChange != null) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = BorderDark)
            Spacer(Modifier.height(10.dp))
            val isUp = panel.ibovespaPctChange >= 0
            val color = if (isUp) GreenPositive else RedNegative
            val arrow = if (isUp) "▲" else "▼"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ibovespa", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "${nfInt.format(panel.ibovespaPoints)} pts  $arrow ${nf2.format(kotlin.math.abs(panel.ibovespaPctChange))}%",
                    color = color,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 3. Maiores altas e baixas (Brasil · B3 e Mundo · bolsas dos EUA)
        if (panel.brGainers.isNotEmpty() || panel.usGainers.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = BorderDark)
            Spacer(Modifier.height(10.dp))
            Text("Maiores altas do dia", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            MoverSubgroup("Brasil · B3", panel.brGainers, nf2)
            MoverSubgroup("Mundo · bolsas dos EUA", panel.usGainers, nf2)
        }

        if (panel.brLosers.isNotEmpty() || panel.usLosers.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = BorderDark)
            Spacer(Modifier.height(10.dp))
            Text("Maiores baixas do dia", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            MoverSubgroup("Brasil · B3", panel.brLosers, nf2)
            MoverSubgroup("Mundo · bolsas dos EUA", panel.usLosers, nf2)
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Moedas, bolsa e rankings do dia, atualizados a cada 6 horas junto com as notícias. Ações do mundo: bolsas dos Estados Unidos.",
            color = TextMuted,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun MoverSubgroup(title: String, items: List<StockMover>, nf2: NumberFormat) {
    if (items.isEmpty()) return
    Text(title, color = AccentRed, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
    items.forEach { s ->
        val isUp = s.pctChange >= 0
        val color = if (isUp) GreenPositive else RedNegative
        val arrow = if (isUp) "▲" else "▼"
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(s.symbol, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(62.dp))
            Text(
                text = s.name,
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text("${s.currencyPrefix}${nf2.format(s.price)}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(8.dp))
            Text("$arrow ${nf2.format(kotlin.math.abs(s.pctChange))}%", color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}
