package com.mactahmin.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Names

/**
 * Takım adı yazı standardı. Uygulamanın her yerinde takım adı bu dört ölçüden biriyle yazılır:
 *  - [hero]   sayfanın kendisi o takımsa (takım sayfası başlığı): 20 sp, yarı kalın
 *  - [title]  sayfa ve kart başlığı (maç ayrıntısı, takım sayfası, kadro başlığı): 16 sp, yarı kalın
 *  - [row]    liste satırı (maç listesi, kupa eşleşmesi, kadro başlığı içi sütunlar): 13 sp
 *  - [compact] sıkışık tablo (karşılaştırma sütunları, aralarındaki maçlar): 12 sp
 * Kural: ad hiçbir zaman küçülmez; aynı kademedeki bütün adlar aynı boyda. Sırasıyla denenir:
 *   tam ad tek satırda -> kısa ad tek satırda ("Manchester City" -> "Man City") ->
 *   (izin varsa) kelime bölmeden iki satır -> sonu "…" ile kısaltılmış kısa ad.
 * Vurgu (ör. maçı kazanan) yalnızca kalınlıkla verilir: [emphasis].
 */
object TeamType {
    val hero = TextStyle(fontFamily = AppFont, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
    val title = TextStyle(fontFamily = AppFont, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val row = TextStyle(fontFamily = AppFont, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal)
    /** maç listesindeki takım adları ve skor (yan yana düzende sığsın diye harf aralığı yok; kullanıcı isteğiyle uygulamada 13, sitede 14) */
    val list = TextStyle(fontFamily = AppFont, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val compact = TextStyle(fontFamily = AppFont, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val emphasis = FontWeight.SemiBold
}

/**
 * Standart takım adı: [team] lig verisindeki ad. Tam ad tek satıra sığmazsa kısa ad yazılır.
 * [maxLines] yalnızca büyük başlıklarda 2 olabilir (ör. maç ayrıntısındaki ortalı takım adları).
 */
@Composable
fun TeamNameText(
    team: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TeamType.row,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    color: Color = Color.Unspecified,
    maxLines: Int = 1,
    /** ada eklenecek kuyruk (ör. " (artık kadroda değil)"); kısaltma yalnızca adın kendisine uygulanır */
    suffix: String = "",
    /** büyük başlıklar: tam ad iki satırda, kısa addan önce gelir */
    preferFull: Boolean = false,
) {
    val full = Names.display(team)
    val short = Names.shortest(team)
    val merged = LocalTextStyle.current.merge(style).let { if (fontWeight != null) it.copy(fontWeight = fontWeight) else it }
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer(cacheSize = 8)
        val density = LocalDensity.current
        val maxPx = constraints.maxWidth
        val text = remember(full, short, suffix, maxPx, merged, density, maxLines, preferFull) {
            if (maxPx == Constraints.Infinity) full to (maxLines > 1)
            else {
                fun fits(t: String, lines: Int): Boolean {
                    if (measurer.measure(t + suffix, merged, maxLines = lines, constraints = Constraints(maxWidth = maxPx)).hasVisualOverflow) return false
                    // birden çok satırda kelime ortadan bölünmemeli
                    return lines == 1 || t.split(' ').all { w -> measurer.measure(w, merged, softWrap = false, maxLines = 1).size.width <= maxPx }
                }
                when {
                    fits(full, 1) -> full to false
                    preferFull && maxLines > 1 && fits(full, maxLines) -> full to true
                    short != full && fits(short, 1) -> short to false
                    maxLines > 1 && fits(full, maxLines) -> full to true
                    maxLines > 1 && short != full && fits(short, maxLines) -> short to true
                    else -> short to false // tek satır, sonu "…"
                }
            }
        }
        val fill = textAlign == TextAlign.End || textAlign == TextAlign.Center || textAlign == TextAlign.Right
        val (shown, wrap) = text
        Text(
            shown + suffix, if (fill) Modifier.fillMaxWidth() else Modifier, color = color, style = merged, textAlign = textAlign,
            maxLines = if (wrap) maxLines else 1, overflow = TextOverflow.Ellipsis, softWrap = wrap,
        )
    }
}
