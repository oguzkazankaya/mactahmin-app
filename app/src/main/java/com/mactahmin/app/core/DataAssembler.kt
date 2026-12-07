package com.mactahmin.app.core

import java.time.LocalDate

/**
 * Veri deposundaki dosyalardan [DataSet] kurar. Uygulama (indirip önbellekten) ve bülten üreticisi
 * (veri deposunun yerel kopyasından) aynı kodu kullanır; böylece site ve uygulama birebir aynı veriyle çalışır.
 */
object DataAssembler {
    /** Bu kadar farklı takım adı bilinmiyorsa sezon kadrosu eksik sayılır, takvim süzülmez (sezon başı). */
    private const val MIN_SEASON_TEAMS = 16

    /** Dosyanın ne sıklıkla yenileneceği (uygulamadaki önbellek için) */
    enum class Fresh { HOURS, DAY, NEVER }

    class Plan(val today: LocalDate, val seasons: List<String>, val euroSeasons: List<String>, val cur: String)

    fun plan(today: LocalDate): Plan {
        val start = Seasons.startYear(today)
        // lig, Avrupa ve yerel kupalar: son 4 sezon (bu sezon + 3 yıllık arşiv). Kupa modelleri yine son 3 sezonla
        // kurulur (KNOCKOUT_MODEL_SEASONS); en eski sezon kupalarda yalnızca arşiv içindir (takım sayfası, geçmiş maçlar)
        val seasons = (0 until 4).map { Seasons.code(start - it) }
        return Plan(today, seasons, seasons, seasons[0])
    }

    /** Okunacak dosyalar (veri deposundaki data/ klasörüne göre yol) */
    fun files(p: Plan): List<Pair<String, Fresh>> = buildList {
        val cur = p.cur
        // geçen sezon: sezon sonu maçları ve sonradan gelen düzeltmeler kaçmasın diye günde bir yenilenir
        for (s in p.seasons) for (c in Competition.DOMESTIC) add(
            "$s/${c.code}.csv" to when (s) { cur -> Fresh.HOURS; p.seasons[1] -> Fresh.DAY; else -> Fresh.NEVER },
        )
        for (s in p.euroSeasons) for (c in Competition.EURO) add("euro/$s/${c.code}.csv" to if (s == cur) Fresh.HOURS else Fresh.DAY)
        for (c in Competition.EURO) add("euro/$cur/${c.code}_table.csv" to Fresh.HOURS)
        for (s in p.euroSeasons) for (c in Competition.CUPS) add("cup/$s/${c.code}.csv" to if (s == cur) Fresh.HOURS else Fresh.DAY)
        // milli takımlar: maçlar ve resmi grup tabloları (geçen sezonunki de: Dünya Kupası / Avrupa Şampiyonası yazın oynanır)
        for (s in p.euroSeasons) for (c in Competition.NATIONAL) add("national/$s/${c.code}.csv" to if (s == cur) Fresh.HOURS else Fresh.DAY)
        for (s in p.euroSeasons.take(2)) for (c in Competition.NATIONAL) if (c != Competition.FRI) {
            add("national/$s/${c.code}_groups.csv" to if (s == cur) Fresh.HOURS else Fresh.DAY)
        }
        // takım kütüphanesi (adlar, logolar): nadiren değişir, günde bir kontrol edilir
        add("teams.csv" to Fresh.DAY)
        add("fixtures.csv" to Fresh.HOURS)
        add("updated.txt" to Fresh.HOURS)
        // doğrulama: düzeltmeler, özet ve resmi tablolar (puan cezaları)
        add("corrections.csv" to Fresh.HOURS)
        add("verify.txt" to Fresh.HOURS)
        for (c in Competition.DOMESTIC) add("standings/$cur/${c.code}.csv" to Fresh.HOURS)
        // sezonun bütün lig fikstürü
        for (c in Competition.DOMESTIC) add("schedule/$cur/${c.code}.csv" to Fresh.HOURS)
        // kilitli maç öncesi tahminler (Frozen): oynanmış maçın tahmini yeniden hesaplanmaz
        for (s in p.seasons) if (s >= Frozen.FROM_SEASON) for (c in Competition.entries) add(
            "frozen/$s/${c.code}.csv" to if (s == cur) Fresh.HOURS else Fresh.DAY,
        )
        // maç başlayana kadar güncellenen tahminler (ilk 11, son oranlar): küçük, sık değişen tek dosya
        if (cur >= Frozen.FROM_SEASON) add("frozen/$cur/${Frozen.OPEN}.csv" to Fresh.HOURS)
    }

    fun build(p: Plan, text: (String) -> String?, offline: Boolean): DataSet {
        val seasons = p.seasons
        val euroSeasons = p.euroSeasons
        val cur = p.cur
        val corrections = text("corrections.csv")?.let { Parser.corrections(it) }.orEmpty()
        // takım kütüphanesi: tam adların eşlenmesi (takvim, kupalar, canlı skor) ve ekran adları bundan önce kurulmalı
        val teamInfo = text("teams.csv")?.let { runCatching { Parser.teams(it) }.getOrNull() }.orEmpty()
        // kütüphane alınamadıysa öncekisi korunur (ekrandaki adlar ve canlı skor eşleşmesi değişmesin)
        if (teamInfo.isNotEmpty()) Names.setLibrary(teamInfo)
        // lig dosyaları (lig x sezon) bütün çekirdeklerde paralel okunur: açılıştaki en uzun iş
        val jobs = Competition.DOMESTIC.flatMap { c -> seasons.map { s -> c to s } }
        // çekirdeklerin en fazla yarısı: telefonda açılış animasyonunu çizen ana iş parçacığına yer kalsın
        val pool = java.util.concurrent.ForkJoinPool(maxOf(1, Runtime.getRuntime().availableProcessors() / 2))
        val parsed: List<List<Match>> = try {
            pool.submit(java.util.concurrent.Callable {
                jobs.parallelStream()
                    .map { (c, s) -> text("$s/${c.code}.csv")?.let { Parser.league(it, s) }.orEmpty() }
                    .collect(java.util.stream.Collectors.toList())
            }).get()
        } catch (e: java.util.concurrent.ExecutionException) {
            throw e.cause ?: e
        } finally {
            pool.shutdown()
        }
        val bySeason = jobs.zip(parsed).toMap()
        val leagueRaw = Competition.DOMESTIC.associateWith { c ->
            Parser.applyCorrections(seasons.flatMap { s -> bySeason[c to s].orEmpty() }, corrections)
        }
        if (leagueRaw.values.all { it.isEmpty() }) {
            throw java.io.IOException("Veriler indirilemedi. İnternet bağlantını kontrol edip tekrar dene.")
        }
        // fikstürde olup doğrulamada sonucu eklenen maçlar lig verisine taşınır
        val fixturesAll = Parser.applyCorrections(text("fixtures.csv")?.let { Parser.league(it, cur) }.orEmpty(), corrections)
        val league = leagueRaw.mapValues { (c, ms) ->
            val keys = ms.map { "${it.home}|${it.away}|${it.date}" }.toHashSet()
            ms + fixturesAll.filter { it.played && it.comp == c && "${it.home}|${it.away}|${it.date}" !in keys }
        }
        // fikstürdeki adlar da bilinen sayılır: sezon başında yeni çıkan takımın henüz sonucu yokken de tam adı eşlenebilsin
        val known = (league.values.flatten() + fixturesAll).flatMap { listOf(it.home, it.away) }.toSet()
        val scheduleAll = Competition.DOMESTIC.flatMap { c ->
            val rows = text("schedule/$cur/${c.code}.csv")?.let { Parser.schedule(it, c, cur, known) }.orEmpty()
            // bu sezonun takımları biliniyorsa eşlenemeyen ad atılır: yoksa tabloda 0 puanlı hayalet takım
            // ve gerçek maçın yanında ikinci bir fikstür oluşur
            val teams = (league[c].orEmpty().filter { it.season == cur } + fixturesAll.filter { it.comp == c })
                .flatMap { listOf(it.home, it.away) }.toSet()
            if (teams.size < MIN_SEASON_TEAMS) rows
            else rows.filter { it.home in teams && it.away in teams }.also { kept ->
                if (kept.size < rows.size) {
                    val bad = rows.flatMap { listOf(it.home, it.away) }.filter { it !in teams }.toSortedSet()
                    System.err.println("takvim ${c.code}: eşlenemeyen takım adı $bad, ${rows.size - kept.size} maç atlandı")
                }
            }
        }
        // başka güne taşınan maç: fikstür dosyası eski tarihte kalmışsa sezon fikstüründeki yeni tarih ve saat kullanılır
        // (yoksa maç eski günde görünür, canlı skoru hiç eşleşmez)
        val schedByPair = scheduleAll.associateBy { "${it.comp.code}|${it.home}|${it.away}" }
        val fixtures = fixturesAll.filter { !it.played }.map { f ->
            val s = schedByPair["${f.comp.code}|${f.home}|${f.away}"]
            if (s != null && s.date != f.date && f.note == null) f.copy(date = s.date, time = s.time, timeTbd = s.timeTbd) else f
        }
        // sezon fikstürü: veri kaynağında henüz olmayan oynanmamış maçlar (her eşleşme sezonda bir kez)
        val haveKeys = (league.values.flatten().filter { it.season == cur } + fixtures)
            .map { "${it.comp.code}|${it.home}|${it.away}" }.toHashSet()
        val scheduled = scheduleAll.filter { "${it.comp.code}|${it.home}|${it.away}" !in haveKeys }
        val euro = euroSeasons.flatMap { s ->
            Competition.EURO.flatMap { c -> text("euro/$s/${c.code}.csv")?.let { Parser.euro(it, s, known) }.orEmpty() }
        }
        val cup = euroSeasons.flatMap { s ->
            Competition.CUPS.flatMap { c -> text("cup/$s/${c.code}.csv")?.let { Parser.euro(it, s, known) }.orEmpty() }
        }
        val national = euroSeasons.flatMap { s ->
            Competition.NATIONAL.flatMap { c -> text("national/$s/${c.code}.csv")?.let { Parser.euro(it, s, known) }.orEmpty() }
        }
        // resmi grup tabloları: (yarışma, sezon) -> grup kodu -> satırlar
        val nationalGroups = euroSeasons.take(2).flatMap { s ->
            Competition.NATIONAL.mapNotNull { c ->
                if (c == Competition.FRI) null
                else text("national/$s/${c.code}_groups.csv")?.let { t -> runCatching { Parser.nationalGroups(t) }.getOrNull() }
                    ?.let { "${c.code}|$s" to it }
            }
        }.toMap()
        val tables = Competition.EURO.associateWith { c ->
            text("euro/$cur/${c.code}_table.csv")?.let { Parser.euroTable(it, known) }.orEmpty()
        }
        return DataSet(
            league = league,
            fixtures = fixtures + scheduled,
            euro = euro,
            updated = text("updated.txt")?.trim(),
            offline = offline,
            euroTables = tables,
            deductions = Competition.DOMESTIC.associateWith { c ->
                text("standings/$cur/${c.code}.csv")?.let { Parser.deductions(it, known) }.orEmpty()
            },
            officialRanks = Competition.DOMESTIC.associateWith { c ->
                text("standings/$cur/${c.code}.csv")?.let { Parser.officialRanks(it, known) }.orEmpty()
            },
            zones = Competition.DOMESTIC.associateWith { c ->
                text("standings/$cur/${c.code}.csv")?.let { Parser.zones(it) }.orEmpty()
            },
            verifySummary = text("verify.txt")?.lineSequence()?.firstOrNull()?.trim(),
            correctionCount = corrections.size,
            cup = cup,
            national = national,
            nationalGroups = nationalGroups,
            teamInfo = teamInfo,
            frozen = FrozenStore().apply {
                // önce bekleyenler, sonra kilitliler (aynı maç ikisinde de varsa kilitli kayıt geçerli)
                if (cur >= Frozen.FROM_SEASON) text("frozen/$cur/${Frozen.OPEN}.csv")?.let { t -> runCatching { add(t) } }
                for (s in seasons) if (s >= Frozen.FROM_SEASON) for (c in Competition.entries) {
                    text("frozen/$s/${c.code}.csv")?.let { t -> runCatching { add(t) } }
                }
            },
        )
    }
}
