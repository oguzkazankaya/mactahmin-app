package com.mactahmin.app.core

/** Ana sayfada gösterilen bir tahmin ("beklenen olay") ve tutup tutmadığı. */
data class Pick(
    val label: String,
    val prob: Double,
    /** null: maç oynanmadı ya da sonucu ölçecek veri yok */
    val hit: Boolean?,
)

object Picks {
    /** Ana tahmin: en olası maç sonucu (1, X, 2). */
    fun main(a: Analysis): Pick {
        val p = a.prediction
        val m = a.match?.takeIf { it.played }
        return when {
            p.home >= p.draw && p.home >= p.away ->
                Pick("1 · ${Names.display(a.home)} kazanır", p.home, m?.let { it.homeGoals!! > it.awayGoals!! })
            p.away >= p.draw && p.away > p.home ->
                Pick("2 · ${Names.display(a.away)} kazanır", p.away, m?.let { it.awayGoals!! > it.homeGoals!! })
            else -> Pick("X · Beraberlik", p.draw, m?.let { it.homeGoals == it.awayGoals })
        }
    }

    /** Diğer beklenen olaylar: her piyasada olasılığı yüksek olan taraf. */
    fun events(a: Analysis): List<Pick> {
        val p = a.prediction
        val m = a.match?.takeIf { it.played }
        val goals = m?.let { it.homeGoals!! + it.awayGoals!! }
        val list = ArrayList<Pick>()
        val o25 = p.over(2.5)
        list += if (o25 >= 0.5) Pick("2.5 Üst", o25, goals?.let { it > 2.5 })
        else Pick("2.5 Alt", 1 - o25, goals?.let { it < 2.5 })
        list += if (p.btts >= 0.5) Pick("KG Var", p.btts, m?.let { it.homeGoals!! > 0 && it.awayGoals!! > 0 })
        else Pick("KG Yok", 1 - p.btts, m?.let { it.homeGoals == 0 || it.awayGoals == 0 })
        a.corners?.let { c -> list += countPick("Korner", c, m?.let { RateModel.corners(it) }) }
        a.cards?.let { c -> list += countPick("Kart", c, m?.let { RateModel.cards(it) }) }
        return list
    }

    private fun countPick(name: String, c: CountPrediction, actual: Pair<Int, Int>?): Pick {
        val line = c.mainLine
        val over = c.over(line)
        val total = actual?.let { it.first + it.second }
        val lineText = formatLine(line)
        return if (over >= 0.5) Pick("$name $lineText Üst", over, total?.let { it > line })
        else Pick("$name $lineText Alt", 1 - over, total?.let { it < line })
    }

    fun formatLine(line: Double): String = line.toString().replace('.', ',')
}
