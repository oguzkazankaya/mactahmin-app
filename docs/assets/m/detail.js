// Santra Live mobil site: maç ayrıntısı (uygulamadaki ui/DetailScreen.kt) ve eski / bültende olmayan maçın bilgisi
// (ui/MatchInfoScreen.kt). Parçalar: skor kartı ve küçülen başlık (DetailScreen Header / CompactHeader), sekmeler
// (PillTabRow + HorizontalPager), Tahminler (MatchExtras.kt MatchInfoCard, PredictionCards.kt, RecViews.kt), Maç olayları
// (HeadlineCard.kt + core/Headline.kt, EventsCard), İstatistikler (StatsCard), Kadrolar (LineupViews.kt, MatchExtras.kt
// eksikler ve oyuncunun maç kartı), Karşılaştırma, Canlı puan durumu (Table.kt LeagueTable), Forum (forum.js).
// Adresler: #/mac/<gün>/<maç anahtarı> (bültendeki key), #/mac-bilgi/<maç anahtarı> ("KOD|YYYY-AA-GG|Ev|Deplasman").
// Maçın olasılık yüzdeleri ve bahis oranları hiçbir yerde gösterilmez (bültendeki pred / p alanları kullanılmaz).
(function () {
  'use strict';
  var RATINGS = null;
  M.json('data/bulletin/ratings.json', { maxAge: 300e3 }).then(function (r) { RATINGS = r || null; }, function () {});
  var esc = M.esc;
  var RED = '#E53935', WIN = '#2E9D5B', LOSS = '#D65151', VALUE = '#E0A100', TIER = '#3F88C5';

  // ------------------------------------------------------------------------------------------------ küçük yardımcılar
  function pad2(n) { return (n < 10 ? '0' : '') + n; }
  /** "2026-12-06" -> "2627" (sezon Temmuz'da başlar) */
  function seasonOf(ymd) { var y = +ymd.slice(0, 4), mo = +ymd.slice(5, 7), s = mo >= 7 ? y : y - 1; return pad2(s % 100) + pad2((s + 1) % 100); }
  function seasonLabel(sc) { return '20' + sc.slice(0, 2) + '/' + sc.slice(2); }
  var CUR = seasonOf(M.date.today());
  /** motorun okuduğu son 4 sezon (DataAssembler.plan): daha eskisi arşiv */
  function engineSeason(sc) { var a = +sc.slice(0, 2), c = +CUR.slice(0, 2); return a <= c && a >= c - 3; }
  function londonDay(iso) { try { return new Date(iso).toLocaleDateString('en-CA', { timeZone: 'Europe/London' }); } catch (e) { return String(iso).slice(0, 10); } }
  function dmy(ymd) { return ymd.slice(8, 10) + '/' + ymd.slice(5, 7) + '/' + ymd.slice(0, 4); }
  function ymdOfDmy(s) { var p = String(s).split('/'); return p.length === 3 ? p[2] + '-' + p[1] + '-' + p[0] : ''; }
  /** dd.MM.yy (uygulamadaki DAY_MONTH) */
  function dayMonth(ymd) { return ymd.slice(8, 10) + '.' + ymd.slice(5, 7) + '.' + ymd.slice(2, 4); }
  function dayDiff(a, b) { return Math.round((Date.parse(a + 'T12:00:00Z') - Date.parse(b + 'T12:00:00Z')) / 864e5); }
  function num(v) { if (v == null || v === '') return null; var n = +v; return isNaN(n) ? null : n; }
  function norm(s) { return String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('tr').replace(/ı/g, 'i').replace(/[^a-z0-9]/g, ''); }
  function sameTeam(a, b) { if (a === b) return true; var x = norm(a), y = norm(b); return !!x && !!y && (x === y || (Math.min(x.length, y.length) >= 5 && (x.indexOf(y) === 0 || y.indexOf(x) === 0))); }
  function jparse(v) { if (typeof v === 'string') { try { return JSON.parse(v); } catch (e) { return null; } } return v; }
  function fmt1(r) { return r.toFixed(1).replace('.', ','); }
  /** Java String.hashCode (manşet kalıbı seçimi uygulamadakiyle aynı olsun) */
  function jhash(s) { var h = 0; for (var i = 0; i < s.length; i++) h = (Math.imul(31, h) + s.charCodeAt(i)) | 0; return h; }
  function teamLink(raw) { return M.href('takim', raw); }
  function compShort(code) { return code; }

  // Material simgeleri
  var IC = {
    check: 'M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z',
    close: 'M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z',
    venue: 'M12 2C8.13 2 5 5.13 5 9c0 5.25 7 13 7 13s7-7.75 7-13c0-3.87-3.13-7-7-7zm0 9.5c-1.38 0-2.5-1.12-2.5-2.5s1.12-2.5 2.5-2.5 2.5 1.12 2.5 2.5-1.12 2.5-2.5 2.5z',
    ref: 'M11.23 6c-1.66 0-3.22.66-4.36 1.73C6.54 6.73 5.61 6 4.5 6 3.12 6 2 7.12 2 8.5S3.12 11 4.5 11c.21 0 .41-.03.61-.08-.05.25-.09.51-.1.78-.18 3.68 2.95 6.68 6.68 6.27 2.55-.28 4.68-2.26 5.19-4.77.15-.71.15-1.4.06-2.06-.09-.6.38-1.13.99-1.13H22V6H11.23zM4.5 9c-.28 0-.5-.22-.5-.5s.22-.5.5-.5.5.22.5.5-.22.5-.5.5zm6.5 6c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3z',
    date: 'M17 12h-5v5h5v-5zM16 1v2H8V1H6v2H5c-1.11 0-1.99.9-1.99 2L3 19c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2h-1V1h-2zm3 18H5V8h14v11z',
    cup: 'M19 5h-2V3H7v2H5c-1.1 0-2 .9-2 2v1c0 2.55 1.92 4.63 4.39 4.94.63 1.5 1.98 2.63 3.61 2.96V19H7v2h10v-2h-4v-3.1c1.63-.33 2.98-1.46 3.61-2.96C19.08 12.63 21 10.55 21 8V7c0-1.1-.9-2-2-2zM5 8V7h2v3.82C5.84 10.4 5 9.3 5 8zm14 0c0 1.3-.84 2.4-2 2.82V7h2v1z',
    tv: 'M21 6h-7.59l3.29-3.29L16 2l-4 4-4-4-.71.71L10.59 6H3c-1.1 0-2 .89-2 2v12c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V8c0-1.11-.9-2-2-2zm0 14H3V8h18v12zM9 10v8l7-4z',
  };
  function hitIcon(hit, size) {
    return '<svg class="dt-hit" viewBox="0 0 24 24" width="' + size + '" height="' + size + '" style="fill:' + (hit ? WIN : LOSS) + '" role="img" aria-label="' + (hit ? 'Tuttu' : 'Tutmadı') + '"><path d="' + (hit ? IC.check : IC.close) + '"/></svg>';
  }

  // ------------------------------------------------------------------------------------------------ veri: CSV, maç bulma
  function csvPath(code, sc) { var c = M.comp(code); return (c.kind === 'league' ? 'data/' : c.kind === 'euro' ? 'data/euro/' : 'data/cup/') + sc + '/' + code + '.csv'; }
  var csvCache = {};
  function csvRows(code, sc) {
    var k = code + '|' + sc;
    if (!csvCache[k]) csvCache[k] = M.text(csvPath(code, sc)).then(M.csv).catch(function () { delete csvCache[k]; return []; });
    return csvCache[k];
  }
  /** Sezon dosyasındaki satır (tarih saat dilimi yüzünden bir gün kayabilir) */
  function findCsv(code, ymd, home, away) {
    return csvRows(code, seasonOf(ymd)).then(function (rows) {
      var best = null, bd = 9;
      rows.forEach(function (r) {
        var d = ymdOfDmy(r.Date); if (!d) return;
        var dd = Math.abs(dayDiff(d, ymd)); if (dd > 1 || dd >= bd) return;
        if (sameTeam(r.HomeTeam, home) && sameTeam(r.AwayTeam, away)) { best = r; bd = dd; }
      });
      return best;
    });
  }
  /** Sezon dosyası satırı -> maç (MatchInfoScreen için) */
  function matchOfCsv(code, r) {
    var d = ymdOfDmy(r.Date);
    var hg = num(r.FTHG), ag = num(r.FTAG);
    var t = /^\d\d:\d\d$/.test(r.Time || '') ? r.Time : null;
    return {
      key: code + '|' + d + '|' + r.HomeTeam + '|' + r.AwayTeam, comp: code, homeRaw: r.HomeTeam, awayRaw: r.AwayTeam,
      home: M.team(r.HomeTeam), away: M.team(r.AwayTeam), date: d, played: hg != null && ag != null && r.Status !== 'pre' && r.Status !== 'pst', hg: hg, ag: ag,
      stage: r.Stage || '', csv: r, ha: num(r.HomeId), aa: num(r.AwayId), time: t,
    };
  }
  function cupOf(r) {
    if (!r || !('Stage' in r)) return null;
    return { stage: r.Stage || '', leg: num(r.Leg), aggHome: num(r.AggHome), aggAway: num(r.AggAway), advance: r.Advance === 'H' || r.Advance === 'A' ? r.Advance : null, neutral: r.Neutral === '1' || r.Neutral === 'True', et: !!r.ET && r.ET !== '0', reg: r.RegHG !== '' && r.RegHG != null };
  }
  function csvStats(r) {
    var out = [];
    if (!r) return out;
    function add(l, a, b) { if (r[a] !== '' && r[a] != null && r[b] !== '' && r[b] != null) out.push([l, String(+r[a]), String(+r[b])]); }
    add('Toplam şut', 'HS', 'AS'); add('İsabetli şut', 'HST', 'AST'); add('Korner', 'HC', 'AC'); add('Sarı kart', 'HY', 'AY'); add('Kırmızı kart', 'HR', 'AR');
    return out;
  }

  // ------------------------------------------------------------------------------------------------ canlı veri / olaylar
  var SHORT_STATS = [['Ball Possession', 'Topa sahip olma %'], ['Total Shots', 'Şut'], ['Shots on Goal', 'İsabetli şut'], ['Corner Kicks', 'Korner'], ['Fouls', 'Faul']];
  var SUMMARY_STATS = [['Ball Possession', 'Topa sahip olma %'], ['expected_goals', 'Gol beklentisi (xG)'], ['Total Shots', 'Toplam şut'], ['Shots on Goal', 'İsabetli şut'],
    ['Blocked Shots', 'Engellenen şut'], ['Shots off Goal', 'İsabetsiz şut'], ['Shots insidebox', 'Ceza sahası içinden şut'], ['Shots outsidebox', 'Ceza sahası dışından şut'],
    ['Corner Kicks', 'Korner'], ['Offsides', 'Ofsayt'], ['Fouls', 'Faul'], ['Yellow Cards', 'Sarı kart'], ['Red Cards', 'Kırmızı kart'], ['Goalkeeper Saves', 'Kurtarış'],
    ['Total passes', 'Pas'], ['Passes accurate', 'İsabetli pas'], ['Passes %', 'Pas isabeti %'], ['goals_prevented', 'Önlenen gol']];
  var FILE_STATS = { pos: 'Ball Possession', xg: 'expected_goals', sh: 'Total Shots', sot: 'Shots on Goal', sof: 'Shots off Goal', bsh: 'Blocked Shots', sib: 'Shots insidebox',
    sob: 'Shots outsidebox', co: 'Corner Kicks', off: 'Offsides', fo: 'Fouls', yc: 'Yellow Cards', rc: 'Red Cards', sav: 'Goalkeeper Saves', pas: 'Total passes', pac: 'Passes accurate', pp: 'Passes %', gp: 'goals_prevented' };
  function statPair(hs, as, name) {
    function v(o) { var x = o[name]; if (x == null) return null; x = String(x).trim().replace(/%$/, '').trim(); return x === '' ? null : x; }
    var h = v(hs), a = v(as);
    if (h == null && a == null) return null;
    if ((name === 'Ball Possession' || name === 'Passes %') && (h == null || a == null)) return null;
    return [h == null ? '0' : h, a == null ? '0' : a];
  }
  function statRows(hs, as, list) { var out = []; list.forEach(function (x) { var p = statPair(hs, as, x[0]); if (p) out.push([x[1], p[0], p[1]]); }); return out; }
  /** "45'+2'" -> saniye (sıralama için) */
  function evSec(m) { m = String(m || ''); var b = parseInt(m.split("'")[0].split('+')[0], 10); if (isNaN(b)) return 0; var pl = (m.split('+')[1] || '').replace(/\D/g, ''); return b * 60 + (+pl || 0); }
  var KIND = { gol: 'GOAL', pen: 'PENALTY', kk: 'OWN_GOAL', sari: 'YELLOW', kirmizi: 'RED' };
  function str(v) { return v == null || v === '' ? null : String(v); }
  function idOf(v) { var n = num(v); return n && n > 0 ? String(n) : null; }
  /** canlı veri olayları ({k,m,h,p,a,pi,ai}) -> olaylar ve oyuncu değişiklikleri */
  function parseEvents(arr) {
    var events = [], subs = [];
    (arr || []).forEach(function (e) {
      if (!e) return;
      if (e.k === 'deg') { subs.push({ kind: 'SUB', home: !!e.h, minute: String(e.m || ''), s: evSec(e.m), player: str(e.p), assist: str(e.a), pid: idOf(e.pi), aid: idOf(e.ai) }); return; }
      var k = KIND[e.k]; if (!k) return;
      events.push({ kind: k, home: !!e.h, minute: String(e.m || ''), s: evSec(e.m), player: str(e.p), assist: k === 'GOAL' ? str(e.a) : null, pid: idOf(e.pi), aid: k === 'GOAL' ? idOf(e.ai) : null });
    });
    return { events: events, subs: subs };
  }
  /** live_fx_v satırı -> canlı skor (data/LiveService.liveOf); durum, dakika, skor ve penaltı live.js yardımcılarından */
  function liveOf(o) {
    if (!o || !M.live) return null;
    var st = M.live.state(o), state = st === 'off' ? 'pre' : st, sc = M.live.score(o);
    var evs = jparse(o.events) || [];
    var p = parseEvents(evs);
    var hs = jparse(o.home_stats), as = jparse(o.away_stats), status = String(o.status || '').toUpperCase();
    return {
      state: state, home: sc ? sc[0] : null, away: sc ? sc[1] : null, clock: M.live.clock(o), events: p.events, subs: p.subs,
      stats: hs && as ? statRows(hs, as, SHORT_STATS) : [], et: state === 'post' && (status === 'AET' || status === 'PEN'), id: num(o.id), row: o,
      raw: evs, hst: hs, ast: as, penalty: state === 'in' ? M.live.penalty(o) : null,
    };
  }
  /** live_fx satırından maç özeti (LiveService.parseSummary): kadrolar, istatistikler, asistler, puanlar */
  function parseSummary(o) {
    var homeId = num(o.home_id), subMin = {}, assists = {};
    var evs = jparse(o.events) || [];
    evs.forEach(function (e) {
      if (e.k === 'deg' && e.m) { if (num(e.pi) != null && !(e.pi in subMin)) subMin[e.pi] = e.m; if (num(e.ai) != null && !(e.ai in subMin)) subMin[e.ai] = e.m; }
      else if (e.k === 'gol' && e.p && e.a && e.a !== e.p) assists[assistKey(e.m, e.p)] = e.a;
    });
    var home = { formation: null, players: [], teamId: null }, away = { formation: null, players: [], teamId: null };
    (jparse(o.lineups) || []).forEach(function (lu) {
      if (!lu) return;
      var team = lu.team || {}, tid = num(team.id), list = [];
      function add(arr, starter) {
        (arr || []).forEach(function (x, j) {
          var p = x && x.player; if (!p || !p.name) return;
          var pid = num(p.id), grid = p.grid ? String(p.grid).split(':').map(Number) : null, sm = pid != null ? subMin[pid] : null;
          list.push({ jersey: p.number != null ? String(p.number) : '', name: p.name, position: p.pos || '', starter: starter, subbedIn: !starter && !!sm, subbedOut: starter && !!sm,
            place: starter ? j + 1 : 99, short: p.name, id: pid != null ? String(pid) : '', subMinute: sm || null, line: grid && !isNaN(grid[0]) ? grid[0] : null, slot: grid && !isNaN(grid[1]) ? grid[1] : null, note: 0 });
        });
      }
      add(lu.startXI, true); add(lu.substitutes, false);
      var col = team.colors && team.colors.player;
      function hex(k) { var v = col && col[k]; return v && /^[0-9a-fA-F]{6}$/.test(v) ? v : null; }
      var tl = { formation: lu.formation || null, players: list, teamId: tid != null ? String(tid) : null, color: hex('primary'), altColor: hex('border'), coach: lu.coach && lu.coach.name || null };
      if (tid != null && tid === homeId) home = tl; else away = tl;
    });
    var hs = jparse(o.home_stats), as = jparse(o.away_stats);
    var ratings = {}, pstats = {};
    var rr = jparse(o.ratings);
    if (rr) Object.keys(rr).forEach(function (k) { var v = +rr[k]; if (v > 0 && v <= 10) ratings[k] = v; });
    var ps = jparse(o.pstats);
    if (ps) Object.keys(ps).forEach(function (k) { var a = ps[k]; if (Array.isArray(a)) pstats[k] = statsOf(a.slice(0, 12), a.slice(12)); });
    Object.keys(pstats).forEach(function (k) { if (!(k in ratings) && pstats[k].rating != null) ratings[k] = pstats[k].rating; });
    return { lineups: { home: home, away: away, announced: home.players.length > 0 || away.players.length > 0 }, stats: hs && as ? statRows(hs, as, SUMMARY_STATS) : [], assists: assists, ratings: ratings, pstats: pstats };
  }
  function assistKey(minute, scorer) { return String(minute || '').replace(/\D/g, '') + '|' + String(scorer).trim(); }
  /** PlayerMatchStats.of */
  function statsOf(b, m) {
    function n(l, i) { var v = l && l[i]; return typeof v === 'number' && !isNaN(v) ? v : null; }
    function bi(i) { var v = n(b, i); return v == null ? null : Math.trunc(v); }
    function mi(i) { var v = n(m, i); return v == null ? null : Math.trunc(v); }
    var r = n(b, 11);
    return { minutes: bi(0), position: typeof b[1] === 'string' ? b[1] : null, substitute: bi(2) === 1, goals: bi(3), assists: bi(4), shots: bi(5), shotsOn: bi(6), saves: bi(7),
      conceded: bi(8), yellow: bi(9), red: bi(10), rating: r > 0 && r <= 10 ? r : null, passes: mi(0), keyPasses: mi(1), passesAccurate: mi(2), tackles: mi(3), blocks: mi(4),
      interceptions: mi(5), duels: mi(6), duelsWon: mi(7), dribbles: mi(8), dribblesWon: mi(9), dribbledPast: mi(10), foulsDrawn: mi(11), foulsCommitted: mi(12), offsides: mi(13),
      penaltyWon: mi(14), penaltyCommitted: mi(15), penaltyScored: mi(16), penaltyMissed: mi(17), penaltySaved: mi(18), captain: mi(19) === 1 };
  }
  /** Bitmiş maçın veri deposundaki dosyası -> canlı satır biçimi -> özet (data/MatchData.parseFile) */
  function parseFile(f) {
    var hid = f.h && f.h[0]; if (hid == null) return null;
    var aid = f.a && f.a[0];
    var row = { home_id: hid, away_id: aid, events: [] };
    (f.ev || []).forEach(function (e) {
      var type = e[3], d = String(e[4] || ''), k;
      if (type === 'Goal' && d === 'Own Goal') k = 'kk';
      else if (type === 'Goal' && d === 'Penalty') k = 'pen';
      else if (type === 'Goal' && d === 'Missed Penalty') k = 'kp';
      else if (type === 'Goal') k = 'gol';
      else if (type === 'Card' && (/red/i.test(d) || /second yellow/i.test(d))) k = 'kirmizi';
      else if (type === 'Card') k = 'sari';
      else if (type === 'subst') k = 'deg';
      else return;
      var o = { k: k, m: e[0] + "'" + (e[1] != null && e[1] > 0 ? '+' + e[1] + "'" : ''), h: e[2] === hid };
      if (e[6] != null) o.p = e[6]; if (e[5] != null) o.pi = e[5]; if (e[8] != null) o.a = e[8]; if (e[7] != null) o.ai = e[7];
      row.events.push(o);
    });
    row.lineups = (f.lu || []).map(function (l) {
      function pl(k) { return (l[k] || []).map(function (p) { var o = { name: p[1] }; if (p[0] != null) o.id = p[0]; if (p[2] != null) o.number = p[2]; if (p[3] != null) o.pos = p[3]; if (p[4] != null) o.grid = p[4]; return { player: o }; }); }
      return { team: { id: l.t }, formation: l.f || null, coach: { name: l.c && l.c[1] || null }, startXI: pl('xi'), substitutes: pl('sub') };
    });
    if (f.s) {
      var side = function (tid) { var src = f.s[String(tid)] || {}, out = {}; Object.keys(src).forEach(function (k) { if (FILE_STATS[k] && src[k] != null) out[FILE_STATS[k]] = src[k]; }); return out; };
      row.home_stats = side(hid); row.away_stats = side(aid);
    }
    var ps = {};
    Object.keys(f.pl || {}).forEach(function (t) {
      (f.pl[t] || []).forEach(function (r) {
        if (r[0] == null) return;
        var a = []; for (var j = 2; j <= 13; j++) a.push(j < r.length ? r[j] : null);
        (r[14] || []).forEach(function (x) { a.push(x); });
        ps[String(r[0])] = a;
      });
    });
    row.pstats = ps;
    var sm = parseSummary(row);
    sm.venue = f.ven || null; sm.city = f.city || null; sm.referee = f.ref || null;
    var pe = parseEvents(row.events);
    var g = f.g || [];
    sm.info = { state: 'post', home: num(g[0]), away: num(g[1]), clock: 'MS', events: pe.events, subs: pe.subs, stats: [], et: false };
    return sm;
  }
  /** Arşiv olay dosyası satırı (data/events/<sezon>/<kod>.json): [tarih, ev, dep, [[dk, tür, ev mi, oyuncu, ikinci]]] */
  function archiveInfo(row, hg, ag) {
    var events = [], subs = [];
    (row[3] || []).forEach(function (e) {
      var k = e[1] === 'deg' ? 'SUB' : KIND[e[1]]; if (!k) return;
      var ev = { kind: k, home: e[2] === 1, minute: String(e[0]), s: evSec(e[0]), player: str(e[3]), assist: str(e[4]), pid: null, aid: null };
      if (k === 'SUB') subs.push(ev); else events.push(ev);
    });
    return { state: 'post', home: hg, away: ag, clock: 'MS', events: events, subs: subs, stats: [], et: false };
  }
  function archiveEvents(code, ymd, home, away, hg, ag) {
    return M.json('data/events/' + seasonOf(ymd) + '/' + code + '.json').then(function (arr) {
      var d = dmy(ymd), hit = null, loose = null;
      (arr || []).forEach(function (r) {
        if (hit || r[0] !== d) return;
        var h = sameTeam(r[1], home), a = sameTeam(r[2], away);
        if (h && a) hit = r; else if (h || a) loose = r;
      });
      var r = hit || loose;
      return r ? archiveInfo(r, hg, ag) : null;
    }).catch(function () { return null; });
  }
  /** Teknik direktör dosyası (data/coaches/<sezon>.json): [ev, dep] ya da null */
  function fileCoaches(code, ymd, home, away) {
    return M.json('data/coaches/' + seasonOf(ymd) + '.json', { maxAge: 3 * 3600e3 }).then(function (o) {
      var d = dmy(ymd), out = null;
      ((o && o[code]) || []).forEach(function (r) { if (!out && r[0] === d && sameTeam(r[1], home) && sameTeam(r[2], away)) out = [r[3] || null, r[4] || null]; });
      return out;
    }).catch(function () { return null; });
  }

  // ------------------------------------------------------------------------------------------------ eksikler (Türkçe nedenler)
  var REASONS = { 'yellow cards': 'Sarı kart cezası', 'red card': 'Kırmızı kart cezası', suspended: 'Cezalı', suspension: 'Cezalı', inactive: 'Kadroda yok', illness: 'Hastalık',
    'lacking match fitness': 'Maç eksikliği', injury: 'Sakatlık', rest: 'Dinlendiriliyor', "coach's decision": 'Teknik karar', 'international duty': 'Milli takım görevi',
    'personal reasons': 'Kişisel nedenler', 'loan agreement': 'Kiralık sözleşmesi gereği', 'doping ban': 'Doping cezası', 'covid-19': 'Covid-19', 'broken leg': 'Bacak kırığı',
    'broken arm': 'Kol kırığı', 'broken ankle': 'Ayak bileği kırığı', 'broken foot': 'Ayak kırığı', concussion: 'Beyin sarsıntısı', 'knee injury - acl': 'Ön çapraz bağ sakatlığı' };
  var PARTS = [['achilles tendon', 'Aşil tendonu'], ['achilles', 'Aşil'], ['hamstring', 'Arka adale'], ['cruciate ligament', 'Çapraz bağ'], ['acl', 'Ön çapraz bağ'], ['knee', 'Diz'],
    ['ankle', 'Ayak bileği'], ['calf', 'Baldır'], ['groin', 'Kasık'], ['thigh', 'Uyluk'], ['muscle', 'Kas'], ['foot', 'Ayak'], ['toe', 'Ayak parmağı'], ['leg', 'Bacak'], ['hip', 'Kalça'],
    ['back', 'Sırt'], ['shoulder', 'Omuz'], ['wrist', 'Bilek'], ['hand', 'El'], ['finger', 'Parmak'], ['arm', 'Kol'], ['elbow', 'Dirsek'], ['head', 'Kafa'], ['face', 'Yüz'], ['nose', 'Burun'],
    ['jaw', 'Çene'], ['eye', 'Göz'], ['rib', 'Kaburga'], ['chest', 'Göğüs'], ['abdominal', 'Karın'], ['pelvis', 'Leğen kemiği'], ['heel', 'Topuk'], ['adductor', 'Adduktor'],
    ['quadriceps', 'Ön adale'], ['meniscus', 'Menisküs'], ['ligament', 'Bağ'], ['collarbone', 'Köprücük kemiği'], ['spine', 'Omurga'], ['neck', 'Boyun'], ['lumbar', 'Bel'], ['tendon', 'Tendon']];
  function reasonTr(en) {
    var s = String(en || '').trim(); if (!s) return 'Belirtilmemiş';
    var low = s.toLowerCase(); if (REASONS[low]) return REASONS[low];
    var kind = /fracture|broken/.test(low) ? 'kırığı' : /surgery/.test(low) ? 'ameliyatı' : /strain/.test(low) ? 'zorlanması' : /sprain/.test(low) ? 'burkulması' :
      /bruise|knock/.test(low) ? 'darbesi' : /injury|problem/.test(low) ? 'sakatlığı' : null;
    var part = null;
    for (var i = 0; i < PARTS.length && !part; i++) if (new RegExp('\\b' + PARTS[i][0].replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '\\b').test(low)) part = PARTS[i][1];
    if (part && kind) return part + ' ' + kind;
    if (part) return part + ' sakatlığı';
    if (kind) return 'Sakatlık';
    if (/suspen|card/.test(low)) return 'Cezalı';
    return s;
  }
  /** data/matchinfo/<sezon>.json kaydı -> eksikler, muhtemel 11, stadyum, hakem (MatchData.parseInfo) */
  function parseExtra(o) {
    var abs = {};
    Object.keys(o.inj || {}).forEach(function (t) {
      abs[t] = (o.inj[t] || []).filter(function (r) { return r && r[0] != null && String(r[0]) !== ''; }).map(function (r) {
        var reason = r[3] == null ? '' : String(r[3]);
        return { id: String(r[0]), name: String(r[1] || ''), doubtful: r[2] === 'q', reason: reason, tr: reasonTr(reason), suspended: /card|suspen/i.test(reason) };
      }).sort(function (a, b) { return (a.doubtful - b.doubtful) || a.name.localeCompare(b.name, 'tr'); });
    });
    var expected = null;
    if (o.xi) {
      var team = function (tid) {
        var t = o.xi[String(tid)];
        if (!t) return { formation: null, players: [], teamId: String(tid), coach: null };
        var list = (t.p || []).map(function (r, i) {
          if (!r || !r[1]) return null;
          var g = r[4] ? String(r[4]).split(':').map(Number) : null;
          return { jersey: r[2] == null ? '' : String(r[2]), name: String(r[1]).replace(/&apos;/g, "'"), position: r[3] || '', starter: true, subbedIn: false, subbedOut: false, place: i + 1,
            short: String(r[1]).replace(/&apos;/g, "'"), id: r[0] ? String(r[0]) : '', line: g ? g[0] : null, slot: g ? g[1] : null, note: +r[5] || 0 };
        }).filter(Boolean);
        return { formation: t.f || null, players: list, teamId: String(tid), coach: t.c || null };
      };
      var lh = team(o.h), la = team(o.a);
      if (lh.players.length || la.players.length) expected = { home: lh, away: la, announced: true };
    }
    return { h: o.h, a: o.a, venue: o.ven || null, city: o.city || null, referee: o.ref || null, absences: abs, expected: expected };
  }
  function findExtra(m) {
    if (!m.ha || !m.aa) return Promise.resolve(null);
    return M.json('data/matchinfo/' + seasonOf(m.date) + '.json', { maxAge: 20 * 60e3 }).then(function (j) {
      var fx = (j && j.fx) || {}, best = null, bd = 9;
      Object.keys(fx).forEach(function (id) {
        var o = fx[id]; if (!o || o.h !== m.ha || o.a !== m.aa) return;
        var dd = Math.abs(dayDiff(o.d, m.date)); if (dd <= 1 && dd < bd) { best = o; bd = dd; }
      });
      return best ? parseExtra(best) : null;
    }).catch(function () { return null; });
  }
  /** Oyuncu puanları: biten maçta takım dosyasındaki bu maçın puanı, değilse sezon ortalaması (data/Players.kt) */
  function squadRatings(sc, ids, ymd, ended) {
    return Promise.all(ids.map(function (id) { return M.json('data/players/' + sc + '/team/' + id + '.json').catch(function () { return null; }); })).then(function (squads) {
      squads = squads.filter(Boolean);
      if (!squads.length) return null;
      var played = {};
      if (ended) squads.forEach(function (sq) {
        (sq.players || []).forEach(function (p) {
          var best = null, bd = 9;
          (p.log || []).forEach(function (g) { if (g.length < 19 || String(g[3]) !== String(sq.team)) return; var dd = Math.abs(dayDiff(g[1], ymd)); if (dd <= 1 && dd < bd && g[18] > 0 && g[18] <= 10) { best = g[18]; bd = dd; } });
          if (best != null) played[p.id] = best;
        });
      });
      if (Object.keys(played).length) return { r: played, match: true };
      var avg = {};
      squads.forEach(function (sq) {
        (sq.players || []).forEach(function (p) {
          var s = 0, n = 0;
          (p.log || []).forEach(function (g) { if (g.length > 18 && g[1] < ymd && g[18] > 0 && g[18] <= 10) { s += g[18]; n++; } });
          if (n) avg[p.id] = s / n;
        });
      });
      return { r: avg, match: false };
    });
  }

  // ------------------------------------------------------------------------------------------------ tahmin sonucu (canlı veriden)
  function cardsOf(evs, home) {
    var mine = evs.filter(function (e) { return !!e.h === home; });
    var reds = mine.filter(function (e) { return e.k === 'kirmizi'; }), yel = mine.filter(function (e) { return e.k === 'sari'; });
    var second = reds.filter(function (r) { return r.p && yel.some(function (y) { return y.p === r.p; }); }).length;
    return yel.length + reds.length - second;
  }
  function in90(e) { var b = parseInt(String(e.m || ''), 10); return isNaN(b) || b <= 90; }
  /** Öneri tuttu mu: veride sonucu yoksa maç sonu canlı veriden (tahminler 90 dakikaya göre) */
  function judgeRec(r, m, L) {
    if (r.hit === true || r.hit === false) return r.hit;
    if (!r.t || !L || L.state !== 'post') return null;
    var evs = L.et ? (L.raw || []).filter(in90) : (L.raw || []), v = null;
    var isGoal = function (e) { return e.k === 'gol' || e.k === 'pen' || e.k === 'kk'; };
    if (r.kind === 'GOALS') {
      if (m.played && !L.et) v = [m.hg, m.ag];
      else if (L.et) v = [evs.filter(function (e) { return isGoal(e) && e.h; }).length, evs.filter(function (e) { return isGoal(e) && !e.h; }).length];
      else v = [L.home, L.away];
    } else if (!L.et && r.kind === 'CORNERS' && L.hst && L.ast) v = [parseInt(L.hst['Corner Kicks'] || 0, 10), parseInt(L.ast['Corner Kicks'] || 0, 10)];
    else if (r.kind === 'CARDS') v = [cardsOf(evs, true), cardsOf(evs, false)];
    if (!v || v[0] == null || v[1] == null || isNaN(v[0]) || isNaN(v[1])) return null;
    var n = r.kind === 'GOALS' ? 10 : 30, idx = Math.min(v[0], n - 1) * n + Math.min(v[1], n - 1);
    var nib = parseInt(r.t.charAt(idx >> 2), 16);
    return isNaN(nib) ? null : ((nib >> (3 - (idx & 3))) & 1) === 1;
  }

  // ------------------------------------------------------------------------------------------------ maç sonu manşeti (core/Headline.kt)
  var H = (function () {
    var VOWELS = 'aeıioöuü', VOICELESS = 'fstkçşhp';
    var FOLD = { 'á': 'a', 'à': 'a', 'â': 'a', 'ã': 'a', 'å': 'a', 'ā': 'a', 'é': 'e', 'è': 'e', 'ê': 'e', 'ë': 'e', 'ä': 'e', 'ę': 'e', 'ė': 'e', 'ē': 'e', 'æ': 'e',
      'í': 'i', 'ì': 'i', 'î': 'i', 'ï': 'i', 'ī': 'i', 'ó': 'o', 'ò': 'o', 'ô': 'o', 'õ': 'o', 'ō': 'o', 'ø': 'ö', 'œ': 'ö', 'ú': 'u', 'ù': 'u', 'û': 'u', 'ū': 'u', 'ć': 'ç', 'č': 'ç', 'š': 'ş', 'ś': 'ş' };
    function sound(word) {
      var w = Array.prototype.map.call(String(word).toLocaleLowerCase('tr'), function (c) { return FOLD[c] || c; }).filter(function (c) { return /\p{L}/u.test(c); });
      if (!w.length) return null;
      var foreignY = w.length >= 2 && w[w.length - 1] === 'y' && (VOWELS.indexOf(w[w.length - 2]) < 0 || w[w.length - 2] === 'e');
      if (foreignY) return mk('i', true, false);
      var v = null; for (var i = w.length - 1; i >= 0; i--) if (VOWELS.indexOf(w[i]) >= 0) { v = w[i]; break; }
      if (!v) return null;
      return mk(v, VOWELS.indexOf(w[w.length - 1]) >= 0, VOICELESS.indexOf(w[w.length - 1]) >= 0);
    }
    function mk(v, endsVowel, hard) {
      var back = 'aıou'.indexOf(v) >= 0;
      return { endsVowel: endsVowel, hard: hard, a2: back ? 'a' : 'e', i4: v === 'a' || v === 'ı' ? 'ı' : v === 'e' || v === 'i' ? 'i' : v === 'o' || v === 'u' ? 'u' : 'ü' };
    }
    function numberWord(n) {
      var u = ['sıfır', 'bir', 'iki', 'üç', 'dört', 'beş', 'altı', 'yedi', 'sekiz', 'dokuz'], t = ['', 'on', 'yirmi', 'otuz', 'kırk', 'elli', 'altmış', 'yetmiş', 'seksen', 'doksan'];
      if (n % 10 !== 0) return u[n % 10];
      if (n === 0) return u[0];
      if (Math.floor(n / 10) % 10 !== 0) return t[Math.floor(n / 10) % 10];
      return n % 1000 !== 0 ? 'yüz' : 'bin';
    }
    function numberSound(text) { var all = String(text).match(/\d+/g); return sound(numberWord(all ? parseInt(all[all.length - 1], 10) : 0)); }
    function locative(t) { var s = numberSound(t); return "'" + (s.hard ? 't' : 'd') + s.a2; }
    function numAblative(t) { var s = numberSound(t); return "'" + (s.hard ? 't' : 'd') + s.a2 + 'n'; }
    function numLik(t) { return "'l" + numberSound(t).i4 + 'k'; }
    function lastWord(w) { var p = w.split(' '); return p[p.length - 1]; }
    function genitive(name) { var w = name.trim(), s = sound(lastWord(w)); if (!s) return w + "'in"; return w + "'" + (s.endsVowel ? 'n' : '') + s.i4 + 'n'; }
    function ablative(name) { var w = name.trim(), s = sound(lastWord(w)); if (!s) return w + "'den"; return w + "'" + (s.hard ? 't' : 'd') + s.a2 + 'n'; }
    function minuteText(m) {
      m = String(m || '');
      var base = m.split("'")[0].split('+')[0].trim().replace(/\D/g, '');
      var i = m.indexOf('+'), plus = i >= 0 ? m.slice(i + 1).replace(/\D/g, '') : '';
      return plus ? base + '+' + plus : base;
    }
    function isLate(m, et) { var b = parseInt(String(m).split("'")[0].split('+')[0].trim(), 10); if (isNaN(b)) return false; return (b >= 85 && b <= 90) || (et && b >= 115); }
    function pretty(full, short) {
      var f = full && full.trim() || null, s = short && short.trim() || null;
      return f && s && f.split(' ').length > 2 && !/[ğışçöüİĞŞÇÖÜ]/.test(f) ? s : (f || s);
    }
    function dec(x) { return x.toFixed(2).replace('.', ','); }
    function build(o) {
      var h = M.team(o.home), a = M.team(o.away), hg = o.hg, ag = o.ag, seed = o.seed, cup = o.cup, et = !!o.extraTime, neutral = !!o.neutral, points = !!o.points;
      var names = o.names || {};
      function pick(salt) { var opts = Array.prototype.slice.call(arguments, 1); var v = (Math.imul(seed, 31) + salt * 7919) | 0; return opts[((v % opts.length) + opts.length) % opts.length]; }
      var events = o.events || [];
      var goals = events.filter(function (e) { return e.kind === 'GOAL' || e.kind === 'PENALTY' || e.kind === 'OWN_GOAL'; }).sort(function (x, y) { return x.s - y.s; });
      var consistent = goals.filter(function (g) { return g.home; }).length === hg && goals.filter(function (g) { return !g.home; }).length === ag;
      var lines = [];
      var pens = cup && cup.advance && hg === ag && (cup.aggHome == null || cup.aggAway == null || cup.aggHome === cup.aggAway);
      var diff = hg - ag;
      var byId = {};
      if (o.lineups) o.lineups.home.players.concat(o.lineups.away.players).forEach(function (p) { if (p.id) byId[p.id] = p; });
      function nameOf(e) { return pretty(e.pid ? (names[e.pid] || (byId[e.pid] && byId[e.pid].name)) : null, e.player); }
      function goalBy(e, salt) {
        if (e.kind === 'OWN_GOAL') return null;
        var n = nameOf(e); if (!n) return null;
        var mt = minuteText(e.minute);
        return e.kind === 'PENALTY' ? pick(salt, genitive(n) + ' ' + mt + '. dakikadaki penaltı golüyle', genitive(n) + ' ' + mt + '. dakikada penaltıdan attığı golle', mt + '. dakikada ' + ablative(n) + ' gelen penaltı golüyle')
          : pick(salt, genitive(n) + ' ' + mt + '. dakikadaki golüyle', mt + '. dakikada ' + ablative(n) + ' gelen golle', genitive(n) + ' ' + mt + '. dakikada attığı golle', genitive(n) + ' ' + mt + '. dakikada gelen golüyle');
      }
      // golcüler (kendi kalesine gol sayılmaz): ad|taraf -> gol
      var scorers = {}, order = [];
      if (consistent) goals.forEach(function (g) { if (g.kind === 'OWN_GOAL') return; var n = nameOf(g); if (!n) return; var k = n + '|' + (g.home ? 1 : 0); if (!(k in scorers)) { scorers[k] = 0; order.push(k); } scorers[k]++; });
      var hatTrick = null;
      order.forEach(function (k) { if (scorers[k] >= 3 && (!hatTrick || scorers[k] > hatTrick.n)) hatTrick = { k: k, name: k.slice(0, k.lastIndexOf('|')), home: k.slice(-1) === '1', n: scorers[k] }; });
      var hatTrickInTitle = false, winnerInTitle = false, title;
      if (diff === 0) {
        var score = hg + '-' + ag, last = goals[goals.length - 1];
        var lateLeveller = consistent && last && hg > 0 && isLate(last.minute, et);
        if (pens) {
          var homeAdv = cup.advance === 'H', w = homeAdv ? h : a, l = homeAdv ? a : h, where = homeAdv || neutral ? l + ' karşısında' : l + ' deplasmanında';
          title = cup.stage === 'final' ? pick(1, w + ', ' + where + ' penaltılarla kupayı kazandı', w + ', penaltı atışlarında güldü ve kupayı kaldırdı')
            : pick(1, w + ', ' + where + ' penaltılarla tur atladı', w + ', penaltı atışlarında güldü: ' + l + ' elendi', 'Tur penaltılarda belirlendi: ' + w + ' kazandı, ' + l + ' elendi');
        } else if (hg === 0) {
          title = pick(2, h + ' ile ' + a + ' golsüz berabere kaldı', h + ' ile ' + a + ' arasında gol sesi çıkmadı: 0-0', h + ' ile ' + a + ' yenişemedi: 0-0', h + ' ile ' + a + ' puanları golsüz paylaştı');
        } else if (lateLeveller) {
          var who = last.home ? h : a, other = last.home ? a : h, wh = last.home || neutral ? other + ' karşısında' : other + ' deplasmanında';
          var by = goalBy(last, 3), mt = minuteText(last.minute);
          if (by && points) title = pick(4, who + ' 1 puanı ' + by + ' kurtardı', who + ', ' + wh + ' ' + by + ' 1 puana uzandı: ' + score, who + ', ' + wh + ' ' + by + ' beraberliği yakaladı: ' + score, who + ', ' + wh + ' ' + by + ' yenilgiden kurtuldu: ' + score);
          else if (by) title = pick(4, who + ', ' + wh + ' ' + by + ' beraberliği yakaladı: ' + score, who + ', ' + wh + ' ' + by + ' yenilgiden kurtuldu: ' + score);
          else title = pick(4, who + ', ' + wh + ' ' + mt + locative(mt) + ' beraberliği yakaladı: ' + score, who + ', ' + wh + ' son dakikalarda eşitliği buldu: ' + score);
        } else if (hg >= 3) {
          title = pick(5, h + ' ile ' + a + ' arasında gol düellosu: ' + score, h + ' ile ' + a + ' ' + score + ' berabere kaldı', 'Gollü maçta kazanan çıkmadı: ' + h + ' ' + score + ' ' + a);
        } else {
          title = pick(5, h + ' ile ' + a + ' ' + score + ' berabere kaldı', h + ' ile ' + a + ' puanları paylaştı: ' + score, h + ' ile ' + a + ' yenişemedi: ' + score, h + ' ile ' + a + ' arasında kazanan çıkmadı: ' + score);
        }
        if (pens) lines.push(et ? 'Maç uzatmalarla birlikte ' + score + ' bitti' : 'Maç ' + score + ' bitti');
      } else {
        var homeWon = diff > 0, W = homeWon ? h : a, L = homeWon ? a : h, wg = Math.max(hg, ag), lg = Math.min(hg, ag), sc = wg + '-' + lg;
        var whr = homeWon || neutral ? L + ' karşısında' : L + ' deplasmanında';
        var worst = 0, worstScore = '0-0', wRun = 0, lRun = 0;
        goals.forEach(function (g) { if (g.home === homeWon) wRun++; else lRun++; var run = wRun - lRun; if (run < worst) { worst = run; worstScore = wRun + '-' + lRun; } });
        var lst = goals[goals.length - 1];
        var lateWinner = consistent && lst && lst.home === homeWon && wg - lg === 1 && isLate(lst.minute, et);
        var etx = et ? 'uzatmalarda ' : '';
        var lastBy = lateWinner ? goalBy(lst, 10) : null;
        var onlyGoal = goals.length === 1 && consistent && wg === 1 && lg === 0 ? goals[0] : null;
        var onlyBy = onlyGoal ? goalBy(onlyGoal, 11) : null, onlyName = onlyGoal ? nameOf(onlyGoal) : null;
        var advanced = cup && cup.advance && (cup.advance === 'H') === homeWon && cup.leg !== 1;
        var advText = cup && cup.stage === 'final' ? 'kupayı kazandı' : 'tur atladı';
        var awayWin = !homeWon && !neutral;
        if (consistent && hatTrick && hatTrick.home === homeWon) {
          hatTrickInTitle = true;
          var n = hatTrick.name;
          title = hatTrick.n === 3 ? pick(12, n + ' hat-trick yaptı: ' + W + ', ' + whr + ' ' + etx + sc + ' kazandı', W + ', ' + whr + ' ' + genitive(n) + " hat-trick'iyle " + etx + sc + ' kazandı', n + ' sahneye çıktı, hat-trick yaptı: ' + W + ' ' + sc + ' kazandı')
            : pick(12, n + ' ' + hatTrick.n + ' gol attı: ' + W + ', ' + whr + ' ' + etx + sc + ' kazandı', W + ', ' + whr + ' ' + genitive(n) + ' ' + hatTrick.n + ' golüyle ' + etx + sc + ' kazandı');
        } else if (lastBy) {
          winnerInTitle = true;
          if (points) title = pick(13, W + ' 3 puanı ' + lastBy + ' kurtardı', W + ', ' + whr + ' ' + lastBy + ' 3 puanı aldı: ' + sc, W + ', ' + whr + ' ' + lastBy + ' son nefeste kazandı: ' + sc, W + ', ' + whr + ' ' + lastBy + ' güldü: ' + sc);
          else if (advanced) title = pick(13, W + ', ' + whr + ' ' + lastBy + ' ' + advText, W + ', ' + lastBy + ' ' + advText + ': ' + sc);
          else title = pick(13, W + ', ' + whr + ' ' + lastBy + ' ' + sc + ' kazandı', W + ', ' + whr + ' ' + lastBy + ' son nefeste kazandı: ' + sc);
        } else if (lateWinner) {
          var mt2 = minuteText(lst.minute);
          title = pick(14, W + ', ' + whr + ' ' + mt2 + locative(mt2) + ' gelen golle ' + sc + ' kazandı', W + ', ' + whr + ' son dakikalarda güldü: ' + sc);
        } else if (consistent && worst <= -2) {
          title = pick(15, W + ', ' + whr + ' ' + (-worst) + ' gol geriden gelip ' + etx + sc + ' kazandı', W + ', ' + whr + ' ' + worstScore + numAblative(worstScore) + ' döndü: ' + sc, W + ', ' + whr + ' müthiş bir geri dönüşle ' + etx + sc + ' kazandı');
        } else if (consistent && worst < 0) {
          title = pick(15, W + ', ' + whr + ' geriden gelip ' + etx + sc + ' kazandı', W + ', ' + whr + ' ' + worstScore + numAblative(worstScore) + ' döndü: ' + sc, W + ', ' + whr + ' geri dönüşe imza attı: ' + sc);
        } else if (wg - lg >= 3) {
          title = pick(16, W + ', ' + whr + ' farka koştu: ' + sc, W + ', ' + whr + ' rahat kazandı: ' + sc, wg >= 4 ? W + ', ' + whr + ' gol yağdırdı: ' + sc : W + ', ' + whr + ' fark attı: ' + sc, W + ', ' + whr + ' ' + sc + numLik(sc) + ' farklı galibiyet aldı');
        } else if (onlyBy && points) {
          title = pick(17, W + ' 3 puanı ' + onlyBy + ' aldı', W + ', ' + whr + ' ' + onlyBy + ' 1-0 kazandı', W + ', ' + whr + ' tek golle kazandı: golü ' + onlyName + ' attı',
            awayWin ? W + ', ' + L + ' deplasmanından ' + onlyBy + ' 3 puanla döndü' : W + ', ' + whr + ' ' + onlyBy + ' 3 puanı aldı');
        } else if (onlyBy && advanced) {
          title = W + ', ' + whr + ' ' + onlyBy + ' ' + advText;
        } else if (onlyBy) {
          title = pick(17, W + ', ' + whr + ' ' + onlyBy + ' 1-0 kazandı', W + ', ' + whr + ' tek golle kazandı: golü ' + onlyName + ' attı');
        } else if (advanced) {
          title = pick(18, W + ', ' + whr + ' ' + etx + sc + ' kazanıp ' + advText, W + ', ' + whr + ' ' + etx + sc + ' kazandı ve ' + advText);
        } else if (points && awayWin) {
          title = pick(18, W + ', ' + whr + ' ' + sc + ' kazandı', W + ', ' + L + ' deplasmanından 3 puanla döndü: ' + sc, W + ', ' + whr + ' ' + sc + ' galip geldi', W + ', ' + whr + ' ' + sc + numLik(sc) + ' galibiyet aldı');
        } else if (points) {
          title = pick(18, W + ', ' + whr + ' ' + sc + ' kazandı', W + ', sahasında ' + L + ' karşısında 3 puanı aldı: ' + sc, W + ', ' + whr + ' ' + sc + ' galip geldi', W + ', ' + whr + ' ' + sc + numLik(sc) + ' galibiyet aldı');
        } else {
          title = pick(18, W + ', ' + whr + ' ' + etx + sc + ' kazandı', W + ', ' + whr + ' ' + etx + sc + ' galip geldi');
        }
        title = title.replace(/  /g, ' ');
        if (lateWinner && !winnerInTitle) { var wn = nameOf(lst); if (wn) lines.push('Galibiyet golü: ' + wn + ' (' + minuteText(lst.minute) + "')"); }
      }
      if (cup && cup.advance && !pens && title.indexOf('tur atladı') < 0 && title.indexOf('kupayı kazandı') < 0) {
        var aw = cup.advance === 'H' ? h : a;
        var agg = cup.aggHome != null && cup.aggAway != null && cup.leg === 2 ? ' (toplam ' + cup.aggHome + '-' + cup.aggAway + ')' : '';
        lines.push(cup.stage === 'final' ? aw + ' kupayı kazandı' + agg : pick(20, aw + ' tur atladı' + agg, 'Turu geçen ' + aw + agg));
      }
      if (consistent) {
        var inTitle = hatTrick && hatTrickInTitle ? hatTrick.k : null;
        var two = order.filter(function (k) { return scorers[k] >= 2 && k !== inTitle; }).sort(function (x, y) { return scorers[y] - scorers[x]; })[0];
        if (two) {
          var nn = two.slice(0, two.lastIndexOf('|')), c = scorers[two];
          lines.push(c === 3 ? pick(21, nn + ' hat-trick yaptı', nn + ' üç golle hat-trick yaptı') : c > 3 ? nn + ' ' + c + ' gol attı' : pick(21, nn + ' 2 gol attı', nn + ' iki golle öne çıktı', nn + ' maçı iki golle tamamladı'));
        }
      }
      [true, false].forEach(function (side) {
        var reds = events.filter(function (e) { return e.kind === 'RED' && e.home === side; }).sort(function (x, y) { return x.s - y.s; });
        if (!reds.length) return;
        var team = side ? h : a, mt = minuteText(reds[0].minute), left = Math.max(7, 11 - reds.length);
        lines.push(reds.length === 1 ? pick(22 + (side ? 0 : 1), team + ' ' + mt + '. dakikada 10 kişi kaldı', team + ' ' + mt + '. dakikada gördüğü kırmızı kartla 10 kişi kaldı', team + ' ' + mt + '. dakikadan itibaren eksik oynadı')
          : team + ' ' + mt + '. dakikadan sonra ' + reds.length + ' kırmızı kart gördü, ' + left + ' kişi kaldı');
      });
      var ratings = o.ratings || {};
      if (Object.keys(byId).length) {
        var bestId = null;
        Object.keys(ratings).forEach(function (id) { var r = ratings[id]; if (byId[id] && r >= 1 && r <= 10 && (bestId == null || r > ratings[bestId])) bestId = id; });
        if (bestId != null) { var pn = pretty(names[bestId], byId[bestId].name); if (pn && ratings[bestId] >= 7) lines.push('Maçın oyuncusu: ' + pn + ' (' + fmt1(ratings[bestId]) + ')'); }
      }
      var sl = statLine(o.stats || [], hg, ag, h, a, pick); if (sl) lines.push(sl);
      var uniq = []; lines.forEach(function (x) { if (uniq.indexOf(x) < 0) uniq.push(x); });
      return { title: title, lines: uniq.slice(0, 4) };
    }
    function statLine(stats, hg, ag, h, a, pick) {
      function pair() {
        var names = Array.prototype.slice.call(arguments), r = stats.filter(function (s) { return names.indexOf(s[0]) >= 0; })[0];
        if (!r) return null;
        var x = parseFloat(String(r[1]).replace(',', '.')), y = parseFloat(String(r[2]).replace(',', '.'));
        return isNaN(x) || isNaN(y) ? null : [x, y];
      }
      var shots = pair('Toplam şut', 'Şut');
      if (shots) {
        var sides = [[h, shots[0], shots[1], hg < ag, hg === ag], [a, shots[1], shots[0], ag < hg, ag === hg]];
        for (var i = 0; i < 2; i++) {
          var t = sides[i];
          if ((t[3] || t[4]) && t[1] >= 15 && t[1] >= 2 * t[2]) {
            var n = Math.trunc(t[1]);
            return t[3] ? pick(30, t[0] + ' ' + n + ' şuta rağmen kaybetti', t[0] + ' ' + n + ' şut çekti ama kaybetti', t[0] + ' ' + n + ' şutla bastırdı, sonuç alamadı')
              : pick(30, t[0] + ' ' + n + ' şuta rağmen kazanamadı', t[0] + ' ' + n + ' şut çekti ama kazanamadı', t[0] + ' ' + n + ' şutla bastırdı, galibiyeti bulamadı');
          }
        }
      }
      var xg = pair('Gol beklentisi (xG)');
      if (xg && hg !== ag) {
        var loserX = hg < ag ? xg[0] : xg[1], winX = hg < ag ? xg[1] : xg[0];
        if (loserX - winX >= 1.0) return 'Gol beklentisinde ' + (hg < ag ? h : a) + ' öndeydi (' + dec(xg[0]) + ' - ' + dec(xg[1]) + ')';
      }
      var pos = pair('Topa sahip olma %');
      if (pos) {
        var ps = [[h, pos[0]], [a, pos[1]]];
        for (var j = 0; j < 2; j++) if (ps[j][1] >= 65) {
          var p = Math.trunc(ps[j][1]);
          return pick(31, ps[j][0] + ' topa %' + p + ' sahip oldu', ps[j][0] + ' topu %' + p + ' oranında elinde tuttu', 'Topa sahip olmada ' + ps[j][0] + ' baskındı: %' + p);
        }
      }
      return null;
    }
    return { build: build, numAblative: numAblative };
  })();

  var nameMaps = {};
  function playerNames(sc) {
    if (!nameMaps[sc]) nameMaps[sc] = M.text('data/players/' + sc + '/index.csv').then(function (t) {
      var map = {}; M.csv(t).forEach(function (r) { if (r.Player && r.Name) map[r.Player] = r.Name; }); return map;
    }).catch(function () { delete nameMaps[sc]; return {}; });
    return nameMaps[sc];
  }

  // ------------------------------------------------------------------------------------------------ ortak görünüm parçaları
  function teamName(raw, cls) { return '<span class="' + (cls || 'dt-tn') + '">' + esc(M.team(raw)) + '</span>'; }
  function crest(raw, size, logo) { return M.crest(raw, size, logo); }
  function sectionCard(title, inner, cls) { return '<div class="sc scd' + (cls ? ' ' + cls : '') + '"><div class="tt">' + esc(title) + '</div>' + inner + '</div>'; }
  function infoCard(text) { return '<div class="sc info t-bm">' + esc(text) + '</div>'; }
  function redBadge(n, hgt) {
    if (!n) return '';
    var w = Math.round(hgt * (n > 1 ? 0.86 : 0.72));
    return '<span class="dt-rc" style="width:' + w + 'px;height:' + hgt + 'px" aria-label="' + (n > 1 ? n + ' kırmızı kart' : 'Kırmızı kart') + '">' + (n > 1 ? '<b style="font-size:' + Math.round(hgt * 0.72) + 'px">' + n + '</b>' : '') + '</span>';
  }
  function whistle() {
    return '<svg viewBox="0 0 24 24" width="15" height="15"><rect x="10.1" y="7.2" width="13.4" height="5.3" rx="1.4" fill="#FFC107"/><circle cx="8.2" cy="14.4" r="7.2" fill="#FFC107"/><circle cx="8.2" cy="14.4" r="2.2" fill="#3A3A3A"/><circle cx="2.4" cy="7.7" r="1.9" fill="none" stroke="#FFC107" stroke-width="1.4"/></svg>';
  }
  function penaltyBadge() { return '<div class="dt-pen">' + whistle() + '<span> Penaltı</span></div>'; }
  function coachLine(coach, raw) {
    if (!coach) return '';
    return '<a class="dt-coach t-ls" href="' + M.href('td', coach, raw) + '"><span class="c-var">TD</span><b>' + esc(coach) + '</b></a>';
  }
  function liveRed(L, home) { return L && L.state !== 'pre' ? L.events.filter(function (e) { return e.kind === 'RED' && e.home === home; }).length : 0; }

  /** Oyuncu yuvarlağı (PlayerPhoto.kt PlayerAvatar): fotoğraf, yoksa numara / baş harfler */
  function initials(name) {
    var w = String(name || '').split(/[ -]/).filter(function (x) { return x && /\p{L}/u.test(x[0]); });
    return M.upper(w.length === 0 ? '–' : w.length === 1 ? w[0].slice(0, 2) : w[0][0] + w[w.length - 1][0]);
  }
  function photoOf(id) { return id ? 'https://media.api-sports.io/football/players/' + id + '.png' : null; }
  function avatar(id, label, size, bg, fg, ring, extra) {
    var rw = ring ? Math.max(1.5, size / 22) : 0;
    var url = photoOf(id);
    return '<span class="dt-av' + (extra ? ' ' + extra : '') + '" style="width:' + size + 'px;height:' + size + 'px;background:' + bg + ';color:' + fg + ';' + (ring ? 'box-shadow:0 0 0 ' + rw + 'px ' + ring + ' inset;padding:' + rw + 'px;' : '') + '" data-ring="' + (ring || '') + '">' +
      '<b style="font-size:' + (size * (label.length >= 3 ? 0.30 : 0.38)).toFixed(1) + 'px">' + esc(label) + '</b>' +
      (url ? '<img src="' + url + '" alt="" loading="lazy" style="inset:' + rw + 'px" onload="this.parentNode.classList.add(\'ok\');var r=this.parentNode.closest(\'[data-ph]\');if(r)r.classList.add(\'hp\')" onerror="this.remove()">' : '') + '</span>';
  }
  function positionLabel(pos) {
    var p = M.upper(pos || '');
    if (!p) return null;
    if (p === 'G' || p.charAt(0) === 'G') return 'Kaleci';
    if (p === 'D') return 'Defans'; if (p === 'M') return 'Orta saha'; if (p === 'F') return 'Forvet';
    if (p.indexOf('CD') === 0 || p === 'SW') return 'Stoper';
    if (p === 'LB' || p === 'RB') return 'Bek';
    if (/WB$/.test(p)) return 'Kanat bek';
    if (p.indexOf('DM') === 0) return 'Ön libero';
    if (p.indexOf('AM') === 0) return 'Ofansif orta saha';
    if (['LW', 'RW', 'LM', 'RM'].indexOf(p) >= 0) return 'Kanat';
    if (p === 'SUB') return null;
    if (p.indexOf('CF') === 0 || /CF$/.test(p) || p.indexOf('ST') === 0 || p === 'LF' || p === 'RF') return 'Forvet';
    if (p.indexOf('CM') === 0 || /CM$/.test(p)) return 'Orta saha';
    return null;
  }
  function ratingColor(r) { return r >= 8 ? '#1F6FD1' : r >= 7 ? '#2E9D5B' : r >= 6 ? '#E08A00' : '#D65151'; }
  function playerHref(id, sc) { return id ? M.href('oyuncu', id, sc) : null; }

  // ------------------------------------------------------------------------------------------------ tahmin kartları (PredictionCards.kt)
  var STYLES = {
    gold: { bg: ['#A0700F', '#E3B03C', '#FAE39A', '#D9A12A', '#A8741A'], glows: [['#FFF8DC', 1], ['#8A5A00', 0]], accent: '#4A3205', ring: ['#6B4708', '#3E2803', '#8A5A0A', '#6B4708'], onAccent: '#FAE39A', ink: '#3B2604', border: ['#FFF3C4', '#B8860B', '#FFF3C4'], title: 'ALTIN TAHMİN', fb: 0.69 },
    ideal: { bg: ['#053B2C', '#0A6B4F', '#12906A', '#0B5E57', '#06363F'], glows: [['#7CFFCB', 1], ['#00B3A4', 0]], accent: '#B6F5DA', ring: ['#B6F5DA', '#FFFFFF', '#4FE3B0', '#B6F5DA'], onAccent: '#053B2C', ink: '#FFFFFF', border: ['#B6F5DA', '#0A6B4F', '#B6F5DA'], title: 'İDEAL TAHMİN', fb: 0.54 },
    surprise: { bg: ['#7D8A99', '#C9D2DC', '#F4F7FA', '#B7C1CC', '#7A8796'], glows: [['#FFFFFF', 1], ['#5A697D', 0]], accent: '#1F2A37', ring: ['#3A4757', '#1F2A37', '#5B6B7D', '#3A4757'], onAccent: '#F4F7FA', ink: '#1F2A37', border: ['#FFFFFF', '#7A8796', '#FFFFFF'], title: 'SÜRPRİZ TAHMİN', fb: 0.39 },
    joker: { bg: ['#0E0B1F', '#22124A', '#0A4157'], glows: [['#FF2E93', 0], ['#00E5FF', 1]], accent: '#C6FF3D', ring: ['#C6FF3D', '#00E5FF', '#FF2E93', '#C6FF3D'], onAccent: '#0E0B1F', ink: '#FFFFFF', border: [], title: 'JOKER', fb: 0.29 },
  };
  STYLES.joker.border = STYLES.joker.ring;
  function rgba(hex, a) { var n = parseInt(hex.slice(1), 16); return 'rgba(' + (n >> 16) + ',' + ((n >> 8) & 255) + ',' + (n & 255) + ',' + a + ')'; }
  function cardIcon(kind, color, size) {
    if (kind === 'gold') return '<svg viewBox="0 0 24 24" width="' + size + '" height="' + size + '"><path d="M3.4 12.7 9.6 18.7 21.1 5.8" fill="none" stroke="' + color + '" stroke-width="4.1" stroke-linecap="round" stroke-linejoin="round"/></svg>';
    if (kind === 'ideal') return '<svg viewBox="0 0 24 24" width="' + size + '" height="' + size + '"><circle cx="12" cy="12" r="10.3" fill="none" stroke="' + color + '" stroke-width="2.64"/><circle cx="12" cy="12" r="5.76" fill="none" stroke="' + color + '" stroke-width="2.64"/><circle cx="12" cy="12" r="1.92" fill="' + color + '"/></svg>';
    if (kind === 'surprise') return '<svg viewBox="0 0 24 24" width="' + size + '" height="' + size + '"><path d="M14.9 0 2.9 13.9H11L8.6 24 21.1 9.6H13z" fill="' + color + '"/></svg>';
    return '<svg viewBox="0 0 24 24" width="' + size + '" height="' + size + '"><path d="M12 0Q13.9 10.1 24 12 13.9 13.9 12 24 10.1 13.9 0 12 10.1 10.1 12 0z" fill="' + color + '"/></svg>';
  }
  /** kartın arkasındaki soluk büyük simge */
  function watermark(kind, ink) {
    var c = kind === 'gold' || kind === 'surprise' ? rgba(ink, 0.07) : 'rgba(255,255,255,.07)';
    if (kind === 'gold') return '<svg class="wm" viewBox="0 0 100 100" preserveAspectRatio="xMaxYMax meet" style="height:90%;right:-5%;bottom:-15%"><path d="M14 53 40 78 88 24" fill="none" stroke="' + c + '" stroke-width="15" stroke-linecap="round" stroke-linejoin="round"/></svg>';
    if (kind === 'ideal') return '<svg class="wm" viewBox="0 0 100 100" style="height:124%;right:-31%;top:0"><circle cx="50" cy="50" r="46" fill="none" stroke="' + c + '" stroke-width="7.4"/><circle cx="50" cy="50" r="27.6" fill="none" stroke="' + c + '" stroke-width="7.4"/><circle cx="50" cy="50" r="9.2" fill="' + c + '"/></svg>';
    if (kind === 'surprise') return '<svg class="wm" viewBox="0 0 62 100" style="height:105%;right:-3%;bottom:-13%"><path d="M38.4 0 7.4 58H28.5L22.3 100 54.6 40H33.5z" fill="' + c + '"/></svg>';
    return '<svg class="wm" viewBox="0 0 100 100" style="height:95%;right:-15%;bottom:-10%"><path d="M50 0Q58 42 100 50 58 58 50 100 42 58 0 50 42 42 50 0z" fill="' + c + '"/></svg>';
  }
  function ring(rate, st, uid) {
    var r = 34.5, c = 2 * Math.PI * r, p = Math.max(0, Math.min(1, rate));
    var stops = st.ring.map(function (col, i) { return '<stop offset="' + (i / (st.ring.length - 1)) + '" stop-color="' + col + '"/>'; }).join('');
    return '<span class="dt-ring"><svg viewBox="0 0 76 76" width="76" height="76"><defs><linearGradient id="g' + uid + '" x1="1" y1="0" x2="0" y2="1">' + stops + '</linearGradient></defs>' +
      '<circle cx="38" cy="38" r="' + r + '" fill="none" stroke="' + rgba(st.ink, 0.16) + '" stroke-width="7"/>' +
      (p > 0 ? '<circle class="arc" cx="38" cy="38" r="' + r + '" fill="none" stroke="url(#g' + uid + ')" stroke-width="7" stroke-linecap="round" transform="rotate(-90 38 38)" stroke-dasharray="' + (c * p).toFixed(2) + ' ' + c.toFixed(2) + '" style="--len:' + (c * p).toFixed(2) + '"/>' : '') +
      '</svg><b style="color:' + st.ink + '">%' + Math.round(rate * 100) + '</b></span>';
  }
  var MONTHS = ['Ocak', 'Şubat', 'Mart', 'Nisan', 'Mayıs', 'Haziran', 'Temmuz', 'Ağustos', 'Eylül', 'Ekim', 'Kasım', 'Aralık'];
  function sinceText(since) {
    var d = /^\d{4}-\d{2}-\d{2}$/.test(since || '') ? since : '2026-01-01';
    var y = d.slice(0, 4);
    return (+d.slice(8, 10)) + ' ' + MONTHS[+d.slice(5, 7) - 1] + ' ' + y + H.numAblative(y);
  }
  var uidN = 0;
  function predCard(kind, r, hit, rec) {
    var st = STYLES[kind];
    var t = rec && rec[kind], rate = t && t.n > 0 ? t.hit / t.n : st.fb;
    var bgStops = st.bg.map(function (c, i) { return c + ' ' + Math.round(i / (st.bg.length - 1) * 427) + 'px'; }).join(',');
    var glows = st.glows.map(function (g) { return 'radial-gradient(circle 205px at ' + (g[1] ? '8% 0' : '100% 100%') + ',' + rgba(g[0], 0.38) + ',transparent)'; }).join(',');
    var bd = st.border.map(function (c) { return rgba(c, 0.8); }).join(',');
    var style = 'background:' + glows + ' padding-box,linear-gradient(128.7deg,' + bgStops + ') padding-box,linear-gradient(135deg,' + bd + ') border-box;' +
      'box-shadow:0 6px 16px ' + rgba(st.bg[st.bg.length - 1], 0.42) + ';color:' + st.ink;
    return '<div class="dt-pc dt-in" style="' + style + '">' + watermark(kind, st.ink) +
      '<div class="ch"><span class="bdg" style="background:' + st.accent + '">' + cardIcon(kind, st.onAccent, 15) + '</span><span class="ti" style="color:' + st.accent + '">' + st.title + '</span>' +
      (hit != null ? '<span class="hc">' + hitIcon(hit, 24) + '</span>' : '') + '</div>' +
      '<div class="cb"><div class="f1"><div class="lb">' + esc(r.label) + '</div><span class="fam" style="background:' + rgba(st.ink, 0.14) + '">' + esc(r.family || '') + '</span></div>' + ring(rate, st, ++uidN) + '</div>' +
      '<div class="dv2" style="background:' + rgba(st.ink, 0.14) + '"></div>' +
      '<div class="rt fit">' + esc(sinceText(rec && rec.since) + ' itibaren %' + Math.round(rate * 100) + ' başarılı olmuştur.') + '</div></div>';
  }
  /** RecViews.kt RecCard */
  function recCard(r, rank, hit, hero) {
    if (hero) {
      return '<div class="dt-hero dt-in"><div class="f1"><div class="k">En güçlü tahmin</div><div class="lb">' + esc(r.label) + '</div><span class="fam">' + esc(r.family || '') + '</span></div>' +
        (hit != null ? '<span class="hc">' + hitIcon(hit, 26) + '</span>' : '') + '</div>';
    }
    return '<div class="sc dt-rec dt-in' + (hit === true ? ' ok' : hit === false ? ' no' : '') + '"><span class="rk">' + rank + '</span><div class="f1"><div class="lb">' + esc(r.label) + '</div><div class="t-ls c-var w4">' + esc(r.family || '') + '</div></div>' +
      (hit != null ? hitIcon(hit, 22) : '') + '</div>';
  }

  // ------------------------------------------------------------------------------------------------ Maç bilgisi kartı (MatchExtras.kt MatchInfoCard)
  var NATION = { England: 'İngiltere', Spain: 'İspanya', Germany: 'Almanya', Italy: 'İtalya', France: 'Fransa', Turkey: 'Türkiye', 'Türkiye': 'Türkiye', Netherlands: 'Hollanda',
    Portugal: 'Portekiz', Poland: 'Polonya', Scotland: 'İskoçya', Wales: 'Galler', 'Northern-Ireland': 'Kuzey İrlanda', 'Northern Ireland': 'Kuzey İrlanda', Ireland: 'İrlanda',
    Romania: 'Romanya', Slovenia: 'Slovenya', Croatia: 'Hırvatistan', Serbia: 'Sırbistan', Sweden: 'İsveç', Norway: 'Norveç', Denmark: 'Danimarka', Belgium: 'Belçika',
    Switzerland: 'İsviçre', Austria: 'Avusturya', Greece: 'Yunanistan', Ukraine: 'Ukrayna', 'Czech-Republic': 'Çekya', 'Czech Republic': 'Çekya', Slovakia: 'Slovakya',
    Hungary: 'Macaristan', Israel: 'İsrail', Georgia: 'Gürcistan', Lithuania: 'Litvanya', Latvia: 'Letonya', Estonia: 'Estonya', Cyprus: 'Kıbrıs', Bulgaria: 'Bulgaristan',
    Russia: 'Rusya', Finland: 'Finlandiya', Azerbaijan: 'Azerbaycan', Kazakhstan: 'Kazakistan', Armenia: 'Ermenistan', Iceland: 'İzlanda', Albania: 'Arnavutluk', Montenegro: 'Karadağ',
    Bosnia: 'Bosna-Hersek', 'Bosnia and Herzegovina': 'Bosna-Hersek', Moldova: 'Moldova', Belarus: 'Belarus', Malta: 'Malta', Luxembourg: 'Lüksemburg' };
  function refName(s) { var i = s.indexOf(','), n = (i < 0 ? s : s.slice(0, i)).trim(), c = i < 0 ? '' : s.slice(i + 1).trim(); return c ? n + ' (' + (NATION[c] || c) + ')' : n; }
  function channelOf(m) {
    if (m.tv) return m.tv;
    var T = M.meta.tv, d = M.date.ymd(m.kickoff || m.date + 'T12:00:00Z');
    return T && d >= T.from && d <= T.until ? T.tv[m.comp] || null : null;
  }
  /** competition: "Türkiye - Süper Lig", kickoff: "6 Aralık 2026 Pazar, 20:00" (Maç bilgisi sekmesi hiç boş kalmaz) */
  function matchInfoCard(venue, city, referee, channel, competition, kickoff) {
    var rows = [];
    if (competition) rows.push(['cup', 'Turnuva', competition]);
    if (kickoff) rows.push(['date', 'Tarih', kickoff]);
    if (venue) rows.push(['venue', 'Stadyum', venue + (city && M.lower(venue).indexOf(M.lower(city)) < 0 ? ', ' + city : '')]);
    if (referee) rows.push(['ref', 'Hakem', refName(referee)]);
    if (channel) rows.push(['tv', 'Yayın', channel]);
    if (!rows.length) return '';
    return M.section(M.upper('Maç bilgisi'), '<div class="dt-mi">' + rows.map(function (r) {
      return '<div class="r"><span class="ic"><svg viewBox="0 0 24 24"><path d="' + IC[r[0]] + '"/></svg></span><div class="f1"><div class="t-ls c-var w4">' + r[1] + '</div><div class="v">' + esc(r[2]) + '</div></div></div>';
    }).join('') + '</div>', { pad: 14, cls: 'dt-in', flush: true });
  }

  // ------------------------------------------------------------------------------------------------ manşet kartı (HeadlineCard.kt HeadlineView)
  function headlineCard(hl) {
    if (!hl) return '';
    return '<div class="sc dt-hl dt-in"><div class="band"><div class="k"><i></i>MAÇ SONU</div><div class="t">' + esc(hl.title) + '</div></div>' +
      (hl.lines.length ? '<div class="ls">' + hl.lines.map(function (l) { return '<div class="l"><i></i><span>' + esc(l) + '</span></div>'; }).join('') + '</div>' : '') + '</div>';
  }

  // ------------------------------------------------------------------------------------------------ maçın oyuncusu (MatchExtras.kt ManOfTheMatchCard)
  /** En yüksek puanlı oyuncu (biten maçta, olayların altında), fotoğrafıyla; kadro ya da puan yoksa boş */
  function motmCard(m, lineups, ratings, pstats, sc) {
    if (!lineups || !ratings) return '';
    var best = null;
    [[lineups.home, true], [lineups.away, false]].forEach(function (t) {
      ((t[0] && t[0].players) || []).forEach(function (p) {
        var r = p.id ? ratings[p.id] : null;
        if (r != null && isFinite(r) && r > 0 && (!best || r > best.r)) best = { p: p, home: t[1], r: r, tid: t[0].teamId };
      });
    });
    if (!best) return '';
    var p = best.p, raw = best.home ? m.homeRaw : m.awayRaw, logo = best.home ? m.homeLogo : m.awayLogo, st = (pstats || {})[p.id], r = best.r;
    var gk = M.upper((st && st.position) || p.position || '').charAt(0) === 'G';
    var line = [st && st.goals > 0 ? st.goals + ' gol' : null, st && st.assists > 0 ? st.assists + ' asist' : null, st && gk && st.saves > 0 ? st.saves + ' kurtarış' : null,
      st && st.keyPasses > 0 ? st.keyPasses + ' kilit pas' : null, st && st.minutes != null ? st.minutes + ' dk' : null].filter(Boolean).slice(0, 3);
    var c = ratingColor(r), circ = 2 * Math.PI * 26.5, href = sc ? playerHref(p.id, sc) : null, tag = href ? 'a' : 'div';
    var body = '<' + tag + ' class="dt-motm"' + (href ? ' href="' + href + '"' : '') + '>' + avatar(p.id, p.jersey || initials(p.name), 68, 'var(--secondary-container)', 'var(--on-secondary-container)', 'var(--primary)') +
      '<div class="f1 col" style="gap:4px;min-width:0"><div class="t-tm w7 ell2">' + esc(p.name) + '</div><div class="row" style="gap:6px">' + crest(raw, 16, logo) +
      '<span class="t-lm c-var ell">' + esc(M.team(raw)) + '</span></div>' + (line.length ? '<div class="ln">' + esc(line.join(' · ')) + '</div>' : '') + '</div>' +
      '<div class="rr"><span class="ring"><svg viewBox="0 0 58 58" width="58" height="58"><circle cx="29" cy="29" r="26.5" fill="none" stroke="color-mix(in srgb,var(--outline-variant) 50%,transparent)" stroke-width="5"/>' +
      '<circle cx="29" cy="29" r="26.5" fill="none" stroke="' + c + '" stroke-width="5" stroke-linecap="round" transform="rotate(-90 29 29)" stroke-dasharray="' + (circ * Math.min(1, r / 10)).toFixed(1) + ' ' + circ.toFixed(1) + '"/></svg><b style="color:' + c + '">' + fmt1(r) + '</b></span><span class="t-ls c-var w4">maç puanı</span></div></' + tag + '>';
    return M.section(M.upper('Maçın oyuncusu'), body, { pad: 14, cls: 'dt-in', flush: true });
  }

  // ------------------------------------------------------------------------------------------------ olaylar (DetailScreen.kt EventsCard)
  function evPlayer(text, id, sc, cls, own) {
    var href = id && sc && !own ? playerHref(id, sc) : null;
    return href ? '<a class="' + (cls || '') + ' pl" href="' + href + '">' + text + '</a>' : '<span class="' + (cls || '') + '">' + text + '</span>';
  }
  function eventLabel(e, end, assists, sc) {
    if (e.kind === 'SUB') {
      return '<div class="sub' + (end ? ' end' : '') + '">' +
        (e.assist ? '<div class="sl">' + (end ? '' : '<i class="up">▲ </i>') + evPlayer(esc(e.assist), e.aid, sc, 'in') + (end ? '<i class="up"> ▲</i>' : '') + '</div>' : '') +
        (e.player ? '<div class="sl">' + (end ? '' : '<i class="dn">▼ </i>') + evPlayer(esc(e.player), e.pid, sc, 'out') + (end ? '<i class="dn"> ▼</i>' : '') + '</div>' : '') + '</div>';
    }
    if (e.kind === 'YELLOW' || e.kind === 'RED') {
      var icon = '<span class="cd" style="background:' + (e.kind === 'RED' ? LOSS : VALUE) + '"></span>';
      // tek satır: kartın rengi simgede, alt yazı yok (uygulamayla aynı)
      var body = '<div class="cdt" title="' + (e.kind === 'RED' ? 'Kırmızı kart' : 'Sarı kart') + '">' + evPlayer(esc(e.player || '–'), e.pid, sc, 'nm') + '</div>';
      return '<div class="crd' + (end ? ' end' : '') + '">' + (end ? body + icon : icon + body) + '</div>';
    }
    var assist = e.kind === 'GOAL' && e.player ? (assists[assistKey(e.minute, e.player)] || e.assist) : null;
    var note = e.kind === 'PENALTY' ? 'Penaltı' : assist ? 'Asist: ' + assist : null;
    var aid = e.aid && assist && assist === e.assist ? e.aid : null;
    var ball = '<span class="ball">⚽</span>';
    var body2 = '<div class="gt">' + evPlayer(esc((e.player || '–') + (e.kind === 'OWN_GOAL' ? ' (K.K)' : '')), e.pid, sc, 'nm', e.kind === 'OWN_GOAL') +
      (note ? (aid ? '<a class="nt pl" href="' + playerHref(aid, sc) + '">' + esc(note) + '</a>' : '<div class="nt">' + esc(note) + '</div>') : '') + '</div>';
    return '<div class="gl' + (end ? ' end' : '') + '">' + (end ? body2 + ball : ball + body2) + '</div>';
  }
  function mark(text, o) {
    o = o || {};
    return '<div class="dt-mk' + (o.first ? ' first' : '') + (o.last ? ' last' : '') + '"><span class="p' + (o.strong ? ' strong' : '') + (o.live ? ' live' : '') + '">' +
      (o.live ? '<span class="pdot"></span>' : '') + esc(text) + '</span></div>';
  }
  function eventsCard(homeRaw, awayRaw, m, info, live, loading, assists, sc) {
    var isLive = live && live.state === 'in';
    var head = '<div class="dt-evh">' + crest(homeRaw, 22, m.homeLogo) + '<span class="f1 tn">' + esc(M.team(homeRaw)) + '</span><span style="width:56px"></span><span class="f1 tn r">' + esc(M.team(awayRaw)) + '</span>' + crest(awayRaw, 22, m.awayLogo) + '</div>';
    var body;
    var events = info ? info.events.concat(info.subs || []).sort(function (a, b) { return a.s - b.s; }) : [];
    if (!info) body = '<div class="dt-evmsg">' + (m.played && !loading ? 'Gol ve kart bilgisi alınamadı (internet bağlantısını kontrol et).' : 'Bilgi bekleniyor…') + '</div>';
    else if (!events.length) body = '<div class="dt-evmsg">' + (isLive ? 'Henüz gol ya da kart yok.' : 'Maçta gol ya da kart yok.') + '</div>';
    else {
      var gk = { GOAL: 1, PENALTY: 1, OWN_GOAL: 1 }, hg = 0, ag = 0;
      var first = events.filter(function (e) { return e.s <= 2700; }), second = events.filter(function (e) { return e.s > 2700; });
      // aynı dakikadaki kart ve oyuncu değişiklikleri tek satırda (ev sahibi solda, deplasman sağda); goller hep ayrı satır
      var groups = function (list) {
        var out = [];
        list.forEach(function (e) {
          var last = out[out.length - 1];
          if (last && !gk[e.kind] && !gk[last[0].kind] && last[0].minute === e.minute) last.push(e); else out.push([e]);
        });
        return out;
      };
      var side = function (g, home, score) {
        return g.filter(function (e) { return !!e.home === home; }).map(function (e) { return eventLabel(e, home, assists, sc); }).join('');
      };
      var row = function (g) {
        var e = g[0], score = null;
        if (g.length === 1 && gk[e.kind]) { if (e.home) hg++; else ag++; score = hg + ' - ' + ag; }
        return '<div class="dt-er"><div class="sd l">' + side(g, true) + '</div><div class="mid"><span class="mn' + (score ? ' g' : '') + '">' + esc(e.minute) + '</span>' +
          (score ? '<span class="gs">' + score + '</span>' : '') + '</div><div class="sd r">' + side(g, false) + '</div></div>';
      };
      body = mark('Başlama', { first: true }) + groups(first).map(row).join('');
      var halfDone = second.length || m.played || info.state === 'post' || info.clock === 'İY';
      if (halfDone) body += mark('İlk yarı  ' + first.filter(function (e) { return gk[e.kind] && e.home; }).length + ' - ' + first.filter(function (e) { return gk[e.kind] && !e.home; }).length);
      body += groups(second).map(row).join('');
      var hs = m.played ? m.hg : info.home, as = m.played ? m.ag : info.away;
      if (hs != null && as != null && (m.played || info.state === 'post')) body += mark('Maç sonu  ' + hs + ' - ' + as, { last: true, strong: true });
      else if (isLive) body += mark('Canlı ' + live.clock, { last: true, live: true });
    }
    return sectionCard(isLive ? 'Maç olayları · canlı ' + live.clock : 'Maç olayları', head + body, 'dt-ev dt-in');
  }

  // ------------------------------------------------------------------------------------------------ istatistikler (StatsCard)
  function statsCard(homeRaw, awayRaw, rows, fromSummary, loading) {
    if (!rows.length) return loading ? M.spinner() : infoCard('Bu maç için istatistik bulunamadı.');
    var out = '<div class="dt-sth"><span class="f1 tn">' + esc(M.team(homeRaw)) + '</span><span class="f1 tn r">' + esc(M.team(awayRaw)) + '</span></div>';
    out += rows.map(function (x) {
      var hv = parseFloat(String(x[1]).replace(',', '.')) || 0, av = parseFloat(String(x[2]).replace(',', '.')) || 0, tot = hv + av > 0 ? hv + av : 1;
      return '<div class="dt-st"><div class="row"><span class="v' + (hv > av ? ' b' : '') + '">' + esc(x[1]) + '</span><span class="f1 lb">' + esc(x[0]) + '</span><span class="v r' + (av > hv ? ' b' : '') + '">' + esc(x[2]) + '</span></div>' +
        '<div class="bar"><i style="flex-grow:' + Math.max(0.001, hv / tot) + ';background:var(--primary)"></i><i style="flex-grow:0.001;background:var(--outline-variant)"></i><i style="flex-grow:' + Math.max(0.001, av / tot) + ';background:var(--tertiary)"></i></div></div>';
    }).join('');
    if (!fromSummary) out += '<div class="t-ls c-var w4" style="padding-top:6px">Ayrıntılı istatistik (ofsayt, kurtarış, pas vb.) bu maç için bulunamadı; eldeki temel istatistikler gösteriliyor.</div>';
    return sectionCard('Maç istatistikleri', out, 'dt-in');
  }

  // ------------------------------------------------------------------------------------------------ kadrolar (LineupViews.kt)
  function hexRgb(h) { var n = parseInt(h, 16); return [(n >> 16) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255]; }
  function lum(c) { return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2]; }
  function dist(a, b) { var r = a[0] - b[0], g = a[1] - b[1], bl = a[2] - b[2]; return Math.sqrt(r * r + g * g + bl * bl); }
  function distinct(a, b) { return (dist(a, b) >= 0.5 && Math.abs(lum(a) - lum(b)) >= 0.3) || dist(a, b) >= 0.75; }
  function css(c) { return 'rgb(' + Math.round(c[0] * 255) + ',' + Math.round(c[1] * 255) + ',' + Math.round(c[2] * 255) + ')'; }
  function kitOf(c) { return { fill: css(c), text: lum(c) > 0.58 ? '#151515' : '#fff', light: lum(c) > 0.85 }; }
  var DEF_HOME = hexRgb('F4F4F4'), DEF_AWAY = hexRgb('1F3A5F'), GRASS_DARK = hexRgb('16703F');
  var KEEPERS = ['F2C94C', '7FD3C3', 'F08A5D', 'B39DDB', '9CCC65'].map(hexRgb);
  function kits(home, away) {
    var h = home.color ? hexRgb(home.color) : DEF_HOME, a = away.color ? hexRgb(away.color) : DEF_AWAY;
    if (!distinct(h, a)) { var alt = away.altColor ? hexRgb(away.altColor) : null; a = alt && distinct(h, alt) ? alt : lum(h) > 0.5 ? DEF_AWAY : DEF_HOME; }
    var ks = KEEPERS.slice().sort(function (x, y) { return Math.min(dist(y, h), dist(y, a), dist(y, GRASS_DARK)) - Math.min(dist(x, h), dist(x, a), dist(x, GRASS_DARK)); });
    return { home: kitOf(h), away: kitOf(a), homeKeeper: kitOf(ks[0]), awayKeeper: kitOf(ks[1]) };
  }
  var SLOTS = { '4-2-3-1': [[3, 6, 5, 2], [4, 8], [11, 10, 7], [9]], '4-3-3': [[3, 6, 5, 2], [8, 4, 7], [11, 9, 10]], '3-4-2-1': [[4, 5, 6], [3, 8, 7, 2], [11, 10], [9]],
    '4-4-2': [[3, 6, 5, 2], [11, 8, 4, 7], [9, 10]], '3-5-2': [[4, 5, 6], [3, 8, 11, 7, 2], [9, 10]], '4-1-4-1': [[3, 6, 5, 2], [4], [11, 10, 8, 7], [9]], '5-3-2': [[3, 4, 5, 6, 2], [11, 8, 7], [9, 10]],
    '3-4-3': [[4, 5, 6], [3, 8, 7, 2], [11, 9, 10]], '3-1-4-2': [[6, 4, 5], [8], [3, 11, 7, 2], [10, 9]], '3-4-1-2': [[4, 5, 6], [3, 8, 7, 2], [9], [11, 10]], '5-4-1': [[3, 4, 5, 6, 2], [11, 10, 8, 7], [9]],
    '4-1-3-2': [[3, 6, 5, 2], [4], [11, 8, 7], [10, 9]], '4-5-1': [[3, 6, 5, 2], [11, 8, 10, 4, 7], [9]], '3-5-1-1': [[4, 5, 6], [3, 8, 11, 7, 2], [10], [9]], '4-4-1-1': [[3, 6, 5, 2], [11, 8, 4, 7], [10], [9]],
    '4-3-1-2': [[3, 6, 5, 2], [11, 4, 7], [8], [10, 9]], '4-3-2-1': [[3, 6, 5, 2], [7, 4, 8], [11, 10], [9]], '4-2-2-2': [[3, 6, 5, 2], [8, 4], [11, 7], [9, 10]], '4-1-2-1-2': [[3, 6, 5, 2], [4], [11, 7], [8], [9, 10]],
    '3-4-3-d': [[4, 5, 8], [6], [3, 2], [7], [11, 9, 10]], '3-3-3-1': [[4, 5, 6], [3, 8, 2], [11, 7, 10], [9]] };
  function depth(pos) {
    var p = M.upper(pos);
    if (p.charAt(0) === 'G') return 0;
    if (/WB$/.test(p)) return 2;
    if (p.indexOf('CD') === 0 || p === 'D' || p.indexOf('SW') === 0 || /B$/.test(p)) return 1;
    if (p.indexOf('DM') === 0) return 2;
    if (p.indexOf('AM') === 0 || p.indexOf('LW') === 0 || p.indexOf('RW') === 0) return 4;
    if (/^(F|CF|S)/.test(p)) return 5;
    return 3;
  }
  function side(pos) {
    var p = M.upper(pos);
    if (p.charAt(0) === 'L' && p.indexOf('-') < 0 && p.length > 1) return 0;
    if (/-L$/.test(p)) return 1;
    if (p.charAt(0) === 'R' && p.indexOf('-') < 0 && p.length > 1) return 4;
    if (/-R$/.test(p)) return 3;
    return 2;
  }
  function starters(t) { return t.players.filter(function (p) { return p.starter; }).sort(function (a, b) { return a.place - b.place; }); }
  function subsOf(t) { return t.players.filter(function (p) { return !p.starter; }); }
  /** core/Live.kt TeamLineup.pitchRows */
  function pitchRows(t) {
    var st = starters(t);
    if (st.length !== 11) return null;
    if (st.every(function (p) { return p.line != null && p.slot != null; })) {
      var by = {};
      st.forEach(function (p) { (by[p.line] = by[p.line] || []).push(p); });
      var rows = Object.keys(by).map(Number).sort(function (a, b) { return a - b; }).map(function (k) { return by[k].sort(function (a, b) { return a.slot - b.slot; }); });
      if (rows[0].length === 1) return rows;
    }
    var slots = SLOTS[String(t.formation || '').trim().toLowerCase()];
    if (slots) {
      var bp = {}; st.forEach(function (p) { bp[p.place] = p; });
      var ok = true; for (var i = 1; i <= 11; i++) if (!bp[i]) ok = false;
      if (ok) return [[bp[1]]].concat(slots.map(function (r) { return r.map(function (k) { return bp[k]; }); }));
    }
    var lines = String(t.formation || '').split('-').map(function (x) { return parseInt(x, 10); }).filter(function (x) { return !isNaN(x); });
    if (!lines.length || lines.reduce(function (s, x) { return s + x; }, 0) !== 10) return null;
    var gk = st.filter(function (p) { return depth(p.position) === 0; })[0] || st[0];
    var out = st.filter(function (p) { return p !== gk; }).sort(function (a, b) { return (depth(a.position) - depth(b.position)) || (a.place - b.place); });
    var res = [[gk]], j = 0;
    lines.forEach(function (n) { res.push(out.slice(j, j + n).sort(function (a, b) { return (side(a.position) - side(b.position)) || (a.place - b.place); })); j += n; });
    return res;
  }
  function playerEvents(events, home) { return events.filter(function (e) { return e.kind === 'OWN_GOAL' ? e.home !== home : e.home === home; }); }
  function surname(s) {
    if (s.indexOf('. ') >= 0) return s.slice(s.indexOf('. ') + 2) || s;
    var t = s.trim(); return t.slice(t.lastIndexOf(' ') + 1) || s;
  }
  function minuteValue(s) { if (!s) return 1e9; return String(s).split('+').reduce(function (a, p) { return a + (parseInt(p.replace(/\D/g, ''), 10) || 0); }, 0); }
  /** Saha (PitchCanvas) */
  function pitchSvg(w, h) {
    var m = 8, sw = 1.5, line = 'rgba(255,255,255,.32)', s = '';
    for (var i = 0; i < 12; i += 2) s += '<rect x="0" y="' + (h * i / 12).toFixed(1) + '" width="' + w + '" height="' + (h / 12).toFixed(1) + '" fill="rgba(255,255,255,.045)"/>';
    s += '<rect x="' + m + '" y="' + m + '" width="' + (w - 2 * m) + '" height="' + (h - 2 * m) + '" rx="3" fill="none" stroke="' + line + '" stroke-width="' + sw + '"/>';
    s += '<line x1="' + m + '" y1="' + h / 2 + '" x2="' + (w - m) + '" y2="' + h / 2 + '" stroke="' + line + '" stroke-width="' + sw + '"/>';
    s += '<circle cx="' + w / 2 + '" cy="' + h / 2 + '" r="' + (w * 0.14).toFixed(1) + '" fill="none" stroke="' + line + '" stroke-width="' + sw + '"/><circle cx="' + w / 2 + '" cy="' + h / 2 + '" r="2.5" fill="' + line + '"/>';
    [true, false].forEach(function (top) {
      var pbW = w * 0.56, pbH = h * 0.12, gbW = w * 0.26, gbH = h * 0.045;
      var yPb = top ? m : h - m - pbH, yGb = top ? m : h - m - gbH;
      s += '<rect x="' + ((w - pbW) / 2).toFixed(1) + '" y="' + yPb.toFixed(1) + '" width="' + pbW.toFixed(1) + '" height="' + pbH.toFixed(1) + '" fill="none" stroke="' + line + '" stroke-width="' + sw + '"/>';
      s += '<rect x="' + ((w - gbW) / 2).toFixed(1) + '" y="' + yGb.toFixed(1) + '" width="' + gbW.toFixed(1) + '" height="' + gbH.toFixed(1) + '" fill="none" stroke="' + line + '" stroke-width="' + sw + '"/>';
      var r = w * 0.11, cy = top ? m + pbH * 0.72 : h - m - pbH * 0.72;
      var a0 = (top ? 35 : 215) * Math.PI / 180, a1 = (top ? 145 : 325) * Math.PI / 180;
      s += '<path d="M' + (w / 2 + r * Math.cos(a0)).toFixed(1) + ' ' + (cy + r * Math.sin(a0)).toFixed(1) + 'A' + r.toFixed(1) + ' ' + r.toFixed(1) + ' 0 0 1 ' + (w / 2 + r * Math.cos(a1)).toFixed(1) + ' ' + (cy + r * Math.sin(a1)).toFixed(1) + '" fill="none" stroke="' + line + '" stroke-width="' + sw + '"/>';
      s += '<circle cx="' + w / 2 + '" cy="' + cy.toFixed(1) + '" r="2" fill="' + line + '"/>';
    });
    return '<svg class="dt-grass" viewBox="0 0 ' + w + ' ' + h + '" width="' + w + '" height="' + h + '" aria-hidden="true">' + s + '</svg>';
  }
  function pitchPlayer(p, ev, kit, x, y, slot, crowded, s, ratings, sc) {
    var mine = ev.filter(function (e) { return e.player && e.player === p.name; });
    var goals = mine.filter(function (e) { return e.kind === 'GOAL' || e.kind === 'PENALTY'; }).length;
    var red = mine.some(function (e) { return e.kind === 'RED'; }), yellow = mine.some(function (e) { return e.kind === 'YELLOW'; });
    var av = 38 * s, k = s, badge = 8.5 * k, rating = ratings[p.id];
    var href = p.id ? playerHref(p.id, sc) : null;
    var tag = href ? 'a' : 'div';
    var h = '<' + tag + ' class="dt-pp" data-ph data-pid="' + esc(p.id) + '"' + (href ? ' href="' + href + '"' : '') + ' style="left:' + (x - slot / 2).toFixed(1) + 'px;top:' + (y - av / 2).toFixed(1) + 'px;width:' + slot.toFixed(1) + 'px">';
    h += '<span class="box" style="width:' + (av + 8) + 'px;height:' + (av + 8) + 'px">' + avatar(p.id, p.jersey || initials(p.name), av, kit.fill, kit.text, 'rgba(255,255,255,.9)', 'kit') ;
    if (goals > 0) h += '<span class="bg tl" style="background:#fff;color:#151515;font-size:' + badge + 'px;line-height:' + 9 * k + 'px">' + (goals > 1 ? '⚽' + goals : '⚽') + '</span>';
    if (red || yellow || rating != null) {
      h += '<span class="tr"' + (rating != null ? ' style="right:-6px"' : '') + '>' + (red || yellow ? '<i class="cd" style="background:' + (red ? '#E53935' : '#FFD000') + '"></i>' : '') +
        (rating != null ? '<span class="bg" style="background:' + ratingColor(rating) + ';font-size:' + badge + 'px;line-height:' + 9 * k + 'px">' + fmt1(rating) + '</span>' : '') + '</span>';
    }
    if (p.note === 1 || p.note === 2) h += '<span class="bg br" style="background:' + (p.note === 1 ? '#1F6FD1' : '#E08A00') + ';font-size:' + 9 * k + 'px;line-height:' + 9 * k + 'px">' + (p.note === 1 ? '+' : '?') + '</span>';
    if (p.subbedOut) h += '<span class="so" style="right:' + (-8 * s) + 'px;font-size:' + 6.5 * k + 'px;line-height:' + 7 * k + 'px">▼' + (p.subMinute ? esc(String(p.subMinute).split("'")[0]) + "'" : '') + '</span>';
    h += '</span><span class="nm" style="font-size:' + 10.5 * k + 'px;line-height:' + 13 * k + 'px">' + (p.jersey ? '<b class="jn">' + esc(p.jersey) + '</b>' : '') + '<span class="ell">' + esc(crowded ? surname(p.short) : p.short) + '</span></span>';
    return h + '</' + tag + '>';
  }
  function teamBar(raw, logo, formation, kit) {
    return '<div class="dt-tbar">' + crest(raw, 24, logo) + '<span class="f1 tt ell">' + esc(M.team(raw)) + '</span>' +
      (formation ? '<span class="fm"><i style="background:' + kit.fill + (kit.light ? ';box-shadow:inset 0 0 0 10px rgba(0,0,0,.08)' : '') + '"></i>' + esc(formation) + '</span>' : '') + '</div>';
  }
  function pitchCard(raw, logo, t, rows, kit, keeper, ev, expected, ratings, sc, w, viewport) {
    var n = Math.max(2, rows.length);
    function above(s) { return 38 * s / 2 + 5; }
    function below(s) { return 38 * s / 2 + 5 + 13 * s + 3; }
    function minH(s) { return (above(s) + below(s) + 10) * n + 24; }
    var natural = Math.max(w * 1.25, minH(1));
    var fit = viewport ? viewport - (24 + 24) - 96 : natural;
    var s = 1; while (s > 0.7 && minH(s) > fit) s = Math.max(0.7, s - 0.05);
    var h = Math.max(minH(s), Math.min(fit, natural));
    var bottom = h - below(s) - 8, top = above(s) + h * 0.1;
    var out = '';
    rows.forEach(function (row, r) {
      var y = bottom - (bottom - top) * (r / Math.max(1, rows.length - 1));
      row.forEach(function (p, i) {
        var x = row.length <= 2 ? w * ((i + 1) / (row.length + 1)) : 8 + (w - 16) * ((i + 0.5) / row.length);
        var slot = Math.min(92, (w - 16) / Math.max(1, row.length) - 4);
        out += pitchPlayer(p, ev, r === 0 ? keeper : kit, x, y, slot, row.length >= 4, s, ratings, sc);
      });
    });
    if (expected) out += '<span class="dt-exp">Muhtemel 11</span>';
    return '<div class="sc dt-pitchc">' + teamBar(raw, logo, t.formation, kit) + '<div class="dt-pitch" style="height:' + h.toFixed(0) + 'px">' + pitchSvg(Math.round(w), Math.round(h)) + out + '</div></div>';
  }
  function listRow(p, kit, ev, dim, ratings, sc) {
    var mine = ev.filter(function (e) { return e.player && e.player === p.name; });
    var href = p.id ? playerHref(p.id, sc) : null, tag = href ? 'a' : 'div';
    var sub = [];
    var pl = positionLabel(p.position);
    var marks = mine.map(function (e) {
      if (e.kind === 'YELLOW') return '<i class="cd" style="background:#FFD000"></i>';
      if (e.kind === 'RED') return '<i class="cd" style="background:#E53935"></i>';
      if (e.kind === 'OWN_GOAL') return '<span class="t-ls c-var"> ⚽ (K.K)</span>';
      return '<span class="t-ls"> ⚽</span>';
    }).join('');
    var change = p.subbedIn && !p.starter ? ['▲ ', '#2E9D5B'] : p.subbedOut ? ['▼ ', '#D65151'] : null;
    var r = ratings[p.id];
    return '<' + tag + ' class="dt-lr" data-ph data-pid="' + esc(p.id) + '"' + (href ? ' href="' + href + '"' : '') + '>' +
      avatar(p.id, p.jersey || initials(p.name), 34, kit.fill, kit.text, kit.light ? 'var(--outline-variant)' : null, 'kit lst') +
      '<div class="f1"><div class="n ell' + (dim ? ' dim' : '') + '">' + esc(p.name) + '</div>' +
      ((p.jersey || pl) ? '<div class="t-ls c-var w4 ell">' + (p.jersey ? '<span class="jn">#' + esc(p.jersey) + (pl ? ' · ' : '') + '</span>' : '') + esc(pl || '') + '</div>' : '') + '</div>' + marks +
      (change ? '<span class="chg" style="color:' + change[1] + ';background:' + rgba(change[1] === '#2E9D5B' ? '#2E9D5B' : '#D65151', 0.13) + '">' + change[0] + esc(p.subMinute || '') + '</span>' : '') +
      (r != null ? '<span class="rt" style="background:' + ratingColor(r) + '">' + fmt1(r) + '</span>' : '') + '</' + tag + '>';
  }
  function teamListCard(raw, logo, caption, inner) {
    return '<div class="sc dt-tlc"><div class="hd">' + crest(raw, 22, logo) + '<span class="f1 tt ell">' + esc(M.team(raw)) + '</span><span class="t-lm c-var">' + esc(caption) + '</span></div>' + inner + '</div>';
  }
  function benchCard(raw, logo, t, kit, keeper, ev, ratings, sc) {
    var subs = subsOf(t); if (!subs.length) return '';
    function kf(p) { return M.upper(p.position).charAt(0) === 'G' ? keeper : kit; }
    var used = subs.filter(function (p) { return p.subbedIn; }).sort(function (a, b) { return minuteValue(a.subMinute) - minuteValue(b.subMinute); });
    var unused = subs.filter(function (p) { return !p.subbedIn; }).sort(function (a, b) { return (parseInt(a.jersey, 10) || 99) - (parseInt(b.jersey, 10) || 99); });
    return teamListCard(raw, logo, 'Yedekler', used.map(function (p) { return listRow(p, kf(p), ev, false, ratings, sc); }).join('') +
      (used.length && unused.length ? '<hr class="dt-hr">' : '') + unused.map(function (p) { return listRow(p, kf(p), ev, true, ratings, sc); }).join(''));
  }
  function listCard(raw, logo, t, kit, keeper, ev, ratings, sc) {
    function kf(p) { return M.upper(p.position).charAt(0) === 'G' ? keeper : kit; }
    if (!t.players.length) return teamListCard(raw, logo, t.formation || 'Kadro', '<div class="t-bs" style="padding:0 16px">Kadro yok.</div>');
    var subs = subsOf(t).sort(function (a, b) { return ((!a.subbedIn) - (!b.subbedIn)) || (minuteValue(a.subMinute) - minuteValue(b.subMinute)); });
    return teamListCard(raw, logo, t.formation || 'Kadro', '<div class="dt-subh">İlk 11</div>' + starters(t).map(function (p) { return listRow(p, kf(p), ev, false, ratings, sc); }).join('') +
      (subs.length ? '<div class="dt-subh">Yedekler</div>' + subs.map(function (p) { return listRow(p, kf(p), ev, !p.subbedIn, ratings, sc); }).join('') : ''));
  }
  function absenceChip(ab) {
    if (!ab.doubtful && !ab.suspended) return '';
    var t = ab.doubtful ? ['Şüpheli', '#E08A00'] : ['Cezalı', '#7E57C2'];
    return '<span class="dt-abc" style="color:' + t[1] + ';background:' + rgba(t[1], 0.14) + '">' + t[0] + '</span>';
  }
  function absenceRow(ab, sc) {
    var href = playerHref(ab.id, sc), tag = href ? 'a' : 'div';
    return '<' + tag + ' class="dt-abr"' + (href ? ' href="' + href + '"' : '') + '>' + avatar(ab.id, initials(ab.name), 32, 'var(--secondary-container)', 'var(--on-secondary-container)', null) +
      '<div class="f1"><div class="n ell">' + esc(ab.name) + '</div><div class="rs ell">' + esc(ab.tr) + '</div></div>' + absenceChip(ab) + '</' + tag + '>';
  }
  function absCount(list) {
    var d = list.filter(function (x) { return x.doubtful; }).length;
    return list.filter(function (x) { return !x.doubtful; }).length + ' eksik' + (d ? ' · ' + d + ' şüpheli' : '');
  }
  var ABS_NOTE = 'Kaynak: kulüplerin ve ligin açıkladığı sakatlık / ceza listeleri. Maç gününe kadar değişebilir.';
  function teamAbsencesCard(list, played, sc) {
    var sorted = list.slice().sort(function (a, b) { return a.doubtful - b.doubtful; });
    return '<div class="sc dt-tab"><div class="hd"><span class="f1 tt">' + (played ? 'Maçta olmayanlar' : 'Eksikler') + '</span>' + (list.length ? '<span class="t-lm c-var w4">' + absCount(list) + '</span>' : '') + '</div>' +
      (list.length ? '' : '<div class="t-bs c-var" style="padding:4px 16px">Bilinen sakat ya da cezalı oyuncu yok.</div>') +
      sorted.map(function (ab) { return absenceRow(ab, sc); }).join('') + '<div class="t-ls c-var w4" style="padding:6px 16px 0">' + ABS_NOTE + '</div></div>';
  }
  function absencesCard(m, homeList, awayList, played, sc) {
    if (!homeList.length && !awayList.length) return '';
    var inner = [[m.homeRaw, m.homeLogo, homeList], [m.awayRaw, m.awayLogo, awayList]].map(function (t) {
      return '<div class="dt-abh">' + crest(t[0], 18, t[1]) + '<span class="f1 ell">' + esc(M.team(t[0])) + '</span><span class="t-ls c-var w4">' + (t[2].length ? absCount(t[2]) : 'eksik yok') + '</span></div>' +
        t[2].map(function (ab) { return absenceRow(ab, sc); }).join('') + '<div class="sp4"></div>';
    }).join('');
    return sectionCard(played ? 'Maçta olmayanlar' : 'Sakat ve cezalı oyuncular', inner + '<div class="t-ls c-var w4">' + ABS_NOTE + '</div>', 'dt-absc');
  }
  function teamSwitch(m, sel) {
    return '<div class="sc dt-tsw">' + [[m.homeRaw, m.homeLogo], [m.awayRaw, m.awayLogo]].map(function (t, i) {
      return '<button type="button" class="o' + (i === sel ? ' on' : '') + '" data-team="' + i + '">' + crest(t[0], 20, t[1]) + '<span class="ell">' + esc(M.team(t[0])) + '</span></button>';
    }).join('') + '</div>';
  }

  // ------------------------------------------------------------------------------------------------ oyuncunun maç kartı (MatchExtras.kt PlayerMatchSheet)
  function sheetHtml(p, st, rating, raw, logo) {
    var r = rating != null ? rating : st && st.rating;
    var pos = positionLabel(st && st.position || p.position);
    var head = '<div class="sc dt-pmh">' + avatar(p.id, p.jersey || initials(p.name), 60, 'var(--secondary-container)', 'var(--on-secondary-container)', 'var(--primary)') +
      '<div class="f1 col" style="gap:4px"><div class="t-tm w7">' + esc(p.name) + '</div><div class="row" style="gap:6px">' + crest(raw, 16, logo) +
      '<span class="t-lm c-var">' + esc([pos, p.jersey ? '#' + p.jersey : null].filter(Boolean).join(' · ')) + '</span></div>' +
      (st ? '<div class="row" style="gap:6px"><span class="pill" style="color:var(--primary);background:color-mix(in srgb,var(--primary) 14%,transparent)">' + (st.substitute ? 'Yedekten girdi' : 'İlk 11') + '</span>' +
        (st.captain ? '<span class="pill" style="color:#E08A00;background:' + rgba('#E08A00', 0.14) + '">Kaptan</span>' : '') + '</div>' : '') + '</div>';
    if (r != null) {
      var c = ratingColor(r), circ = 2 * Math.PI * 26.5;
      head += '<div class="rr"><span class="ring"><svg viewBox="0 0 58 58" width="58" height="58"><circle cx="29" cy="29" r="26.5" fill="none" stroke="color-mix(in srgb,var(--outline-variant) 50%,transparent)" stroke-width="5"/>' +
        '<circle cx="29" cy="29" r="26.5" fill="none" stroke="' + c + '" stroke-width="5" stroke-linecap="round" transform="rotate(-90 29 29)" stroke-dasharray="' + (circ * Math.min(1, r / 10)).toFixed(1) + ' ' + circ.toFixed(1) + '"/></svg><b style="color:' + c + '">' + fmt1(r) + '</b></span><span class="t-ls c-var w4">maç puanı</span></div>';
    }
    head += '</div>';
    if (!st) return head + '<div class="t-bm c-var">Bu maç için oyuncu istatistiği yok.</div>';
    function tile(label, value, icon, hint, strong) {
      return '<div class="tile' + (strong ? ' on' : '') + '"><span class="t-lm">' + icon + '</span><b>' + esc(value) + '</b><span class="t-ls c-var w4">' + label + '</span>' + (hint ? '<span class="h c-var">' + esc(hint) + '</span>' : '') + '</div>';
    }
    var out = head + '<div class="dt-tiles">' + tile('Dakika', st.minutes != null ? st.minutes + "'" : '–', '⏱') + tile('Gol', String(st.goals || 0), '⚽', null, (st.goals || 0) > 0) +
      tile('Asist', String(st.assists || 0), '👟', null, (st.assists || 0) > 0) + tile('Şut', String(st.shots || 0), '🎯', (st.shotsOn || 0) + ' isabetli') + '</div>';
    function S(l, v, frac) { return { l: l, v: v == null ? null : String(v), f: frac }; }
    function ratio(l, a, b) { return b == null ? S(l, null) : S(l, (a || 0) + ' / ' + b, b > 0 ? (a || 0) / b : 0); }
    function group(title, color, rows) {
      rows = rows.filter(function (x) { return x.v != null; }); if (!rows.length) return '';
      return '<div class="sc dt-grp"><div class="gh"><i style="background:' + color + '"></i>' + title + '</div>' + rows.map(function (x) {
        var zero = x.v === '0' || x.v === '0 / 0';
        return '<div class="gr"><div class="row"><span class="f1">' + esc(x.l) + '</span><b' + (zero ? ' class="z"' : '') + '>' + esc(x.v) + '</b></div>' +
          (x.f != null ? '<div class="gb" style="background:' + rgba(color, 0.15) + '"><i style="width:' + (Math.max(0, Math.min(1, x.f)) * 100).toFixed(1) + '%;background:' + color + '"></i></div>' : '') + '</div>';
      }).join('') + '</div>';
    }
    if (M.upper(st.position || p.position).charAt(0) === 'G') out += group('Kalecilik', '#7E57C2', [S('Kurtarış', st.saves), S('Yenilen gol', st.conceded), S('Kurtarılan penaltı', st.penaltySaved)]);
    var pct = st.passesAccurate != null && st.passes > 0 ? Math.floor((st.passesAccurate * 100 + st.passes / 2) / st.passes) : null;
    out += group('Pas', '#3D7DD8', [S('Pas', st.passes), st.passesAccurate != null ? S('İsabetli pas', st.passesAccurate + (pct != null ? ' (%' + pct + ')' : ''), pct != null ? pct / 100 : null) : S('İsabetli pas', null), S('Kilit pas', st.keyPasses)]);
    out += group('Hücum', '#E0782A', [ratio('Başarılı çalım', st.dribblesWon, st.dribbles), S('Maruz kaldığı faul', st.foulsDrawn), S('Ofsayt', st.offsides)]);
    out += group('Savunma', '#1E9C8C', [S('Top kapma', st.tackles), S('Pas arası', st.interceptions), S('Şut engelleme', st.blocks), ratio('Kazanılan ikili', st.duelsWon, st.duels), S('Çalımla geçildi', st.dribbledPast)]);
    out += group('Disiplin', '#D9A400', [S('Yaptığı faul', st.foulsCommitted), S('Sarı kart', st.yellow), S('Kırmızı kart', st.red)]);
    var pens = [['Kazandırdığı penaltı', st.penaltyWon], ['Yaptırdığı penaltı', st.penaltyCommitted], ['Penaltı golü', st.penaltyScored], ['Kaçırdığı penaltı', st.penaltyMissed]].filter(function (x) { return (x[1] || 0) > 0; });
    if (pens.length) out += group('Penaltı', '#D65151', pens.map(function (x) { return S(x[0], x[1]); }));
    return out;
  }
  function openSheet(p, st, rating, raw, logo, sc) {
    var href = p.id ? playerHref(p.id, sc) : null;
    M.dialog({
      body: '<div class="dt-shc">' + sheetHtml(p, st, rating, raw, logo) + (href ? '<a class="btn dt-tonal" href="' + href + '" data-close>Oyuncu sayfasını aç</a>' : '') + '</div>',
      buttons: [],
      mount: function (dlg, close) {
        dlg.parentNode.classList.add('dt-sheet');
        dlg.insertAdjacentHTML('afterbegin', '<div class="dt-grab"></div>');
        M.on(dlg, 'click', '[data-close]', function () { close(); });
        // aşağı çekince kapanır
        var y0 = null, dy = 0;
        dlg.addEventListener('touchstart', function (e) { if (dlg.scrollTop <= 0) { y0 = e.touches[0].clientY; dy = 0; dlg.style.transition = 'none'; } }, { passive: true });
        dlg.addEventListener('touchmove', function (e) { if (y0 == null) return; dy = Math.max(0, e.touches[0].clientY - y0); if (dy > 0) dlg.style.transform = 'translateY(' + dy + 'px)'; }, { passive: true });
        dlg.addEventListener('touchend', function () { if (y0 == null) return; y0 = null; dlg.style.transition = ''; if (dy > 110) close(); else dlg.style.transform = ''; });
      },
    });
  }

  // ------------------------------------------------------------------------------------------------ karşılaştırma
  function fullDate(s) { var p = String(s).split('.'); return p.length === 3 ? pad2(+p[0]) + '.' + p[1] + '.' + p[2] : s; }
  function resultLine(date, home, score, away, res) {
    var c = res === 'G' ? WIN : res === 'B' ? '#9E9E9E' : res === 'M' ? LOSS : null;
    return '<div class="dt-rl"><span class="d">' + esc(fullDate(date)) + '</span><span class="f1 tn r">' + esc(home) + '</span><b' + (c ? ' style="color:' + c + '"' : '') + '> ' + esc(String(score).replace('-', ' - ')) + ' </b><span class="f1 tn">' + esc(away) + '</span><span class="c"></span></div>';
  }
  function teamForm(raw, list) {
    var out = '<div class="dt-tfh"><span class="f1 t-ts w6">' + esc(M.team(raw)) + '</span>' + M.formBadges(list.map(function (x) { return x[0]; })) + '</div>';
    if (!list.length) return out + '<div class="t-bs">Son bir yılda kayıtlı maç yok.</div>';
    return out + list.map(function (x) {
      var sc = String(x[3]).split('-'), me = M.team(raw);
      return x[4] ? resultLine(x[1], me, x[3], x[2], x[0]) : resultLine(x[1], x[2], sc[1] + '-' + sc[0], me, x[0]);
    }).join('');
  }

  // ------------------------------------------------------------------------------------------------ canlı puan durumu (Table.kt LeagueTable)
  function liveTableCard(m, tables, liveRows, elo) {
    var c = M.comp(m.comp), t = tables && tables.comps && tables.comps[m.comp];
    var title = c.domestic ? (c.country ? c.title : c.title) + ' · Canlı puan durumu' : c.kind === 'cup' ? c.title + ' · Turnuva ağacı' : c.title + ' · Canlı lig aşaması';
    var base = t ? (c.domestic ? t.rows : t.table) : null;
    if (!base) return sectionCard(title, M.spinner());
    if (!base.length) return sectionCard(title, '<div class="t-bm">Bu sezon için puan durumu henüz yok.</div>');
    // oynanmakta olan maçlar "şu an bitse"
    var lines = base.map(function (r) { return { raw: r.raw, team: r.team, logo: r.logo, p: r.p, gf: r.gf, ga: r.ga, pts: r.pts, ded: r.ded, base: r.rank }; });
    var by = {}; lines.forEach(function (l) { by[l.raw] = l; });
    var any = false;
    (liveRows || []).forEach(function (x) {
      var L = x.L; if (!L || L.state !== 'in' || L.home == null) return;
      var h = by[x.m.homeRaw], a = by[x.m.awayRaw]; if (!h || !a) return;
      any = true;
      [[h, L.home, L.away], [a, L.away, L.home]].forEach(function (s) { s[0].p++; s[0].gf += s[1]; s[0].ga += s[2]; s[0].pts += s[1] > s[2] ? 3 : s[1] === s[2] ? 1 : 0; });
    });
    if (any) lines.sort(function (x, y) { return (y.pts - x.pts) || ((y.gf - y.ga) - (x.gf - x.ga)) || (y.gf - x.gf) || (x.base - y.base); });
    var zoneByRank = {}; if (c.domestic) base.forEach(function (r) { zoneByRank[r.rank] = r.zone; });
    var zc = {}; ((t && t.zones) || []).forEach(function (z) { zc[z.code] = z.color; });
    var hl = [m.homeRaw, m.awayRaw];
    var out = '<div class="dt-lt"><div class="hd"><span class="c1">#</span><span class="f1">Takım (Reyting)</span><span class="c2">O</span><span class="c3">AV</span><span class="c4">P</span></div><hr class="dt-hr0">';
    out += lines.map(function (l, i) {
      var rank = i + 1, mine = hl.indexOf(l.raw) >= 0, gd = l.gf - l.ga;
      var zone = c.domestic ? (zc[zoneByRank[rank]] || 'transparent') : rank <= 8 ? WIN : rank <= 24 ? TIER : 'transparent';
      var arrow = rank < l.base ? '<span class="ar" style="color:' + WIN + '">▲</span>' : rank > l.base ? '<span class="ar" style="color:' + LOSS + '">▼</span>' : '';
      var e = elo[l.raw];
      return '<a class="rw' + (mine ? ' on' : '') + '" href="' + teamLink(l.raw) + '"><span class="c1"><i style="background:' + zone + '"></i> ' + rank + arrow + '</span>' + crest(l.raw, 16, l.logo) +
        '<span class="f1 col"><span class="ell">' + esc(l.team) + (e != null ? '<span class="el"> (' + Math.round(e) + ')</span>' : '') + '</span>' +
        (l.ded ? '<span class="ded">−' + l.ded + ' puan ceza</span>' : '') + '</span><span class="c2">' + l.p + '</span><span class="c3">' + (gd > 0 ? '+' + gd : gd) + '</span><span class="c4">' + l.pts + '</span></a>';
    }).join('') + '<div class="sp4"></div>';
    if (c.domestic && t.zones && t.zones.length) {
      out += '<div class="dt-zl">' + t.zones.map(function (z) { return '<span><i style="background:' + z.color + '"></i>' + esc(z.label) + '</span>'; }).join('') + '</div>';
      if (t.zoneNote) out += '<div class="t-ls c-var w4" style="padding-top:4px">' + esc(t.zoneNote) + '</div>';
      out += '<div class="sp4"></div>';
    }
    out += '<div class="t-ls c-var w4">' + (any ? 'Canlı: oynanmakta olan maçlar "şu an bitse" gibi işlendi; ▲/▼ sıra değişimi. ' : '') +
      (c.domestic ? 'Parantez içindeki sayı lig reytingidir.' : 'Yeşil: doğrudan Son 16, mavi: play-off. Parantez içi Avrupa reytingidir.') + '</div></div>';
    return sectionCard(title, out, 'dt-in');
  }

  // ------------------------------------------------------------------------------------------------ sayfa: maç ayrıntısı
  var LIMITED_TEXT = 'Bu maç için tahmin yapılmadı: takımlardan en az biri verisi olmayan bir alt ligde oynuyor. Skor, maç olayları ve turnuva ağacı yine gösterilir.';
  var NOTES = {
    PAST: 'Maç öncesinde, yalnızca o güne kadarki verilerle yapılan tahminler ve sonuçları.',
    UPCOMING: 'Tahmin motorumuz maçı 10.000 kez simüle etti. Altın tahmin: piyasa ve kendi modelimiz aynı sonuçta birleşti. İdeal: tutması en olası gördüğü seçenek. Sürpriz / Joker: oranı yüksek seçenekler arasında tahmin motorumuzun en güçlü bulduğu. Kartlar birbiriyle çelişmez; uygun aday yoksa çıkmaz.',
  };
  /** Bülteni gün gün arar: maç anahtarının günü, istenen gün ve komşuları */
  function findMatch(day, key) {
    var kd = (/\|(\d{4}-\d{2}-\d{2})\|/.exec(key) || [])[1];
    var days = [];
    [day, kd, day && M.date.shift(day, -1), day && M.date.shift(day, 1), kd && M.date.shift(kd, 1), kd && M.date.shift(kd, -1)].forEach(function (d) { if (d && /^\d{4}-\d{2}-\d{2}$/.test(d) && days.indexOf(d) < 0) days.push(d); });
    var i = 0;
    function next() {
      if (i >= days.length) return Promise.resolve(null);
      var d = days[i++];
      return M.bulletin.day(d).then(function (b) {
        var m = b && (b.matches || []).filter(function (x) { return x.key === key; })[0];
        return m ? { m: m, day: d } : next();
      }, next);
    }
    return next();
  }
  function shareMatch(m) {
    var d = M.date.ymd(m.kickoff);
    var text = M.team(m.homeRaw) + ' - ' + M.team(m.awayRaw);
    if (m.kickoff) text += ' · ' + M.date.dayMonthLong(m.kickoff) + (m.timeTbd ? '' : ' ' + M.date.hm(m.kickoff));
    if (!m.limited && !m.played) {
      var r = (m.recs || []).filter(function (x) { return x.sure; })[0] || (m.recs || [])[0];
      if (r) text += '\nSantra Live tahmini: ' + r.label;
    }
    var url = 'https://santralive.com/bulten#' + d + '/' + encodeURIComponent(m.key);
    text += '\n' + url;
    if (navigator.share) navigator.share({ text: text }).catch(function () {});
    else if (navigator.clipboard) navigator.clipboard.writeText(text).then(function () { M.toast('Bağlantı kopyalandı.'); }, function () {});
  }

  /** Sekmeli maç sayfası */
  function detailPage(ctx, m, day) {
    var el = ctx.el, S = ctx.state;
    S.scroll = S.scroll || {};
    var sc = seasonOf(M.date.ymd(m.kickoff || day + 'T12:00:00+03:00'));
    m.date = londonDay(m.kickoff) || day;
    var current = sc === CUR;
    var comp = M.comp(m.comp);
    var D = { L: null, summary: null, summaryLoaded: false, file: null, fileDone: false, extra: null, fileCoaches: null, past: null, pastLoading: !!m.played, names: null,
      cup: null, csv: null, record: null, tables: null, squad: null, others: [], alive: true };
    var timers = [];
    // maçı favorilere ekle (üyelik gerekmez; favori takımın maçında hep dolu) + paylaş
    function favOn() { var S = window.SantraSync; return !!S && (S.isTeam(m.homeRaw) || S.isTeam(m.awayRaw) || (S.isMatch && S.isMatch(m.key))); }
    function acts(pop) {
      var on = favOn();
      ctx.setActions([{
        html: '<button type="button" class="ib pt-star' + (on ? ' on' : '') + (pop ? ' pop' : '') + '" aria-label="' + (on ? 'Favorilerden çıkar' : 'Favorilerime ekle') + '">' + M.icon(on ? 'star' : 'starO') + '</button>',
        on: function () {
          if (navigator.vibrate) try { navigator.vibrate(12); } catch (e) {}
          M.toggleMatchFav(m).then(function () { if (ctx.alive()) acts(true); });
        },
      }, { icon: 'share', label: 'Paylaş', on: function () { shareMatch(m); } }]);
    }
    acts(false);
    var offFav = M.sub('fav', function () { if (ctx.alive()) acts(false); else offFav(); });

    el.innerHTML = '<div class="dt"><div class="dt-head"><div class="sc dt-hd"><div class="in"></div></div></div><div class="dt-stick"><div class="dt-cmp"><div class="sc dt-ch"><div class="ci"></div></div></div><div class="dt-tabw"></div></div><div class="dt-pager"><div class="dt-pages"></div></div></div>';
    var root = el.firstChild, headEl = root.querySelector('.dt-head'), stick = root.querySelector('.dt-stick'), cmpEl = root.querySelector('.dt-cmp'), tabw = root.querySelector('.dt-tabw');
    var pager = root.querySelector('.dt-pager'), pagesEl = root.querySelector('.dt-pages');
    var headCard = headEl.firstChild, cmpCard = cmpEl.firstChild;
    var tabsEl = null, tabNames = [], pageEls = {}, cur = 0, forumMounted = false, forumH = null, firstPaint = true;

    function started() { return m.played || (D.L && D.L.state !== 'pre'); }
    function ended() { return m.played || (D.L && D.L.state === 'post'); }
    function info() { var lv = D.L && D.L.state !== 'pre' ? D.L : null; return m.played ? D.past || (D.pastLoading ? null : lv) : lv || D.past; }
    function tabList() {
      // ilk sekme: maç olayları, maç sonu, maçın oyuncusu ve maç bilgisi (başlamamış maçta yalnızca maç bilgisi)
      var t = ['Maç Detayları'];
      if (started()) t.push('İstatistikler');
      t.push('Tahminler');
      if (current) t.push('Kadrolar');
      t.push('Karşılaştırma');
      if (comp.kind !== 'cup') t.push('Canlı puan durumu');
      t.push('Forum');
      return t;
    }

    // ---- başlık
    function headerHtml() {
      var L = D.L, played = m.played, liveOn = !played && L && L.state !== 'pre' && L.home != null && L.away != null;
      var lu = D.summary && D.summary.lineups && D.summary.lineups.announced ? D.summary.lineups : null;
      var upcoming = !played && !started();
      var xc = D.extra && D.extra.expected;
      var hc = (lu && lu.home.coach) || (D.fileCoaches && D.fileCoaches[0]) || (upcoming && xc ? xc.home.coach : null);
      var ac = (lu && lu.away.coach) || (D.fileCoaches && D.fileCoaches[1]) || (upcoming && xc ? xc.away.coach : null);
      var date = m.timeTbd ? dayMonth(M.date.ymd(m.kickoff)) + ' (tarih / saat kesinleşmedi)' : (function (s) { return s.charAt(0).toLocaleUpperCase('tr') + s.slice(1); })(M.date.long(m.kickoff));
      var mid;
      if (played) mid = '<div class="sc2">' + m.hg + ' - ' + m.ag + '</div><div class="sub">MS</div>';
      else if (liveOn) mid = '<div class="sc2"' + (L.state === 'in' ? ' style="color:' + RED + '"' : '') + '>' + L.home + ' - ' + L.away + '</div><div class="sub"' + (L.state === 'in' ? ' style="color:' + RED + ';font-weight:700"' : ' style="font-weight:700"') + '>' + (L.state === 'in' ? 'Canlı ' + esc(L.clock) : 'MS') + '</div>';
      else if (!m.timeTbd) {
        var d = M.date.ymd(m.kickoff), t = M.date.today();
        mid = '<div class="sc2">' + M.date.hm(m.kickoff) + '</div><div class="sub">' + (d === t ? 'Bugün' : d === M.date.shift(t, 1) ? 'Yarın' : d === M.date.shift(t, -1) ? 'Dün' : M.date.dayMonth(m.kickoff).replace('.', '')) + '</div>';
      } else mid = '<div class="v">v</div>';
      function side(home) {
        var raw = home ? m.homeRaw : m.awayRaw, form = ((m.form || {})[home ? 'h' : 'a'] || []).slice(0, 5).map(function (x) { return x[0]; });
        var rank = home ? m.homeRank : m.awayRank, elo = home ? m.homeElo : m.awayElo, reds = liveOn ? liveRed(L, home) : 0;
        return '<div class="tm"><a class="th" href="' + teamLink(raw) + '">' + crest(raw, 44, home ? m.homeLogo : m.awayLogo) + '<span class="nmw"><span class="nm">' + esc(home ? m.home : m.away) + '</span>' + redBadge(reds, 16) + '</span></a>' +
          (form.length ? '<div class="fm">' + M.formBadges(form, 16) + '</div>' : '') + (L && L.state === 'in' && L.penalty === home ? penaltyBadge() : '') +
          (rank != null ? '<div class="sm">' + rank + '. sırada</div>' : '') + (elo != null ? '<div class="sm">Reyting ' + Math.round(elo) + '</div>' : '') + coachLine(home ? hc : ac, raw) + '</div>';
      }
      return '<div class="top">' + M.leagueTag(m.comp) + '<span class="t-lm c-var">' + esc([m.stage, date].filter(Boolean).join('  ·  ')) + '</span></div>' +
        '<div class="mrow">' + side(true) + '<div class="mid">' + mid + '</div>' + side(false) + '</div>' + (m.cupNote ? '<div class="cn">' + esc(m.cupNote) + '</div>' : '');
    }
    function compactHtml() {
      var L = D.L, played = m.played, liveOn = !played && L && L.state !== 'pre' && L.home != null && L.away != null, inPlay = liveOn && L.state === 'in';
      var score, sub;
      if (played) { score = m.hg + ' - ' + m.ag; sub = 'MS'; }
      else if (liveOn) { score = L.home + ' - ' + L.away; sub = L.state === 'in' ? L.clock : 'MS'; }
      else if (!m.timeTbd) {
        score = M.date.hm(m.kickoff); var d = M.date.ymd(m.kickoff), t = M.date.today();
        sub = d === t ? 'Bugün' : d === M.date.shift(t, 1) ? 'Yarın' : M.date.dayMonth(m.kickoff).replace('.', '');
      } else { score = 'v'; sub = ''; }
      var pill = inPlay ? 'background:' + RED + ';color:#fff' : played || liveOn ? 'background:var(--primary);color:#fff' : 'background:color-mix(in srgb,var(--primary) var(--pa),transparent);color:var(--primary)';
      return crest(m.homeRaw, 24, m.homeLogo) + '<span class="f1 nm">' + esc(m.home) + '</span>' + redBadge(liveOn ? liveRed(L, true) : 0, 14) +
        '<div class="cc"><span class="pl" style="' + pill + '">' + esc(score) + '</span>' + (sub ? '<span class="sb"' + (inPlay ? ' style="color:' + RED + '"' : '') + '>' + esc(sub) + '</span>' : '') + '</div>' +
        redBadge(liveOn ? liveRed(L, false) : 0, 14) + '<span class="f1 nm r">' + esc(m.away) + '</span>' + crest(m.awayRaw, 24, m.awayLogo);
    }

    // ---- sekme içerikleri
    /** maç öncesi verilerle hesaplandı notu yalnızca Tahminler sekmesinde (uygulamayla aynı) */
    function footHtml(recs) { return recs && m.played ? '<div class="dt-foot">Tahminler yalnızca maç öncesi verilerle hesaplandı.</div>' : ''; }
    function infoHtml() {
      var xs = D.summary || {}, ex = D.extra || {};
      var date = m.timeTbd ? dayMonth(M.date.ymd(m.kickoff)) + ' (tarih / saat kesinleşmedi)' : M.date.full(m.kickoff) + ', ' + M.date.hm(m.kickoff);
      return matchInfoCard(xs.venue || ex.venue || m.venue, xs.city || ex.city || m.city, xs.referee || ex.referee || m.referee, channelOf(m),
        (comp.country ? comp.country + ' - ' : '') + String(comp.title || m.comp).split(' (')[0], date);
    }
    function recsHtml() {
      var L = D.L, I = info();
      var mode = m.played || (I && I.state === 'post') ? 'PAST' : L && L.state === 'in' ? 'PAST' : 'UPCOMING';
      var xs = D.summary || {}, ex = D.extra || {};
      var out = '';
      if (m.limited) out += infoCard(LIMITED_TEXT);
      var LL = I && I.state === 'post' ? D.L || null : null;
      function judged(r) { return r ? Object.assign({}, r, { hit: judgeRec(r, m, LL) }) : null; }
      var recs = (m.recs || []).map(judged);
      if (!m.limited) {
        var j = recs.filter(function (r) { return r.hit != null; });
        out += '<div class="dt-rh"><span class="f1">Tahminler</span>' + (mode === 'PAST' && j.length ? hitIcon(true, 16) + '<span class="t-ll w7"> ' + j.filter(function (r) { return r.hit === true; }).length + '/' + j.length + ' tuttu</span>' : '') + '</div>';
      }
      var sure = recs.filter(function (r) { return r.sure; }).slice(0, 1);
      var sp = m.limited ? null : judged(m.surprise), jk = m.limited ? null : judged(m.joker), idl = m.limited ? null : judged(m.ideal);
      if (sp && sp.p < 30) { if (!jk) jk = sp; sp = null; }
      var rest = recs.filter(function (r) { return !r.sure && !(sp && r.label === sp.label) && !(jk && r.label === jk.label) && !(idl && r.label === idl.label); });
      var rec = D.record;
      sure.forEach(function (r) { out += predCard('gold', r, r.hit, rec); });
      if (idl) out += predCard('ideal', idl, idl.hit, rec);
      if (sp) out += predCard('surprise', sp, sp.hit, rec);
      if (jk) out += predCard('joker', jk, jk.hit, rec);
      var special = sure.length || idl || sp || jk;
      if (special && rest.length) out += '<div class="dt-other">DİĞER TAHMİNLER</div>';
      if (!recs.length && !m.limited) out += infoCard('Uygun tahmin bulunamadı.');
      rest.forEach(function (r, i) { out += recCard(r, i + 1, r.hit, i === 0 && !special); });
      out += '<div class="dt-note">' + (m.limited ? '' : esc(NOTES[mode]) + '<br>') + 'Tahminler istatistikseldir, kesinlik içermez ve bahis tavsiyesi değildir.</div>';
      return out + footHtml(true);
    }
    function eventsHtml() {
      var I = info(), sm = D.summary;
      var hl = null;
      var fin = m.played || (I && I.state === 'post');
      var hg = m.played ? m.hg : I && I.home, ag = m.played ? m.ag : I && I.away;
      if (fin && hg != null && ag != null) {
        try {
          hl = H.build({ home: m.homeRaw, away: m.awayRaw, hg: hg, ag: ag, events: I ? I.events : [], stats: sm && sm.stats.length ? sm.stats : (I ? I.stats : []),
            ratings: sm ? sm.ratings : {}, lineups: sm && sm.lineups, cup: D.cup, extraTime: (I && I.et) || (D.cup && D.cup.reg), neutral: D.cup && D.cup.neutral,
            points: comp.kind === 'league' || (D.cup && D.cup.stage === 'league-phase') || /lig aşaması/i.test(m.stage || ''), names: D.names || {}, seed: jhash(m.key) });
        } catch (e) { console.error(e); }
      }
      // olaylar, maç sonu manşeti, maçın oyuncusu, en altta maç bilgisi (DetailScreen.kt ile aynı sıra)
      return (started() ? eventsCard(m.homeRaw, m.awayRaw, m, I, D.L, D.pastLoading, sm ? sm.assists : {}, current ? sc : null) : '') + headlineCard(hl) +
        (fin && sm ? motmCard(m, sm.lineups, sm.ratings, sm.pstats, current ? sc : null) : '') + infoHtml();
    }
    function statsHtml() {
      var sm = D.summary, I = info();
      var rows = sm && sm.stats.length ? sm.stats : I && I.stats && I.stats.length ? I.stats : csvStats(D.csv);
      return statsCard(m.homeRaw, m.awayRaw, rows, !!(sm && sm.stats.length), !D.summaryLoaded) + footHtml();
    }
    function lineupsHtml() {
      var sm = D.summary, I = info(), x = D.extra;
      var isEnded = ended(), announced = sm && sm.lineups && sm.lineups.announced;
      var expected = x && x.expected && D.summaryLoaded && !announced && !isEnded && !(I && I.state === 'in') ? x.expected : null;
      var shown = expected || (sm && sm.lineups) || null;
      var known = D.summaryLoaded && (announced || (x && x.expected && !m.played && !(I && (I.state === 'post' || I.state === 'in'))));
      var abs = x ? [x.absences[String(x.h)] || [], x.absences[String(x.a)] || []] : null;
      if (!D.summaryLoaded) return M.spinner() + footHtml();
      if (!shown || !shown.announced) {
        return infoCard(!shown ? 'Kadro bilgisi alınamadı (internet bağlantısını kontrol et).' : 'Kadrolar henüz açıklanmadı. Genelde maçtan yaklaşık 1 saat önce açıklanır; açıklanınca burada görünecek.') +
          (abs ? absencesCard(m, abs[0], abs[1], isEnded, sc) : '') + footHtml();
      }
      // puanlar: canlı / bitmiş maçta bu maçın puanı, maç öncesinde sezon ortalaması
      var live = sm && Object.keys(sm.ratings || {}).length && !expected ? { r: sm.ratings, match: true } : null;
      var rt = live || (D.squad && (D.squad.match || !isEnded) ? D.squad : null);
      var ratings = rt ? rt.r : {};
      var k = kits(shown.home, shown.away);
      var sel = S.lineupTeam || 0, home = sel === 0;
      var t = home ? shown.home : shown.away, raw = home ? m.homeRaw : m.awayRaw, logo = home ? m.homeLogo : m.awayLogo;
      var evs = expected ? [] : (I ? I.events : []);
      var ev = playerEvents(evs, home), kit = home ? k.home : k.away, keeper = home ? k.homeKeeper : k.awayKeeper;
      var hr = pitchRows(shown.home), ar = pitchRows(shown.away);
      var w = Math.max(200, (el.clientWidth || 390) - 24 - 20);
      var viewport = (el.clientHeight || 700) - stick.offsetHeight;
      var body = '';
      if (hr && ar) body += pitchCard(raw, logo, t, home ? hr : ar, kit, keeper, ev, !!expected, ratings, current ? sc : null, w, viewport) + benchCard(raw, logo, t, kit, keeper, ev, ratings, current ? sc : null);
      else body += listCard(raw, logo, t, kit, keeper, ev, ratings, current ? sc : null);
      if (abs) body += teamAbsencesCard(home ? abs[0] : abs[1], isEnded, sc);
      var pst = expected ? {} : (sm && sm.pstats) || {};
      var out = (known ? '<div class="dt-tswrap">' + teamSwitch(m, sel) + '</div>' : '') + '<div class="dt-swipe" data-side="' + sel + '">' + body + '</div>';
      if (Object.keys(pst).length) out += '<div class="dt-cap">Oyuncunun bu maçtaki istatistikleri için üzerine dokun.</div>';
      if (Object.keys(ratings).length) out += '<div class="dt-cap">' + (rt && rt.match ? 'Puanlar: oyuncuların bu maçtaki puanı (0-10)' : 'Puanlar: oyuncuların bu sezonki ortalama maç puanı (0-10)') + '</div>';
      D.shown = { lu: shown, pstats: pst, ratings: ratings };
      return out + footHtml();
    }
    function compareHtml() {
      var h2h = m.h2h || [], f = m.form || {};
      return sectionCard('Aralarındaki son maçlar', h2h.length ? h2h.map(function (x) { return resultLine(x[0], x[1], x[2], x[3]); }).join('') : '<div class="t-bm">Kayıtlı maç yok.</div>', 'dt-in') +
        sectionCard('Son 5 maç', teamForm(m.homeRaw, f.h || []) + '<hr class="dt-hr1">' + teamForm(m.awayRaw, f.a || []), 'dt-in') + footHtml();
    }
    function tableHtml() {
      // bütün takımların reytingi bülten üreticisinin ratings.json'undan (uygulamayla aynı); maçın iki takımı bültenden
      var elo = {}, k = M.comp(m.comp).euro ? 'e' : 'l';
      if (RATINGS) Object.keys(RATINGS).forEach(function (t) { if (RATINGS[t][k] != null) elo[t] = RATINGS[t][k]; });
      elo[m.homeRaw] = m.homeElo; elo[m.awayRaw] = m.awayElo;
      var rows = D.others.map(function (o) { return { m: o, L: o === m ? D.L : liveOf(M.live && M.live.find ? M.live.find(o) : null) }; });
      return liveTableCard(m, D.tables, rows, elo) + footHtml();
    }
    var BUILD = { 'Maç Detayları': eventsHtml, 'İstatistikler': statsHtml, Tahminler: recsHtml, Kadrolar: lineupsHtml, 'Karşılaştırma': compareHtml, 'Canlı puan durumu': tableHtml };

    // ---- sekmeler ve sayfalar
    function ensureTabs() {
      var names = tabList();
      var liveIdx = D.L && D.L.state === 'in' && !m.played ? [names.indexOf('Tahminler')] : [];
      var sig = names.join('|') + '#' + liveIdx.join(',');
      if (tabsEl && tabsEl._sig === sig) return;
      // açılış sekmesi hep Maç Detayları (kullanıcı sekme seçene kadar)
      var keep = S.tab || 'Maç Detayları';
      tabNames = names;
      var i = keep ? names.indexOf(keep) : -1;
      cur = i >= 0 ? i : 0;
      tabsEl = M.tabs(names, cur, function (j) { go(j, true); }, { live: liveIdx });
      tabsEl._sig = sig;
      tabw.innerHTML = ''; tabw.appendChild(tabsEl);
      // sayfa kapları (forum kabı korunur)
      var old = pageEls; pageEls = {};
      pagesEl.innerHTML = '';
      names.forEach(function (n) {
        var p = old[n] || M.h('<div class="dt-pg" data-tab="' + esc(n) + '"></div>');
        pageEls[n] = p; pagesEl.appendChild(p);
      });
      place(false);
    }
    function place(anim) {
      pagesEl.style.transition = anim ? 'transform .3s var(--ease)' : 'none';
      pagesEl.style.transform = 'translateX(' + (-cur * 100) + '%)';
      fitHeight();
    }
    function fitHeight() {
      var p = pageEls[tabNames[cur]]; if (!p) return;
      var min = Math.max(200, el.clientHeight - stick.offsetHeight);
      Object.keys(pageEls).forEach(function (k) { pageEls[k].style.minHeight = min + 'px'; });
      pager.style.height = Math.max(min, p.offsetHeight) + 'px';
    }
    function collapsePoint() { return Math.max(0, headEl.offsetHeight - cmpEl.offsetHeight); }
    function go(i, anim) {
      if (i === cur || i < 0 || i >= tabNames.length) { place(anim); return; }
      var cp = collapsePoint();
      S.scroll[tabNames[cur]] = Math.max(0, el.scrollTop - cp);
      cur = i; S.tab = tabNames[i];
      fill(tabNames[i]);
      tabsEl.select(i, true);
      place(anim);
      if (el.scrollTop >= cp) el.scrollTop = cp + (S.scroll[tabNames[i]] || 0);
      onScroll();
    }
    function fill(name) {
      var p = pageEls[name]; if (!p) return;
      if (name === 'Forum') {
        if (forumMounted) return;
        forumMounted = true;
        p.innerHTML = M.spinner();
        M.need('forum').then(function () {
          if (!D.alive) return;
          p.innerHTML = '';
          if (!(M.forum && M.forum.mount)) throw new Error('forum');
          forumH = M.forum.mount(p, m, ctx);
          fitHeight();
        }).catch(function () { p.innerHTML = M.empty('edit', 'Forum yüklenemedi', 'Bağlantını kontrol edip tekrar dene.'); fitHeight(); });
        return;
      }
      var html;
      try { html = BUILD[name](); } catch (e) { console.error(e); html = M.failHtml(); }
      if (!setHtml(p, html)) return;
      if (!firstPaint) M.$$('.dt-in', p).forEach(function (x) { x.classList.remove('dt-in'); });
      fitText(p);
    }
    function setHtml(x, html) { if (x._html === html) return false; x._html = html; x.innerHTML = html; return true; }
    function paint() {
      if (!D.alive) return;
      // kartlar yerinde kalır (canlı efekt katmanı silinmesin), yalnızca içleri yenilenir
      setHtml(headCard.firstChild, headerHtml());
      setHtml(cmpCard.firstChild, compactHtml());
      ensureTabs();
      // görünen sayfa ve komşuları (kaydırırken boş görünmesin)
      tabNames.forEach(function (n, i) { if (Math.abs(i - cur) <= 1 || n === 'Forum' && forumMounted) fill(n); else if (n !== 'Forum') setHtml(pageEls[n], ''); });
      firstPaint = false;
      fitHeight(); onScroll();
    }
    var queued = false;
    function repaint() { if (queued) return; queued = true; requestAnimationFrame(function () { queued = false; if (ctx.alive()) paint(); }); }

    // ---- başlığın küçülmesi (HeaderCollapse): tam başlık kayarken küçük skor şeridi belirir
    function onScroll() {
      var ch = cmpEl.offsetHeight;
      if (ch && ch !== D.cmpH) { D.cmpH = ch; root.style.setProperty('--cmph', ch + 'px'); }
      var cp = collapsePoint(), f = cp > 0 ? Math.max(0, Math.min(1, el.scrollTop / cp)) : 0;
      headEl.style.opacity = String(1 - f);
      cmpEl.style.opacity = String(f);
      cmpEl.style.pointerEvents = f >= 0.99 ? 'auto' : 'none';
      stick.classList.toggle('stuck', f >= 0.99);
      // canlı efekt (live.js data-fxk) o an görünen skor kartında oynar
      var big = f < 0.5;
      if (big !== headCard.hasAttribute('data-fxk')) {
        if (big) { headCard.setAttribute('data-fxk', m.key); cmpCard.removeAttribute('data-fxk'); }
        else { cmpCard.setAttribute('data-fxk', m.key); headCard.removeAttribute('data-fxk'); }
      }
      root.style.setProperty('--dt-stick', stick.offsetHeight + 'px');
    }
    el.addEventListener('scroll', onScroll, { passive: true });

    // ---- yana kaydırma: sekmeler (HorizontalPager) ve kadroda takım (SwipeTeams)
    (function swipe() {
      var sx, sy, mode = null, dx = 0, w = 1, t0 = 0, sw = null, dragged = false;
      pager.addEventListener('touchstart', function (e) {
        if (e.touches.length !== 1) return;
        var t = e.touches[0];
        sx = t.clientX; sy = t.clientY; mode = null; dx = 0; w = pager.clientWidth || 1; t0 = Date.now(); dragged = false;
        // kenardan geri kaydırma kabuğun
        if (sx <= 24 && M.stack.length > 1) mode = 'none';
        sw = e.target.closest('.dt-swipe');
      }, { passive: true });
      pager.addEventListener('touchmove', function (e) {
        if (mode === 'none') return;
        var t = e.touches[0], x = t.clientX - sx, y = t.clientY - sy;
        if (mode === null) {
          if (Math.abs(x) < 10 && Math.abs(y) < 10) return;
          if (Math.abs(y) >= Math.abs(x)) { mode = 'none'; return; }
          // kadroda gidilecek takım varsa takım değişir, yoksa sekme
          var side = sw ? +sw.getAttribute('data-side') : -1, target = side + (x < 0 ? 1 : -1);
          mode = sw && target >= 0 && target <= 1 ? 'team' : 'page';
          dragged = true;
        }
        e.preventDefault();
        dx = x;
        if (mode === 'team') {
          var dir = (+sw.getAttribute('data-side')) === 0 ? 1 : -1;
          var v = dir === 1 ? Math.min(0, dx) : Math.max(0, dx);
          sw.style.transition = 'none'; sw.style.transform = 'translateX(' + v + 'px)'; sw.style.opacity = String(1 - Math.min(1, Math.abs(v) / w) * 0.6);
        } else {
          var p = cur - dx / w;
          if (p < 0) p = p / 3; if (p > tabNames.length - 1) p = tabNames.length - 1 + (p - tabNames.length + 1) / 3;
          var ni = dx < 0 ? cur + 1 : cur - 1;
          if (ni >= 0 && ni < tabNames.length && !pageEls[tabNames[ni]].firstChild) fill(tabNames[ni]);
          pagesEl.style.transition = 'none'; pagesEl.style.transform = 'translateX(' + (-p * w) + 'px)';
          indicator(p);
        }
      }, { passive: false });
      pager.addEventListener('touchend', function () {
        if (mode === 'team') {
          var side = +sw.getAttribute('data-side'), dir = side === 0 ? 1 : -1;
          if (Math.abs(dx) > w * 0.18 && (dx < 0) === (dir === 1)) {
            S.lineupTeam = side + dir;
            fill('Kadrolar');
            var nsw = pageEls.Kadrolar.querySelector('.dt-swipe');
            if (nsw) { nsw.style.transition = 'none'; nsw.style.transform = 'translateX(' + (w * 0.35 * dir) + 'px)'; nsw.style.opacity = '0.8'; void nsw.offsetWidth; nsw.style.transition = 'transform .38s cubic-bezier(.2,.9,.3,1), opacity .38s'; nsw.style.transform = ''; nsw.style.opacity = ''; }
            fitHeight();
          } else { sw.style.transition = 'transform .3s cubic-bezier(.2,.9,.3,1), opacity .3s'; sw.style.transform = ''; sw.style.opacity = ''; }
        } else if (mode === 'page') {
          var v = dx / Math.max(1, Date.now() - t0);
          var to = cur;
          if (dx < -w * 0.5 || (v < -0.35 && dx < -20)) to = cur + 1;
          else if (dx > w * 0.5 || (v > 0.35 && dx > 20)) to = cur - 1;
          to = Math.max(0, Math.min(tabNames.length - 1, to));
          tabsEl.querySelector('.ind').style.transition = '';
          if (to !== cur) go(to, true); else { place(true); tabsEl.select(cur, true); }
        }
        mode = null;
        if (dragged) setTimeout(function () { dragged = false; }, 350);
      });
      // sürükleme sonunda tıklama sayılmasın
      pager.addEventListener('click', function (e) { if (dragged) { e.preventDefault(); e.stopPropagation(); dragged = false; } }, true);
    })();
    function indicator(p) {
      var bs = M.$$('.tab', tabsEl), ind = tabsEl.querySelector('.ind');
      var i0 = Math.max(0, Math.min(bs.length - 1, Math.floor(p))), i1 = Math.max(0, Math.min(bs.length - 1, i0 + 1)), f = Math.max(0, Math.min(1, p - i0));
      var a = bs[i0], b = bs[i1];
      ind.style.transition = 'none';
      ind.style.left = (a.offsetLeft + 4 + (b.offsetLeft - a.offsetLeft) * f) + 'px';
      ind.style.width = (a.offsetWidth - 8 + (b.offsetWidth - a.offsetWidth) * f) + 'px';
    }

    // ---- tıklamalar: kadroda takım seçici, maç istatistiği olan oyuncu (maç kartı)
    M.on(root, 'click', '[data-team]', function (e, b) {
      var i = +b.getAttribute('data-team'); if (i === (S.lineupTeam || 0)) return;
      S.lineupTeam = i; fill('Kadrolar'); fitHeight();
    });
    M.on(root, 'click', '.dt-swipe [data-pid]', function (e, a) {
      var id = a.getAttribute('data-pid'), sh = D.shown;
      if (!id || !sh || !sh.pstats[id]) return;
      e.preventDefault();
      var homeP = sh.lu.home.players.filter(function (p) { return p.id === id; })[0], p = homeP || sh.lu.away.players.filter(function (p) { return p.id === id; })[0];
      if (!p) return;
      openSheet(p, sh.pstats[id], sh.ratings[id], homeP ? m.homeRaw : m.awayRaw, homeP ? m.homeLogo : m.awayLogo, current ? sc : null);
    });
    if (window.ResizeObserver) { var ro = new ResizeObserver(function () { fitHeight(); }); ro.observe(pagesEl); D.ro = ro; }

    // ---- veri
    function loadSummary() {
      var L = D.L, id = L && L.id;
      var p = id && M.sb() ? Promise.resolve(M.sb().from('live_fx_v').select('home_id,away_id,events,home_stats,away_stats,lineups,ratings,pstats').eq('id', id))
        .then(function (r) { return r && r.data && r.data[0] ? parseSummary(r.data[0]) : null; }).catch(function () { return null; }) : Promise.resolve(null);
      return p.then(function (sm) {
        if (!(m.played || (L && L.state === 'post'))) return sm;
        return loadFile().then(function (f) {
          if (!f) return sm;
          if (!sm || !sm.lineups.announced) { var c = Object.assign({}, f); if (sm && sm.stats.length) c.stats = sm.stats; return c; }
          sm.stats = sm.stats.length ? sm.stats : f.stats;
          if (!Object.keys(sm.pstats).length) sm.pstats = f.pstats;
          if (!Object.keys(sm.ratings).length) sm.ratings = f.ratings;
          if (!Object.keys(sm.assists).length) sm.assists = f.assists;
          sm.venue = f.venue; sm.city = f.city; sm.referee = f.referee;
          return sm;
        });
      }).then(function (sm) {
        if (!D.alive) return;
        if (sm || !D.summary) D.summary = sm || D.summary;
        D.summaryLoaded = true;
        loadSquad();
        repaint();
      });
    }
    var fileP = null;
    function loadFile() {
      if (fileP) return fileP;
      if (!current || !m.ha || !m.aa) return (fileP = Promise.resolve(null));
      var d0 = m.date, ds = [d0, M.date.shift(d0, -1), M.date.shift(d0, 1)], i = 0;
      function next() {
        if (i >= ds.length) return Promise.resolve(null);
        return M.json('data/match/' + sc + '/' + ds[i++] + '_' + m.ha + '_' + m.aa + '.json').then(parseFile, next);
      }
      return (fileP = next().catch(function () { return null; }));
    }
    function lineupSoon() {
      if (m.played || !m.kickoff) return false;
      var k = Date.parse(m.kickoff), now = Date.now();
      return now > k - 80 * 60e3 && now < k + 5 * 60e3;
    }
    function poll() {
      if (gone()) return;
      loadSummary().then(function () {
        if (!D.alive || m.played || (D.L && D.L.state === 'post')) return;
        timers.push(setTimeout(poll, D.L && D.L.state === 'in' ? 30e3 : lineupSoon() ? 120e3 : 300e3));
      });
    }
    var squadKey = null;
    function loadSquad() {
      var sm = D.summary, x = D.extra;
      var has = (sm && sm.lineups && sm.lineups.announced) || (x && x.expected);
      if (!has || !current || !m.ha || !m.aa) return;
      var key = (ended() ? 'e' : 'o');
      if (squadKey === key) return;
      squadKey = key;
      squadRatings(sc, [m.ha, m.aa], m.date, ended()).then(function (r) { if (D.alive && r) { D.squad = r; repaint(); } });
    }
    function loadPast() {
      if (!m.played) return;
      // olaylar: canlı veri satırı (son günler), yoksa maç dosyası, o da yoksa sezonun olay dosyası
      var L = D.L;
      if (L && (L.events.length || L.subs.length)) { D.past = L; D.pastLoading = false; return; }
      if (D.pastReq) return;
      D.pastReq = true;
      loadFile().then(function (f) {
        if (f && f.info && (f.info.events.length || f.info.subs.length)) return f.info;
        return archiveEvents(m.comp, m.date, m.homeRaw, m.awayRaw, m.hg, m.ag);
      }).then(function (inf) { if (!D.alive) return; D.past = inf || null; D.pastLoading = false; repaint(); });
    }

    // ilk çizim, sonra veriler
    paint();
    M.bulletin.record().then(function (r) { D.record = r; repaint(); }).catch(function () {});
    if (current) findExtra(m).then(function (x) { if (!D.alive) return; D.extra = x; loadSquad(); repaint(); });
    if (m.played) fileCoaches(m.comp, m.date, m.homeRaw, m.awayRaw).then(function (c) { if (D.alive && c) { D.fileCoaches = c; repaint(); } });
    if (comp.kind !== 'league') findCsv(m.comp, m.date, m.homeRaw, m.awayRaw).then(function (r) { if (D.alive && r) { D.csv = r; D.cup = cupOf(r); repaint(); } });
    else if (m.played) findCsv(m.comp, m.date, m.homeRaw, m.awayRaw).then(function (r) { if (D.alive && r) { D.csv = r; repaint(); } });
    if (current && (m.played)) playerNames(sc).then(function (n) { if (D.alive) { D.names = n; repaint(); } });
    if (comp.kind !== 'cup') M.bulletin.tables().then(function (t) { D.tables = t; repaint(); }).catch(function () { D.tables = { comps: {} }; repaint(); });
    M.bulletin.day(day).then(function (b) { D.others = ((b && b.matches) || []).filter(function (x) { return x.comp === m.comp; }); }).catch(function () {});
    var offLive = null;
    function liveUpdate() {
      if (gone() || !M.live || !M.live.find) return;
      var row = null; try { row = M.live.find(m); } catch (e) {}
      var prevRow = D.L && D.L.row;
      D.L = liveOf(row);
      if (m.played) loadPast();
      if (row !== prevRow) repaint();
    }
    M.need('live').then(function () {
      if (!D.alive || !M.live) return;
      try { M.live.start(); } catch (e) {}
      liveUpdate();
      if (M.live.on) offLive = M.live.on(liveUpdate);
    }).catch(function () {}).then(function () {
      if (!D.alive) return;
      loadPast();
      poll();
    });
    // pencere boyutu değişince saha yeniden ölçülür
    var onResize = function () { if (tabNames[cur] === 'Kadrolar') fill('Kadrolar'); fitHeight(); onScroll(); };
    window.addEventListener('resize', onResize);
    // sayfa kaydı yeniden kurulursa (aynı adres) leave çağrılmaz: eski kurulum kendini kapatır
    function gone() { if (D.alive && !ctx.alive()) ctx.cleanup(); return !D.alive; }
    ctx.cleanup = function () {
      if (!D.alive) return;
      D.alive = false;
      timers.forEach(clearTimeout);
      if (offLive) try { offLive(); } catch (e) {}
      if (forumH && forumH.destroy) try { forumH.destroy(); } catch (e) {}
      if (D.ro) D.ro.disconnect();
      window.removeEventListener('resize', onResize);
    };
  }

  /** Uzun metni tek satıra sığdırır (AutoSizeText): yazı en çok 8px'e kadar küçülür */
  function fitText(root) {
    requestAnimationFrame(function () {
      M.$$('.fit', root).forEach(function (x) {
        var fs = parseFloat(getComputedStyle(x).fontSize), guard = 0;
        while (x.scrollWidth > x.clientWidth + 0.5 && fs > 8 && guard++ < 20) { fs -= 0.5; x.style.fontSize = fs + 'px'; x.style.lineHeight = (fs * 1.25) + 'px'; }
      });
    });
  }

  // ------------------------------------------------------------------------------------------------ sayfa: maç bilgisi (MatchInfoScreen.kt)
  function infoPage(ctx, code, ymd, home, away) {
    var el = ctx.el;
    ctx.setTitle('Maç bilgisi');
    ctx.setActions([]);
    el.innerHTML = '<div class="list dt-info">' + M.skeleton(3) + '</div>';
    var list = el.firstChild, alive = true;
    ctx.cleanup = function () { alive = false; };
    return findCsv(code, ymd, home, away).then(function (r) {
      if (!alive) return;
      var m = r ? matchOfCsv(code, r) : { key: code + '|' + ymd + '|' + home + '|' + away, comp: code, homeRaw: home, awayRaw: away, home: M.team(home), away: M.team(away), date: ymd, played: false, hg: null, ag: null, stage: '' };
      var sc = seasonOf(m.date), current = sc === CUR, archived = !engineSeason(sc);
      var st = { coaches: null, info: null, loading: true, summary: null, summaryLoaded: false, names: null, h2h: null };
      function draw() {
        if (!alive) return;
        var c = M.comp(code);
        var sub = [m.stage ? stageLabel(m.stage) : null, seasonLabel(sc) + ' sezonu', dayMonth(m.date)].filter(Boolean).join('  ·  ');
        function team(raw, coach) {
          return '<div class="tm"><a class="th" href="' + teamLink(raw) + '">' + crest(raw, 44) + '<span class="nmw"><span class="nm">' + esc(M.team(raw)) + '</span></span></a>' + coachLine(coach, raw) + '</div>';
        }
        var head = '<div class="sc dt-hd dt-ihd"><div class="in"><div class="top">' + M.leagueTag(code) + '<span class="t-lm c-var">' + esc(sub) + '</span></div>' +
          '<div class="mrow ctr">' + team(m.homeRaw, st.coaches && st.coaches[0]) + '<div class="mid"><div class="sc2">' + (m.played ? m.hg + ' - ' + m.ag : '-') + '</div>' + (m.played ? '<div class="sub">MS</div>' : '') + '</div>' +
          team(m.awayRaw, st.coaches && st.coaches[1]) + '</div><div class="cn">' + (archived ? 'Arşiv maçı: tahmin yapılmaz.' : '2026 öncesi maç: tahmin yapılmaz, yalnızca modele veri olarak kullanılır.') + '</div></div></div>';
        var I = st.info, sm = st.summary, hl = null;
        if (m.played && m.hg != null) {
          try {
            var cup = cupOf(m.csv);
            hl = H.build({ home: m.homeRaw, away: m.awayRaw, hg: m.hg, ag: m.ag, events: I ? I.events : [], stats: sm && sm.stats.length ? sm.stats : csvStats(m.csv), ratings: sm ? sm.ratings : {},
              lineups: sm && sm.lineups, cup: cup, extraTime: cup && (cup.et || cup.reg), neutral: cup && cup.neutral, points: c.kind === 'league' || (cup && cup.stage === 'league-phase'), names: {}, seed: jhash(m.key) });
          } catch (e) { console.error(e); }
        }
        var out = head + eventsCard(m.homeRaw, m.awayRaw, m, I, null, st.loading, sm ? sm.assists : {}, null) + headlineCard(hl) + (sm ? motmCard(m, sm.lineups, sm.ratings, sm.pstats, null) : '');
        var rows = sm && sm.stats.length ? sm.stats : csvStats(m.csv);
        out += statsCard(m.homeRaw, m.awayRaw, rows, !!(sm && sm.stats.length), !st.summaryLoaded);
        if (st.h2h && (!archived || st.h2h.length)) {
          out += sectionCard('O tarihe kadarki karşılaşmalar', st.h2h.length ? st.h2h.map(function (x) {
            return '<div class="dt-rl"><span class="d">' + dayMonth(x.d) + '</span><span class="f1 tn r">' + esc(M.team(x.h)) + '</span><b> ' + x.hg + ' - ' + x.ag + ' </b><span class="f1 tn">' + esc(M.team(x.a)) + '</span><span class="c">' + esc(compShort(x.c)) + '</span></div>';
          }).join('') : '<div class="t-bm">Kayıtlı maç yok.</div>', 'dt-in');
        }
        list.innerHTML = out;
      }
      draw();
      if (m.played) fileCoaches(code, m.date, m.homeRaw, m.awayRaw).then(function (cc) { st.coaches = cc; draw(); });
      // olaylar ve özet: süren sezonda maç dosyası, yoksa sezonun olay dosyası
      var fp = current && m.ha && m.aa ? M.json('data/match/' + sc + '/' + m.date + '_' + m.ha + '_' + m.aa + '.json').then(parseFile, function () { return null; }) : Promise.resolve(null);
      fp.then(function (f) {
        st.summary = f; st.summaryLoaded = true;
        if (f && f.info && (f.info.events.length || f.info.subs.length)) return f.info;
        return m.played ? archiveEvents(code, m.date, m.homeRaw, m.awayRaw, m.hg, m.ag) : null;
      }).then(function (inf) { st.info = inf; st.loading = false; draw(); });
      // o tarihe kadarki karşılaşmalar (motorun okuduğu sezonlar)
      if (!archived) headToHead(m).then(function (l) { st.h2h = l; draw(); }); else st.h2h = [];
    });
  }
  function stageLabel(s) {
    var L = { 'league-phase': 'Lig Aşaması', 'preliminary-round': 'Ön Tur', 'qualifying-round': 'Eleme Turu', 'first-round': '1. Tur', 'second-round': '2. Tur', 'third-round': '3. Tur', 'fourth-round': '4. Tur',
      'fifth-round': '5. Tur', 'sixth-round': '6. Tur', 'seventh-round': '7. Tur', 'eighth-round': '8. Tur', 'round-of-64': 'Son 64', 'round-of-32': 'Son 32', 'knockout-round-playoffs': 'Play-off Turu',
      'round-of-16': 'Son 16', quarterfinals: 'Çeyrek Final', semifinals: 'Yarı Final', final: 'Final', '': 'Diğer' };
    if (s in L) return L[s];
    if (s.indexOf('group-') === 0) return M.upper(s.slice(6)) + ' Grubu';
    var t = s.replace(/-/g, ' '); return t.charAt(0).toUpperCase() + t.slice(1);
  }
  /** Stats.headToHead: iki takımın o tarihten önceki son 8 maçı (motorun sezonlarındaki lig, kupa ve Avrupa dosyalarından) */
  function headToHead(m) {
    var c = +CUR.slice(0, 2), seasons = [0, 1, 2, 3].map(function (i) { return pad2(c - i) + pad2(c - i + 1); });
    var codes = M.comps.map(function (x) { return x.code; });
    var jobs = [];
    seasons.forEach(function (sc) { codes.forEach(function (code) { jobs.push(csvRows(code, sc).then(function (rows) { return rows.map(function (r) { return { c: code, r: r }; }); })); }); });
    return Promise.all(jobs).then(function (all) {
      var out = [];
      all.forEach(function (l) {
        l.forEach(function (x) {
          var r = x.r, d = ymdOfDmy(r.Date), hg = num(r.FTHG), ag = num(r.FTAG);
          if (!d || d >= m.date || hg == null || ag == null) return;
          var a = sameTeam(r.HomeTeam, m.homeRaw) && sameTeam(r.AwayTeam, m.awayRaw), b = sameTeam(r.HomeTeam, m.awayRaw) && sameTeam(r.AwayTeam, m.homeRaw);
          if (a || b) out.push({ d: d, h: r.HomeTeam, a: r.AwayTeam, hg: hg, ag: ag, c: x.c });
        });
      });
      return out.sort(function (x, y) { return x.d < y.d ? 1 : -1; }).slice(0, 8);
    });
  }

  // ------------------------------------------------------------------------------------------------ yönlendirme
  function cleanup(ctx) { if (ctx.cleanup) try { ctx.cleanup(); } catch (e) {} }
  function openKey(ctx, day, key) {
    var parts = String(key || '').split('|');
    return findMatch(day, key).then(function (f) {
      if (!ctx.alive()) return;
      if (f && f.m.predictable !== false) { ctx.setTitle('Maç analizi'); return detailPage(ctx, f.m, f.day); }
      if (parts.length >= 4) return infoPage(ctx, parts[0], parts[1], parts[2], parts.slice(3).join('|'));
      ctx.el.innerHTML = '<div class="list">' + M.empty('warn', 'Maç bulunamadı', 'Bu maç artık bültende yok.') + '</div>';
    });
  }
  M.page('mac', {
    title: function () { return 'Maç analizi'; },
    render: function (ctx) {
      var a = ctx.p.args.slice(), day = /^\d{4}-\d{2}-\d{2}$/.test(a[0] || '') ? a.shift() : null;
      // isteğe bağlı son parça: forumda gösterilecek yorum (#/mac/<gün>/<anahtar>/<yorum kimliği>)
      if (a.length > 1 && /^\d+$/.test(a[a.length - 1]) && a.slice(0, -1).join('/').split('|').length >= 4) { ctx.focus = +a.pop(); ctx.state.tab = 'Forum'; }
      var key = a.join('/');
      ctx.el.innerHTML = '<div class="list">' + M.skeleton(3) + M.skeleton(4) + '</div>';
      return openKey(ctx, day || ((/\|(\d{4}-\d{2}-\d{2})\|/.exec(key) || [])[1]), key);
    },
    leave: cleanup,
  });
  M.page('mac-bilgi', {
    title: function () { return 'Maç bilgisi'; },
    render: function (ctx) {
      var a = ctx.p.args, key = /^\d{4}-\d{2}-\d{2}$/.test(a[0] || '') ? a.slice(1).join('/') : a.join('/');
      var parts = key.split('|');
      if (parts.length < 4) { ctx.el.innerHTML = '<div class="list">' + M.empty('warn', 'Maç bulunamadı', 'Bağlantı geçersiz.') + '</div>'; return; }
      return infoPage(ctx, parts[0], parts[1], parts[2], parts.slice(3).join('|'));
    },
    leave: cleanup,
  });
})();
