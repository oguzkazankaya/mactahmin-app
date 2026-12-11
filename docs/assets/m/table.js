// Puan durumları (ui/Table.kt StandingsPage, ui/LeadersCard.kt): üstte tek yarışma seçici (CompPicker: Ligler / Avrupa
// / Milli takımlar grupları), Avrupa kupalarında "Lig aşaması / Turnuva ağacı", milli turnuvalarda "Gruplar / Eleme turları"
// sekmeleri, yerel kupalarda yalnızca turnuva ağacı,
// puan tablosu (bölge renkleri, reyting, canlı "şu an bitse"), krallıklar. Üst çubukta favori lig yıldızı.
// Adres: #/puan/<yarışma kodu> (argümansız: son açılan lig, yoksa Süper Lig).
(function () {
  'use strict';
  var esc = M.esc;
  // uygulamadaki vm.lastTableComp: oturum boyunca son açılan lig / Avrupa kupası
  var lastComp = null;

  function codeOf(p) { return p.args[0] || lastComp || 'T1'; }
  function isCup(c) { return c.kind === 'cup'; }
  /** Competition.label: "bayrak Ülke - Lig" (Avrupa kupasında yalnızca ad) */
  function label(c) { return c.country ? c.flag + ' ' + c.country + ' - ' + c.title : c.title; }

  // ---------------------------------------------------------------- favori lig (SantraSync; yoksa bu tarayıcıda)
  var FK = 'santra-fav-ligler';
  function favOn(code) {
    if (window.SantraSync) return window.SantraSync.isComp(code);
    try { var l = JSON.parse(localStorage.getItem(FK) || 'null'); return !!(l && l.c && l.c.indexOf(code) >= 0); } catch (e) { return false; }
  }
  function favToggle(code) {
    if (window.SantraSync) return window.SantraSync.toggleComp(code);
    var l = { c: [], at: 0 };
    try { l = JSON.parse(localStorage.getItem(FK) || 'null') || l; } catch (e) {}
    var i = l.c.indexOf(code); if (i >= 0) l.c.splice(i, 1); else l.c.push(code);
    l.at = Date.now();
    try { localStorage.setItem(FK, JSON.stringify(l)); } catch (e) {}
    return i < 0;
  }
  function starAction(code, pop) {
    var on = favOn(code);
    return {
      html: '<button type="button" class="ib pt-star' + (on ? ' on' : '') + (pop ? ' pop' : '') + '" aria-label="' + (on ? 'Favorilerden çıkar' : 'Favorilerime ekle') + '">' + M.icon(on ? 'star' : 'starO') + '</button>',
      on: function () {
        favToggle(code);
        if (navigator.vibrate) try { navigator.vibrate(12); } catch (e) {}
        var e = M.stack[M.stack.length - 1];
        if (e && e.ctx) e.ctx.setActions([starAction(code, true)]);
      },
    };
  }

  // ---------------------------------------------------------------- reytingler (bültendeki maçların homeElo / awayElo)
  // Takımın sıradaki maçındaki reyting = güncel reyting (maç oynanmadan değişmez); sıradaki maçı yoksa son maçınınki.
  function ratings(code, euro) {
    // önce bülten üreticisinin yazdığı reytingler (data/bulletin/ratings.json, uygulamayla aynı): lig tablosunda lig,
    // Avrupa tablosunda Avrupa reytingi; dosya yoksa bültendeki maçlardan
    return M.json('data/bulletin/ratings.json', { maxAge: 300e3 }).then(function (all) {
      var out = {}, k = euro ? 'e' : 'l';
      Object.keys(all || {}).forEach(function (t) { if (all[t][k] != null) out[t] = all[t][k]; });
      return Object.keys(out).length ? out : ratingsFromDays(code, euro);
    }, function () { return ratingsFromDays(code, euro); });
  }
  function ratingsFromDays(code, euro) {
    return M.bulletin.index().then(function (ix) {
      var days = (ix && ix.days || []).map(function (d) { return d.date; });
      return Promise.all(days.map(function (d) { return M.bulletin.day(d).catch(function () { return null; }); }));
    }).then(function (all) {
      var now = Date.now(), next = {}, last = {};
      all.forEach(function (day) {
        (day && day.matches || []).forEach(function (m) {
          var same = m.comp === code;
          if (!same && !(euro && M.comp(m.comp).euro)) return;
          var t = new Date(m.kickoff).getTime();
          [[m.homeRaw, m.homeElo], [m.awayRaw, m.awayElo]].forEach(function (x) {
            if (x[0] == null || x[1] == null) return;
            // aynı yarışmanın maçı öncelikli (Avrupa reytingi üç kupada ortak)
            var w = same ? 0 : 1;
            if (!m.played && t >= now - 3 * 3600e3) {
              var n = next[x[0]];
              if (!n || w < n.w || (w === n.w && t < n.t)) next[x[0]] = { t: t, v: x[1], w: w };
            } else {
              var l = last[x[0]];
              if (!l || w < l.w || (w === l.w && t > l.t)) last[x[0]] = { t: t, v: x[1], w: w };
            }
          });
        });
      });
      var out = {};
      Object.keys(last).forEach(function (k) { out[k] = last[k].v; });
      Object.keys(next).forEach(function (k) { out[k] = next[k].v; });
      return out;
    });
  }

  // ---------------------------------------------------------------- canlı tablo (core/Live.kt LiveTable)
  // Oynanmakta olan (ya da bitmiş ama veriye henüz girmemiş) maçlar "şu an bitse" gibi işlenir.
  var H2H = { T1: 1, SP1: 1, I1: 1, T2: 1, SP2: 1, I2: 1 };
  function liveCandidates(code, euro) {
    var today = M.date.today(), ds = [];
    for (var i = 4; i >= 0; i--) ds.push(M.date.shift(today, -i));
    return M.bulletin.index().then(function (ix) {
      var have = {}; (ix && ix.days || []).forEach(function (d) { have[d.date] = 1; });
      return Promise.all(ds.filter(function (d) { return have[d]; }).map(function (d) { return M.bulletin.day(d).catch(function () { return null; }); }));
    }).then(function (all) {
      var now = Date.now(), out = [];
      all.forEach(function (day) {
        (day && day.matches || []).forEach(function (m) {
          if (m.comp !== code || m.played || new Date(m.kickoff).getTime() > now) return;
          if (euro && !/^Lig Aşaması/.test(m.stage || '')) return;
          out.push(m);
        });
      });
      return out;
    });
  }
  function fetchLive(code, ms) {
    var sb = M.sb();
    if (!sb || !ms.length) return Promise.resolve({});
    var days = {};
    ms.forEach(function (m) { var d = M.date.ymd(m.kickoff); days[d] = days[M.date.shift(d, -1)] = days[M.date.shift(d, 1)] = 1; });
    return sb.from('live_fx_v').select('id,comp,state,home_id,away_id,home_name,away_name,home_score,away_score,kickoff')
      .eq('comp', code).in('day', Object.keys(days)).then(function (r) {
        var rows = (r && r.data) || [], out = {};
        ms.forEach(function (m) {
          var ko = new Date(m.kickoff).getTime();
          var x = rows.filter(function (x) { return m.ha && m.aa && x.home_id === m.ha && x.away_id === m.aa && Math.abs(new Date(x.kickoff).getTime() - ko) <= 2 * 864e5; })[0];
          if (x && x.state && x.state !== 'pre' && x.home_score != null && x.away_score != null) out[m.key] = x;
        });
        return out;
      }).catch(function () { return {}; });
  }
  function baseLines(cd) {
    var rows = cd.rows || cd.table || [];
    return rows.map(function (r, i) {
      return { team: r.raw, name: r.team, logo: r.logo, p: r.p, w: r.w, d: r.d, l: r.l, gf: r.gf, ga: r.ga, ded: r.ded || 0,
        base: cd.rows ? i + 1 : r.rank, live: false, zone: r.zone };
    });
  }
  function pts(l) { return 3 * l.w + l.d - l.ded; }
  function applyLive(base, ms, live, h2h) {
    var map = {}; base.forEach(function (l) { map[l.team] = Object.assign({}, l); });
    var any = false;
    ms.forEach(function (m) {
      var s = live[m.key]; if (!s) return;
      [[m.homeRaw, s.home_score, s.away_score], [m.awayRaw, s.away_score, s.home_score]].forEach(function (x) {
        var r = map[x[0]]; if (!r) return;
        var f = x[1], a = x[2];
        r.p++; r.w += f > a ? 1 : 0; r.d += f === a ? 1 : 0; r.l += f < a ? 1 : 0; r.gf += f; r.ga += a; r.live = true; any = true;
      });
    });
    if (!any) return base;
    return base.map(function (l) { return map[l.team]; }).sort(function (a, b) {
      var d = pts(b) - pts(a); if (d) return d;
      if (!h2h) { d = (b.gf - b.ga) - (a.gf - a.ga); if (d) return d; d = b.gf - a.gf; if (d) return d; }
      return a.base - b.base;
    });
  }

  // ---------------------------------------------------------------- tablo (LeagueTable)
  function signed(n) { return n > 0 ? '+' + n : String(n); }
  function zoneColor(c, cd, rank, l) {
    if (c.domestic) {
      if (!l.zoneCode) return 'transparent';
      var z = (cd.zones || []).filter(function (z) { return z.code === l.zoneCode; })[0];
      return z ? z.color : 'transparent';
    }
    return rank <= 8 ? 'var(--win)' : rank <= 24 ? '#3F88C5' : 'transparent';
  }
  // puan tablosu sütunları (Table.kt STAT_COLS): O, G, B, M, AV, P
  var STAT_HD = '<span class="o">O</span><span class="wdl">G</span><span class="wdl">B</span><span class="wdl">M</span><span class="av">AV</span><span class="p">P</span>';
  function statCells(p, w, d, l, gd, pt) {
    return '<span class="o">' + p + '</span><span class="wdl">' + w + '</span><span class="wdl">' + d + '</span><span class="wdl">' + l + '</span>' +
      '<span class="av">' + signed(gd) + '</span><span class="p">' + pt + '</span>';
  }
  function tableHtml(c, cd, lines, elo) {
    if (!lines.length) return '<div class="t-bm">Bu sezon için puan durumu henüz yok.</div>';
    var anyLive = lines.some(function (l) { return l.live; });
    // bölge sıraya bağlı: canlı sıralamada da yeni sıranın bölgesi (Zones.of(comp, rank, n))
    var zoneByRank = {};
    if (c.domestic) (cd.rows || []).forEach(function (r, i) { zoneByRank[i + 1] = r.zone; });
    var h = '<div class="pt-tbl"><div class="pt-hd t-lm"><span class="rk">#</span><span class="f1">Takım (Reyting)</span>' + STAT_HD + '</div><hr class="pt-dv">';
    lines.forEach(function (l, i) {
      var rank = i + 1;
      l.zoneCode = zoneByRank[rank];
      var e = elo && elo[l.team];
      h += '<button type="button" class="pt-r" data-team="' + esc(l.team) + '">' +
        '<span class="rk"><i style="background:' + zoneColor(c, cd, rank, l) + '"></i><span class="n">' + rank + '</span>' +
        (rank < l.base ? '<span class="mv up">▲</span>' : rank > l.base ? '<span class="mv dn">▼</span>' : '') + '</span>' +
        M.crest(l.team, 16, l.logo) +
        '<span class="nm"><span class="t"><span class="tn ell" data-fit="' + esc(l.team) + '">' + esc(l.name || M.team(l.team)) + '</span>' + (e != null ? '<small> (' + Math.round(e) + ')</small>' : '') + '</span>' +
        (l.ded ? '<span class="ded">−' + l.ded + ' puan ceza</span>' : '') + '</span>' +
        statCells(l.p, l.w, l.d, l.l, l.gf - l.ga, pts(l)) + '</button>';
    });
    h += '<div class="sp4" style="height:6px"></div>';
    if (c.domestic && (cd.zones || []).length) {
      h += '<div class="pt-zl">' + cd.zones.map(function (z) {
        return '<span><i style="background:' + esc(z.color) + '"></i>' + esc(z.label) + '</span>';
      }).join('') + '</div><div class="pt-note" style="padding-top:4px">' + esc(cd.zoneNote || '') + '</div><div class="sp4"></div>';
    }
    h += '<div class="pt-note">' + (anyLive ? 'Canlı: oynanmakta olan maçlar "şu an bitse" gibi işlendi; ▲/▼ sıra değişimi. ' : '') +
      (c.domestic ? 'Parantez içindeki sayı lig reytingidir.' : 'Yeşil: doğrudan Son 16, mavi: play-off. Parantez içi Avrupa reytingidir.') + '</div></div>';
    return h;
  }

  // ---------------------------------------------------------------- iç saha / deplasman + lig istatistikleri (Table.kt SplitTable / LeagueStatsCard)
  /** tables.json satırlarından veri adı -> { görünen ad, logo } */
  function teamInfo(cd) { var o = {}; (cd.rows || []).forEach(function (r) { o[r.raw] = { name: r.team, logo: r.logo }; }); return o; }
  function splitHtml(cd, home) {
    var rows = (home ? cd.home : cd.away) || [], info = teamInfo(cd);
    if (!rows.length) return '<div class="t-bm">Bu sezon için puan durumu henüz yok.</div>';
    // satır: [veri adı, O, G, B, M, atılan, yenilen]
    var h = '<div class="pt-tbl"><div class="pt-hd t-lm"><span class="rk">#</span><span class="f1">Takım</span>' + STAT_HD + '</div><hr class="pt-dv">';
    rows.forEach(function (r, i) {
      var t = info[r[0]] || {};
      h += '<button type="button" class="pt-r" data-team="' + esc(r[0]) + '"><span class="rk"><i></i><span class="n">' + (i + 1) + '</span></span>' +
        M.crest(r[0], 16, t.logo) + '<span class="nm"><span class="t"><span class="tn ell" data-fit="' + esc(r[0]) + '">' + esc(t.name || M.team(r[0])) + '</span></span></span>' +
        statCells(r[1], r[2], r[3], r[4], r[5] - r[6], r[2] * 3 + r[3]) + '</button>';
    });
    return h + '<div class="sp4" style="height:6px"></div><div class="pt-note">' +
      (home ? 'Yalnızca takımların kendi sahasındaki lig maçları.' : 'Yalnızca takımların deplasmandaki lig maçları.') + '</div></div>';
  }
  function dec1(x) { return M.num(x, 1); }
  function pctOf(n, of) { return '%' + (of ? Math.round(100 * n / of) : 0); }
  function statsHtml(cd) {
    var s = cd.stats;
    if (!s || !s.n) return '';
    var info = teamInfo(cd);
    function tile(l, v) { return '<div class="ls-t"><span class="l">' + esc(l) + '</span><span class="v">' + esc(v) + '</span></div>'; }
    var b = '<div class="ls-in"><div class="ls-ts">' + tile('Gol / maç', dec1(s.g / s.n)) +
      (s.cn ? tile('Korner / maç', dec1(s.c / s.cn)) : '') + (s.kn ? tile('Sarı kart / maç', dec1(s.y / s.kn)) : '') + '</div>';
    var parts = [['Ev sahibi', s.hw, 'h'], ['Beraberlik', s.d, 'd'], ['Deplasman', s.aw, 'a']];
    b += '<div class="ls-res"><div class="tt">Maç sonuçları</div><div class="bar">' + parts.filter(function (p) { return p[1] > 0; }).map(function (p) { return '<i class="' + p[2] + '" style="flex:' + p[1] + ' 1 0"></i>'; }).join('') + '</div>' +
      '<div class="lg">' + parts.map(function (p) { return '<span><i class="' + p[2] + '"></i>' + p[0] + ' ' + pctOf(p[1], s.n) + '</span>'; }).join('') + '</div></div>';
    [['3 ve üzeri gollü maçlar', s.o3], ['İki takımın da gol attığı maçlar', s.bs], ['Golsüz biten maçlar', s.nil]].forEach(function (x) {
      b += '<div class="ls-sh"><div class="r"><span class="f1 ell">' + esc(x[0]) + '</span><span class="v">' + x[1] + ' maç · ' + pctOf(x[1], s.n) + '</span></div>' +
        '<div class="tr"><i style="width:' + (s.n ? Math.min(100, 100 * x[1] / s.n) : 0) + '%"></i></div></div>';
    });
    if (s.kn && s.r) b += '<div class="ls-nt">Bu sezon ' + s.r + ' kırmızı kart gösterildi.</div>';
    b += '</div>';
    if ((s.lead || []).length) {
      b += '<div class="ls-th">Takımlar</div>' + s.lead.map(function (l, i) {
        var t = info[l[2]] || {};
        return (i ? '<hr class="ls-dv">' : '') + '<button type="button" class="ls-ld" data-team="' + esc(l[2]) + '">' + M.crest(l[2], 22, t.logo) +
          '<span class="f1 col"><span class="lb ell">' + esc(l[1]) + '</span><span class="tn ell" data-fit="' + esc(l[2]) + '">' + esc(t.name || M.team(l[2])) + '</span></span>' +
          '<span class="v">' + esc(l[3]) + '</span></button>';
      }).join('');
    }
    return '<div style="height:12px"></div>' + M.section('Lig istatistikleri', b, { pad: 14, trailing: s.n + ' maç', cls: 'ls', flush: true });
  }

  // ---------------------------------------------------------------- turnuva ağacı (CupTree)
  var ORDER = ['league-phase', 'preliminary-round', 'qualifying-round', 'first-round', 'second-round', 'third-round',
    'fourth-round', 'fifth-round', 'sixth-round', 'seventh-round', 'eighth-round', 'round-of-64', 'round-of-32', 'knockout-round-playoffs', 'round-of-16', 'quarterfinals',
    'semifinals', 'third-place', 'final', 'playoffs', 'playoff-semifinals', 'playoff-final'];
  var GROUP = 'group-';
  function order(s) { if (s.indexOf('group-') === 0) return ORDER.indexOf('eighth-round') + 1; var i = ORDER.indexOf(s); return i < 0 ? 99 : i; }
  var HALF = [1, 8, 4, 5, 2, 7, 3, 6];

  function projectedTree(at) {
    function lab(rk) { var a = rk % 2 === 1 ? rk : rk - 1; return a + './' + (a + 1) + '.'; }
    function pair(rk) { var a = rk % 2 === 1 ? rk : rk - 1; return { text: (at[a] || '') + ' / ' + (at[a + 1] || ''), sub: lab(rk) }; }
    function tbd(t, s) { return { text: t, sub: s, tbd: true }; }
    var rounds = [
      ['Play-off', HALF.map(function (s) { return [pair(17 - s), pair(16 + s)]; })],
      ['Son 16', HALF.map(function (s) { return [pair(s), tbd('Play-off galibi', lab(17 - s) + ' – ' + lab(16 + s))]; })],
      ['Çeyrek Final', [0, 2, 4, 6].map(function (i) { return [tbd('Galip', lab(HALF[i]) + ' tarafı'), tbd('Galip', lab(HALF[i + 1]) + ' tarafı')]; })],
      ['Yarı Final', [0, 4].map(function (i) { return [tbd('Galip', lab(HALF[i]) + ' – ' + lab(HALF[i + 1])), tbd('Galip', lab(HALF[i + 2]) + ' – ' + lab(HALF[i + 3]))]; })],
      ['Final', [[tbd('Galip', '1. yarı'), tbd('Galip', '2. yarı')]]],
    ];
    function slot(s) { return '<div class="sl"><span class="tx' + (s.tbd ? ' tbd' : '') + '">' + esc(s.text) + '</span>' + (s.sub ? '<span class="sb t-ls">' + esc(s.sub) + '</span>' : '') + '</div>'; }
    return '<div class="pt-proj">' + rounds.map(function (r) {
      return '<div class="cl"><div class="ct t-ll">' + esc(r[0]) + '</div><div class="bx">' + r[1].map(function (b) {
        return '<div class="mb">' + slot(b[0]) + '<hr class="pt-dv">' + slot(b[1]) + '</div>';
      }).join('') + '</div></div>';
    }).join('') + '</div><div class="pt-note t-bs" style="margin-top:10px">Lig aşaması şu an bitse oluşacak ağaç. "/" ile ayrılan takımlar kurada birbirinin yerine gelebilir ' +
      '(ör. 9./10. – 23./24.). Eleme turları başlayınca gerçek eşleşmeler gösterilir. Yana kaydırabilirsin.</div>';
  }

  function tieTeam(name, raw, logo, goals, winner, won) {
    return '<div class="tt" data-team="' + esc(raw) + '">' + M.crest(raw, 18, logo) + '<span class="nm ell' + (won ? ' won' : '') + (winner && !won ? ' lost' : '') + '">' + esc(name) + '</span>' +
      '<span class="g' + (won ? ' won' : '') + '">' + (goals == null ? '' : goals) + '</span></div>';
  }
  function tieHtml(t) {
    var legs;
    if (t.legs.length === 1) {
      var m = t.legs[0];
      legs = m.hg != null ? M.date.dayMonth(m.kickoff) : M.date.dayMonth(m.kickoff) + ' · ' + M.date.hm(m.kickoff);
    } else {
      legs = t.legs.map(function (m) {
        var sc = m.hg != null && m.ag != null ? m.hg + '-' + m.ag : '';
        return M.date.dayMonth(m.kickoff) + ': ' + [m.home, sc, m.away].filter(Boolean).join(' ');
      }).join('\n');
    }
    // tur atlama olasılığı (probA) gösterilmez: maçın olasılık yüzdeleri kullanıcıya gösterilmez (kullanıcı kuralı)
    return '<div class="pt-tie">' + tieTeam(t.a, t.rawA, t.logoA, t.ga, t.winner, t.winner === 'a') + '<div style="height:4px"></div>' +
      tieTeam(t.b, t.rawB, t.logoB, t.gb, t.winner, t.winner === 'b') + '<div class="pt-lg t-ls">' + esc(legs) + '</div></div>';
  }
  function groupTable(g) {
    return '<div class="pt-grp"><div class="gh"><span class="f1 t-ll w6">' + esc(g.name) + '</span>' + STAT_HD.replace(/class="/g, 'class="t-lm ') + '</div>' +
      g.rows.map(function (r) {
        var gd = r.gf - r.ga;
        return '<div class="gr" data-team="' + esc(r.raw) + '"><span class="rk">' + r.rank + '</span>' + M.crest(r.raw, 16, r.logo) +
          '<span class="nm ell" data-fit="' + esc(r.raw) + '">' + esc(r.team) + '</span>' + statCells(r.p, r.w, r.d, r.l, gd, r.pts) + '</div>';
      }).join('') + '</div>';
  }
  function chevron(closed) { return '<span class="pt-chev' + (closed ? ' cl' : '') + '">' + M.icon('up') + '</span>'; }
  /** RealBracket: tur tur eşleşmeler; collapsible: yalnızca bir tur açık (varsayılan en son tur) */
  function bracketHtml(ties, collapsible, groups, open) {
    var keys = [], by = {};
    ties.forEach(function (t) { if (!by[t.stage]) { by[t.stage] = []; keys.push(t.stage); } by[t.stage].push(t); });
    if (groups.length) {
      keys.push(GROUP);
      keys.sort(function (a, b) { return (b === GROUP ? order('group-x') : order(b)) - (a === GROUP ? order('group-x') : order(a)); });
    }
    return '<div class="pt-br">' + keys.map(function (st) {
      var shown = !collapsible || open === st;
      var list = by[st] || [];
      if (st === GROUP) {
        return '<div class="rh' + (collapsible ? ' tap' : '') + '" data-round="' + GROUP + '"><span class="f1 t-ts w7 c-pri">Grup aşaması</span>' +
          (collapsible ? '<span class="t-lm c-var">' + groups.length + ' grup</span>' + chevron(!shown) : '') + '</div>' +
          (shown ? groups.map(groupTable).join('') : '');
      }
      return '<div class="rh' + (collapsible ? ' tap' : '') + '" data-round="' + esc(st) + '"><span class="f1 t-ts w7 c-pri">' + esc(list[0].stageLabel) + '</span>' +
        (collapsible ? '<span class="t-lm c-var">' + list.length + ' eşleşme</span>' + chevron(!shown) : '') + '</div>' +
        (shown ? list.map(tieHtml).join('') : '');
    }).join('') + '</div>';
  }

  // ---------------------------------------------------------------- krallıklar (LeadersCard)
  function stat(l, k) { return +l[k] || 0; }
  var CATS = [
    ['GOALS', 'Gol', 'Gol krallığı', 25, function (l) { return stat(l, 'Goals'); }, function (l) { return stat(l, 'Assists'); }, function (l) { return stat(l, 'Assists') > 0 ? stat(l, 'Assists') + ' asist' : null; }],
    ['ASSISTS', 'Asist', 'Asist krallığı', 25, function (l) { return stat(l, 'Assists'); }, function (l) { return stat(l, 'Goals'); }, function (l) { return stat(l, 'Goals') > 0 ? stat(l, 'Goals') + ' gol' : null; }],
    ['RATING', 'Puan', 'En yüksek puan ortalaması', 15, function (l) { return parseFloat(l.Rating) || 0; }, function (l) { return stat(l, 'Rated'); }, function (l) { return stat(l, 'Rated') < stat(l, 'Games') ? stat(l, 'Rated') + ' maçta puan' : null; }],
    ['SHOTS', 'Şut', 'En çok şut', 15, function (l) { return stat(l, 'Shots'); }, function (l) { return stat(l, 'OnTarget'); }, function (l) { return stat(l, 'OnTarget') + ' isabetli'; }],
    ['KEY', 'Kilit pas', 'En çok kilit pas', 15, function (l) { return stat(l, 'KeyPasses'); }, function (l) { return stat(l, 'Assists'); }, function (l) { return stat(l, 'Assists') > 0 ? stat(l, 'Assists') + ' asist' : null; }],
    ['TACKLES', 'Top kapma', 'Top kapma + araya girme', 15, function (l) { return stat(l, 'Tackles'); }, function () { return 0; }, function () { return null; }],
    ['DRIBBLES', 'Çalım', 'En çok başarılı çalım', 15, function (l) { return stat(l, 'Dribbles'); }, function () { return 0; }, function () { return null; }],
    ['SAVES', 'Kurtarış', 'En çok kurtarış', 15, function (l) { return stat(l, 'Saves'); }, function () { return 0; }, function () { return null; }],
    ['CARDS', 'Kart', 'En çok sarı kart', 15, function (l) { return stat(l, 'Yellow'); }, function (l) { return stat(l, 'Red'); }, function (l) { return stat(l, 'Red') > 0 ? stat(l, 'Red') + ' kırmızı' : null; }],
  ].map(function (a) { return { name: a[0], chip: a[1], title: a[2], top: a[3], value: a[4], second: a[5], note: a[6] }; });

  /** Güncel sezon kodu ("2627"): Temmuz'dan itibaren yeni sezon */
  function season() {
    var d = M.date.today(), y = +d.slice(2, 4), mo = +d.slice(5, 7);
    var a = mo >= 7 ? y : y - 1;
    return ('0' + a).slice(-2) + ('0' + (a + 1)).slice(-2);
  }
  /** teams.csv: veri kimliği -> veri adı (Engine.teamById) */
  var teamsP = null;
  function teams() {
    if (!teamsP) teamsP = M.text('data/teams.csv').then(function (t) {
      var byId = {};
      M.csv(t).forEach(function (r) {
        var id = r.Id; if (!id) return;
        var known = (r.Comps || '').split('|').some(function (c) { return c && M.comp(c).kind === 'league'; });
        if (!byId[id] || (known && !byId[id].known)) byId[id] = { name: r.Name, known: known };
      });
      var out = {}; Object.keys(byId).forEach(function (k) { out[k] = byId[k].name; });
      return out;
    }).catch(function () { teamsP = null; return {}; });
    return teamsP;
  }
  function initials(name) {
    var w = String(name).split(/[ -]/).filter(function (x) { return x && /\p{L}/u.test(x.charAt(0)); });
    var s = !w.length ? '' : w.length === 1 ? w[0].slice(0, 2) : w[0].charAt(0) + w[w.length - 1].charAt(0);
    return s.toLocaleUpperCase('en');
  }
  /** PlayerAvatar: fotoğraf (yoksa baş harfler); ring: halka rengi */
  function avatar(id, name, size, ring) {
    var lb = initials(name), bw = Math.max(1.5, size / 22);
    return '<span class="pt-avt" style="width:' + size + 'px;height:' + size + 'px' + (ring ? ';border:' + bw + 'px solid ' + ring + ';padding:' + bw + 'px' : '') + '">' +
      '<span class="in"><span class="ab" style="font-size:' + (size * (lb.length >= 3 ? 0.30 : 0.38)).toFixed(1) + 'px">' + esc(lb) + '</span>' +
      (id && M.photosOn() ? '<img alt="" loading="lazy" src="https://media.api-sports.io/football/players/' + encodeURIComponent(id) + '.png" onload="this.parentNode.classList.add(\'ok\')" onerror="this.remove()">' : '') + '</span></span>';
  }
  function leadersHtml(list, st, byId) {
    var cats = CATS.filter(function (c) { return list.some(function (l) { return c.value(l) > 0; }); });
    var cat = cats.filter(function (c) { return c.name === st.cat; })[0] || CATS[0];
    var sorted = list.filter(function (l) { return cat.value(l) > 0; }).sort(function (a, b) {
      return (cat.value(b) - cat.value(a)) || (cat.second(b) - cat.second(a)) || (stat(a, 'Minutes') - stat(b, 'Minutes'));
    });
    var ranked = sorted.length > cat.top ? sorted.filter(function (l) { return cat.value(l) >= cat.value(sorted[cat.top - 1]); }) : sorted;
    var h = '<div class="sc pt-ld"><div class="lt">' + esc(cat.title) + '</div><div class="lc">' +
      (cats.length ? cats : CATS.slice(0, 2)).map(function (c) { return M.chip(c.chip, { on: c === cat, attrs: ' data-cat="' + c.name + '"' }); }).join('') + '</div><div class="lbd">';
    if (!ranked.length) return h + '<div class="t-bm">Bu yarışmada henüz kayıt yok.</div></div></div>';
    var shown = st.all ? ranked : ranked.slice(0, 10), prev = -1, rank = 0;
    shown.forEach(function (p, i) {
      var v = cat.value(p);
      if (v !== prev) { rank = i + 1; prev = v; }
      var team = byId[p.Team], top = rank === 1, note = cat.note(p);
      var val = cat.name === 'RATING' ? M.num(p.Rating, 2) : String(v);
      if (i > 0) h += '<hr class="pt-dv soft">';
      h += '<button type="button" class="pr" data-player="' + esc(p.Player) + '">' +
        '<span class="rk' + (top ? ' pt-top' : '') + '">' + (i > 0 && rank !== i + 1 ? '' : rank) + '</span>' +
        avatar(p.Player, p.Name, 36, top ? 'var(--primary)' : null) +
        '<span class="f1 col"><span class="nm ell">' + esc(p.Name) + '</span><span class="pt-sub">' + (team ? M.crest(team, 14) : '') +
        '<span class="ell">' + esc([team ? M.team(team) : null, stat(p, 'Games') + ' maç', note].filter(Boolean).join(' · ')) + '</span></span></span>' +
        '<span class="v' + (top ? ' pt-top' : '') + '">' + esc(val) + '</span></button>';
    });
    if (ranked.length > 10) h += '<div class="more"><button type="button" class="btn txt" data-all="1">' + (st.all ? 'Daha az göster' : 'Tümünü göster (' + ranked.length + ')') + '</button></div>';
    h += '<div class="t-bs c-var">' + (cat.name === 'RATING' ? "Maç puanlarının ortalaması; yarışmada en çok maç oynayanların en az %40'ı kadar maçta puan alanlar."
      : 'Maç maç oyuncu istatistiklerinden; eşitlikte daha az dakikada yapan önde.') + '</div>';
    return h + '</div></div>';
  }

  // ---------------------------------------------------------------- yarışma seçici (CompPicker)
  function pickerHtml(c, canPick) {
    var title = c.country ? M.compTitle(c.code, { logo: 22 }) : esc(c.title.split(' (')[0]);
    return '<div class="sc pt-pick' + (canPick ? ' tap' : '') + '"' + (canPick ? ' role="button" tabindex="0"' : '') + '>' +
      (c.country || !M.logosOn() ? '' : '<img class="pt-lg" src="' + M.leagueLogo(c.apiId) + '" alt="" onerror="this.style.visibility=\'hidden\'">') +
      '<span class="f1 ttl">' + title + '</span>' + (canPick ? '<span class="pt-chev cl c-pri">' + M.icon('up') + '</span>' : '') + '</div>';
  }
  function openPicker(anchor, cur, comps, onPick) {
    var groups = [['LİGLER', comps.filter(function (c) { return c.domestic; })], ['AVRUPA', comps.filter(function (c) { return c.euro; })],
      ['MİLLİ TAKIMLAR', comps.filter(function (c) { return c.national; })]];
    var items = [], heads = [];
    groups.forEach(function (g) {
      if (!g[1].length) return;
      heads.push(items.length);
      items.push({ html: '<span class="gh">' + g[0] + '</span>', fn: function () {} });
      g[1].forEach(function (c) {
        items.push({
          html: (c.country || !M.logosOn() ? '' : '<img class="crest" style="width:22px;height:22px" src="' + M.leagueLogo(c.apiId) + '" alt="" onerror="this.style.visibility=\'hidden\'">') +
            '<span class="' + (c.code === cur ? 'w7' : 'w4') + '">' + M.compTitle(c.code) + '</span>',
          fn: function () { onPick(c); },
        });
      });
    });
    var chev = anchor.querySelector('.pt-chev');
    if (chev) chev.classList.remove('cl');
    M.dropdown(anchor, items);
    var w = M.$$('.m-pop-w').pop(), pop = w && w.firstChild;
    if (!pop) return;
    pop.classList.add('pt-menu');
    var r = anchor.getBoundingClientRect();
    pop.style.right = 'auto'; pop.style.left = Math.max(8, r.left) + 'px';
    pop.style.transformOrigin = 'top left';
    M.$$('.pi', pop).forEach(function (b, i) {
      if (heads.indexOf(i) >= 0) { b.classList.add('ghd'); b.disabled = true; b.addEventListener('click', function (e) { e.stopPropagation(); }); }
    });
    // liste kapanınca ok yeniden aşağı döner
    var mo = new MutationObserver(function () { if (!w.parentNode) { mo.disconnect(); if (chev) chev.classList.add('cl'); } });
    mo.observe(w.parentNode, { childList: true });
  }

  // ---------------------------------------------------------------- sayfa
  M.page('puan', {
    title: function (p) { var c = M.comp(codeOf(p)); return isCup(c) && !c.euro ? label(c) : 'Puan durumları'; },
    actions: function (p) { return [starAction(codeOf(p))]; },
    leave: function (ctx) { if (ctx.state.off) ctx.state.off(); clearInterval(ctx.state.timer); },
    render: function (ctx) {
      var code = codeOf(ctx.p), c = M.comp(code), el = ctx.el, st = ctx.state;
      if (!(isCup(c) && !c.euro)) lastComp = code;
      var euro = !!c.euro, local = c.kind === 'cup' && !euro;
      if (st.lcat == null) st.lcat = { cat: 'GOALS', all: false };
      el.innerHTML = '<div class="pt">' + M.skeleton(6) + '</div>';
      // hesap / favori değişince yıldız yenilenir
      if (st.off) st.off();
      st.off = M.sub('account', function () { if (ctx.alive()) ctx.setActions([starAction(code)]); });

      return Promise.all([M.bulletin.tables(), M.bulletin.logos().catch(function () { return {}; })]).then(function (res) {
        if (!ctx.alive()) return;
        var tables = (res[0] && res[0].comps) || {}, cd = tables[code] || {};
        // seçicide ligler ve Avrupa kupaları (verisi olanlar); yerel kupalarda seçici yok
        var comps = M.comps.filter(function (x) {
          var d = tables[x.code];
          if (!d) return false;
          if (x.domestic) return (d.rows || []).length > 0;
          if (x.euro) return (d.ties || []).length > 0 || (d.table || []).length > 0;
          // milli turnuvalar: grubu ya da eşleşmesi olanlar (hazırlık maçlarının tablosu yok)
          if (x.national && x.code !== 'FRI') return (d.ties || []).length > 0 || (d.groups || []).length > 0;
          return false;
        });
        var nat = !!c.national;
        var canPick = (c.domestic || euro || nat) && comps.length > 1;
        var base = baseLines(cd);
        var lines = base, elo = null, live = {}, ms = [];
        var hasTies = (cd.ties || []).length > 0, hasGroups = (cd.groups || []).length > 0;
        // milli turnuva: gruplar ve eleme turları (ikisi de varsa sekmeli)
        var natTabs = nat && hasTies && hasGroups;
        function tab() {
          if (local) return 1;
          if (nat) return !hasGroups ? 1 : st.tab != null ? st.tab : (natTabs ? 1 : 0);
          return st.tab != null ? st.tab : (euro && hasTies ? 1 : 0);
        }
        function week() { var w = 0; lines.forEach(function (l) { if (l.p > w) w = l.p; }); return w > 0 ? ' · ' + w + '. hafta' : ''; }
        // ligde tablo görünümü: genel, iç saha, deplasman (başka lig seçilince genel; uygulamada rememberSaveable(comp))
        if (st.viewCode !== code) { st.view = 0; st.viewCode = code; }
        var split = c.domestic && (cd.home || []).length > 0;
        function heading() {
          if (nat) return tab() === 1 ? 'Eleme turları' : 'Gruplar';
          if (split && st.view === 1) return 'İç saha puan durumu';
          if (split && st.view === 2) return 'Deplasman puan durumu';
          return c.domestic ? 'Puan durumu' + week() : tab() === 1 ? 'Turnuva ağacı' : 'Lig aşaması' + week();
        }

        el.innerHTML = '<div class="pt"><div class="pk-w">' + pickerHtml(c, canPick) + '</div><div class="tb-w"></div><div class="hdg t-tm w6"></div>' +
          '<div class="sc pt-card"><div class="in"></div></div><div class="ls-w"></div><div class="ld-w"></div></div>';
        var root = el.firstChild, card = root.querySelector('.pt-card .in'), hdg = root.querySelector('.hdg');
        if (euro || natTabs) {
          var tabs = M.tabs(euro ? ['Lig aşaması', 'Turnuva ağacı'] : ['Gruplar', 'Eleme turları'], tab(), function (i) { st.tab = i; draw(); }, { fixed: true });
          root.querySelector('.tb-w').appendChild(tabs);
        } else if (split) {
          root.querySelector('.tb-w').appendChild(M.tabs(['Genel', 'İç saha', 'Deplasman'], st.view, function (i) { st.view = i; drawTable(); }, { fixed: true }));
        } else root.querySelector('.tb-w').remove();
        if (c.domestic) { var lsw = root.querySelector('.ls-w'); lsw.innerHTML = statsHtml(cd); M.fitShort(lsw); }

        function drawTable() {
          card.innerHTML = split && st.view ? splitHtml(cd, st.view === 1) : tableHtml(c, cd, lines, elo);
          hdg.textContent = heading(); M.fitShort(card);
        }
        function draw() {
          hdg.textContent = heading();
          if (tab() === 1) {
            var ties = cd.ties || [], groups = cd.groups || [];
            if (ties.length || groups.length) {
              if (local) {
                ties = ties.slice().sort(function (a, b) { return order(b.stage) - order(a.stage); });
                if (st.open === undefined) {
                  var keys = ties.map(function (t) { return t.stage; });
                  if (groups.length) { keys.push(GROUP); keys.sort(function (a, b) { return order(b === GROUP ? 'group-x' : b) - order(a === GROUP ? 'group-x' : a); }); }
                  st.open = keys[0] || null;
                }
                card.innerHTML = bracketHtml(ties, true, groups, st.open);
              } else if (ties.length) card.innerHTML = bracketHtml(ties, false, [], null);
              else card.innerHTML = '<div class="t-bm">Eleme turları başlayınca eşleşmeler burada gösterilir.</div>';
            } else if (local) card.innerHTML = '<div class="t-bm">Bu sezonun kupa maçları başlayınca eşleşmeler burada gösterilir.</div>';
            else if (nat) card.innerHTML = '<div class="t-bm">Eleme turları başlayınca eşleşmeler burada gösterilir.</div>';
            else {
              var at = {}; (cd.table || []).forEach(function (r) { at[r.rank] = r.team; });
              card.innerHTML = at[24] == null ? '<div class="t-bm">Turnuva ağacı lig aşaması tablosu oluşunca gösterilir.</div>' : projectedTree(at);
            }
          } else if (nat) {
            // milli turnuvanın grupları (resmi tablolar), alt alta
            var gs = cd.groups || [];
            card.innerHTML = gs.length ? '<div class="pt-br">' + gs.map(groupTable).join('') +
              '<div class="t-ls c-var">Sıralar ve puanlar resmi puan durumundan.</div></div>'
              : '<div class="t-bm">Grup maçları başlayınca puan durumu burada gösterilir.</div>';
          } else drawTable();
          M.fitShort(card);
        }
        draw();

        // takım / oyuncu / tur başlığı / seçici
        M.on(root, 'click', '[data-team]', function (e, t) { M.go('takim', t.getAttribute('data-team')); });
        M.on(root, 'click', '[data-round]', function (e, t) {
          var k = t.getAttribute('data-round');
          st.open = st.open === k ? null : k;
          draw();
        });
        var pk = root.querySelector('.pt-pick');
        if (canPick) pk.addEventListener('click', function () {
          openPicker(pk, code, comps, function (x) { if (x.code !== code) M.replace('puan', x.code); });
        });

        // reytingler ve canlı skorlar arkadan gelir
        if (!local && !nat) {
          ratings(code, euro).then(function (r) { if (!ctx.alive()) return; elo = r; if (tab() === 0 && !(split && st.view)) drawTable(); }).catch(function () {});
          var poll = function () {
            return liveCandidates(code, euro).then(function (list) {
              ms = list;
              return fetchLive(code, ms);
            }).then(function (l) {
              if (!ctx.alive()) return;
              live = l;
              var next = applyLive(base, ms, live, !!H2H[code]);
              var changed = next !== lines;
              lines = next;
              if (changed) { if (tab() === 0 && !(split && st.view)) drawTable(); else hdg.textContent = heading(); }
              // devam eden ya da yeni bitmiş maç varken dakikada bir yenilenir
              if (!ms.length) clearInterval(st.timer);
            }).catch(function () {});
          };
          clearInterval(st.timer);
          poll().then(function () { if (ms.length && ctx.alive()) st.timer = setInterval(function () { if (!ctx.alive()) return clearInterval(st.timer); if (!document.hidden) poll(); }, 60e3); });
        }

        // krallıklar
        var ldw = root.querySelector('.ld-w');
        Promise.all([M.text('data/players/' + season() + '/leaders.csv', { maxAge: 3 * 3600e3 }), teams()]).then(function (r) {
          if (!ctx.alive()) return;
          var list = M.csv(r[0]).filter(function (l) { return l.Comp === code && l.Player && l.Name; }), byId = r[1];
          if (!list.length) return;
          function drawL() { ldw.innerHTML = '<div style="height:12px"></div>' + leadersHtml(list, st.lcat, byId); }
          drawL();
          M.on(ldw, 'click', '[data-cat]', function (e, b) { st.lcat.cat = b.getAttribute('data-cat'); st.lcat.all = false; var x = ldw.querySelector('.lc').scrollLeft; drawL(); ldw.querySelector('.lc').scrollLeft = x; });
          M.on(ldw, 'click', '[data-all]', function () { st.lcat.all = !st.lcat.all; var x = ldw.querySelector('.lc').scrollLeft; drawL(); ldw.querySelector('.lc').scrollLeft = x; });
          M.on(ldw, 'click', '[data-player]', function (e, b) { M.go('oyuncu', b.getAttribute('data-player')); });
        }).catch(function () {});
      });
    },
  });
})();
