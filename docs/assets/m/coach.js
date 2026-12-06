// Santra Live mobil site: teknik direktör profili (ui/CoachPage.kt + MainViewModel.coachGames). Adres:
// #/td/<ad>[/<takım (ham ad)>]. Maçlar teknik direktör dosyalarından (data/coaches/<sezon>.json) derlenir; son 4 sezon
// hemen, daha eskileri (2011-12'den) istenince arşivden. Veri takım sayfasıyla ortak katmandan (window.MT, team.js).
(function () {
  'use strict';
  var M = window.M;
  var FIRST_SEASON_START = 2011;

  /** Baş harfler (avatar): "Unai Emery" -> "UE", "T. Frank" -> "TF" */
  function initials(name) {
    var p = String(name || '').split(/[\s.]+/).filter(Boolean);
    return !p.length ? '?' : p.length === 1 ? M.upper(p[0].slice(0, 2)) : M.upper(p[0].slice(0, 1) + p[p.length - 1].slice(0, 1));
  }
  function epochDay(ymd) { return Date.UTC(+ymd.slice(0, 4), +ymd.slice(5, 7) - 1, +ymd.slice(8, 10)) / 864e5; }
  function seasonKey(c) { return parseInt(c.slice(0, 2), 10); }

  // ---------------------------------------------------------------- maçlar (MainViewModel.coachGames)
  /** Sezonlardaki maçları: [{m, team, coach}], alınamayan sezon sayısı */
  function coachGames(name, seasons) {
    var key = MT.coachKey(name), failed = 0, out = [];
    return Promise.all(seasons.map(function (season) {
      return MT.coachRows(season, key).then(function (rows) {
        if (rows == null) { failed++; return; }
        function homeSide(r) { return r.hc && MT.coachKey(r.hc) === key; }
        var by = {};
        rows.forEach(function (r) { var t = homeSide(r) ? r.home : r.away; (by[t] = by[t] || []).push(r); });
        return Promise.all(Object.keys(by).map(function (team) {
          return MT.seasonMatches(team, season).catch(function () { return null; }).then(function (ms) {
            ms = ms || [];
            by[team].forEach(function (r) {
              var m = ms.filter(function (x) { return x.home === r.home && x.away === r.away && Math.abs(epochDay(x.date) - epochDay(r.date)) <= 1; })[0];
              if (!m || !m.played) return;
              out.push({ m: m, team: team, coach: (homeSide(r) ? r.hc : r.ac) || name });
            });
          });
        }));
      });
    })).then(function () { return { games: out, failed: failed }; });
  }
  function merge(a, b) {
    var seen = {}, all = a.concat(b).filter(function (g) { if (seen[g.m.key]) return false; seen[g.m.key] = 1; return true; });
    return all.sort(function (x, y) { return x.m.ko - y.m.ko; });
  }

  // ---------------------------------------------------------------- özet (Record)
  function pts(g) { var home = g.m.home === g.team, f = home ? g.m.hg : g.m.ag, a = home ? g.m.ag : g.m.hg; return f > a ? 3 : f === a ? 1 : 0; }
  function resultChar(g) { var p = pts(g); return p === 3 ? 'G' : p === 1 ? 'B' : 'M'; }
  function record(games) {
    var w = 0, d = 0, gf = 0, ga = 0, lp = 0, ln = 0;
    games.forEach(function (g) {
      var p = pts(g), home = g.m.home === g.team;
      if (p === 3) w++; else if (p === 1) d++;
      gf += home ? g.m.hg : g.m.ag; ga += home ? g.m.ag : g.m.hg;
      if (M.comp(g.m.comp).domestic) { lp += p; ln++; }
    });
    return { n: games.length, w: w, d: d, l: games.length - w - d, gf: gf, ga: ga, win: games.length ? Math.round(100 * w / games.length) : 0, ppg: ln ? lp / ln : null };
  }

  // ---------------------------------------------------------------- parçalar
  function card(title, body, cls) { return '<div class="sc csec' + (cls ? ' ' + cls : '') + '"><div class="cst">' + M.esc(title) + '</div>' + body + '</div>'; }
  function header(shown, team) {
    return '<div class="sc chead"><div class="cband"><span class="cav">' + M.esc(initials(shown)) + '</span><div class="f1 col"><span class="cov">TEKNİK DİREKTÖR</span>' +
      '<span class="cnm">' + M.esc(shown) + '</span></div></div>' +
      (team ? '<button type="button" class="cteam" data-team="' + M.esc(team) + '">' + MT.crest(team, 28) + '<span class="f1 col"><span class="l">Takımı</span><span class="v ell">' + M.esc(MT.display(team)) + '</span></span><b>›</b></button>' : '') + '</div>';
  }
  function seasonCard(label, games) {
    var r = record(games);
    var b = '<div class="tstats">' + MT.stat('Maç', String(r.n)) + MT.stat('G', String(r.w)) + MT.stat('B', String(r.d)) + MT.stat('M', String(r.l)) + MT.stat('Attı-Yedi', r.gf + '-' + r.ga, 1.5) + '</div>' +
      '<div class="cwin"><span class="l">Galibiyet</span><span class="f1 tr">' + (r.win > 0 ? '<i style="width:' + r.win + '%"></i>' : '') + '</span><b>%' + r.win + '</b></div>' +
      (r.ppg != null ? '<div class="cppg">Ligde maç başı ' + r.ppg.toFixed(2).replace('.', ',') + ' puan</div>' : '') +
      '<div class="cfrm"><span>Son 5: </span>' + M.formBadges(games.slice(-5).reverse().map(resultChar)) + '</div>';
    return card(label + ' sezonu (bütün turnuvalar)', b);
  }
  function careerCard(games, st, older) {
    var groups = {}, order = [];
    games.forEach(function (g) { var k = g.m.season + '|' + g.team; if (!groups[k]) { groups[k] = []; order.push(k); } groups[k].push(g); });
    order.sort(function (a, b) {
      var d = seasonKey(b) - seasonKey(a); if (d) return d;
      var ma = Math.max.apply(null, groups[a].map(function (g) { return g.m.ko; })), mb = Math.max.apply(null, groups[b].map(function (g) { return g.m.ko; }));
      return mb - ma;
    });
    var t = record(games);
    var b = '<div class="csum">' + games.length + ' maç · ' + t.w + ' G · ' + t.d + ' B · ' + t.l + ' M · galibiyet %' + t.win + '</div><div class="crs">' + order.map(function (k) {
      var season = k.split('|')[0], team = k.slice(season.length + 1), r = record(groups[k]);
      return '<button type="button" class="crow" data-team="' + M.esc(team) + '" data-s="' + season + '"><span class="cpill">' + MT.seasonLabel(season) + '</span>' + MT.crest(team, 20) +
        '<span class="f1 col">' + MT.name(team, 'cn') + '<span class="s">' + r.n + ' maç · ' + r.w + 'G ' + r.d + 'B ' + r.l + 'M · ' + r.gf + ' gol attı, ' + r.ga + ' yedi</span></span><b>%' + r.win + '</b></button>';
    }).join('') + '</div>';
    if (st.older && !st.olderDone) b += '<div class="cmore">' + M.spinner() + '</div>';
    else if (!st.older && older.length) b += '<div class="cmore">' + M.chip("Önceki sezonları göster (2011-12'den)", { attrs: ' data-older="1"' }) + '</div>';
    return card('Kariyeri', b);
  }

  // ---------------------------------------------------------------- sayfa
  M.page('td', {
    title: function (p) { return p.args[0] || 'Teknik direktör'; },
    render: function (ctx) {
      var el = ctx.el, st = ctx.state, name = String(ctx.p.args[0] || ''), team0 = ctx.p.args[1] || null;
      var data = { first: null, second: null };
      var recent, older;
      el.innerHTML = '<div class="cpg">' + M.skeleton(2) + '</div>';
      var ready = M.need('team').then(function () {
        recent = MT.engineSeasons.slice();
        var oldest = Math.min.apply(null, recent.map(seasonKey)) + 2000;
        older = [];
        for (var y = oldest - 1; y >= FIRST_SEASON_START; y--) older.push(MT.code(y));
        return MT.lib().then(function () { return M.bulletin.logos().catch(function () {}); });
      }).then(function () {
        if (!ctx.alive()) return;
        draw();
        coachGames(name, recent).then(function (r) { if (!ctx.alive()) return; data.first = r; draw(); });
        if (st.older) loadOlder();
      });
      function loadOlder() {
        st.older = true; st.olderDone = false;
        coachGames(name, older).then(function (r) { if (!ctx.alive()) return; data.second = r; st.olderDone = true; draw(); });
      }
      function draw() {
        var games = merge(data.first ? data.first.games : [], data.second ? data.second.games : []);
        var failed = (data.first ? data.first.failed : 0) + (data.second ? data.second.failed : 0);
        var current = games.length ? games[games.length - 1].team : team0;
        // dosyalardaki en uzun yazım (kısaltılmış ad yerine tam ad)
        var shown = games.map(function (g) { return g.coach; }).concat([name]).reduce(function (a, b) { return b.length > a.length ? b : a; }, '');
        var y = el.scrollTop;
        var h = '<div class="cpg">' + header(shown || name, current);
        if (!data.first) { el.innerHTML = h + '<div class="cload">' + M.spinner() + '</div></div>'; return; }
        if (!games.length) h += MT.info(failed > 0 ? 'Teknik direktör bilgisi alınamadı (internet bağlantısını kontrol et).' : 'Bu teknik direktörün son sezonlarda kayıtlı maçı yok.');
        var season = games.filter(function (g) { return g.m.season === MT.cur; });
        if (season.length) h += seasonCard(MT.seasonLabel(MT.cur), season);
        if (games.length) {
          h += careerCard(games, st, older);
          var last = games.slice(-10).reverse();
          h += card('Son maçları', '<div class="clast">' + last.map(function (g) { return MT.seasonRow(g.m, g.team, null, !M.comp(g.m.comp).domestic); }).join('') + '</div>', 'cmatch');
        }
        h += '<div class="cnote">Maçlar kadro kayıtlarındaki teknik direktörden derlenir; kaydı olmayan maçlar sayılmaz.</div>';
        el.innerHTML = h + '</div>';
        el.scrollTop = y;
        MT.fit(el);
        data.games = games;
      }
      el.addEventListener('click', function (e) {
        var t = e.target.closest('button'); if (!t || !el.contains(t)) return;
        if (t.hasAttribute('data-older')) { loadOlder(); draw(); return; }
        if (t.classList.contains('cteam')) return M.go('takim', t.getAttribute('data-team'));
        if (t.classList.contains('crow')) { var s = t.getAttribute('data-s'); return M.go('takim', t.getAttribute('data-team'), s === MT.cur ? null : s); }
        if (t.classList.contains('srow')) {
          var k = t.getAttribute('data-k'), g = (data.games || []).filter(function (x) { return x.m.key === k; })[0];
          if (g) MT.openMatch(g.m);
        }
      });
      return ready;
    },
  });
})();
