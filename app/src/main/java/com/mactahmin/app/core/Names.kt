package com.mactahmin.app.core

import java.text.Normalizer

/**
 * Takım adları: Avrupa kupası verisindeki (ESPN) adları lig verisindeki (football-data) adlara eşler
 * ve ekranda gösterilecek okunaklı adları üretir.
 */
object Names {
    /** ESPN adı -> football-data adı */
    private val EURO_ALIAS = mapOf(
        "AC Milan" to "Milan",
        "AFC Bournemouth" to "Bournemouth",
        "AS Monaco" to "Monaco",
        "AS Roma" to "Roma",
        "Athletic Club" to "Ath Bilbao",
        "Atlético Madrid" to "Ath Madrid",
        "Bayer Leverkusen" to "Leverkusen",
        "Borussia Dortmund" to "Dortmund",
        "Borussia Mönchengladbach" to "M'gladbach",
        "Brighton & Hove Albion" to "Brighton",
        "Celta Vigo" to "Celta",
        "Eintracht Frankfurt" to "Ein Frankfurt",
        "Internazionale" to "Inter",
        "Manchester City" to "Man City",
        "Manchester United" to "Man United",
        "Newcastle United" to "Newcastle",
        "Nottingham Forest" to "Nott'm Forest",
        "Paris Saint-Germain" to "Paris SG",
        "Rayo Vallecano" to "Vallecano",
        "Real Betis" to "Betis",
        "Real Sociedad" to "Sociedad",
        "SC Freiburg" to "Freiburg",
        "Stade Rennais" to "Rennes",
        "TSG Hoffenheim" to "Hoffenheim",
        "Tottenham Hotspur" to "Tottenham",
        "VfB Stuttgart" to "Stuttgart",
        "VfL Wolfsburg" to "Wolfsburg",
        "West Ham United" to "West Ham",
        "Wolverhampton Wanderers" to "Wolves",
        "Olympique Lyonnais" to "Lyon",
        "Olympique de Marseille" to "Marseille",
        "OGC Nice" to "Nice",
        "Lille OSC" to "Lille",
        "RC Lens" to "Lens",
        "Stade Brestois" to "Brest",
        "Istanbul Basaksehir" to "Buyuksehyr",
        "Başakşehir" to "Buyuksehyr",
        "Göztepe" to "Goztep",
        "1. FC Union Berlin" to "Union Berlin",
        "1. FSV Mainz 05" to "Mainz",
        "Mallorca" to "Mallorca",
        "Espanyol" to "Espanol",
    )

    /** football-data adı -> ekranda gösterilecek ad */
    private val DISPLAY = mapOf(
        "Buyuksehyr" to "Başakşehir",
        "Fenerbahce" to "Fenerbahçe",
        "Besiktas" to "Beşiktaş",
        "Goztep" to "Göztepe",
        "Kasimpasa" to "Kasımpaşa",
        "Karagumruk" to "Karagümrük",
        "Genclerbirligi" to "Gençlerbirliği",
        "Eyupspor" to "Eyüpspor",
        "Corum" to "Çorum FK",
        "Ankaragucu" to "Ankaragücü",
        "Istanbulspor" to "İstanbulspor",
        "Ad. Demirspor" to "Adana Demirspor",
        "Rizespor" to "Çaykur Rizespor",
        "Ath Madrid" to "Atlético Madrid",
        "Ath Bilbao" to "Athletic Bilbao",
        "Man City" to "Manchester City",
        "Man United" to "Manchester United",
        "Nott'm Forest" to "Nottingham Forest",
        "Paris SG" to "Paris Saint-Germain",
        "Ein Frankfurt" to "Eintracht Frankfurt",
        "M'gladbach" to "Mönchengladbach",
        "Sociedad" to "Real Sociedad",
        "Vallecano" to "Rayo Vallecano",
        "Betis" to "Real Betis",
        "Celta" to "Celta Vigo",
        "Espanol" to "Espanyol",
        "La Coruna" to "Deportivo La Coruña",
        "FC Koln" to "Köln",
        "St Etienne" to "Saint-Étienne",
        "St Pauli" to "St. Pauli",
        "Sheffield United" to "Sheffield Utd",
    )

    private val byNormalized: Map<String, String> = EURO_ALIAS.mapKeys { normalize(it.key) }

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .trim()

    /** Avrupa kupası adını lig verisindeki ada çevirir (bilinmiyorsa aynen bırakır). */
    fun canonical(euroName: String, knownDomestic: Set<String> = emptySet()): String {
        EURO_ALIAS[euroName]?.let { return it }
        byNormalized[normalize(euroName)]?.let { return it }
        if (knownDomestic.isNotEmpty()) {
            val n = normalize(euroName)
            knownDomestic.firstOrNull { normalize(it) == n }?.let { return it }
        }
        return euroName
    }

    fun display(name: String): String = DISPLAY[name] ?: name
}
