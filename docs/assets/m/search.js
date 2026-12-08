// Takım ve oyuncu arama (ui/SearchPage.kt): verideki bütün takımlar (ligler, kupalar ve ülke adıyla milli takımlar) ve
// bu sezonun oyuncu dizini;
// Türkçe karakterlere duyarsız. Takıma dokununca takım sayfası, oyuncuya dokununca oyuncu sayfası açılır.
(function () {
  'use strict';
  var esc = M.esc;
  // uygulamadaki searchQuery: sayfa kapanıp açılınca son arama kalır
  var query = '';

  /** Names.normalize: aksanlar atılır, küçük harf (Türkçe yerel ayarı olmadan; "İ" -> "i", "ı" kalır) */
  var normCache = {};
  function norm(s) {
    s = String(s || '');
    var c = normCache[s]; if (c != null) return c;
    var b = /^[\x00-\x7f]*$/.test(s) ? s : s.normalize('NFD').replace(/\p{M}+/gu, '');
    return (normCache[s] = b.toLowerCase().trim());
  }
  /** Güncel sezon kodu ("2627"): Temmuz'dan itibaren yeni sezon */
  function season() {
    var d = M.date.today(), y = +d.slice(2, 4), mo = +d.slice(5, 7);
    var a = mo >= 7 ? y : y - 1;
    return ('0' + a).slice(-2) + ('0' + (a + 1)).slice(-2);
  }
  /** ui/PlayerPage.kt positionLabel */
  function position(pos) {
    var p = String(pos || '').toUpperCase();
    if (!p.trim()) return null;
    if (p === 'G' || p.charAt(0) === 'G') return 'Kaleci';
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
  }
  function initials(name) {
    var w = String(name).split(/[ -]/).filter(function (x) { return x && /\p{L}/u.test(x.charAt(0)); });
    var s = !w.length ? '' : w.length === 1 ? w[0].slice(0, 2) : w[0].charAt(0) + w[w.length - 1].charAt(0);
    return s.toLocaleUpperCase('en');
  }

  // takımlar (teams.csv: veri adı, kimlik, bu sezonki yarışmalar) -> arama listesi ve kimlik -> ad
  var teamsP = null;
  function teams() {
    if (!teamsP) teamsP = M.text('data/teams.csv').then(function (t) {
      var rows = M.csv(t), byId = {}, list = [], seen = {};
      rows.forEach(function (r) {
        var n = r.Name; if (!n || seen[n]) return; seen[n] = 1;
        // takımın bu sezon oynadığı lig (Engine.teamLeague) -> "bayrak Ülke - Lig"
        var lg = (r.Comps || '').split('|').filter(function (c) { return c && M.comp(c).kind === 'league'; })[0];
        var c = lg && M.comp(lg);
        var d = M.team(n);
        list.push({ name: n, display: d, key: norm(d) + ' ' + norm(n), league: c ? (c.country ? c.flag + ' ' + c.country + ' - ' + c.title : c.title) : null });
        if (r.Id && (!byId[r.Id] || (lg && !byId[r.Id].lg))) byId[r.Id] = { name: n, lg: !!lg };
      });
      var ids = {}; Object.keys(byId).forEach(function (k) { ids[k] = byId[k].name; });
      // milli takımlar (milli reytingi olanlar; SearchPage.kt engine.nationalTeams): bayrak + "Milli takım"
      return Promise.all([M.json('data/bulletin/ratings.json', { maxAge: 300e3 }).catch(function () { return {}; }), M.need('team').catch(function () {})]).then(function (r) {
        var all = r[0] || {};
        Object.keys(all).forEach(function (n) {
          if (!all[n] || all[n].n == null) return;
          var flag = window.MT && window.MT.trFlag ? window.MT.trFlag(n) : null, d = M.team(n);
          var sub = [flag, 'Milli takım'].filter(Boolean).join(' ');
          if (seen[n]) { list.forEach(function (t) { if (t.name === n) { t.league = sub; t.nat = true; t.key += ' ' + norm('Milli takımı'); } }); return; }
          seen[n] = 1;
          list.push({ name: n, display: d, key: norm(d) + ' ' + norm(n) + ' ' + norm('Milli takımı'), league: sub, nat: true });
        });
        list.sort(function (a, b) { return a.display < b.display ? -1 : a.display > b.display ? 1 : 0; });
        return { list: list, byId: ids };
      });
    }).catch(function (e) { teamsP = null; throw e; });
    return teamsP;
  }
  var playersP = null;
  function players() {
    if (!playersP) playersP = M.text('data/players/' + season() + '/index.csv', { maxAge: 12 * 3600e3 }).then(function (t) {
      return M.csv(t).filter(function (r) { return r.Player && r.Name && r.Team; }).map(function (r) {
        return { id: r.Player, name: r.Name, teamId: r.Team, pos: r.Pos, key: norm(r.Name) };
      });
    }).catch(function () { playersP = null; return []; });
    return playersP;
  }

  function avatar(id, name, size) {
    var lb = initials(name);
    return '<span class="sr-avt" style="width:' + size + 'px;height:' + size + 'px"><span class="ab" style="font-size:' + (size * (lb.length >= 3 ? 0.30 : 0.38)).toFixed(1) + 'px">' + esc(lb) + '</span>' +
      (M.photosOn() ? '<img alt="" loading="lazy" src="https://media.api-sports.io/football/players/' + encodeURIComponent(id) + '.png" onload="this.parentNode.classList.add(\'ok\')" onerror="this.remove()">' : '') + '</span>';
  }

  M.page('ara', {
    title: function () { return 'Ara'; },
    render: function (ctx) {
      var el = ctx.el;
      el.innerHTML = '<div class="sr"><label class="sr-in"><span class="ic">' + M.icon('search') + '</span>' +
        '<input type="search" enterkeyhint="search" autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="Takım ya da oyuncu adı"></label>' +
        '<div class="sr-ls"></div></div>';
      var input = el.querySelector('input'), ls = el.querySelector('.sr-ls');
      input.value = query;
      var all = [], byId = {}, pl = [];

      function draw() {
        var q = norm(query.trim());
        var hits = q.length < 2 ? [] : all.filter(function (t) { return t.key.indexOf(q) >= 0; })
          .map(function (t, i) { return [(norm(t.display).indexOf(q) === 0 ? 0 : 2) + (t.nat ? 0 : 1), i, t]; })
          .sort(function (a, b) { return a[0] - b[0] || a[1] - b[1]; }).slice(0, 60).map(function (x) { return x[2]; });
        var phits = q.length < 3 ? [] : pl.filter(function (p) { return p.key.indexOf(q) >= 0; })
          .map(function (p, i) { return [p.key.indexOf(q) === 0 || p.key.indexOf(' ' + q) >= 0 ? 0 : 1, i, p]; })
          .sort(function (a, b) { return a[0] - b[0] || a[1] - b[1]; }).slice(0, 40).map(function (x) { return x[2]; });
        var h = '';
        if (q.length >= 2 && !hits.length && !phits.length) h += M.empty('search', 'Sonuç bulunamadı', 'Adın bir kısmını yazmayı dene (ör. "Gala", "United" ya da "Türkiye").');
        else if (q.length < 2) h += '<div class="sr-hint">En az iki harf yaz. Bütün takımlar, milli takımlar (ülke adıyla) ve oyuncular (en az üç harfle) aranır.</div>';
        hits.forEach(function (t) {
          h += '<button type="button" class="sr-r" data-team="' + esc(t.name) + '">' + M.crest(t.name, 24) +
            '<span class="tx"><span class="nm ell">' + esc(t.display) + '</span>' + (t.league ? '<span class="lg2">' + esc(t.league) + '</span>' : '') + '</span></button><hr class="sr-dv">';
        });
        if (phits.length) {
          h += '<div class="sr-ph">Oyuncular</div>';
          phits.forEach(function (p) {
            var team = byId[p.teamId];
            h += '<button type="button" class="sr-r pl" data-player="' + esc(p.id) + '"><span class="av">' + avatar(p.id, p.name, 36) +
              (team ? '<span class="bd">' + M.crest(team, 15) + '</span>' : '') + '</span>' +
              '<span class="tx"><span class="nm ell">' + esc(p.name) + '</span><span class="lg2 ell">' + esc([team ? M.team(team) : null, position(p.pos)].filter(Boolean).join(' · ')) + '</span></span></button><hr class="sr-dv">';
          });
        }
        ls.innerHTML = h;
      }
      input.addEventListener('input', function () { query = input.value; draw(); });
      M.on(ls, 'click', '[data-team]', function (e, b) { M.go('takim', b.getAttribute('data-team')); });
      M.on(ls, 'click', '[data-player]', function (e, b) { M.go('oyuncu', b.getAttribute('data-player')); });
      draw();
      // sayfa açılınca yazma alanı odaklanır (sayfa geçişi bitmeden klavye açılmasın diye kısa gecikmeyle)
      setTimeout(function () { if (ctx.alive()) try { input.focus({ preventScroll: true }); } catch (e) {} }, 60);

      // takım listesi önce, oyuncu dizini arkadan gelir
      players().then(function (p) { if (!ctx.alive()) return; pl = p; draw(); });
      return Promise.all([teams(), M.bulletin.logos().catch(function () { return {}; })]).then(function (r) {
        if (!ctx.alive()) return;
        all = r[0].list; byId = r[0].byId;
        draw();
      });
    },
  });
})();
