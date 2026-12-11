// Santra Live mobil site: takım sayfası (ui/TeamPage.kt) ve takım / oyuncu / teknik direktör ekranlarının ortak veri
// katmanı (window.MT). Uygulamadaki core/DataAssembler + Parser + Names + data/ArchiveService ile aynı dosyalardan, aynı
// kurallarla maç listesi kurulur (sitede motor yok; reyting gibi motor değerleri bülten dosyalarından okunur).
(function () {
  'use strict';
  var M = window.M;

  // ================================================================ veri katmanı (window.MT)
  var MT = window.MT = {};

  // core/Names.kt EURO_ALIAS (kupa / kaynaktaki tam ad -> lig verisindeki ad)
  var ALIAS = {"AC Milan":"Milan","AFC Bournemouth":"Bournemouth","AS Monaco":"Monaco","AS Roma":"Roma","Athletic Club":"Ath Bilbao","Atlético Madrid":"Ath Madrid","Bayer Leverkusen":"Leverkusen","Borussia Dortmund":"Dortmund","Borussia Mönchengladbach":"M'gladbach","Brighton & Hove Albion":"Brighton","Celta Vigo":"Celta","Eintracht Frankfurt":"Ein Frankfurt","Internazionale":"Inter","Manchester City":"Man City","Manchester United":"Man United","Newcastle United":"Newcastle","Nottingham Forest":"Nott'm Forest","Paris Saint-Germain":"Paris SG","Rayo Vallecano":"Vallecano","Real Betis":"Betis","Real Sociedad":"Sociedad","SC Freiburg":"Freiburg","Stade Rennais":"Rennes","TSG Hoffenheim":"Hoffenheim","Tottenham Hotspur":"Tottenham","VfB Stuttgart":"Stuttgart","VfL Wolfsburg":"Wolfsburg","West Ham United":"West Ham","Wolverhampton Wanderers":"Wolves","Olympique Lyonnais":"Lyon","Olympique de Marseille":"Marseille","OGC Nice":"Nice","Lille OSC":"Lille","RC Lens":"Lens","Stade Brestois":"Brest","Istanbul Basaksehir":"Buyuksehyr","Başakşehir":"Buyuksehyr","Göztepe":"Goztep","1. FC Union Berlin":"Union Berlin","1. FSV Mainz 05":"Mainz","Mallorca":"Mallorca","Espanyol":"Espanol","1. FC Heidenheim 1846":"Heidenheim","Amed SFK":"Amedspor","Caykur Rizespor":"Rizespor","Çaykur Rizespor":"Rizespor","Erzurum BB":"Erzurumspor","Gaziantep FK":"Gaziantep","Goztepe":"Goztep","Çorum FK":"Corum","Corum FK":"Corum","Fatih Karagumruk":"Karagumruk","Adana Demirspor":"Ad. Demirspor","Bodrum FK":"Bodrumspor","Coventry City":"Coventry","Luton Town":"Luton","Deportivo":"La Coruna","Deportivo La Coruña":"La Coruna","Real Valladolid":"Valladolid","FC Augsburg":"Augsburg","FC Cologne":"FC Koln","Hamburg SV":"Hamburg","SC Paderborn 07":"Paderborn","SV Elversberg":"Elversberg","VfL Bochum":"Bochum","SV Darmstadt 98":"Darmstadt","FC St. Pauli":"St Pauli","St. Pauli":"St Pauli","AJ Auxerre":"Auxerre","Le Havre AC":"Le Havre","AS Saint-Étienne":"St Etienne","Saint-Étienne":"St Etienne","Clermont Foot":"Clermont","FC Heidenheim":"Heidenheim","1. FC Köln":"FC Koln","Hull City":"Hull","Leeds United":"Leeds","Ipswich Town":"Ipswich","Leicester City":"Leicester","Hellas Verona":"Verona","Hamburger SV":"Hamburg","Racing Santander":"Santander","Real Oviedo":"Oviedo"};
  // core/Names.kt DISPLAY_SHORT (kütüphanede kısa adı olmayan uzun adlar)
  var DISPLAY_SHORT = { 'Brighton & Hove Albion': 'Brighton', 'Wolverhampton Wanderers': 'Wolves', 'Paris Saint-Germain': 'PSG', 'Borussia Mönchengladbach': "M'gladbach", 'Borussia Dortmund': 'Dortmund' };
  // core/Models.kt Competition.short
  var SHORT = { T1: 'TR', E0: 'ENG', SP1: 'ESP', D1: 'GER', I1: 'ITA', F1: 'FRA', T2: 'TR2', E1: 'EN2', SP2: 'ES2', D2: 'GE2', I2: 'IT2', F2: 'FR2',
    UCL: 'ŞL', UEL: 'AL', UECL: 'KL', TKF: 'TK', FAC: 'FAC', EFL: 'EFL', CDR: 'CDR', DFB: 'DFB', CIT: 'CIT', CDF: 'CDF',
    WC: 'DK', EC: 'AŞ', UNL: 'UL', WCQ: 'DKE', ECQ: 'AŞE', FRI: 'HZ' };
  MT.compShort = function (code) { return SHORT[code] || code; };

  function norm(s) { s = String(s || ''); if (!/^[\x00-\x7f]*$/.test(s)) s = s.normalize('NFD').replace(/[̀-ͯ]/g, ''); return s.toLowerCase().trim(); }
  MT.norm = norm;
  var ALIAS_N = {};
  Object.keys(ALIAS).forEach(function (k) { ALIAS_N[norm(k)] = ALIAS[k]; });

  // ---------------------------------------------------------------- sezonlar (core/Models.kt Seasons)
  function pad(n) { return (n < 10 ? '0' : '') + n; }
  MT.code = function (y) { return pad(y % 100) + pad((y + 1) % 100); };
  MT.startYear = function (ymd) { var y = +ymd.slice(0, 4), m = +ymd.slice(5, 7); return m >= 7 ? y : y - 1; };
  MT.today = function () { return M.date.today(); };
  MT.cur = MT.code(MT.startYear(MT.today()));
  MT.prev = MT.code(MT.startYear(MT.today()) - 1);
  /** motorun okuduğu sezonlar (bu sezon + 3 yıllık arşiv; DataAssembler.plan) */
  MT.engineSeasons = [0, 1, 2, 3].map(function (i) { return MT.code(MT.startYear(MT.today()) - i); });
  /** "2627" -> "2026/27" */
  MT.seasonLabel = function (c) { return '20' + c.slice(0, 2) + '/' + c.slice(2); };
  var seasonKey = function (c) { return parseInt(c.slice(0, 2), 10); };

  // ---------------------------------------------------------------- takım kütüphanesi (data/teams.csv)
  var lib = null;
  MT.lib = function () {
    if (lib) return lib;
    lib = M.text('data/teams.csv').then(function (t) {
      var L = { byName: {}, byId: {}, byApi: {}, byEspn: {}, known: {} };
      M.csv(t).forEach(function (r) {
        var n = r.Name; if (!n) return;
        var x = { name: n, espn: r.Espn || n, id: r.Id || null, short: r.Short || null, comps: (r.Comps || '').split('|').filter(Boolean),
          apiId: parseInt(r.ApiId, 10) || null, logo: /^https:\/\//.test(r.Logo || '') ? r.Logo : null };
        L.byName[n] = x;
        if (x.id && !(x.id in L.byId)) L.byId[x.id] = n;
        if (x.apiId && !(x.apiId in L.byApi)) L.byApi[x.apiId] = n;
        if (!(x.espn in L.byEspn)) L.byEspn[x.espn] = n;
        if (!(norm(n) in L.known)) L.known[norm(n)] = n;
      });
      return (MT.L = L);
    }).catch(function (e) { lib = null; throw e; });
    return lib;
  };
  MT.L = { byName: {}, byId: {}, byApi: {}, byEspn: {}, known: {} };
  /** Kupa / kaynaktaki adı lig verisindeki ada çevirir (Names.canonical) */
  MT.canonical = function (name) {
    if (ALIAS[name]) return ALIAS[name];
    var L = MT.L;
    if (L.byEspn[name]) return L.byEspn[name];
    var n = norm(name);
    return ALIAS_N[n] || L.known[n] || name;
  };
  /** Ekrandaki ad (Names.display) */
  MT.display = function (raw) { var x = MT.L.byName[raw]; return M.meta.names[raw] || (x && x.espn) || raw; };
  /** En kısa bilinen ad (Names.shortest) */
  MT.shortest = function (raw) {
    var d = MT.display(raw), x = MT.L.byName[raw], s = x && x.short;
    return (s && s.length < d.length ? s : null) || DISPLAY_SHORT[d] || autoShort(d);
  };
  /** Kısa adı bilinmeyen adlar için yedek (Names.kt autoShort): "Sheffield United" -> "Sheffield Utd", "Norwich City" -> "Norwich" */
  function autoShort(d) {
    var r = d.replace(/ United\b/, ' Utd').replace(/ (City|Town)$/, '');
    return r.trim() && r.length < d.length ? r : d;
  }
  MT.teamId = function (raw) { var x = MT.L.byName[raw]; return x ? x.id : null; };
  /** API takım kimliği (apiId, yoksa kimlik) */
  MT.apiId = function (raw) { var x = MT.L.byName[raw]; if (!x) return null; var v = x.apiId || parseInt(x.id, 10) || null; return v > 0 ? v : null; };
  MT.logo = function (raw) {
    if (M.logos[raw]) return M.logos[raw];
    var a = MT.apiId(raw);
    return a ? M.url('logos/t/' + a + '.png') : null;
  };
  /** TeamLogo: logo (yüklenemezse renkli baş harf arması) */
  MT.crest = function (raw, size) { return M.crest(raw, size, MT.logo(raw)); };

  /** Takım adı (TeamNameText): tam ad sığmazsa kısa ad; sığdırma MT.fit ile yerleşince yapılır */
  MT.name = function (raw, cls, suffix) {
    var full = MT.display(raw), short = MT.shortest(raw);
    return '<span class="tn ' + (cls || '') + '" data-f="' + M.esc(full) + '"' + (short !== full ? ' data-s="' + M.esc(short) + '"' : '') +
      (suffix ? ' data-x="' + M.esc(suffix) + '"' : '') + '>' + M.esc(full + (suffix || '')) + '</span>';
  };
  MT.fit = function (root) {
    M.$$('.tn[data-s]', root).forEach(function (el) {
      var x = el.getAttribute('data-x') || '';
      el.textContent = el.getAttribute('data-f') + x;
      if (el.scrollWidth > el.clientWidth + 1) el.textContent = el.getAttribute('data-s') + x;
    });
  };

  // ---------------------------------------------------------------- saat (Londra saati -> Türkiye)
  var LON = new Intl.DateTimeFormat('en-GB', { timeZone: 'Europe/London', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });
  function londonMs(ymd, hm) {
    var y = +ymd.slice(0, 4), mo = +ymd.slice(5, 7), d = +ymd.slice(8, 10), h = 12, mi = 0;
    var t = /^(\d{1,2}):(\d{2})/.exec(hm || '');
    if (t) { h = +t[1]; mi = +t[2]; }
    var guess = Date.UTC(y, mo - 1, d, h, mi), o = {};
    LON.formatToParts(new Date(guess)).forEach(function (p) { o[p.type] = p.value; });
    var wall = Date.UTC(+o.year, +o.month - 1, +o.day, +o.hour % 24, +o.minute);
    return guess - (wall - guess);
  }
  function dmy(s) {
    var p = String(s || '').trim().split('/'); if (p.length !== 3) return null;
    var y = +p[2]; if (y < 100) y += 2000;
    if (!(+p[0]) || !(+p[1]) || !y) return null;
    return y + '-' + pad(+p[1]) + '-' + pad(+p[0]);
  }
  function int(v) { if (v == null || v === '') return null; var n = Number(v); return isFinite(n) ? Math.trunc(n) : null; }
  /** İlk yarı skoru (Parser.kt half): iki sütun da doluysa [ev, dep] */
  function half(r) { var h = int(r.HTHG), a = int(r.HTAG); return h != null && a != null ? [h, a] : null; }
  /** Maç istatistiği (Parser.kt stats): şut, isabetli şut, korner, sarı kart; hiçbiri yoksa null */
  function stats(r) {
    var s = { hs: int(r.HS), as: int(r.AS), hst: int(r.HST), ast: int(r.AST), hc: int(r.HC), ac: int(r.AC), hy: int(r.HY), ay: int(r.AY) };
    return s.hs == null && s.hc == null && s.hy == null ? null : s;
  }

  /** Maç (core/Models.kt Match) */
  function match(o) {
    o.played = o.hg != null && o.ag != null;
    o.ko = londonMs(o.date, o.time);
    o.key = o.comp + '|' + o.date + '|' + o.home + '|' + o.away;
    return o;
  }
  MT.involves = function (m, t) { return m.home === t || m.away === t; };
  /** Maçın Türkiye günü (bülten dosyası) */
  MT.day = function (m) { return M.date.ymd(m.ko); };

  // ---------------------------------------------------------------- dosya okuma (core/Parser.kt)
  var parsed = {};
  function leagueFile(path, season) {
    if (parsed[path]) return parsed[path];
    return (parsed[path] = M.text(path).then(function (t) {
      return M.csv(t).map(function (r) {
        var c = M.comp(r.Div); if (!c.domestic || !r.Div || !(r.Div in SHORT)) return null;
        var date = dmy(r.Date); if (!date || !r.HomeTeam || !r.AwayTeam) return null;
        var hg = int(r.FTHG), ag = int(r.FTAG), ok = hg != null && ag != null;
        return match({ comp: r.Div, season: season, date: date, time: r.Time || '', home: r.HomeTeam, away: r.AwayTeam,
          hg: ok ? hg : null, ag: ok ? ag : null, st: stats(r), ht: ok ? half(r) : null });
      }).filter(Boolean);
    }).catch(function (e) { delete parsed[path]; if (/^404/.test(e.message)) return []; throw e; }));
  }
  function cupFile(path, season) {
    if (parsed[path]) return parsed[path];
    return (parsed[path] = M.text(path).then(function (t) {
      return M.csv(t).map(function (r) {
        var c = M.comp(r.Div); if (c.domestic || !(r.Div in SHORT)) return null;
        var date = dmy(r.Date); if (!date || !r.HomeTeam || !r.AwayTeam) return null;
        var done = (r.Status || '').trim() === 'post', hg = int(r.FTHG), ag = int(r.FTAG), played = done && hg != null && ag != null;
        var stage = (r.Stage || '').trim();
        return match({ comp: r.Div, season: season, date: date, time: r.Time || '', home: MT.canonical(r.HomeTeam), away: MT.canonical(r.AwayTeam),
          hg: played ? hg : null, ag: played ? ag : null, stage: stage, st: played ? stats(r) : null, neutral: (r.Neutral || '').trim() === '1' || stage === 'final',
          ht: played ? half(r) : null, reg: played && int(r.RegHG) != null && int(r.RegAG) != null ? [int(r.RegHG), int(r.RegAG)] : null });
      }).filter(Boolean);
    }).catch(function (e) { delete parsed[path]; if (/^404/.test(e.message)) return []; throw e; }));
  }
  function scheduleFile(path, code, season) {
    return M.text(path).then(function (t) {
      return M.csv(t).map(function (r) {
        var st = r.Status || ''; if (st === 'post') return null;
        var date = dmy(r.Date); if (!date || !r.HomeTeam || !r.AwayTeam) return null;
        return match({ comp: code, season: season, date: date, time: r.Time || '', home: MT.canonical(r.HomeTeam), away: MT.canonical(r.AwayTeam),
          hg: null, ag: null, note: st === 'postponed' ? 'Ertelendi' : null, tbd: (r.TimeValid || '').trim() === '0' });
      }).filter(Boolean);
    }).catch(function () { return []; });
  }
  var corrP = null;
  function corrections() {
    return corrP || (corrP = M.text('data/corrections.csv').then(function (t) {
      var by = {};
      M.csv(t).forEach(function (r) { if (r.Div && r.Date) by[r.Div + '|' + r.Date + '|' + (r.HomeTeam || '') + '|' + (r.AwayTeam || '')] = r; });
      return by;
    }).catch(function () { return {}; }));
  }
  function applyCorr(list, by) {
    if (!Object.keys(by).length) return list;
    return list.map(function (m) {
      var d = m.date.slice(8, 10) + '/' + m.date.slice(5, 7) + '/' + m.date.slice(0, 4);
      var c = by[m.comp + '|' + d + '|' + m.home + '|' + m.away]; if (!c) return m;
      var x = Object.assign({}, m), hg = int(c.FTHG), ag = int(c.FTAG);
      if (hg != null && ag != null) { x.hg = hg; x.ag = ag; x.ht = null; }
      var nd = dmy(c.NewDate); if (nd) x.date = nd;
      if (c.NewTime) x.time = c.NewTime;
      x.note = (c.Note || '').trim() || null;
      return match(x);
    });
  }

  // ---------------------------------------------------------------- takımın sezon maçları
  /** Takımın oynadığı ülkeler (teams.csv yarışmaları); bilinmiyorsa null (bütün ligler okunur) */
  function countries(team) {
    var x = MT.L.byName[team], out = {};
    (x ? x.comps : []).forEach(function (c) { var k = M.comp(c); if (k.country) out[k.country] = 1; });
    return Object.keys(out).length ? out : null;
  }
  function domesticFor(cs) { return M.comps.filter(function (c) { return c.domestic && (!cs || cs[c.country]); }); }
  function cupsFor(cs) { return M.comps.filter(function (c) { return c.kind === 'cup' && (!cs || cs[c.country]); }); }
  var euroComps = function () { return M.comps.filter(function (c) { return c.euro; }); };
  /** milli takım mı (kütüphanede milli yarışması olan; kütüphanede yoksa bilinmez, milli dosyalar da okunur) */
  function nationalMaybe(team) {
    var x = MT.L.byName[team];
    return !x || !x.comps.length || x.comps.some(function (c) { return M.comp(c).national; });
  }
  var natComps = function () { return M.comps.filter(function (c) { return c.national; }); };

  var curSeasonP = {};
  /** Bu sezonun lig verisi + fikstür + sezon fikstürü (DataAssembler.build), bir ülke kümesi için */
  function currentDomestic(comps) {
    var key = comps.map(function (c) { return c.code; }).join(',');
    if (curSeasonP[key]) return curSeasonP[key];
    var cur = MT.cur;
    return (curSeasonP[key] = Promise.all([
      Promise.all(comps.map(function (c) { return leagueFile('data/' + cur + '/' + c.code + '.csv', cur); })),
      leagueFile('data/fixtures.csv', cur),
      Promise.all(comps.map(function (c) { return scheduleFile('data/schedule/' + cur + '/' + c.code + '.csv', c.code, cur); })),
      corrections(),
    ]).then(function (r) {
      var by = r[3], codes = {};
      comps.forEach(function (c) { codes[c.code] = 1; });
      var fxAll = applyCorr(r[1], by).filter(function (m) { return codes[m.comp]; });
      var out = [];
      comps.forEach(function (c, i) {
        var ms = applyCorr(r[0][i], by), keys = {};
        ms.forEach(function (m) { keys[m.home + '|' + m.away + '|' + m.date] = 1; });
        ms = ms.concat(fxAll.filter(function (m) { return m.played && m.comp === c.code && !keys[m.home + '|' + m.away + '|' + m.date]; }));
        var rows = r[2][i];
        var teams = {};
        ms.concat(fxAll.filter(function (m) { return m.comp === c.code; })).forEach(function (m) { teams[m.home] = teams[m.away] = 1; });
        if (Object.keys(teams).length >= 16) rows = rows.filter(function (m) { return teams[m.home] && teams[m.away]; });
        c._sched = rows;
        c._league = ms;
        out = out.concat(ms);
      });
      var sched = {};
      comps.forEach(function (c) { c._sched.forEach(function (s) { sched[s.comp + '|' + s.home + '|' + s.away] = s; }); });
      var fixtures = fxAll.filter(function (f) { return !f.played; }).map(function (f) {
        var s = sched[f.comp + '|' + f.home + '|' + f.away];
        if (s && s.date !== f.date && !f.note) return match(Object.assign({}, f, { date: s.date, time: s.time, tbd: s.tbd }));
        return f;
      });
      var have = {};
      out.concat(fixtures).forEach(function (m) { have[m.comp + '|' + m.home + '|' + m.away] = 1; });
      var scheduled = [];
      comps.forEach(function (c) { c._sched.forEach(function (s) { if (!have[s.comp + '|' + s.home + '|' + s.away]) scheduled.push(s); }); delete c._sched; delete c._league; });
      return out.concat(fixtures, scheduled);
    }).catch(function (e) { delete curSeasonP[key]; throw e; }));
  }
  function uniq(list) {
    var g = {}, order = [];
    list.forEach(function (m) {
      var k = m.comp + '|' + m.home + '|' + m.away + '|' + m.date;
      if (!g[k]) { g[k] = []; order.push(k); }
      g[k].push(m);
    });
    return order.map(function (k) { return g[k].filter(function (m) { return m.played; })[0] || g[k][0]; }).sort(function (a, b) { return a.ko - b.ko; });
  }
  /** Motor sezonu (son 4): Engine.teamSeasonMatches */
  function engineSeason(team, season, wide) {
    var cs = wide ? null : countries(team);
    var dom = domesticFor(cs), cups = cupsFor(cs), eu = euroComps().concat(nationalMaybe(team) ? natComps() : []);
    var parts = [
      season === MT.cur ? currentDomestic(dom) : Promise.all(dom.map(function (c) { return leagueFile('data/' + season + '/' + c.code + '.csv', season); })).then(function (l) { return [].concat.apply([], l); }),
      Promise.all(cups.concat(eu).map(function (c) { return cupFile('data/' + c.dir + season + '/' + c.code + '.csv', season); })).then(function (l) { return [].concat.apply([], l); }),
    ];
    return Promise.all(parts).then(function (r) {
      var all = r[0].concat(r[1]).filter(function (m) { return m.season === season && MT.involves(m, team); });
      // takımın ülkesi bilinmiyorsa ya da ülkesinin liglerinde yoksa (lig değiştirmiş olabilir) bütün ligler okunur
      if (!wide && cs && !all.some(function (m) { return M.comp(m.comp).domestic; }) && season !== MT.cur) return engineSeason(team, season, true);
      return uniq(all);
    });
  }

  // ---------------------------------------------------------------- arşiv (data/ArchiveService.kt)
  var archIdx = null;
  MT.archiveIndex = function () {
    return archIdx || (archIdx = M.text('data/archive/teams.csv').then(function (t) {
      var out = {};
      M.csv(t).forEach(function (r) {
        if (!r.Team) return;
        var team = MT.canonical(r.Team);
        (r.Seasons || '').split(';').forEach(function (part) {
          var s = part.split(':')[0]; if (!/^\d{4}$/.test(s)) return;
          var comps = (part.split(':')[1] || '').split('|').filter(function (c) { return c in SHORT; });
          var o = out[team] = out[team] || {};
          o[s] = (o[s] || []).concat(comps.filter(function (c) { return (o[s] || []).indexOf(c) < 0; }));
        });
      });
      return out;
    }).catch(function (e) { archIdx = null; throw e; }));
  };
  function archiveSeason(team, season) {
    return MT.archiveIndex().then(function (idx) {
      var comps = idx[team] && idx[team][season];
      if (!comps) return null;
      return Promise.all(comps.map(function (code) {
        var c = M.comp(code);
        if (c.domestic) return leagueFile('data/' + season + '/' + code + '.csv', season).then(function (l) {
          return l.map(function (m) { var h = MT.canonical(m.home), a = MT.canonical(m.away); return h === m.home && a === m.away ? m : match(Object.assign({}, m, { home: h, away: a })); });
        });
        return cupFile('data/' + c.dir + season + '/' + code + '.csv', season);
      })).then(function (l) {
        var seen = {};
        return [].concat.apply([], l).filter(function (m) { if (!MT.involves(m, team) || seen[m.key]) return false; seen[m.key] = 1; return true; })
          .sort(function (a, b) { return a.ko - b.ko; });
      });
    });
  }
  MT.isArchive = function (season) { return MT.engineSeasons.indexOf(season) < 0; };
  var smCache = {};
  /** Takımın bir sezondaki bütün maçları (tarih sırasıyla). Arşiv sezonu alınamazsa null. */
  MT.seasonMatches = function (team, season) {
    var k = team + '|' + season;
    if (smCache[k]) return smCache[k];
    var p = MT.lib().then(function () { return MT.isArchive(season) ? archiveSeason(team, season) : engineSeason(team, season); });
    smCache[k] = p;
    p.catch(function () { delete smCache[k]; });
    return p;
  };
  /** Takımın sezonları: motor sezonlarından maçı olanlar + arşiv sezonları (en yeniden eskiye) */
  MT.teamSeasons = function (team) {
    var k = 'seasons|' + team;
    if (smCache[k]) return smCache[k];
    return (smCache[k] = Promise.all([
      Promise.all(MT.engineSeasons.map(function (s) { return MT.seasonMatches(team, s).then(function (l) { return l && l.length ? s : null; }, function () { return null; }); })),
      MT.archiveIndex().then(function (i) { return Object.keys(i[team] || {}); }, function () { return []; }),
    ]).then(function (r) {
      var all = r[0].filter(Boolean).concat(r[1]), seen = {};
      return all.filter(function (s) { if (seen[s]) return false; seen[s] = 1; return true; }).sort(function (a, b) { return seasonKey(b) - seasonKey(a); });
    }));
  };

  // ---------------------------------------------------------------- teknik direktörler (data/coaches/<sezon>.json)
  /** Ad anahtarı: baş harf + soyad ("Thomas Frank" = "T. Frank"); CoachPage.kt Coaches.key */
  MT.coachKey = function (name) {
    var f = String(name || '').trim().toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/ı/g, 'i');
    var p = f.split(/[\s.]+/).filter(Boolean);
    if (!p.length) return '';
    if (p.length === 1) return p[0];
    return p[0].slice(0, 1) + ' ' + p[p.length - 1];
  };
  MT.coachFile = function (season) {
    return M.json('data/coaches/' + season + '.json', season === MT.cur ? { maxAge: 3 * 3600e3 } : null);
  };
  /** Takımın sezondaki son maçının teknik direktörü (ArchiveService.latestCoach) */
  MT.latestCoach = function (team, season) {
    return Promise.all([MT.lib(), MT.coachFile(season)]).then(function (r) {
      var obj = r[1], best = null, bd = '';
      Object.keys(obj).forEach(function (code) {
        (obj[code] || []).forEach(function (row) {
          var side = MT.canonical(row[1]) === team ? 3 : MT.canonical(row[2]) === team ? 4 : 0;
          if (!side || !row[side]) return;
          var d = dmy(row[0]); if (!d) return;
          if (!best || d > bd) { best = row[side]; bd = d; }
        });
      });
      return best;
    }).catch(function () { return null; });
  };
  /** Sezonda adı eşleşen teknik direktörün maç satırları (ArchiveService.coachRows); dosya alınamazsa null */
  MT.coachRows = function (season, key) {
    return Promise.all([MT.lib(), MT.coachFile(season)]).then(function (r) {
      var out = [];
      Object.keys(r[1]).forEach(function (code) {
        if (!(code in SHORT)) return;
        (r[1][code] || []).forEach(function (row) {
          var hc = row[3] || null, ac = row[4] || null;
          if (!(hc && MT.coachKey(hc) === key) && !(ac && MT.coachKey(ac) === key)) return;
          var d = dmy(row[0]); if (!d) return;
          out.push({ comp: code, date: d, home: MT.canonical(row[1]), away: MT.canonical(row[2]), hc: hc, ac: ac });
        });
      });
      return out;
    }).catch(function () { return null; });
  };

  // ---------------------------------------------------------------- oyuncular (data/Players.kt)
  MT.squad = function (season, teamId) {
    return M.json('data/players/' + season + '/team/' + teamId + '.json', { maxAge: 3600e3 }).then(function (js) {
      var players = (js.players || []).map(function (p) {
        if (!p.id || !p.name) return null;
        var games = (p.log || []).filter(function (g) { return g && g.length >= 18 && /^\d{4}-\d{2}-\d{2}$/.test(g[1]); }).map(function (g) {
          var mins = g[9] == null ? null : (g[9] >= 1 && g[9] <= 130 ? g[9] : null);
          var det = Array.isArray(g[19]) ? g[19].map(function (v) { return v == null ? -1 : Math.trunc(v); }) : null;
          return { event: String(g[0]), date: g[1], comp: String(g[2]), team: String(g[3]), opp: String(g[4]), home: g[5] === 'H', gf: g[6] | 0, ga: g[7] | 0,
            starter: g[8] === 1, minutes: mins, goals: g[10] | 0, assists: g[11] | 0, shots: g[12] | 0, onTarget: g[13] | 0, yellow: g[14] | 0, red: g[15] | 0,
            saves: g[16] | 0, conceded: g[17] | 0, rating: g.length > 18 && g[18] != null && g[18] > 0 && g[18] <= 10 ? +g[18] : null, detail: det };
        }).sort(function (a, b) { return a.date < b.date ? -1 : a.date > b.date ? 1 : a.event < b.event ? -1 : a.event > b.event ? 1 : 0; });
        function pos(k) { var v = p[k]; return v > 0 ? v : null; }
        var x = { id: String(p.id), name: p.name, short: p.short || null, pos: p.pos || null, no: p.no != null && p.no !== '' ? String(p.no) : null,
          age: pos('age'), dob: p.dob || null, h: pos('h') >= 140 && pos('h') <= 220 ? p.h : null, w: pos('w') >= 40 && pos('w') <= 130 ? p.w : null,
          nation: p.nat || null, left: !!p.left, now: p.now || null, games: games,
          photo: typeof p.ph === 'string' && p.ph.indexOf('https://media.api-sports.io/') === 0 ? p.ph : null };
        x.apps = games.length;
        x.starts = games.filter(function (g) { return g.starter; }).length;
        ['minutes', 'goals', 'assists', 'yellow', 'red'].forEach(function (k) { x[k] = games.reduce(function (s, g) { return s + (g[k] || 0); }, 0); });
        x.keeper = /^G/i.test(x.pos || '');
        x.group = groupOf(x.pos);
        return x;
      }).filter(Boolean);
      return { teamId: String(teamId), season: season, players: players };
    });
  };
  function groupOf(pos) {
    var p = String(pos || '').toUpperCase();
    if (p.charAt(0) === 'G') return 0;
    if (p === 'D' || p.indexOf('CD') === 0 || /B$/.test(p) || p.indexOf('SW') === 0) return 1;
    if (p === 'SUB') return 2;
    if (p === 'F' || /CF$/.test(p) || p.indexOf('CF') === 0 || p.indexOf('ST') === 0 || p === 'LW' || p === 'RW' || p === 'LF' || p === 'RF') return 3;
    return 2;
  }
  /** Mevki kodu -> Türkçe (PlayerPage.kt positionLabel) */
  MT.position = function (pos) {
    var p = String(pos || '').toUpperCase();
    if (!p.trim()) return null;
    if (p.charAt(0) === 'G') return 'Kaleci';
    if (p === 'D') return 'Defans';
    if (p === 'M') return 'Orta saha';
    if (p === 'F') return 'Forvet';
    if (p.indexOf('CD') === 0 || p === 'SW') return 'Stoper';
    if (p === 'LB' || p === 'RB') return 'Bek';
    if (/WB$/.test(p)) return 'Kanat bek';
    if (p.indexOf('DM') === 0) return 'Ön libero';
    if (p.indexOf('AM') === 0) return 'Ofansif orta saha';
    if (p === 'LW' || p === 'RW' || p === 'LM' || p === 'RM') return 'Kanat';
    if (p === 'SUB') return null;
    if (p.indexOf('CF') === 0 || /CF$/.test(p) || p.indexOf('ST') === 0 || p === 'LF' || p === 'RF') return 'Forvet';
    if (p.indexOf('CM') === 0 || /CM$/.test(p)) return 'Orta saha';
    return null;
  };
  // İngilizce ülke adı -> [Türkçe ad, bayrak kodu] (PlayerPage.kt NATION; adlar milli takımların adlarıyla aynı)
  var NATION = { 'England': ['İngiltere', 'gbeng'], 'Scotland': ['İskoçya', 'gbsct'], 'Wales': ['Galler', 'gbwls'], 'Northern Ireland': ['Kuzey İrlanda', null],
    'Republic of Ireland': ['İrlanda', 'IE'], 'Rep. Of Ireland': ['İrlanda', 'IE'], 'Ireland': ['İrlanda', 'IE'], 'Turkey': ['Türkiye', 'TR'], 'Türkiye': ['Türkiye', 'TR'],
    'Ivory Coast': ['Fildişi Sahili', 'CI'], "Côte d'Ivoire": ['Fildişi Sahili', 'CI'], 'Czech Republic': ['Çekya', 'CZ'], 'Czechia': ['Çekya', 'CZ'],
    'DR Congo': ['Demokratik Kongo', 'CD'], 'Congo DR': ['Demokratik Kongo', 'CD'], 'Congo': ['Kongo', 'CG'], 'Bosnia-Herzegovina': ['Bosna-Hersek', 'BA'],
    'Bosnia and Herzegovina': ['Bosna-Hersek', 'BA'], 'Bosnia & Herzegovina': ['Bosna-Hersek', 'BA'], 'Cape Verde': ['Yeşil Burun Adaları', 'CV'],
    'Cape Verde Islands': ['Yeşil Burun Adaları', 'CV'], 'USA': ['ABD', 'US'], 'United States': ['ABD', 'US'], 'Kosovo': ['Kosova', 'XK'], 'Curacao': ['Curaçao', 'CW'],
    'Korea Republic': ['Güney Kore', 'KR'], 'North Macedonia': ['Kuzey Makedonya', 'MK'], 'FYR Macedonia': ['Kuzey Makedonya', 'MK'], 'The Gambia': ['Gambiya', 'GM'],
    'Gambia': ['Gambiya', 'GM'], 'Guinea-Bissau': ['Gine-Bissau', 'GW'], 'Cyprus': ['Güney Kıbrıs', 'CY'], 'Liechtenstein': ['Lihtenştayn', 'LI'],
    'Antigua and Barbuda': ['Antigua ve Barbuda', 'AG'], 'St. Kitts and Nevis': ['Saint Kitts ve Nevis', 'KN'], 'Saint Kitts and Nevis': ['Saint Kitts ve Nevis', 'KN'],
    'St. Vincent / Grenadines': ['Saint Vincent ve Grenadinler', 'VC'], 'Saint Vincent and the Grenadines': ['Saint Vincent ve Grenadinler', 'VC'],
    'Trinidad and Tobago': ['Trinidad ve Tobago', 'TT'], 'Turks and Caicos': ['Turks ve Caicos Adaları', 'TC'], 'US Virgin Islands': ['ABD Virjin Adaları', 'VI'],
    'Sao Tome and Principe': ['São Tomé ve Príncipe', 'ST'], 'Chinese Taipei': ['Çin Taipei', 'TW'], 'Macao': ['Makao', 'MO'], 'Palestine': ['Filistin', 'PS'],
    'Timor-Leste': ['Doğu Timor', 'TL'] };
  var isoByEn = null;
  /** Eski / kaldırılmış kodlar (DD "Almanya", YU, SU …) ters eşlemede DE gibi güncel kodun önüne geçmesin */
  var OLD_ISO = { DD: 1, YU: 1, CS: 1, SU: 1, ZR: 1, BU: 1, TP: 1, NT: 1, AN: 1, DY: 1, HV: 1, RH: 1, VD: 1, YD: 1, NH: 1, FX: 1, QO: 1, EU: 1, EZ: 1, UN: 1, ZZ: 1 };
  /** İngilizce ülke adı -> Türkçe (PlayerPage.kt nationTr) */
  MT.nation = function (en) {
    if (!en) return null;
    if (NATION[en]) return NATION[en][0];
    try {
      var iso = isoOf(en); if (!iso) return en;
      return new Intl.DisplayNames(['tr'], { type: 'region' }).of(iso) || en;
    } catch (e) { return en; }
  };
  function isoOf(en) {
    if (NATION[en]) return NATION[en][1];
    if (!isoByEn) {
      isoByEn = {};
      try {
        var dn = new Intl.DisplayNames(['en'], { type: 'region' }), A = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
        for (var i = 0; i < 26; i++) for (var j = 0; j < 26; j++) {
          var c = A[i] + A[j], n = dn.of(c);
          if (n && n !== c && !OLD_ISO[c] && !(n in isoByEn)) isoByEn[n] = c;
        }
      } catch (e) {}
    }
    return isoByEn[en] || null;
  }
  /** Ülkenin bayrağı (emoji; PlayerPage.kt nationFlag), bilinmiyorsa null */
  MT.nationFlag = function (en) { return flagOfCode(en ? isoOf(en) : null); };
  var isoByTr = null;
  /** Türkçe ülke adının (milli takım adı) bayrağı (PlayerPage.kt flagOfTr), bilinmiyorsa null */
  MT.trFlag = function (name) {
    var tr = String(name || '').replace(/ Milli Takımı$/, ''), code;
    Object.keys(NATION).some(function (k) { if (NATION[k][0] === tr) { code = NATION[k][1] || ''; return true; } return false; });
    if (code === '') return null;
    if (!code) {
      if (!isoByTr) {
        isoByTr = {};
        try {
          var dn = new Intl.DisplayNames(['tr'], { type: 'region' }), A = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
          for (var i = 0; i < 26; i++) for (var j = 0; j < 26; j++) { var c = A[i] + A[j], n = dn.of(c); if (n && n !== c && !OLD_ISO[c] && !(n in isoByTr)) isoByTr[n] = c; }
        } catch (e) {}
      }
      code = isoByTr[tr];
    }
    return flagOfCode(code);
  };
  function flagOfCode(code) {
    if (!code) return null;
    if (code.length === 2) return String.fromCodePoint.apply(null, code.toUpperCase().split('').map(function (c) { return 0x1F1E6 + c.charCodeAt(0) - 65; }));
    return String.fromCodePoint.apply(null, [0x1F3F4].concat(code.toLowerCase().split('').map(function (c) { return 0xE0000 + c.charCodeAt(0); }), [0xE007F]));
  };
  /** Ad -> baş harfler (PlayerPhoto.kt initialsOf) */
  MT.initials = function (name) {
    var w = String(name || '').split(/[ \-]/).filter(function (x) { return x && /\p{L}/u.test(x[0]); });
    var s = !w.length ? '' : w.length === 1 ? w[0].slice(0, 2) : w[0][0] + w[w.length - 1][0];
    return M.upper(s);
  };
  /** PlayerAvatar: fotoğraf (yoksa / yüklenemezse forma numarası ya da baş harfler) */
  MT.avatar = function (photo, label, size, opt) {
    opt = opt || {};
    var ring = opt.ring ? Math.max(1.5, size / 22) : 0;
    var fs = size * (label.length >= 3 ? 0.30 : 0.38);
    return '<span class="pav' + (opt.cls ? ' ' + opt.cls : '') + '" style="width:' + size + 'px;height:' + size + 'px;' + (ring ? 'border:' + ring + 'px solid ' + opt.ring + ';padding:' + ring + 'px;' : '') + '">' +
      '<span class="in" style="' + (opt.bg ? 'background:' + opt.bg + ';' : '') + (opt.fg ? 'color:' + opt.fg + ';' : '') + 'font-size:' + fs.toFixed(1) + 'px">' + M.esc(label) +
      (photo && M.photosOn() ? '<img src="' + M.esc(photo) + '" alt="" loading="lazy" onload="this.parentNode.classList.add(\'ok\')" onerror="this.remove()">' : '') + '</span></span>';
  };

  // ---------------------------------------------------------------- maç bilgisi: eksikler (data/MatchData.kt)
  var REASONS = { 'yellow cards': 'Sarı kart cezası', 'red card': 'Kırmızı kart cezası', 'suspended': 'Cezalı', 'suspension': 'Cezalı', 'inactive': 'Kadroda yok',
    'illness': 'Hastalık', 'lacking match fitness': 'Maç eksikliği', 'injury': 'Sakatlık', 'rest': 'Dinlendiriliyor', "coach's decision": 'Teknik karar',
    'international duty': 'Milli takım görevi', 'personal reasons': 'Kişisel nedenler', 'loan agreement': 'Kiralık sözleşmesi gereği', 'doping ban': 'Doping cezası',
    'covid-19': 'Covid-19', 'broken leg': 'Bacak kırığı', 'broken arm': 'Kol kırığı', 'broken ankle': 'Ayak bileği kırığı', 'broken foot': 'Ayak kırığı',
    'concussion': 'Beyin sarsıntısı', 'knee injury - acl': 'Ön çapraz bağ sakatlığı' };
  var PARTS = [['achilles tendon', 'Aşil tendonu'], ['achilles', 'Aşil'], ['hamstring', 'Arka adale'], ['cruciate ligament', 'Çapraz bağ'], ['acl', 'Ön çapraz bağ'],
    ['knee', 'Diz'], ['ankle', 'Ayak bileği'], ['calf', 'Baldır'], ['groin', 'Kasık'], ['thigh', 'Uyluk'], ['muscle', 'Kas'], ['foot', 'Ayak'], ['toe', 'Ayak parmağı'],
    ['leg', 'Bacak'], ['hip', 'Kalça'], ['back', 'Sırt'], ['shoulder', 'Omuz'], ['wrist', 'Bilek'], ['hand', 'El'], ['finger', 'Parmak'], ['arm', 'Kol'],
    ['elbow', 'Dirsek'], ['head', 'Kafa'], ['face', 'Yüz'], ['nose', 'Burun'], ['jaw', 'Çene'], ['eye', 'Göz'], ['rib', 'Kaburga'], ['chest', 'Göğüs'],
    ['abdominal', 'Karın'], ['pelvis', 'Leğen kemiği'], ['heel', 'Topuk'], ['adductor', 'Adduktor'], ['quadriceps', 'Ön adale'], ['meniscus', 'Menisküs'],
    ['ligament', 'Bağ'], ['collarbone', 'Köprücük kemiği'], ['spine', 'Omurga'], ['neck', 'Boyun'], ['lumbar', 'Bel'], ['tendon', 'Tendon']];
  MT.reasonTr = function (en) {
    var s = String(en || '').trim(); if (!s) return 'Belirtilmemiş';
    var low = s.toLowerCase();
    if (REASONS[low]) return REASONS[low];
    var kind = /fracture|broken/.test(low) ? 'kırığı' : /surgery/.test(low) ? 'ameliyatı' : /strain/.test(low) ? 'zorlanması' : /sprain/.test(low) ? 'burkulması'
      : /bruise|knock/.test(low) ? 'darbesi' : /injury|problems|problem/.test(low) ? 'sakatlığı' : null;
    var part = null;
    for (var i = 0; i < PARTS.length; i++) if (new RegExp('\\b' + PARTS[i][0].replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '\\b').test(low)) { part = PARTS[i][1]; break; }
    if (part && kind) return part + ' ' + kind;
    if (part) return part + ' sakatlığı';
    if (kind) return 'Sakatlık';
    if (/suspen|card/.test(low)) return 'Cezalı';
    return s;
  };
  MT.matchInfo = function (season) {
    return M.json('data/matchinfo/' + season + '.json', { maxAge: 20 * 60e3 }).then(function (js) {
      var fx = js.fx || {}, out = [];
      Object.keys(fx).forEach(function (id) {
        var o = fx[id]; if (!o || !/^\d{4}-\d{2}-\d{2}$/.test(o.d || '') || !(o.h > 0) || !(o.a > 0)) return;
        var abs = {};
        Object.keys(o.inj || {}).forEach(function (t) {
          abs[t] = (o.inj[t] || []).map(function (r) {
            if (!r || r[0] == null || r[0] === '') return null;
            var reason = r[3] == null ? '' : String(r[3]);
            return { id: String(r[0]), name: r[1] || '', doubtful: r[2] === 'q', reason: reason, reasonTr: MT.reasonTr(reason), suspended: /card|suspen/i.test(reason) };
          }).filter(Boolean);
        });
        out.push({ id: id, date: o.d, h: o.h, a: o.a, abs: abs });
      });
      return out;
    }).catch(function () { return []; });
  };
  /** Takımın sıradaki maçındaki eksikler (MatchData.nextAbsences) */
  MT.nextAbsences = function (season, teamApi) {
    var today = MT.today();
    return MT.matchInfo(season).then(function (all) {
      var x = all.filter(function (x) { return (x.h === teamApi || x.a === teamApi) && x.date >= today; }).sort(function (a, b) { return a.date < b.date ? -1 : 1; })[0];
      return x ? { x: x, list: x.abs[teamApi] || [] } : null;
    });
  };
  MT.absenceStyle = function (ab) { return ab.doubtful ? ['Şüpheli', '#E08A00'] : ab.suspended ? ['Cezalı', '#7E57C2'] : ['Yok', '#D65151']; };
  MT.absenceChip = function (ab) {
    if (!ab.doubtful && !ab.suspended) return '';
    var s = MT.absenceStyle(ab);
    return '<span class="abchip" style="color:' + s[1] + ';background:' + s[1] + '24">' + s[0] + '</span>';
  };

  // ---------------------------------------------------------------- reytingler (bülten dosyalarından; sitede motor yok)
  /** Takımın güncel lig / Avrupa / kupa reytingi: bültendeki en yakın maçının maç öncesi reytingi */
  MT.ratings = function (team) {
    // önce bülten üreticisinin yazdığı reytingler (data/bulletin/ratings.json: TeamPage.kt ile aynı değerler);
    // dosya yoksa (eski veri) bültendeki maçların reytinginden
    return M.json('data/bulletin/ratings.json', { maxAge: 300e3 }).then(function (all) {
      var r = all && all[team];
      if (!r) return fromDays(team);
      return [['Lig', r.l], ['Avrupa', r.e], ['Kupa', r.c], ['Milli', r.n]].filter(function (x) { return x[1] != null; });
    }, function () { return fromDays(team); });
  };
  function fromDays(team) {
    return M.bulletin.index().then(function (ix) {
      return Promise.all((ix.days || []).map(function (d) { return M.bulletin.day(d.date).catch(function () { return null; }); }));
    }).then(function (days) {
      var now = Date.now(), best = {};
      days.forEach(function (d) {
        ((d && d.matches) || []).forEach(function (m) {
          var side = m.homeRaw === team ? 'home' : m.awayRaw === team ? 'away' : null;
          var v = side && m[side + 'Elo']; if (!v) return;
          var kind = /^Lig/.test(m.eloLabel || '') ? 'Lig' : /^Avrupa/.test(m.eloLabel || '') ? 'Avrupa' : /^Kupa/.test(m.eloLabel || '') ? 'Kupa' : null;
          if (!kind) return;
          var t = new Date(m.kickoff).getTime();
          // oynanmamış en yakın maçın maç öncesi reytingi güncel reytingdir; yoksa en son oynanmış maçınki
          var score = m.played ? -1e15 + t : (t >= now - 3 * 3600e3 ? -t : -2e15 + t);
          if (!best[kind] || score > best[kind].s) best[kind] = { s: score, v: v };
        });
      });
      return ['Lig', 'Avrupa', 'Kupa'].filter(function (k) { return best[k]; }).map(function (k) { return [k, Math.round(best[k].v)]; });
    }).catch(function () { return []; });
  }

  // ---------------------------------------------------------------- canlı skor (Supabase live_fx_v; LiveService)
  /** Takımın şu an süren / yeni biten maçları: Match.key -> {state, hs, as, clock} */
  MT.liveFor = function (apiId, matches) {
    var sb = M.sb(), now = Date.now();
    var near = matches.filter(function (m) { return !m.played && m.ko < now + 10 * 60e3 && m.ko > now - 4 * 3600e3; });
    if (!sb || !apiId || !near.length) return Promise.resolve({});
    return sb.from('live_fx_v').select('id,comp,state,status,elapsed,extra,home_id,away_id,home_score,away_score,kickoff')
      .or('home_id.eq.' + apiId + ',away_id.eq.' + apiId).gte('kickoff', new Date(now - 6 * 3600e3).toISOString()).then(function (r) {
        var out = {};
        ((r && r.data) || []).forEach(function (x) {
          var t = new Date(x.kickoff).getTime();
          var m = near.filter(function (m) { return m.comp === x.comp && Math.abs(m.ko - t) < 3 * 3600e3; })[0];
          if (!m) return;
          var st = String(x.status || '').toUpperCase();
          var state = /^(PST|CANC|ABD|AWD|WO|SUSP|INT|TBD|NS)$/.test(st) ? 'pre' : (x.state || 'pre');
          var clock = state === 'post' ? 'MS' : st === 'HT' ? 'İY' : st === 'BT' ? 'Ara' : st === 'P' ? 'Pen.' :
            state === 'in' && x.elapsed != null ? x.elapsed + "'" + (x.extra > 0 ? '+' + x.extra + "'" : '') : state === 'in' ? 'Canlı' : '';
          out[m.key] = { state: state, hs: x.home_score, as: x.away_score, clock: clock };
        });
        return out;
      }, function () { return {}; });
  };

  // ---------------------------------------------------------------- takım istatistikleri (core/TeamStats.kt)
  /** done: [[maç, [ev, dep]]] tarih sırasıyla; hiç yoksa null */
  MT.teamStats = function (team, done) {
    var own = done.filter(function (x) { return MT.involves(x[0], team); }).slice().sort(function (a, b) { return a[0].ko - b[0].ko; })
      .map(function (x) { var h = x[0].home === team; return [x[0], h ? x[1][0] : x[1][1], h ? x[1][1] : x[1][0]]; });
    if (!own.length) return null;
    function rec(list) {
      var r = { n: list.length, w: 0, d: 0, l: 0, gf: 0, ga: 0 };
      list.forEach(function (x) { r.gf += x[1]; r.ga += x[2]; if (x[1] > x[2]) r.w++; else if (x[1] === x[2]) r.d++; else r.l++; });
      return r;
    }
    var n = own.length, avgs = [];
    avgs.push({ k: 'g', l: 'Gol', own: own.reduce(function (s, x) { return s + x[1]; }, 0) / n, opp: own.reduce(function (s, x) { return s + x[2]; }, 0) / n, n: n });
    [['sh', 'Şut', 'hs', 'as'], ['st', 'İsabetli şut', 'hst', 'ast'], ['co', 'Korner', 'hc', 'ac'], ['ye', 'Sarı kart', 'hy', 'ay']].forEach(function (d) {
      var c = 0, a = 0, b = 0;
      own.forEach(function (x) {
        var s = x[0].st; if (!s || s[d[2]] == null || s[d[3]] == null) return;
        c++;
        if (x[0].home === team) { a += s[d[2]]; b += s[d[3]]; } else { a += s[d[3]]; b += s[d[2]]; }
      });
      if (c) avgs.push({ k: d[0], l: d[1], own: a / c, opp: b / c, n: c });
    });
    var res = own.map(function (x) { return x[1] > x[2] ? 'G' : x[1] === x[2] ? 'B' : 'M'; });
    var longest = 0, cur = 0;
    res.forEach(function (c) { cur = c === 'G' ? cur + 1 : 0; if (cur > longest) longest = cur; });
    function back(ok) { var k = 0; for (var i = res.length - 1; i >= 0 && ok(res[i]); i--) k++; return k; }
    function best(list, diff, goals) {
      var b = null;
      list.forEach(function (x) { if (!b || diff(x) > diff(b) || (diff(x) === diff(b) && (goals(x) > goals(b) || (goals(x) === goals(b) && x[0].ko >= b[0].ko)))) b = x; });
      return b;
    }
    // yarılar (TeamStats.Halves): ilk yarı skoru bilinen maçlar; ikinci yarı 90 dakika skorundan
    var hv = { n: 0, f1: 0, a1: 0, f2: 0, a2: 0, led: 0, lnw: 0, cb: 0 };
    own.forEach(function (x) {
      var m = x[0]; if (!m.ht) return;
      var home = m.home === team, f = x[1], a = x[2];
      var rh = m.reg ? m.reg[0] : (home ? f : a), ra = m.reg ? m.reg[1] : (home ? a : f);
      var hf = home ? m.ht[0] : m.ht[1], hA = home ? m.ht[1] : m.ht[0], rf = home ? rh : ra, rA = home ? ra : rh;
      if (rf < hf || rA < hA) return;
      hv.n++; hv.f1 += hf; hv.a1 += hA; hv.f2 += rf - hf; hv.a2 += rA - hA;
      if (hf > hA) { hv.led++; if (f <= a) hv.lnw++; }
      if (hf < hA && f > a) hv.cb++;
    });
    var notable = [];
    var bw = best(own.filter(function (x) { return x[1] > x[2]; }), function (x) { return x[1] - x[2]; }, function (x) { return x[1]; });
    if (bw) notable.push(['En farklı galibiyet', bw[0]]);
    var bl = best(own.filter(function (x) { return x[1] < x[2]; }), function (x) { return x[2] - x[1]; }, function (x) { return x[2]; });
    if (bl) notable.push(['En farklı yenilgi', bl[0]]);
    return {
      all: rec(own),
      home: rec(own.filter(function (x) { return x[0].home === team && !x[0].neutral; })),
      away: rec(own.filter(function (x) { return x[0].away === team && !x[0].neutral; })),
      avgs: avgs,
      cs: own.filter(function (x) { return x[2] === 0; }).length,
      fts: own.filter(function (x) { return x[1] === 0; }).length,
      bs: own.filter(function (x) { return x[1] > 0 && x[2] > 0; }).length,
      o3: own.filter(function (x) { return x[1] + x[2] >= 3; }).length,
      unb: back(function (c) { return c !== 'M'; }), win: back(function (c) { return c === 'G'; }), longest: longest,
      notable: notable,
      halves: hv.n ? hv : null,
    };
  };
  function dec1(x) { return (Math.round(x * 10) / 10).toFixed(1).replace('.', ','); }
  function pctOf(k, n) { return '%' + (n ? Math.round(100 * k / n) : 0); }
  /** İstatistik sekmesi (TeamPage.kt teamStatsItems) */
  MT.statsHtml = function (team, s, live) {
    function line(label, r, cls) {
      var cells = r ? [r.n, r.w, r.d, r.l, r.gf + '-' + r.ga] : ['O', 'G', 'B', 'M', 'Gol'];
      return '<div class="tsr' + (cls ? ' ' + cls : '') + '"><span class="f1 ell">' + M.esc(label || '') + '</span>' +
        cells.map(function (c, i) { return '<span class="c' + (i === 4 ? ' w' : '') + '">' + c + '</span>'; }).join('') + '</div>';
    }
    function share(label, k) {
      return '<div class="ls-sh"><div class="r"><span class="f1 ell">' + M.esc(label) + '</span><span class="v">' + k + ' maç · ' + pctOf(k, s.all.n) + '</span></div>' +
        '<div class="tr"><i style="width:' + (s.all.n ? Math.min(100, 100 * k / s.all.n) : 0) + '%"></i></div></div>';
    }
    var b = '<div class="ls-in">' + line(null, null, 'hd') + line('Toplam', s.all, 'b') + (s.home.n ? line('İç saha', s.home) : '') + (s.away.n ? line('Deplasman', s.away) : '') +
      '<div style="height:10px"></div>' + share('Gol yemeden biten maçlar', s.cs) + share('Gol atamadan biten maçlar', s.fts) +
      share('İki takımın da gol attığı maçlar', s.bs) + share('3 ve üzeri gollü maçlar', s.o3) + '</div>';
    var h = M.section('Sezon dökümü', b, { pad: 14, trailing: s.all.n + ' maç', cls: 'ls tsx', flush: true });
    var a = '<div class="ls-in"><div class="tsa-h">' + MT.crest(team, 16) + '<span class="f1 ell" data-fit="' + M.esc(team) + '">' + M.esc(MT.display(team)) + '</span><span class="o">Rakipler</span></div>' +
      s.avgs.map(function (x) {
        return '<div class="tsa"><div class="r"><b class="p">' + dec1(x.own) + '</b><span class="f1 ell">' + M.esc(x.l) + '</span><b class="t">' + dec1(x.opp) + '</b></div>' +
          '<div class="bar">' + (x.own > 0 ? '<i class="p" style="flex:' + x.own + ' 1 0"></i>' : '') + (x.opp > 0 ? '<i class="t" style="flex:' + x.opp + ' 1 0"></i>' : '') + '</div></div>';
      }).join('') + '</div>';
    h += M.section('Maç başına', a, { pad: 14, cls: 'ls tsx', flush: true });
    var hv = s.halves;
    if (hv) {
      var hl = function (label, x, y) {
        return '<div class="tsh' + (label == null ? ' hd' : '') + '"><span class="f1 ell">' + M.esc(label || '') + '</span><span class="c">' + x + '</span><span class="c">' + y + '</span></div>';
      };
      var rn = function (label, k) { return '<div class="tsrun i"><span class="f1">' + M.esc(label) + '</span><b>' + k + ' maç</b></div>'; };
      h += M.section('Yarılar', '<div class="ls-in">' + hl(null, 'İlk yarı', 'İkinci yarı') + hl('Attığı gol', hv.f1, hv.f2) + hl('Yediği gol', hv.a1, hv.a2) +
        '<div style="height:6px"></div>' + rn('İlk yarıyı önde kapattığı maçlar', hv.led) + rn('Önde kapatıp kazanamadığı maçlar', hv.lnw) +
        rn('İlk yarıda geride olup kazandığı maçlar', hv.cb) + '</div>', { pad: 14, cls: 'ls tsx', flush: true, trailing: hv.n < s.all.n ? hv.n + ' maç' : null });
    }
    var runs = [];
    var dup = s.win >= 2 && s.win === s.unb;
    if (s.unb >= 2 && !dup) runs.push(['Süren yenilmezlik serisi', s.unb]);
    if (s.win >= 2) runs.push(['Süren galibiyet serisi', s.win]);
    if (s.longest >= 2 && s.longest !== s.win) runs.push(['Sezonun en uzun galibiyet serisi', s.longest]);
    if (runs.length || s.notable.length) {
      var m = runs.map(function (r, i) { return (i ? '<hr class="ls-dv">' : '') + '<div class="tsrun"><span class="f1">' + M.esc(r[0]) + '</span><b>' + r[1] + ' maç</b></div>'; }).join('') +
        s.notable.map(function (x) {
          return '<div class="tsn">' + M.esc(x[0]) + '</div><div class="tsm">' + MT.seasonRow(x[1], team, live[x[1].key], !M.comp(x[1].comp).domestic) + '</div>';
        }).join('');
      h += M.section('Seriler ve öne çıkanlar', m, { pad: 14, cls: 'ls tsx', flush: true });
    }
    return h;
  };

  // ---------------------------------------------------------------- maç açma (App.kt openMatch)
  /** Tahmin yapılan maç (Engine.predictable) maç sayfasında, eskisi maç bilgisi sayfasında açılır */
  MT.openMatch = function (m) {
    var day = MT.day(m);
    var predictable = seasonKey(m.season) >= seasonKey(MT.prev) && day >= '2026-12-01';
    M.go(predictable ? 'mac' : 'mac-bilgi', day, m.key);
  };

  // ---------------------------------------------------------------- ortak parçalar
  var LIVE = '#E53935';
  /** Kupa maçlarında kısa tur adı (TeamPage.kt shortStage) */
  var STAGE = { 'league-phase': 'Lig A.', 'preliminary-round': 'Ön T.', 'qualifying-round': 'Eleme', 'first-round': '1. Tur', 'second-round': '2. Tur',
    'third-round': '3. Tur', 'fourth-round': '4. Tur', 'fifth-round': '5. Tur', 'sixth-round': '6. Tur', 'seventh-round': '7. Tur', 'eighth-round': '8. Tur',
    'round-of-64': 'Son 64', 'round-of-32': 'Son 32', 'knockout-round-playoffs': 'PO', 'round-of-16': 'Son 16', 'quarterfinals': 'ÇF', 'semifinals': 'YF', 'final': 'Final' };
  function shortStage(m) {
    var s = m.stage; if (!s) return null;
    if (STAGE[s]) return STAGE[s];
    if (/^group-/.test(s)) return s.replace(/^group-/, '').toUpperCase() + ' Grubu';
    var t = s.replace(/-/g, ' '); return t.charAt(0).toUpperCase() + t.slice(1);
  }
  MT.ddmm = function (ymd) { return ymd.slice(8, 10) + '.' + ymd.slice(5, 7); };
  MT.resultOf = function (m, team, h, a) { var home = m.home === team, f = home ? h : a, g = home ? a : h; return f > g ? 'G' : f === g ? 'B' : 'M'; };
  MT.badge = function (c, size) { return M.formBadges(c, size); };
  /** Sezon listesindeki kompakt maç satırı (TeamPage.kt SeasonRow) */
  MT.seasonRow = function (m, team, live, showComp) {
    var isLive = !m.played && live && live.state === 'in', liveDone = !m.played && live && live.state === 'post';
    var sc = m.played ? [m.hg, m.ag] : (isLive || liveDone) && live.hs != null && live.as != null ? [live.hs, live.as] : null;
    var sub = '';
    if (showComp) sub = '<span class="tcmp">' + M.cupLogo(m.comp, 12) + '<span>' + M.esc(MT.compShort(m.comp)) + '</span></span>';
    else { var st = shortStage(m); if (st) sub = '<span class="stg">' + M.esc(st) + '</span>'; }
    var mid = sc ? sc[0] + '-' + sc[1] : (m.tbd ? 'v' : M.date.hm(m.ko));
    return '<button type="button" class="srow" data-k="' + M.esc(m.key) + '"><span class="dt"><span class="d">' + MT.ddmm(MT.day(m)) + '</span>' + sub + '</span>' +
      MT.name(m.home, 'h' + (m.home === team ? ' own' : '')) + '<span class="tlg">' + MT.crest(m.home, 14) + '</span>' +
      '<span class="scr' + (sc ? ' b' : ' t') + (isLive ? ' lv' : '') + '"><span>' + M.esc(mid) + '</span>' + (isLive ? '<span class="clk">' + M.esc(live.clock) + '</span>' : '') + '</span>' +
      '<span class="tlg">' + MT.crest(m.away, 14) + '</span>' + MT.name(m.away, 'a' + (m.away === team ? ' own' : '')) +
      '<span class="rb">' + (sc && !isLive ? MT.badge(MT.resultOf(m, team, sc[0], sc[1]), 17) : '') + '</span></button>';
  };
  MT.LIVE = LIVE;
  /** TeamStat kutucuğu */
  MT.stat = function (label, value, w) { return '<div class="tstat" style="flex:' + (w || 1) + ' 1 0"><span class="l">' + M.esc(label) + '</span><span class="v">' + M.esc(value) + '</span></div>'; };
  MT.info = function (text) { return '<div class="sc info t-bm">' + M.esc(text) + '</div>'; };
  /** Bölüm başlığı (renkli çizgi + büyük harf) */
  MT.head = function (text) { return '<div class="thd"><i></i><span>' + M.esc(M.upper(text)) + '</span></div>'; };
  /** Açılır bölüm oku (ExpandChevron) */
  MT.chev = function (closed, size) { return '<span class="chev' + (closed ? ' cl' : '') + '">' + M.icon('up', size || 22) + '</span>'; };

  // ================================================================ takım sayfası (ui/TeamPage.kt)
  M.page('takim', {
    title: function (p) { return MT.display(p.args[0] || '') || M.team(p.args[0] || ''); },
    actions: function (p, ctx) {
      var team = p.args[0], season = p.args[1] || MT.cur;
      return [{
        html: '<button type="button" class="seapill" aria-label="Sezon seç: ' + MT.seasonLabel(season) + '">' + M.icon('date', 16) + '<b>' + MT.seasonLabel(season) + '</b>' + MT.chev(true, 20) + '</button>',
        bind: function (el) {
          el.addEventListener('click', function () {
            el.querySelector('.chev').classList.remove('cl');
            MT.teamSeasons(team).then(function (list) {
              if (list.indexOf(season) < 0) list = [season].concat(list).sort(function (a, b) { return seasonKey(b) - seasonKey(a); });
              M.dropdown(el, list.map(function (c) {
                return { text: MT.seasonLabel(c) + ' sezonu', on: c === season, fn: function () { if (c !== season) M.replace('takim', team, c === MT.cur ? null : c); } };
              }));
              // menü kapanınca ok yeniden aşağı
              var w = M.$('.m-pop-w');
              if (w) new MutationObserver(function (r, o) { if (!w.isConnected) { o.disconnect(); var c2 = el.querySelector('.chev'); if (c2) c2.classList.add('cl'); } }).observe(document.body, { childList: true });
            });
          });
        },
      }];
    },
    render: function (ctx) {
      var team = ctx.p.args[0], season = ctx.p.args[1] || MT.cur, st = ctx.state, el = ctx.el;
      if (!team) { el.innerHTML = '<div class="list">' + MT.info('Takım bulunamadı.') + '</div>'; return; }
      if (st.tab == null) st.tab = 0;
      if (!st.closed) st.closed = {};
      el.innerHTML = '<div class="tpg">' + M.skeleton(2) + M.skeleton(4) + '</div>';
      var isCurrent = season === MT.cur, archived = MT.isArchive(season);
      var data = { matches: null, failed: false, live: {}, coach: null, ratings: [], rank: null, league: null, squad: null, abs: null };
      var ready = MT.lib().then(function () {
        ctx.setTitle(MT.display(team));
        return Promise.all([
          M.bulletin.logos().catch(function () {}),
          MT.seasonMatches(team, season).catch(function () { return null; }),
          isCurrent ? MT.ratings(team) : [],
          isCurrent ? M.bulletin.tables().catch(function () { return null; }) : null,
        ]);
      }).then(function (r) {
        if (!ctx.alive()) return;
        data.matches = r[1] || [];
        data.failed = r[1] == null;
        data.ratings = r[2] || [];
        if (isCurrent) {
          var lm = data.matches.filter(function (m) { return M.comp(m.comp).domestic; })[0];
          data.league = lm ? lm.comp : null;
          var tb = r[3] && r[3].comps && data.league && r[3].comps[data.league];
          var row = tb && (tb.rows || []).filter(function (x) { return x.raw === team; })[0];
          data.rank = row ? row.rank : null;
          // lig sıralaması grafiği (TeamPage.kt RankChart): oyun günleri ve takımın her lig maçından sonraki sırası
          var pos = tb && tb.pos && tb.pos[team];
          data.rankPts = pos && pos.length >= 2 && tb.pd ? pos.map(function (p) { return { date: tb.pd[p[0]], rank: p[1] }; }) : null;
          data.rankTeams = tb ? (tb.rows || []).length : 0;
          MT.latestCoach(team, season).then(function (c) { if (!ctx.alive() || !c) return; data.coach = c; draw(); });
        }
        draw();
        pollLive();
        // sezon listesi arka planda hazırlansın (seçici anında açılsın)
        setTimeout(function () { if (ctx.alive()) MT.teamSeasons(team).catch(function () {}); }, 1500);
        var un = M.sub('account', function () { if (!ctx.alive()) return un(); drawStar(); });
      });

      function pollLive() {
        if (!ctx.alive() || !isCurrent) return;
        MT.liveFor(MT.apiId(team), data.matches).then(function (lv) {
          if (!ctx.alive()) return;
          if (JSON.stringify(lv) !== JSON.stringify(data.live)) { data.live = lv; drawList(); }
          var now = Date.now();
          if (data.matches.some(function (m) { return !m.played && m.ko < now + 15 * 60e3 && m.ko > now - 4 * 3600e3; })) setTimeout(pollLive, 30e3);
        });
      }
      function scoreOf(m) {
        if (m.played) return [m.hg, m.ag];
        var l = data.live[m.key];
        return l && l.state === 'post' && l.hs != null && l.as != null ? [l.hs, l.as] : null;
      }
      function followed() { return !!(window.SantraSync && window.SantraSync.isTeam(team)); }
      function starHtml() {
        var on = followed();
        return '<button type="button" class="tstar' + (on ? ' on' : '') + '" aria-label="' + (on ? 'Favori takımlarımdan çıkar' : 'Favorilerime ekle') + '">' + M.icon('star', 24) + '</button>';
      }
      function drawStar() { var b = M.$('.tstar', el); if (b) b.outerHTML = starHtml(); var t = M.$('.fnote', el); if (t) t.classList.toggle('hide', !followed()); }

      function summary() {
        var ms = data.matches, done = [];
        ms.forEach(function (m) { var s = scoreOf(m); if (s) done.push([m, s]); });
        var w = 0, d = 0, l = 0, gf = 0, ga = 0;
        done.forEach(function (x) {
          var home = x[0].home === team, f = home ? x[1][0] : x[1][1], a = home ? x[1][1] : x[1][0];
          gf += f; ga += a; if (f > a) w++; else if (f === a) d++; else l++;
        });
        var over = [];
        if (national()) over.push('Milli takım');
        if (data.league) over.push(M.comp(data.league).title.split(' (')[0]);
        if (data.rank) over.push(data.rank + '. sırada');
        var h = '<div class="sc tsum"><div class="band"><div class="row tr1"><span class="lgc">' + MT.crest(team, 42) + '</span><div class="f1 col">' +
          (over.length ? '<div class="over ell">' + M.esc(M.upper(over.join(' · '))) + '</div>' : '') +
          '<div class="tname">' + M.esc(MT.display(team)) + '</div>' +
          (isCurrent && data.coach ? '<button type="button" class="coach"><span>Teknik direktör  </span><b>' + M.esc(data.coach) + '</b></button>' : '') +
          '</div>' + starHtml() + '</div>';
        if (isCurrent && data.ratings.length) {
          h += '<div class="rhd">REYTİNG</div><div class="rts">' + data.ratings.map(function (x) { return '<div class="rt"><b>' + x[1] + '</b><span>' + x[0] + '</span></div>'; }).join('') + '</div>';
        }
        h += '</div><div class="bd"><div class="fnote t-bs c-var' + (followed() ? '' : ' hide') + '">Maçları Favorilerim\'e kendiliğinden eklenir; ilk 11, gol, kırmızı kart, kaçan penaltı ve sonuç bildirimleri hep açık.</div>' +
          '<div class="thd2"><i></i><span>' + MT.seasonLabel(season) + ' SEZONU · BÜTÜN TURNUVALAR</span></div>' +
          '<div class="tstats">' + MT.stat('Maç', String(done.length)) + MT.stat('G', String(w)) + MT.stat('B', String(d)) + MT.stat('M', String(l)) + MT.stat('Attı-Yedi', gf + '-' + ga, 1.5) + '</div>';
        if (done.length) {
          h += '<div class="son5"><span>Son 5</span>' + M.formBadges(done.slice(-5).reverse().map(function (x) { return MT.resultOf(x[0], team, x[1][0], x[1][1]); })) + '</div>';
        }
        return h + '</div></div>';
      }
      /** takım tribünü (forumda takıma özel sohbet; TribunePage.kt TribuneEntry) */
      function tribuneEntry() {
        return '<button type="button" class="sc ttrib" data-tribune><span class="tti">' + M.icon('groups', 24) + '</span>' +
          '<span class="f1 col"><b class="ell">' + M.esc(M.team(team) + ' Tribünü') + '</b><span class="ell">Taraftarlarla sohbet et</span></span>' +
          M.icon('down', 24, 'ttc') + '</button>';
      }
      var hasSquad = false;
      // milli takım: milli maçları olan (kadro verisi yok: oyuncu verisi kulüplerden)
      function national() { return (data.matches || []).some(function (m) { return M.comp(m.comp).national; }); }
      function draw() {
        hasSquad = isCurrent && !!MT.teamId(team) && !national();
        if (!ctx.alive()) return;
        var y = el.scrollTop;
        el.innerHTML = '<div class="tpg">' + summary() + tribuneEntry() +
          (hasSquad || hasStats() ? '<div class="tchips">' + M.chip('Maçlar', { on: shownTab() === 0, attrs: ' data-tab="0"' }) +
            (hasSquad ? M.chip('Kadro', { on: shownTab() === 1, attrs: ' data-tab="1"' }) : '') +
            (hasStats() ? M.chip('İstatistik', { on: shownTab() === 2, attrs: ' data-tab="2"' }) : '') + '</div>' : '') +
          '<div class="tbody"></div></div>';
        drawList();
        el.scrollTop = y;
        MT.fit(el);
      }
      /** gösterilen sekme (TeamPage.kt shown): seçili sekme yoksa Maçlar */
      function shownTab() { return st.tab === 1 && !hasSquad ? 0 : st.tab === 2 && !hasStats() ? 0 : st.tab; }
      /** oynanmış maç varsa İstatistik sekmesi */
      function hasStats() { return (data.matches || []).some(function (m) { return scoreOf(m); }); }
      function drawList() {
        var box = M.$('.tbody', el); if (!box) return;
        if (hasSquad && st.tab === 1) return drawSquad(box);
        var ms = data.matches, done = ms.filter(function (m) { return scoreOf(m); }).length;
        var groups = {};
        ms.forEach(function (m) { (groups[m.comp] = groups[m.comp] || []).push(m); });
        var codes = Object.keys(groups).sort(function (a, b) { return M.comp(a).ordinal - M.comp(b).ordinal; });
        if (st.only && !groups[st.only]) st.only = null;
        var statsTab = st.tab === 2 && done > 0;
        var h = statsTab ? '' : '<div class="ttl">' + MT.seasonLabel(season) + ' · ' + ms.length + ' maç (' + done + ' oynandı, ' + (ms.length - done) + ' kaldı)</div>';
        if (!ms.length) h += MT.info(data.failed && archived ? 'Arşiv indirilemedi (internet bağlantısını kontrol et).' : 'Bu sezon için kayıtlı maç yok.');
        if (codes.length > 1) {
          var oc = st.only;
          h += '<div class="tfilt">' + M.chip(oc ? M.comp(oc).title.replace(/^UEFA /, '') + ' (' + groups[oc].length + ')' : 'Tümü (' + ms.length + ')', {
            lead: oc && M.logosOn() ? '<img class="crest" style="width:18px;height:18px" src="' + M.leagueLogo(M.comp(oc).apiId) + '" alt="" onerror="this.remove()">' : null,
            trail: M.icon('down'), attrs: ' data-filt="1" aria-label="Turnuva seç"' }) + '</div>';
        }
        if (statsTab) {
          // takımın sezon istatistikleri (turnuva seçiciyle tek turnuvaya daraltılır)
          var sel = [];
          ms.forEach(function (m) { var sc = scoreOf(m); if (sc && (!st.only || m.comp === st.only)) sel.push([m, sc]); });
          var ts = MT.teamStats(team, sel);
          var rk = ts && data.rankPts && (!st.only || st.only === data.league);
          box.innerHTML = h + (ts ? (rk ? rankCard() : '') + MT.statsHtml(team, ts, data.live) : MT.info('Bu turnuvada henüz oynanmış maç yok.'));
          MT.fit(box); M.fitShort(box);
          if (rk) drawRank();
          return;
        }
        codes.filter(function (c) { return !st.only || c === st.only; }).forEach(function (code) {
          var c = M.comp(code), list = groups[code], closed = !!st.closed[code];
          var played = list.filter(function (m) { return scoreOf(m); }).length;
          h += '<div class="cgrp' + (closed ? ' closed' : '') + '"><button type="button" class="chd' + (c.domestic ? '' : ' eu') + '" data-c="' + code + '">' +
            (c.country || !M.logosOn() ? '' : '<img class="crest" style="width:20px;height:20px;margin-right:6px" src="' + M.leagueLogo(c.apiId) + '" alt="" onerror="this.remove()">') +
            '<span class="f1 col"><span class="ct ell">' + M.compTitle(code, { logo: 18 }) + '</span><span class="cn">' + list.length + ' maç · ' + played + ' oynandı</span></span>' +
            MT.chev(closed) + '</button><div class="crows"><div class="cin">' + list.map(function (m) { return MT.seasonRow(m, team, data.live[m.key]); }).join('') + '</div></div></div>';
        });
        box.innerHTML = h;
        MT.fit(box);
      }

      function rankCard() {
        var n = Math.max(data.rankTeams, Math.max.apply(null, data.rankPts.map(function (p) { return p.rank; })));
        return M.section('Lig sıralaması', '<div class="ls-in"><div class="tsrk" role="img" aria-label="Lig sıralaması grafiği: ' + data.rankPts.length + ' maç' +
          (data.rank ? ', şu an ' + data.rank + '. sırada' : '') + '"></div><div class="pfoot tsrk-f">Her lig maçından sonraki sıra · ' + n + ' takım</div></div>' +
          '<div class="tsrk-sel"></div>', { pad: 14, trailing: data.rank ? 'Şu an ' + data.rank + '.' : null, flush: true, cls: 'tsx' });
      }
      function drawRank() {
        var box = M.$('.tsrk', el); if (!box) return;
        var pts = data.rankPts;
        if (st.rankSel == null || st.rankSel < 0 || st.rankSel >= pts.length) st.rankSel = pts.length - 1;
        var sel = st.rankSel;
        var n = Math.max(data.rankTeams, Math.max.apply(null, pts.map(function (p) { return p.rank; })));
        var W = box.clientWidth || 300, H = 150, left = 28, right = 8, top = 10, bottom = 10, w = W - left - right, h = H - top - bottom;
        function y(r) { return top + (n <= 1 ? h / 2 : h * (r - 1) / (n - 1)); }
        function x(i) { return left + (pts.length === 1 ? w / 2 : w * i / (pts.length - 1)); }
        // ızgara: 1., her 5. sıra ve son sıra (son sıraya çok yakın 5'in katı atlanır)
        var ticks = [1]; for (var t = 5; t < n; t += 5) if (n - t >= 4) ticks.push(t); if (n > 1) ticks.push(n);
        var s = '<svg width="' + W + '" height="' + H + '" viewBox="0 0 ' + W + ' ' + H + '">';
        ticks.forEach(function (t) {
          var yy = y(t).toFixed(1);
          s += '<line x1="' + left + '" y1="' + yy + '" x2="' + (W - right) + '" y2="' + yy + '" class="gr"/><text x="' + (left - 6) + '" y="' + yy + '" class="lb">' + t + '.</text>';
        });
        s += '<line x1="' + x(sel).toFixed(1) + '" y1="' + top + '" x2="' + x(sel).toFixed(1) + '" y2="' + (top + h) + '" class="vl"/>';
        s += '<polyline class="ln" points="' + pts.map(function (p, i) { return x(i).toFixed(1) + ',' + y(p.rank).toFixed(1); }).join(' ') + '"/>';
        pts.forEach(function (p, i) {
          var r = i === sel ? 6 : 4, cx = x(i).toFixed(1), cy = y(p.rank).toFixed(1);
          s += '<circle cx="' + cx + '" cy="' + cy + '" r="' + (r + 2) + '" class="rg"/><circle cx="' + cx + '" cy="' + cy + '" r="' + r + '" class="dt"/>';
        });
        var tx = pts[sel].rank + '.', pw = 12 + tx.length * 7.6, ph = 20, scx = x(sel), scy = y(pts[sel].rank);
        var bx = Math.max(0, Math.min(W - pw, scx - pw / 2)), by = scy - 12 - ph; if (by < 0) by = scy + 12;
        s += '<rect x="' + bx.toFixed(1) + '" y="' + by.toFixed(1) + '" width="' + pw.toFixed(1) + '" height="' + ph + '" rx="' + ph / 2 + '" class="tp"/>' +
          '<text x="' + (bx + pw / 2).toFixed(1) + '" y="' + (by + ph / 2).toFixed(1) + '" class="tt">' + tx + '</text>';
        box.innerHTML = s + '</svg>';
        // seçili noktanın maçı (TeamPage.kt SeasonRow)
        var d = pts[sel].date, m = (data.matches || []).filter(function (x) { return x.comp === data.league && x.date === d; })[0];
        var sb = M.$('.tsrk-sel', el);
        if (sb) { sb.innerHTML = m ? '<div class="tsm">' + MT.seasonRow(m, team, data.live[m.key]) + '</div>' : ''; MT.fit(sb); }
      }
      var onRankResize = function () { if (!ctx.alive()) return window.removeEventListener('resize', onRankResize); if (M.$('.tsrk', el)) drawRank(); };
      window.addEventListener('resize', onRankResize);

      function drawSquad(box) {
        if (!data.squad) {
          box.innerHTML = M.spinner();
          var tid = MT.teamId(team), api = MT.apiId(team);
          Promise.all([MT.squad(season, tid).catch(function () { return null; }), api ? MT.nextAbsences(season, api) : null]).then(function (r) {
            if (!ctx.alive()) return;
            data.squad = r[0] || 'fail'; data.abs = r[1] && r[1].list.length ? r[1].list : [];
            if (st.tab === 1) drawList();
          });
          return;
        }
        if (data.squad === 'fail') { box.innerHTML = MT.info('Kadro bilgisi bulunamadı: bu takımın oyuncu verisi henüz yok ya da internet bağlantısı kesik.'); return; }
        box.innerHTML = MT.squadHtml(data.squad, data.abs || []);
      }

      // dokunuşlar
      el.addEventListener('click', function (e) {
        var rc = e.target.closest('.tsrk');
        if (rc && data.rankPts) {
          var r = rc.getBoundingClientRect(), w = r.width - 28 - 8, n = data.rankPts.length;
          st.rankSel = Math.max(0, Math.min(n - 1, Math.round((e.clientX - r.left - 28) / (w / (n - 1)))));
          return drawRank();
        }
        var t = e.target.closest('button'); if (!t || !el.contains(t)) return;
        if (t.classList.contains('tstar')) return toggleFav();
        if (t.classList.contains('coach')) return M.go('td', data.coach, team);
        if (t.hasAttribute('data-tribune')) return M.go('tribun', team);
        if (t.hasAttribute('data-tab')) {
          var i = +t.getAttribute('data-tab'); if (i === st.tab) return;
          st.tab = i;
          M.$$('[data-tab]', el).forEach(function (b) { b.classList.toggle('on', +b.getAttribute('data-tab') === i); });
          drawList(); return;
        }
        if (t.hasAttribute('data-filt')) {
          var ms = data.matches, groups = {};
          ms.forEach(function (m) { (groups[m.comp] = groups[m.comp] || []).push(m); });
          var codes = Object.keys(groups).sort(function (a, b) { return M.comp(a).ordinal - M.comp(b).ordinal; });
          M.dropdown(t, [{ text: 'Tümü (' + ms.length + ')', html: '<span' + (!st.only ? ' style="font-weight:700"' : '') + '>Tümü (' + ms.length + ')</span>', fn: function () { st.only = null; drawList(); } }].concat(codes.map(function (c) {
            return { html: (M.logosOn() ? '<img class="crest" style="width:22px;height:22px" src="' + M.leagueLogo(M.comp(c).apiId) + '" alt="" onerror="this.style.visibility=\'hidden\'">' : '') + '<span' + (st.only === c ? ' style="font-weight:700"' : '') + '>' +
              M.esc(M.comp(c).title.replace(/^UEFA /, '') + ' (' + groups[c].length + ')') + '</span>', fn: function () { st.only = c; drawList(); } };
          })));
          return;
        }
        if (t.classList.contains('chd')) {
          var code = t.getAttribute('data-c'), g = t.parentNode, closing = !st.closed[code];
          if (closing) st.closed[code] = 1; else delete st.closed[code];
          g.classList.toggle('closed', closing);
          M.$('.chev', t).classList.toggle('cl', closing);
          return;
        }
        if (t.classList.contains('srow')) {
          var k = t.getAttribute('data-k'), m = data.matches.filter(function (x) { return x.key === k; })[0];
          if (m) MT.openMatch(m);
          return;
        }
        if (t.hasAttribute('data-pid')) return M.go('oyuncu', t.getAttribute('data-pid'), season, MT.teamId(team));
      });
      function toggleFav() {
        var S = window.SantraSync, name = MT.display(team);
        if (!S) return;
        var on = !S.isTeam(team);
        S.toggleTeam(team, MT.apiId(team)).then(function (r) {
          if (r && r.error) M.toast(r.error);
          else M.toast(on ? name + ' favori takımlarına eklendi: maçlarının bildirimleri hep açık, ilk 11 açıklanınca da haber verilir.' : name + ' favori takımlarından çıkarıldı.');
          if (ctx.alive()) drawStar();
        });
        drawStar();
        var b = M.$('.tstar', el); if (b) { b.classList.add('pop'); if (navigator.vibrate) try { navigator.vibrate(12); } catch (e) {} }
      }
      return ready;
    },
  });

  // ---------------------------------------------------------------- kadro (PlayerPage.kt squadItems)
  var GROUP_TITLES = ['Kaleciler', 'Defans', 'Orta saha', 'Forvet'], GROUP_SINGULAR = ['Kaleci', 'Defans', 'Orta saha', 'Forvet'];
  MT.squadHtml = function (sq, absences) {
    var all = sq.players;
    if (!all.length) return MT.info('Bu takımın kadro bilgisi yok.');
    var current = all.filter(function (p) { return !p.left; });
    function order(a, b) { return b.minutes - a.minutes || (a.name < b.name ? -1 : a.name > b.name ? 1 : 0); }
    var absent = {};
    absences.forEach(function (a) { absent[a.id] = a; });
    var h = '';
    if (current.some(function (p) { return p.apps > 0; })) h += highlights(current);
    for (var gi = 0; gi < 4; gi++) {
      var list = current.filter(function (p) { return p.group === gi; }).sort(order);
      if (list.length) h += group(GROUP_TITLES[gi], list, absent);
    }
    var gone = all.filter(function (p) { return p.left; }).sort(order);
    if (gone.length) h += group('Bu sezon oynayıp ayrılanlar', gone, absent);
    return h;
  };
  function maxBy(list, f) { var b = null; list.forEach(function (p) { if (!b || f(p, b) > 0) b = p; }); return b; }
  function highlights(players) {
    var tiles = [];
    var g = maxBy(players.filter(function (p) { return p.goals > 0; }), function (a, b) { return a.goals - b.goals || b.minutes - a.minutes; });
    if (g) tiles.push(['En golcü', g, g.goals + ' gol']);
    var a = maxBy(players.filter(function (p) { return p.assists > 0; }), function (a, b) { return a.assists - b.assists || b.minutes - a.minutes; });
    if (a) tiles.push(['En çok asist', a, a.assists + ' asist']);
    var m = maxBy(players, function (a, b) { return a.minutes - b.minutes; });
    if (m && m.minutes > 0) tiles.push(['En çok süre', m, m.minutes + ' dk']);
    if (!tiles.length) return '';
    return '<div class="sqtop">' + tiles.map(function (t) {
      var p = t[1];
      return '<button type="button" class="sc tile" data-pid="' + M.esc(p.id) + '"><span class="l">' + t[0] + '</span>' +
        MT.avatar(p.photo, p.no || MT.initials(p.name), 48, { bg: 'var(--secondary-container)', fg: 'var(--on-secondary-container)', ring: 'var(--primary)' }) +
        '<span class="n ell">' + M.esc(p.short && p.short.length < p.name.length ? p.short : p.name) + '</span><span class="v">' + t[2] + '</span></button>';
    }).join('') + '</div>';
  }
  function group(title, list, absent) {
    return '<div class="sc sqg"><div class="gh"><span class="f1">' + M.esc(title) + '</span><span class="c">Maç</span><span class="c">Gol</span><span class="c">Asist</span></div>' +
      list.map(function (p) { return row(p, absent[p.id]); }).join('') + '</div>';
  }
  function row(p, ab) {
    var col = ab ? MT.absenceStyle(ab)[1] : null;
    var sub = [];
    if (p.no && p.photo) sub.push('#' + p.no);
    var pl = MT.position(p.pos); if (pl && pl !== GROUP_SINGULAR[p.group]) sub.push(pl);
    if (p.age) sub.push(p.age + ' yaş');
    var nt = MT.nation(p.nation); if (nt) sub.push(nt);
    return '<button type="button" class="sqr' + (ab ? ' ab' : '') + '" data-pid="' + M.esc(p.id) + '"' + (col ? ' style="--ab:' + col + '"' : '') + '>' +
      '<span class="av">' + MT.avatar(p.photo, p.no || MT.initials(p.name), 36, { bg: 'var(--secondary-container)', fg: 'var(--on-secondary-container)', ring: col }) +
      (col ? '<i class="mk" style="background:' + col + '">' + (ab.doubtful ? '?' : '!') + '</i>' : '') + '</span>' +
      '<span class="f1 col"><span class="row"><span class="nm ell">' + M.esc(p.name) + '</span>' + (ab ? MT.absenceChip(ab) : '') + '</span>' +
      (ab ? '<span class="rs ell">' + M.esc(ab.reasonTr) + '</span>' : '') +
      (sub.length ? '<span class="psub ell">' + M.esc(sub.join(' · ')) + '</span>' : '') + '</span>' +
      [p.apps, p.goals, p.assists].map(function (v) { return '<span class="c' + (v > 0 ? ' on' : '') + '">' + v + '</span>'; }).join('') + '</button>';
  }
})();
