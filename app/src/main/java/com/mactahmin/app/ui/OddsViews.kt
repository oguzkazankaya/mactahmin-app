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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.OddsBook
import kotlin.math.abs

/** Tablodaki bir satır: şirket adı ve seçeneklerin oranları */
private class OddsLine(val name: String, val prices: List<Double?>, val kind: LineKind = LineKind.BOOK)

private enum class LineKind { BOOK, SUMMARY, MODEL }

/** Biten maçta kazanan seçeneğin turuncu vurgusu (açık ve koyu temada okunur) */
private val WIN_BG = Color(0xFFF6B878)
private val WIN_FG = Color(0xFF2B1600)

/**
 * Oranlar sekmesi: her pazar için bir kart; satırlarda bahis şirketleri, en altta modelin
 * marjsız (adil) oranı. Maç bittiyse kazanan seçenek turuncu ile işaretlenir.
 */
@Composable
fun OddsSection(a: Analysis) {
    val m = a.match
    val p = a.prediction
    val book = m?.odds?.book
    val hg = m?.homeGoals?.takeIf { m.played }
    val ag = m?.awayGoals?.takeIf { m.played }
    val total = if (hg != null && ag != null) hg + ag else null

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Maç sonucu
        OddsMarketCard(
            title = "Maç Sonucu",
            columns = listOf("1", "X", "2"),
            lines = bookLines(book) { it.ms?.toList() } + OddsLine("Model", listOf(p.home, p.draw, p.away).map(::fair), LineKind.MODEL),
            winner = if (hg != null && ag != null) (if (hg > ag) 0 else if (hg == ag) 1 else 2) else null,
        )
        // 2,5 alt / üst
        val o25 = p.over(2.5)
        OddsMarketCard(
            title = "Alt/Üst 2,5",
            columns = listOf("Alt", "Üst"),
            lines = bookLines(book) { it.ou25?.toList() } + OddsLine("Model", listOf(fair(1 - o25), fair(o25)), LineKind.MODEL),
            winner = total?.let { if (it > 2.5) 1 else 0 },
        )
        // Asya handikapı (çizgi ev sahibine göre)
        val line = book?.ahLine
        val ahLines = bookLines(book) { it.ah?.toList() }
        if (line != null && ahLines.isNotEmpty()) {
            val diff = if (hg != null && ag != null) hg + line - ag else null
            OddsMarketCard(
                title = "Asya Handikapı (${ahText(line)})",
                columns = listOf("1", "2"),
                lines = ahLines,
                winner = diff?.let { if (it >= 0.5) 0 else if (it <= -0.5) 1 else null },
            )
        }
        // Yalnızca model oranı olan pazarlar
        OddsMarketCard(
            title = "Karşılıklı Gol",
            columns = listOf("Var", "Yok"),
            lines = listOf(OddsLine("Model", listOf(fair(p.btts), fair(1 - p.btts)), LineKind.MODEL)),
            winner = if (hg != null && ag != null) (if (hg > 0 && ag > 0) 0 else 1) else null,
        )
        for (l in listOf(1.5, 3.5)) {
            val o = p.over(l)
            OddsMarketCard(
                title = "Alt/Üst ${dec1(l)}",
                columns = listOf("Alt", "Üst"),
                lines = listOf(OddsLine("Model", listOf(fair(1 - o), fair(o)), LineKind.MODEL)),
                winner = total?.let { if (it > l) 1 else 0 },
            )
        }
        Text(
            buildString {
                if (book != null) {
                    append(if (book.closing) "Şirket oranları maç başlamadan hemen önceki kapanış oranlarıdır. " else "Şirket oranları açılış oranlarıdır. ")
                    append("Kaynak: football-data.co.uk. ")
                } else {
                    append("Bu maç için bahis şirketi oranı bulunamadı. ")
                }
                append("Model: tahminimizden hesaplanan marjsız (adil) oran. Türk iddaa şirketlerinin oranları henüz eklenmedi.")
            },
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

private fun bookLines(book: OddsBook?, pick: (com.mactahmin.app.core.BookPrices) -> List<Double>?): List<OddsLine> =
    book?.books.orEmpty().mapNotNull { b ->
        pick(b)?.let { OddsLine(b.name, it, if (b.summary) LineKind.SUMMARY else LineKind.BOOK) }
    }

@Composable
private fun OddsMarketCard(title: String, columns: List<String>, lines: List<OddsLine>, winner: Int?) {
    var open by rememberSaveable(title) { mutableStateOf(true) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.animateContentSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (open) "Kapat" else "Aç",
                )
            }
            if (!open) return@Column
            Spacer(Modifier.height(6.dp))
            // seçenek başlıkları
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(NAME_W))
                columns.forEach {
                    Text(
                        it,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            lines.forEach { l ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    NameBadge(l)
                    l.prices.forEachIndexed { i, v -> OddCell(v, win = winner == i, model = l.kind == LineKind.MODEL, modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

private val NAME_W = 92.dp

@Composable
private fun NameBadge(l: OddsLine) {
    val (bg, fg) = when (l.kind) {
        LineKind.BOOK -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurface
        LineKind.SUMMARY -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        LineKind.MODEL -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        contentColor = fg,
        modifier = Modifier.width(NAME_W - 6.dp).height(36.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                l.name,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
    Spacer(Modifier.width(6.dp))
}

@Composable
private fun OddCell(v: Double?, win: Boolean, model: Boolean, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (win) WIN_BG else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (win) WIN_FG else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(horizontal = 3.dp).height(36.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                v?.let { dec(it) } ?: "-",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (model) FontWeight.Bold else FontWeight.SemiBold,
            )
        }
    }
}
