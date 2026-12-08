package com.mactahmin.app.core

import java.text.Normalizer

/**
 * Takım adları: kupa verisindeki ve kaynaktaki tam adları lig verisindeki adlara eşler
 * ve ekranda gösterilecek okunaklı adları üretir.
 */
object Names {
    /** tam ad -> lig verisindeki ad */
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
        "1. FC Heidenheim 1846" to "Heidenheim",
        // kaynaktaki lig adları (canlı skor eşleştirmesi için)
        "Amed SFK" to "Amedspor",
        "Caykur Rizespor" to "Rizespor",
        "Çaykur Rizespor" to "Rizespor",
        "Erzurum BB" to "Erzurumspor",
        "Gaziantep FK" to "Gaziantep",
        "Goztepe" to "Goztep",
        "Çorum FK" to "Corum",
        "Corum FK" to "Corum",
        "Fatih Karagumruk" to "Karagumruk",
        "Adana Demirspor" to "Ad. Demirspor",
        "Bodrum FK" to "Bodrumspor",
        "Coventry City" to "Coventry",
        "Luton Town" to "Luton",
        "Deportivo" to "La Coruna",
        "Deportivo La Coruña" to "La Coruna",
        "Real Valladolid" to "Valladolid",
        "FC Augsburg" to "Augsburg",
        "FC Cologne" to "FC Koln",
        "Hamburg SV" to "Hamburg",
        "SC Paderborn 07" to "Paderborn",
        "SV Elversberg" to "Elversberg",
        "VfL Bochum" to "Bochum",
        "SV Darmstadt 98" to "Darmstadt",
        "FC St. Pauli" to "St Pauli",
        "St. Pauli" to "St Pauli",
        "AJ Auxerre" to "Auxerre",
        "Le Havre AC" to "Le Havre",
        "AS Saint-Étienne" to "St Etienne",
        "Saint-Étienne" to "St Etienne",
        "Clermont Foot" to "Clermont",
        "FC Heidenheim" to "Heidenheim",
        "1. FC Köln" to "FC Koln",
        "Hull City" to "Hull",
        "Leeds United" to "Leeds",
        "Ipswich Town" to "Ipswich",
        "Leicester City" to "Leicester",
        "Hellas Verona" to "Verona",
        "Hamburger SV" to "Hamburg",
        "Racing Santander" to "Santander",
        "Real Oviedo" to "Oviedo",
    )

    /** Veri kaynağındaki ad -> ekranda gösterilecek doğru ve tam ad (bütün lig ve Avrupa takımları) */
    private val DISPLAY = mapOf(
        // --- Süper Lig
        "Ad. Demirspor" to "Adana Demirspor",
        "Alanyaspor" to "Alanyaspor",
        "Amedspor" to "Amedspor",
        "Ankaragucu" to "Ankaragücü",
        "Antalyaspor" to "Antalyaspor",
        "Besiktas" to "Beşiktaş",
        "Bodrumspor" to "Bodrum FK",
        "Buyuksehyr" to "Başakşehir",
        "Corum" to "Çorum FK",
        "Erzurumspor" to "Erzurumspor FK",
        "Eyupspor" to "Eyüpspor",
        "Fenerbahce" to "Fenerbahçe",
        "Galatasaray" to "Galatasaray",
        "Gaziantep" to "Gaziantep FK",
        "Genclerbirligi" to "Gençlerbirliği",
        "Goztep" to "Göztepe",
        "Hatayspor" to "Hatayspor",
        "Istanbulspor" to "İstanbulspor",
        "Karagumruk" to "Fatih Karagümrük",
        "Kasimpasa" to "Kasımpaşa",
        "Kayserispor" to "Kayserispor",
        "Kocaelispor" to "Kocaelispor",
        "Konyaspor" to "Konyaspor",
        "Pendikspor" to "Pendikspor",
        "Rizespor" to "Çaykur Rizespor",
        "Samsunspor" to "Samsunspor",
        "Sivasspor" to "Sivasspor",
        "Trabzonspor" to "Trabzonspor",
        // --- Premier League
        "Arsenal" to "Arsenal",
        "Aston Villa" to "Aston Villa",
        "Bournemouth" to "Bournemouth",
        "Brentford" to "Brentford",
        "Brighton" to "Brighton & Hove Albion",
        "Burnley" to "Burnley",
        "Chelsea" to "Chelsea",
        "Coventry" to "Coventry City",
        "Crystal Palace" to "Crystal Palace",
        "Everton" to "Everton",
        "Fulham" to "Fulham",
        "Hull" to "Hull City",
        "Ipswich" to "Ipswich Town",
        "Leeds" to "Leeds United",
        "Leicester" to "Leicester City",
        "Liverpool" to "Liverpool",
        "Luton" to "Luton Town",
        "Man City" to "Manchester City",
        "Man United" to "Manchester United",
        "Newcastle" to "Newcastle United",
        "Nott'm Forest" to "Nottingham Forest",
        "Sheffield United" to "Sheffield United",
        "Southampton" to "Southampton",
        "Sunderland" to "Sunderland",
        "Tottenham" to "Tottenham Hotspur",
        "West Ham" to "West Ham United",
        "Wolves" to "Wolverhampton Wanderers",
        // --- La Liga
        "Alaves" to "Alavés",
        "Almeria" to "Almería",
        "Ath Bilbao" to "Athletic Bilbao",
        "Ath Madrid" to "Atlético Madrid",
        "Barcelona" to "Barcelona",
        "Betis" to "Real Betis",
        "Cadiz" to "Cádiz",
        "Celta" to "Celta Vigo",
        "Elche" to "Elche",
        "Espanol" to "Espanyol",
        "Getafe" to "Getafe",
        "Girona" to "Girona",
        "Granada" to "Granada",
        "La Coruna" to "Deportivo La Coruña",
        "Las Palmas" to "Las Palmas",
        "Leganes" to "Leganés",
        "Levante" to "Levante",
        "Malaga" to "Málaga",
        "Mallorca" to "Mallorca",
        "Osasuna" to "Osasuna",
        "Oviedo" to "Real Oviedo",
        "Real Madrid" to "Real Madrid",
        "Santander" to "Racing Santander",
        "Sevilla" to "Sevilla",
        "Sociedad" to "Real Sociedad",
        "Valencia" to "Valencia",
        "Valladolid" to "Real Valladolid",
        "Vallecano" to "Rayo Vallecano",
        "Villarreal" to "Villarreal",
        // --- Bundesliga
        "Augsburg" to "Augsburg",
        "Bayern Munich" to "Bayern Münih",
        "Bochum" to "Bochum",
        "Darmstadt" to "Darmstadt 98",
        "Dortmund" to "Borussia Dortmund",
        "Ein Frankfurt" to "Eintracht Frankfurt",
        "Elversberg" to "Elversberg",
        "FC Koln" to "Köln",
        "Freiburg" to "Freiburg",
        "Hamburg" to "Hamburger SV",
        "Heidenheim" to "Heidenheim",
        "Hoffenheim" to "Hoffenheim",
        "Holstein Kiel" to "Holstein Kiel",
        "Leverkusen" to "Bayer Leverkusen",
        "M'gladbach" to "Borussia Mönchengladbach",
        "Mainz" to "Mainz 05",
        "Paderborn" to "Paderborn",
        "RB Leipzig" to "RB Leipzig",
        "Schalke 04" to "Schalke 04",
        "St Pauli" to "St. Pauli",
        "Stuttgart" to "VfB Stuttgart",
        "Union Berlin" to "Union Berlin",
        "Werder Bremen" to "Werder Bremen",
        "Wolfsburg" to "Wolfsburg",
        // --- Serie A
        "Atalanta" to "Atalanta",
        "Bologna" to "Bologna",
        "Cagliari" to "Cagliari",
        "Como" to "Como",
        "Cremonese" to "Cremonese",
        "Empoli" to "Empoli",
        "Fiorentina" to "Fiorentina",
        "Frosinone" to "Frosinone",
        "Genoa" to "Genoa",
        "Inter" to "Inter",
        "Juventus" to "Juventus",
        "Lazio" to "Lazio",
        "Lecce" to "Lecce",
        "Milan" to "Milan",
        "Monza" to "Monza",
        "Napoli" to "Napoli",
        "Parma" to "Parma",
        "Pisa" to "Pisa",
        "Roma" to "Roma",
        "Salernitana" to "Salernitana",
        "Sassuolo" to "Sassuolo",
        "Torino" to "Torino",
        "Udinese" to "Udinese",
        "Venezia" to "Venezia",
        "Verona" to "Hellas Verona",
        // --- Ligue 1
        "Angers" to "Angers",
        "Auxerre" to "Auxerre",
        "Brest" to "Brest",
        "Clermont" to "Clermont Foot",
        "Le Havre" to "Le Havre",
        "Le Mans" to "Le Mans",
        "Lens" to "Lens",
        "Lille" to "Lille",
        "Lorient" to "Lorient",
        "Lyon" to "Lyon",
        "Marseille" to "Marseille",
        "Metz" to "Metz",
        "Monaco" to "Monaco",
        "Montpellier" to "Montpellier",
        "Nantes" to "Nantes",
        "Nice" to "Nice",
        "Paris FC" to "Paris FC",
        "Paris SG" to "Paris Saint-Germain",
        "Reims" to "Reims",
        "Rennes" to "Rennes",
        "St Etienne" to "Saint-Étienne",
        "Strasbourg" to "Strasbourg",
        "Toulouse" to "Toulouse",
        "Troyes" to "Troyes",
        // --- Avrupa kupaları (yalnızca kupada yer alan takımlar)
        "AEK Athens" to "AEK Atina",
        "AEK Larnaca" to "AEK Larnaka",
        "AGF" to "AGF Aarhus",
        "AZ Alkmaar" to "AZ Alkmaar",
        "Aberdeen" to "Aberdeen",
        "Ajax Amsterdam" to "Ajax",
        "Anderlecht" to "Anderlecht",
        "Apoel Nicosia" to "APOEL",
        "Ararat-Armenia" to "Ararat-Armenia",
        "BK Häcken" to "Häcken",
        "Benfica" to "Benfica",
        "Bodo/Glimt" to "Bodø/Glimt",
        "Borac Banja Luka" to "Borac Banja Luka",
        "Braga" to "Braga",
        "Breidablik" to "Breiðablik",
        "CSKA Sofia" to "CSKA Sofya",
        "Celtic" to "Celtic",
        "Cercle Brugge KSV" to "Cercle Brugge",
        "Club Brugge" to "Club Brugge",
        "Dinamo Minsk" to "Dinamo Minsk",
        "Dinamo Zagreb" to "Dinamo Zagreb",
        "Djurgården" to "Djurgården",
        "Drita Gjilan" to "Drita",
        "Dynamo Kyiv" to "Dinamo Kiev",
        "Egnatia" to "Egnatia",
        "F.C. København" to "Kopenhag",
        "FC Astana" to "Astana",
        "FC Basel" to "Basel",
        "FC Lugano" to "Lugano",
        "FC Midtjylland" to "Midtjylland",
        "FC Noah" to "Noah",
        "FC Nordsjælland" to "Nordsjælland",
        "FC Porto" to "Porto",
        "FC Thun" to "Thun",
        "FC Twente" to "Twente",
        "FC Utrecht" to "Utrecht",
        "FCSB" to "FCSB",
        "FK Qarabag" to "Karabağ",
        "FK TSC" to "TSC Bačka Topola",
        "Ferencvaros" to "Ferencváros",
        "Feyenoord Rotterdam" to "Feyenoord",
        "Go Ahead Eagles" to "Go Ahead Eagles",
        "HJK Helsinki" to "HJK Helsinki",
        "Hajduk Split" to "Hajduk Split",
        "Hamrun Spartans" to "Hamrun Spartans",
        "Hapoel Be'er" to "Hapoel Beer Sheva",
        "Heart of Midlothian" to "Hearts",
        "IF Elfsborg" to "Elfsborg",
        "Iberia 1999" to "Iberia 1999",
        "Inter D'Escaldes" to "Inter Club d'Escaldes",
        "Jablonec" to "Jablonec",
        "Jagiellonia Bialystok" to "Jagiellonia Białystok",
        "KAA Gent" to "Gent",
        "KF Shkëndija" to "Shkëndija",
        "Kairat Almaty" to "Kairat Almatı",
        "Kauno Zalgiris" to "Kauno Žalgiris",
        "KuPS Kuopio" to "KuPS",
        "LASK Linz" to "LASK",
        "Larne" to "Larne",
        "Lausanne Sports" to "Lausanne-Sport",
        "Lech Poznan" to "Lech Poznań",
        "Legia Warsaw" to "Legia Varşova",
        "Levski Sofia" to "Levski Sofya",
        "Lillestrom" to "Lillestrøm",
        "Lincoln Red Imps" to "Lincoln Red Imps",
        "Ludogorets Razgrad" to "Ludogorets",
        "Maccabi Tel-Aviv" to "Maccabi Tel Aviv",
        "Malmö FF" to "Malmö",
        "Mjällby AIF" to "Mjällby",
        "Mlada Boleslav" to "Mladá Boleslav",
        "Molde" to "Molde",
        "NEC Nijmegen" to "NEC Nijmegen",
        "NK Celje" to "Celje",
        "OFI Crete" to "OFI Girit",
        "Olimpija Ljubljana" to "Olimpija Ljubljana",
        "Olympiacos" to "Olympiakos",
        "Omonia Nicosia" to "Omonia",
        "PAOK" to "PAOK",
        "PSV Eindhoven" to "PSV Eindhoven",
        "Pafos" to "Pafos",
        "Panathinaikos" to "Panathinaikos",
        "Petrocub" to "Petrocub",
        "RB Salzburg" to "Red Bull Salzburg",
        "Racing Genk" to "Genk",
        "Raków Czestochowa" to "Raków Częstochowa",
        "Rangers" to "Rangers",
        "Rapid Vienna" to "Rapid Viyana",
        "Red Star Belgrade" to "Kızılyıldız",
        "Riga FC" to "Riga FC",
        "Rigas Futbola Skola" to "RFS",
        "Rijeka" to "Rijeka",
        "SK Brann" to "Brann",
        "SK Sturm Graz" to "Sturm Graz",
        "Sabah FK" to "Sabah",
        "Shakhtar Donetsk" to "Şahtar Donetsk",
        "Shamrock Rovers" to "Shamrock Rovers",
        "Shelbourne" to "Shelbourne",
        "Sigma Olomouc" to "Sigma Olomouc",
        "Sint-Truidense" to "Sint-Truiden",
        "Slavia Prague" to "Slavia Prag",
        "Slovan Bratislava" to "Slovan Bratislava",
        "Sparta Prague" to "Sparta Prag",
        "Sporting CP" to "Sporting Lizbon",
        "St. Gallen" to "St. Gallen",
        "The New Saints" to "The New Saints",
        "Torreense" to "Torreense",
        "Union St.-Gilloise" to "Union Saint-Gilloise",
        "Universitatea Craiova" to "Universitatea Craiova",
        "Viking FK" to "Viking",
        "Vikingur Reykjavik" to "Víkingur Reykjavík",
        "Viktoria Plzen" to "Viktoria Plzeň",
        "Vitória de Guimaraes" to "Vitória Guimarães",
        "Young Boys" to "Young Boys",
        "Zrinjski Mostar" to "Zrinjski Mostar",
    )

    // normalize() önbelleği: byNormalized'dan önce kurulmalı (nesne alanları sırayla başlatılır)
    private val MARKS = Regex("\\p{M}+")
    private val normCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val byNormalized: Map<String, String> = EURO_ALIAS.mapKeys { normalize(it.key) }

    /**
     * Aksanları atılmış küçük harfli ad. Önbellekli: Android'de Normalizer ve düzenli ifade pahalı,
     * aynı takım adı açılışta binlerce kez soruluyor.
     */
    fun normalize(s: String): String = normCache.getOrPut(s) { normalizeText(s) }

    /** [normalize] ile aynı, ama önbelleğe yazmaz: canlı anlatım satırları gibi her seferinde farklı metinler için. */
    fun normalizeText(s: String): String {
        val base = if (s.all { it.code < 128 }) s else MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "")
        return base.lowercase().trim()
    }

    /** lig takımlarının normalleştirilmiş adları (aynı küme için bir kez kurulur) */
    private var knownRef: Set<String>? = null
    private var knownIndex: Map<String, String> = emptyMap()

    @Synchronized
    private fun indexOf(known: Set<String>): Map<String, String> {
        if (knownRef !== known) {
            // aynı normalleştirilmiş ada sahip birden çok takım varsa ilk görülen (eski davranış)
            knownIndex = HashMap<String, String>(known.size * 2).also { m -> for (k in known) m.putIfAbsent(normalize(k), k) }
            knownRef = known
        }
        return knownIndex
    }

    /** Takım kütüphanesi (data/teams.csv): tam ad -> veri adı ve veri adı -> tam ad */
    @Volatile private var libByEspn: Map<String, String> = emptyMap()
    @Volatile private var libDisplay: Map<String, String> = emptyMap()
    @Volatile private var libShort: Map<String, String> = emptyMap()

    /** Takım kütüphanesini yükler (veri her kurulduğunda; adlar ve logolar bu kaynaktan eşlenir). */
    fun setLibrary(info: Map<String, TeamInfo>) {
        val byEspn = HashMap<String, String>(info.size * 2)
        for ((name, t) in info) byEspn.putIfAbsent(t.espn, name)
        libByEspn = byEspn
        libDisplay = info.mapValues { it.value.espn }
        libShort = info.mapNotNull { (n, t) -> t.short?.takeIf { it.isNotBlank() }?.let { n to it } }.toMap()
    }

    /** Kupa / kaynaktaki tam adı lig verisindeki ada çevirir (bilinmiyorsa aynen bırakır). */
    fun canonical(euroName: String, knownDomestic: Set<String> = emptySet()): String {
        EURO_ALIAS[euroName]?.let { return it }
        // kütüphane adı lig verisinde yoksa (kütüphane lig verisinden önce üretilmiş) aksan / yazım eşleştirmesine düşülür
        libByEspn[euroName]?.let { if (knownDomestic.isEmpty() || it in knownDomestic) return it }
        val n = normalize(euroName)
        byNormalized[n]?.let { return it }
        if (knownDomestic.isNotEmpty()) indexOf(knownDomestic)[n]?.let { return it }
        return euroName
    }

    /** Ekranda gösterilecek ad: elle yazılmış Türkçe / tam ad, yoksa kütüphanedeki tam ad. */
    fun display(name: String): String = DISPLAY[name] ?: libDisplay[name] ?: name

    /**
     * Tek satırlık sıkışık listeler için ad (takım sayfası fikstürü, aralarındaki maçlar): ekrandaki ad uzunsa
     * kütüphanedeki kısa ad ("Manchester City" -> "Man City", "Tottenham Hotspur" -> "Spurs").
     */
    /** En kısa bilinen ad (kısa ad; yoksa ekrandaki ad): tam ad sığmadığında kullanılır */
    fun shortest(name: String): String {
        val d = display(name)
        return libShort[name]?.takeIf { it.isNotBlank() && it.length < d.length } ?: DISPLAY_SHORT[d] ?: autoShort(d)
    }

    /** Kısa adı bilinmeyen adlar için yedek: "Sheffield United" -> "Sheffield Utd", "Norwich City" -> "Norwich" (site MT.shortest aynı) */
    private fun autoShort(d: String): String {
        val r = d.replace(Regex(" United\\b"), " Utd").replace(Regex(" (City|Town)$"), "")
        return if (r.isNotBlank() && r.length < d.length) r else d
    }

    /** Kütüphanede kısa adı olmayan bilinen uzun adlar */
    private val DISPLAY_SHORT = mapOf(
        "Brighton & Hove Albion" to "Brighton",
        "Wolverhampton Wanderers" to "Wolves",
        "Paris Saint-Germain" to "PSG",
        "Borussia Mönchengladbach" to "M'gladbach",
        "Borussia Dortmund" to "Dortmund",
    )

    fun short(name: String): String {
        val d = display(name)
        if (d.length <= 14) return d
        return libShort[name]?.takeIf { it.length < d.length } ?: d
    }
}
