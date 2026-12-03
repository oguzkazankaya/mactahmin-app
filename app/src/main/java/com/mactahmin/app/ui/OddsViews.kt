package com.mactahmin.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Analysis
import kotlin.math.abs

/** Kartın kaynağı: bahis şirketlerinin ortalama oranı ya da modelin marjsız oranı */
private enum class Source(val label: String) { MARKET("Piyasa ortalaması"), MODEL("Model oranı") }

/** Biten maçta kazanan seçeneğin turuncu vurgusu (açık ve koyu temada okunur) */
private val WIN_BG = Color(0xFFF6B878)
private val WIN_FG = Color(0xFF2B1600)

/**
 * Oranlar sekmesi: her pazar için tek satırlık bir kart. Şirket oranı varsa piyasa ortalaması,
 * yoksa modelin marjsız (adil) oranı gösterilir. Maç bittiyse kazanan seçenek turuncu ile işaretlenir.
 */
@Composable
fun OddsSection(a: Analysis) {
    val m = a.match
    val p = a.prediction
    val odds = m?.odds
    val hg = m?.homeGoals?.takeIf { m.played }
    val ag = m?.awayGoals?.takeIf { m.played }
    val total = if (hg != null && ag != null) hg + ag else null

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OddsMarketCard(
            title = "Maç Sonucu",
            columns = listOf("1", "X", "2"),
            source = if (odds != null) Source.MARKET else Source.MODEL,
            prices = if (odds != null) listOf(odds.home, odds.draw, odds.away) else listOf(p.home, p.draw, p.away).map(::fair),
            winner = if (hg != null && ag != null) (if (hg > ag) 0 else if (hg == ag) 1 else 2) else null,
        )
        for (l in listOf(1.5, 2.5, 3.5)) {
            val o = p.over(l)
            val market = l == 2.5 && odds?.over25 != null && odds.under25 != null
            OddsMarketCard(
                title = "Alt/Üst ${dec1(l)}",
                columns = listOf("Alt", "Üst"),
                source = if (market) Source.MARKET else Source.MODEL,
                prices = if (market) listOf(odds!!.under25, odds.over25) else listOf(fair(1 - o), fair(o)),
                winner = total?.let { if (it > l) 1 else 0 },
            )
        }
        OddsMarketCard(
            title = "Karşılıklı Gol",
            columns = listOf("Var", "Yok"),
            source = Source.MODEL,
            prices = listOf(fair(p.btts), fair(1 - p.btts)),
            winner = if (hg != null && ag != null) (if (hg > 0 && ag > 0) 0 else 1) else null,
        )
        val line = odds?.ahLine
        if (odds != null && line != null && odds.ahHome != null && odds.ahAway != null) {
            val diff = if (hg != null && ag != null) hg + line - ag else null
            OddsMarketCard(
                title = "Asya Handikapı (${ahText(line)})",
                columns = listOf("1", "2"),
                source = Source.MARKET,
                prices = listOf(odds.ahHome, odds.ahAway),
                winner = diff?.let { if (it >= 0.5) 0 else if (it <= -0.5) 1 else null },
            )
        }
        Text(
            "Piyasa ortalaması: bahis şirketlerinin ortalama oranı (football-data.co.uk). " +
                "Model oranı: tahminimizden hesaplanan marjsız (adil) oran. Türk iddaa oranları henüz eklenmedi.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** Olasılıktan marjsız oran (çok düşük olasılıkta gösterilmez) */
private fun fair(prob: Double): Double? = if (prob >= 0.01) 1 / prob else null

private fun ahText(line: Double): String {
    val s = if (line == 0.0) "0" else (if (line > 0) "+" else "−") + dec2trim(abs(line))
    return "Ev $s"
}

private fun dec2trim(x: Double): String = String.format(TR, "%.2f", x).trimEnd('0').trimEnd(',', '.')

@Composable
private fun OddsMarketCard(title: String, columns: List<String>, source: Source, prices: List<Double?>, winner: Int?) {
    var open by rememberSaveable(title) { mutableStateOf(true) }
    Card(Modifier.fillMaxWidth(), border = cardBorder()) {
        Column(Modifier.animateContentSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "  ${source.label}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (open) "Kapat" else "Aç",
                )
            }
            if (!open) return@Column
            Spacer(Modifier.height(6.dp))
            Row {
                columns.forEach {
                    Text(
                        it,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row {
                prices.forEachIndexed { i, v -> OddCell(v, win = winner == i, modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun OddCell(v: Double?, win: Boolean, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (win) WIN_BG else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (win) WIN_FG else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(horizontal = 3.dp).height(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(v?.let { dec(it) } ?: "-", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}
