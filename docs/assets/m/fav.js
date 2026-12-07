// Santra Live mobil site: Favorilerim (ui/FavoriteTeamsPage.kt: Takımlar / Ligler ve turnuvalar), favori takımların
// maçları (ui/FavoritesPage.kt) ve favori takım seçme (ui/TeamPickerPage.kt).
// Üyelik gerekmez: favoriler bu tarayıcıda, girişliyken hesapta (favori takımlar favorite_teams, favori maçlar favorites,
// favori ligler user_metadata.fav_ligler): ikisi de docs/assets/sync.js (window.SantraSync) üzerinden, uygulamayla aynı anahtarlar.
(function () {
  'use strict';
  var D = document;
  var ADD = 'M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z';

  // ---------------------------------------------------------------- favoriler (SantraSync)
  var SS = function () { return window.SantraSync; };
  function teams() { var s = SS(); return s ? Object.keys(s.state.teams || {}) : []; }
  function isComp(code) {
    var s = SS(); if (s) return s.isComp(code);
    try { var l = JSON.parse(localStorage.getItem('santra-fav-ligler') || 'null'); return !!(l && l.c && l.c.indexOf(code) >= 0); } catch (e) { return false; }
  }
  /** API takım kimliği (favorite_teams.team_id): logo adresinden (logos/t/<kimlik>.png), yoksa teams.csv */
  var apiIds = null;
  function teamId(raw) {
    var u = M.teamLogo(raw) || '', m = /\/logos\/t\/(\d+)\.png/.exec(u);
    if (m) return Promise.resolve(+m[1]);
    if (!apiIds) apiIds = M.text('data/teams.csv').then(function (t) {
      var o = {}; M.csv(t).forEach(function (r) { if (r.ApiId) o[r.Name] = +r.ApiId; }); return o;
    }).catch(function () { return {}; });
    return apiIds.then(function (o) { return o[raw] || 0; });
  }
  /** Favori takım ekle / çıkar (MainViewModel.toggleFollow). quiet: bildirim yazısı yok (takım seçme ekranı) */
  function toggleTeam(raw, quiet) {
    var s = SS();
    if (!s) return Promise.resolve(null);
    var on = !s.isTeam(raw);
    return (on ? teamId(raw) : Promise.resolve(0)).then(function (id) { return s.toggleTeam(raw, id); }).then(function (r) {
      if (!r) return null;
      if (r.error) { M.toast(r.error); return null; }
      var name = M.team(raw);
      if (!quiet) M.toast(r.on ? name + ' favori takımlarına eklendi: maçlarının bildirimleri hep açık, ilk 11 açıklanınca da haber verilir.' : name + ' favori takımlarından çıkarıldı.');
      M.emit('fav');
      return r;
    });
  }
  function toggleComp(code) {
    var s = SS(), on;
    if (s) on = s.toggleComp(code);
    else {
      var l; try { l = JSON.parse(localStorage.getItem('santra-fav-ligler') || 'null') || { c: [] }; } catch (e) { l = { c: [] }; }
      var i = l.c.indexOf(code); on = i < 0; if (on) l.c.push(code); else l.c.splice(i, 1);
      l.at = Date.now(); try { localStorage.setItem('santra-fav-ligler', JSON.stringify(l)); } catch (e) {}
    }
    M.emit('fav');
    return on;
  }
  /**
   * Maçı favorilere ekle / çıkar (MainViewModel.toggleMatchFavorite; üyelik gerekmez). Favori takımın maçı hep favoridir.
   * m: bülten maçı (key, homeRaw, awayRaw)
   */
  function toggleMatch(m) {
    var s = SS();
    if (!s || !s.toggleMatch) return Promise.resolve(null);
    if (s.isTeam(m.homeRaw) || s.isTeam(m.awayRaw)) { M.toast('Favori takımının maçı: hep favorilerinde, bildirimleri açık.'); return Promise.resolve(null); }
    var fx = M.live && M.live.find ? M.live.find(m) : null;
    return s.toggleMatch(m.key, fx && fx.id ? 'a' + fx.id : null).then(function (r) {
      if (!r) return null;
      if (r.error) { M.toast(r.error); return null; }
      M.toast(r.on ? 'Maç favorilere eklendi: listenin başında görünür.' : 'Maç favorilerden çıkarıldı.');
      M.emit('fav');
      return r;
    });
  }
  M.toggleMatchFav = toggleMatch;
  M.favorites = { teams: teams, isComp: isComp, toggleTeam: toggleTeam, toggleComp: toggleComp, toggleMatch: toggleMatch };
  /** hesap / favori değişince sayfa yeniden çizilir (sayfa kapanınca abonelik bırakılır) */
  function watch(ctx, fn) {
    var offs = [];
    function h() { if (!ctx.alive()) { offs.forEach(function (f) { f(); }); return; } fn(); }
    offs.push(M.sub('account', h), M.sub('fav', h));
  }

  // ---------------------------------------------------------------- takvim (Engine.calendar karşılığı)
  // Bülten günleri (dün..+7 gün: maç anahtarı, canlı skor, tur bilgisi) ve ötesi için sezon fikstürü: ulusal liglerde
  // data/schedule/<sezon>/<KOD>.csv, Avrupa / kupa maçlarında data/euro|cup/<sezon>/<KOD>.csv (oynanmamışlar).
  // Saatler İngiltere saatinde (core/Models.kt kickoffOf), Türkiye saatine çevrilir.
  function season(today) { var y = +today.slice(2, 4), mo = +today.slice(5, 7); if (mo < 7) y--; return ('0' + y).slice(-2) + ('0' + (y + 1)).slice(-2); }
  var LON = new Intl.DateTimeFormat('en-US', { timeZone: 'Europe/London', hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit' });
  function london(dmy, hm) {
    var d = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(dmy || ''); if (!d) return null;
    var t = /^(\d{1,2}):(\d{2})$/.exec(hm || '') || [0, 12, 0];
    var guess = Date.UTC(+d[3], +d[2] - 1, +d[1], +t[1], +t[2]);
    var p = {}; LON.formatToParts(new Date(guess)).forEach(function (x) { p[x.type] = x.value; });
    var off = Date.UTC(+p.year, +p.month - 1, +p.day, +p.hour % 24, +p.minute) - guess;
    return { at: new Date(guess - off), date: d[3] + '-' + ('0' + d[2]).slice(-2) + '-' + ('0' + d[1]).slice(-2) };
  }
  var calP = null, calAt = 0;
  function calendar() {
    if (calP && Date.now() - calAt < 120e3) return calP;
    calAt = Date.now();
    var today = M.date.today(), sc = season(today);
    calP = M.bulletin.index().then(function (idx) {
      var days = (idx && idx.days || []).map(function (d) { return d.date; }).sort();
      return Promise.all(days.map(function (d) { return M.bulletin.day(d).then(function (x) { return { date: d, matches: (x && x.matches) || [] }; }).catch(function () { return { date: d, matches: [] }; }); }));
    }).then(function (days) {
      var out = {}, seen = {}, last = days.length ? days[days.length - 1].date : today;
      days.forEach(function (d) {
        out[d.date] = d.matches.map(function (m) { seen[m.comp + '|' + m.homeRaw + '|' + m.awayRaw] = 1; return m; });
      });
      // bültenin ötesi: sezon fikstürü
      var files = [];
      M.comps.forEach(function (c) {
        if (c.kind === 'league') files.push({ c: c, path: 'data/schedule/' + sc + '/' + c.code + '.csv', sched: true });
        else files.push({ c: c, path: 'data/' + c.dir + sc + '/' + c.code + '.csv' });
      });
      return Promise.all(files.map(function (f) {
        return M.text(f.path, { maxAge: 3600e3 }).then(function (t) { return { f: f, rows: M.csv(t) }; }).catch(function () { return { f: f, rows: [] }; });
      })).then(function (all) {
        all.forEach(function (x) {
          var c = x.f.c;
          // hafta: iki takımın o tarihten önceki maç sayısının büyüğü + 1 (Engine.matchweek)
          var dates = {};
          if (x.f.sched) x.rows.forEach(function (r) {
            var k = london(r.Date, r.Time); if (!k) return;
            (dates[r.HomeTeam] = dates[r.HomeTeam] || []).push(k.date); (dates[r.AwayTeam] = dates[r.AwayTeam] || []).push(k.date);
          });
          x.rows.forEach(function (r) {
            if (!r.HomeTeam || !r.AwayTeam) return;
            if (x.f.sched ? r.Status === 'post' : (r.FTHG !== '' || r.Status === 'post')) return;
            var k = london(r.Date, r.Time); if (!k) return;
            var day = M.date.ymd(k.at);
            if (day <= last || seen[c.code + '|' + r.HomeTeam + '|' + r.AwayTeam]) return;
            seen[c.code + '|' + r.HomeTeam + '|' + r.AwayTeam] = 1;
            var wk = null;
            if (x.f.sched) {
              var h = (dates[r.HomeTeam] || []).filter(function (d) { return d < k.date; }).length, a = (dates[r.AwayTeam] || []).filter(function (d) { return d < k.date; }).length;
              wk = Math.max(h, a) + 1 + '. hafta';
            }
            (out[day] = out[day] || []).push({
              key: c.code + '|' + k.date + '|' + r.HomeTeam + '|' + r.AwayTeam, comp: c.code, home: M.team(r.HomeTeam), away: M.team(r.AwayTeam),
              homeRaw: r.HomeTeam, awayRaw: r.AwayTeam, kickoff: k.at.toISOString(), timeTbd: r.TimeValid === '0', stage: wk, played: false, sched: true,
              postponed: r.Status === 'postponed',
            });
          });
        });
        return out;
      });
    });
    calP.catch(function () { calP = null; });
    return calP;
  }
  M.favCalendar = calendar;

  // ---------------------------------------------------------------- maç satırı (MatchesScreen.kt MatchRow, showComp + showStage)
  function liveRow(m) { return !m.sched && M.live ? M.live.find(m) : null; }
  function matchRow(m, i) {
    var L = liveRow(m), st = L ? M.live.state(L) : null;
    var played = !!m.played, isLive = !played && st === 'in', liveDone = !played && st === 'post';
    var sc = L ? M.live.score(L) : null;
    var hs = played ? m.hg : (isLive || liveDone) && sc ? sc[0] : null, as = played ? m.ag : (isLive || liveDone) && sc ? sc[1] : null;
    var postponed = !played && !isLive && (st === 'off' || m.postponed);
    var finished = (played || liveDone) && hs != null && as != null;
    var hw = finished && hs > as, aw = finished && as > hs;
    var time;
    if (isLive) { var c = M.live.clock(L) || ''; time = '<span class="fv-clk">' + (/'$/.test(c) ? M.esc(c.slice(0, -1)) + '<i>\'</i>' : M.esc(c)) + '</span>'; }
    else if (played || liveDone) time = '<span class="t-lm w7 c-var">MS</span>';
    else if (postponed) time = '<span class="t-lm c-err">Ert.</span>';
    else time = '<span class="t-lm">' + (m.timeTbd || !m.kickoff ? '' : M.date.hm(m.kickoff)) + '</span>';
    function line(raw, name, emph, dim, reds, pen) {
      return '<div class="fv-tl">' + M.crest(raw, 18, raw === m.homeRaw ? m.homeLogo : m.awayLogo) + '<span class="ell' + (emph ? ' w6' : '') + (dim ? ' c-var' : '') + '">' + M.esc(name) + '</span>' +
        (reds > 0 ? '<span class="fv-rc">' + (reds > 1 ? reds : '') + '</span>' : '') + (pen ? '<span class="fv-pen" aria-label="Penaltı">P</span>' : '') + '</div>';
    }
    var pen = isLive && L ? M.live.penalty(L) : null;
    var rh = (isLive || liveDone) && L ? M.live.reds(L, true) : 0, ra = (isLive || liveDone) && L ? M.live.reds(L, false) : 0;
    var h = '<div class="fv-row" role="button" data-i="' + i + '"' + (isLive ? ' data-fxk="' + M.esc(m.key) + '"' : '') + '><div class="fv-r1"><div class="fv-time">' + time + '</div><div class="fv-teams">' +
      line(m.homeRaw, m.home, hw || (isLive && hs != null && hs > as), aw, rh, pen === true) +
      line(m.awayRaw, m.away, aw || (isLive && hs != null && as > hs), hw, ra, pen === false) + '</div>';
    if (hs != null && as != null) {
      h += '<div class="fv-sc' + (isLive ? ' live' : '') + '">' + [[hs, hs > as], [as, as > hs]].map(function (x) {
        var cls = x[1] || isLive ? 'w8' : 'w6';
        var col = isLive ? '' : finished && !x[1] && hs !== as ? ' c-var' : '';
        return '<span class="' + cls + col + '">' + x[0] + '</span>';
      }).join('') + '</div>';
    }
    h += '</div>';
    var sub = [M.comp(m.comp).title.split(' (')[0], m.stage].filter(Boolean).join(' · ');
    if (sub) h += '<div class="fv-sub t-ls c-var ell">' + M.esc(sub) + '</div>';
    return h + '</div>';
  }

  var DAYF = new Intl.DateTimeFormat('tr-TR', { timeZone: 'Europe/Istanbul', day: 'numeric', month: 'long', weekday: 'long' });
  function cap(s) { return s ? M.upper(s.charAt(0)) + s.slice(1) : s; }
  function dayTitle(d, today) {
    if (d === today) return 'Bugün';
    if (d === M.date.shift(today, -1)) return 'Dün';
    if (d === M.date.shift(today, 1)) return 'Yarın';
    return cap(DAYF.format(M.date.noon(d)));
  }
  function infoCard(icon, text) {
    return M.card('<div class="fv-info"><span class="ic">' + M.icon(icon, 18) + '</span><span class="t-bm w5">' + M.esc(text) + '</span></div>');
  }

  // ---------------------------------------------------------------- Favorilerim
  M.page('favorilerim', {
    title: function () { return 'Favorilerim'; },
    render: function (ctx) {
      var st = ctx.state, el = ctx.el;
      if (st.tab == null) st.tab = ctx.p.args[0] === 'ligler' ? 1 : 0;
      el.innerHTML = '<div class="fv-page"><div class="fv-tabs"></div><div class="fv-body"></div></div>';
      el.querySelector('.fv-tabs').appendChild(M.tabs(['Takımlar', 'Ligler ve turnuvalar'], st.tab, function (i) { st.tab = i; draw(true); }, { fixed: true }));
      var body = el.querySelector('.fv-body');
      var cal = null, leagueOf = {};
      function draw(anim) {
        body.innerHTML = st.tab === 0 ? teamsTab() : compsTab();
        if (anim) { body.classList.remove('fv-fade'); void body.offsetWidth; body.classList.add('fv-fade'); }
      }
      function teamsTab() {
        var s = SS();
        var list = teams();
        if (!list.length) return s && !s.state.ready ? M.spinner() : M.empty('star', 'Henüz favori takımın yok', 'İstediğin kadar takım seç: maçları listenin başında görünür; lig, kupa ve Avrupa maçlarında ilk 11 açıklanınca, gollerde ve maç sonunda bildirim gelir.', ['Takım seç', 'pick']);
        list.sort(function (a, b) { var x = M.team(a), y = M.team(b); return x < y ? -1 : x > y ? 1 : 0; });
        var h = '<div class="fv-list">' + infoCard('bell', 'Lig, kupa ve Avrupa maçlarında bildirimler hep açık: ilk 11, gol, kırmızı kart, kaçan penaltı ve maç sonucu');
        list.forEach(function (t) {
          var sub = nextText(t);
          h += M.card('<div class="fv-team">' + M.crest(t, 40) + '<div class="f1"><div class="t-tm ell fv-tn">' + M.esc(M.team(t)) + '</div>' +
            (sub ? '<div class="t-lm c-var ell">' + M.esc(sub) + '</div>' : '') + '</div>' +
            '<button type="button" class="ib fv-rm" data-rm="' + M.esc(t) + '" aria-label="Favorilerden çıkar">' + M.icon('star') + '</button></div>', { tap: true, attrs: ' role="button" data-team="' + M.esc(t) + '"' });
        });
        h += '<div class="fv-add">' + M.chip('Takım ekle', { lead: M.icon(ADD), attrs: ' data-act="pick"' }) + '</div></div>';
        return h;
      }
      /** "Sıradaki: LASK · 9 Ara Çar 23:00" ya da takımın ligi */
      function nextText(t) {
        if (cal) {
          var today = M.date.today(), days = Object.keys(cal).filter(function (d) { return d >= today; }).sort();
          for (var i = 0; i < days.length; i++) {
            var ms = cal[days[i]].filter(function (m) { return !m.played && (m.homeRaw === t || m.awayRaw === t); }).sort(function (a, b) { return a.kickoff < b.kickoff ? -1 : 1; });
            if (ms.length) {
              var m = ms[0], opp = m.homeRaw === t ? m.away : m.home, at = new Date(m.kickoff);
              return 'Sıradaki: ' + opp + ' · ' + M.date.dayMonth(at) + ' ' + M.date.weekday(at) + ' ' + M.date.hm(at);
            }
          }
        }
        var lg = leagueOf[t];
        return lg ? M.comp(lg).title : null;
      }
      function compsTab() {
        var groups = [['Ligler', 'league'], ['Avrupa kupaları', 'euro'], ['Yerel kupalar', 'cup'], ['Milli takımlar', 'national']];
        var h = '<div class="fv-list">' + infoCard('star', 'Favori ligler ve turnuvalar maç listesinde en üstte görünür');
        groups.forEach(function (g) {
          var list = M.comps.filter(function (c) { return c.kind === g[1]; });
          if (!list.length) return;
          h += '<div class="fv-gh">' + M.esc(M.upper(g[0])) + '</div>';
          h += M.card(list.map(function (c, i) {
            var on = isComp(c.code);
            return (i > 0 ? '<hr class="dv fv-dv">' : '') + '<div class="fv-comp" role="button" data-comp="' + c.code + '"><span class="fv-cl">' +
              (c.domestic && c.flag ? '<span class="flag">' + c.flag + '</span>' : M.cupLogo(c.code, 26)) + '</span>' +
              '<div class="f1"><div class="t-ts w6 ell">' + M.esc(c.title.split(' (')[0]) + '</div>' + (c.country ? '<div class="t-lm c-var">' + M.esc(c.country) + '</div>' : '') + '</div>' +
              M.star(on, 22, ' data-star="' + c.code + '"', 'color-mix(in srgb, var(--on-surface-variant) 60%, transparent)') + '</div>';
          }).join(''));
        });
        return h + '</div>';
      }
      M.on(body, 'click', '[data-act]', function (e, b) {
        var a = b.getAttribute('data-act');
        if (a === 'login') M.go('uyelik'); else if (a === 'pick') M.go('takim-sec');
      });
      M.on(body, 'click', '[data-rm]', function (e, b) {
        e.stopPropagation();
        var t = b.getAttribute('data-rm');
        toggleTeam(t, false).then(function () { if (ctx.alive()) draw(); });
      });
      M.on(body, 'click', '[data-team]', function (e, b) { if (!e.target.closest('[data-rm]')) M.go('takim', b.getAttribute('data-team')); });
      M.on(body, 'click', '[data-star]', function (e, b) {
        e.stopPropagation();
        var on = toggleComp(b.getAttribute('data-star'));
        M.setStar(b, on);
      });
      // hazırlık maçlarının puan durumu yok
      M.on(body, 'click', '[data-comp]', function (e, b) { var cc = b.getAttribute('data-comp'); if (!e.target.closest('[data-star]') && cc !== 'FRI') M.go('puan', cc); });
      watch(ctx, function () { if (st.tab === 0) draw(); });
      draw();
      // sıradaki maçlar ve takımların ligi
      leagues().then(function (o) { leagueOf = o; if (ctx.alive() && st.tab === 0) draw(); });
      calendar().then(function (c) { cal = c; if (ctx.alive() && st.tab === 0) draw(); }).catch(function () {});
    },
  });
  /** takım -> bu sezon oynadığı lig (Engine.teamLeague): puan tablolarından */
  function leagues() {
    return M.bulletin.tables().then(function (t) {
      var o = {}, cs = (t && t.comps) || {};
      M.comps.forEach(function (c) { if (c.kind === 'league' && cs[c.code]) (cs[c.code].rows || []).forEach(function (r) { if (!(r.raw in o)) o[r.raw] = c.code; }); });
      return o;
    }).catch(function () { return {}; });
  }

  // ---------------------------------------------------------------- Favori takımların maçları
  M.page('favori-maclar', {
    title: function () { return 'Favori takımların maçları'; },
    render: function (ctx) {
      var el = ctx.el, cal = null, rows = [];
      el.innerHTML = '<div class="fv-fm"></div>';
      var root = el.firstChild;
      function draw() {
        var ts = teams().sort(function (a, b) { var x = M.team(a), y = M.team(b); return x < y ? -1 : x > y ? 1 : 0; });
        var set = {}; ts.forEach(function (t) { set[t] = 1; });
        var h = '';
        if (ts.length) {
          h += '<div class="t-lm c-var fv-fl">Favori takımların</div><div class="chips fv-chips">' + ts.map(function (t) {
            return M.chip(M.team(t), { lead: M.crest(t, 18), attrs: ' data-team="' + M.esc(t) + '"' });
          }).join('') + '</div><hr class="dv fv-hr">';
        }
        if (!cal) { root._h = null; root.innerHTML = h + M.spinner(); return; }
        var today = M.date.today(), from = M.date.shift(today, -1);
        rows = [];
        var days = Object.keys(cal).filter(function (d) { return d >= from; }).sort().map(function (d) {
          var ms = cal[d].filter(function (m) { return set[m.homeRaw] || set[m.awayRaw]; }).sort(function (a, b) { return a.kickoff < b.kickoff ? -1 : a.kickoff > b.kickoff ? 1 : 0; });
          return { d: d, ms: ms };
        }).filter(function (x) { return x.ms.length; });
        if (!days.length) {
          h += M.empty('star', 'Favori takımlarının yaklaşan maçı yok', 'Takım sayfasındaki yıldıza dokunarak takımları ekle. Maçları burada ve maç listesinin başında görünür; ilk 11, gol, kart ve sonuç bildirimleri telefonuna gelir.');
        } else {
          h += '<div class="fv-list fv-days">' + days.map(function (x) {
            return M.card('<div class="t-ts w6 fv-dh">' + M.esc(dayTitle(x.d, today) + ' · ' + x.ms.length + ' maç') + '</div><hr class="dv">' +
              x.ms.map(function (m, i) { rows.push({ m: m, d: x.d }); return (i > 0 ? '<hr class="dv ins">' : '') + matchRow(m, rows.length - 1); }).join(''));
          }).join('') + '</div>';
        }
        // değişmediyse yeniden çizilmez (canlı efekt katmanı silinmesin)
        if (root._h === h) return;
        root._h = h; root.innerHTML = h;
      }
      M.on(root, 'click', '[data-team]', function (e, b) { M.go('takim', b.getAttribute('data-team')); });
      M.on(root, 'click', '[data-i]', function (e, b) {
        var r = rows[+b.getAttribute('data-i')]; if (!r) return;
        M.go('mac', r.m.sched ? M.date.ymd(r.m.kickoff) : r.d, r.m.key);
      });
      watch(ctx, draw);
      draw();
      // canlı skor (bugünün ve dünün maçları)
      M.need('live').then(function () {
        if (!M.live || !ctx.alive()) return;
        M.live.start();
        var off = M.live.on(function () { if (!ctx.alive()) { off(); return; } if (cal) draw(); });
        if (cal) draw();
      }).catch(function () {});
      return calendar().then(function (c) { cal = c; if (ctx.alive()) draw(); });
    },
  });

  // ---------------------------------------------------------------- Favori takımlarını seç
  M.page('takim-sec', {
    title: function () { return 'Favori takımlarını seç'; },
    render: function (ctx) {
      var st = ctx.state, el = ctx.el, onboarding = ctx.p.args[0] === 'ilk';
      var leaguesList = M.comps.filter(function (c) { return c.kind === 'league'; });
      if (st.tab == null) st.tab = 0;
      el.classList.add('fv-pickpage');
      el.innerHTML = '<div class="fv-pick"><div class="fv-ptop">' + infoCard('bell', 'İstediğin kadar takım seç: lig, kupa, Avrupa ve milli maçlarda ilk 11, gol, kırmızı kart, kaçan penaltı ve sonuç bildirimleri gelir.') + '</div>' +
        '<div class="fv-ptabs"></div><div class="fv-plist"></div>' +
        '<div class="fv-bar">' + (onboarding ? '<button type="button" class="btn txt" data-done="1">Şimdi değil</button>' : '') + '<button type="button" class="btn fv-done" data-done="1"></button></div></div>';
      // son sekme milli takımlar (bülten üreticisinin reytinglerinde milli reytingi olanlar, Türkçe alfabe sırasıyla)
      var tabs = M.tabs(leaguesList.map(function (c) { return (c.flag ? c.flag + ' ' : '') + c.title; }).concat('🌍 Milli takımlar'), st.tab, function (i) { st.tab = i; draw(true); });
      M.$$('.tab', tabs).forEach(function (b, i) { var c = leaguesList[i]; if (c.flag) b.innerHTML = '<span class="flag">' + c.flag + '</span>&nbsp;' + M.esc(c.title); });
      el.querySelector('.fv-ptabs').appendChild(tabs);
      var list = el.querySelector('.fv-plist'), done = el.querySelector('.fv-done'), tables = null, nats = null;
      function count() { var n = teams().length; done.textContent = n ? 'Bitti · ' + n + ' takım' : 'Bitti'; }
      function draw(reset) {
        count();
        var natTab = st.tab >= leaguesList.length;
        if (natTab ? !nats : !tables) { list.innerHTML = M.spinner(); return; }
        var ts;
        if (natTab) {
          ts = nats.slice().sort(function (a, b) { return M.team(a).localeCompare(M.team(b), 'tr'); });
        } else {
          var c = leaguesList[st.tab], t = tables[c.code];
          ts = (t && t.rows || []).map(function (r) { return r.raw; });
          ts.sort(function (a, b) { var x = M.team(a), y = M.team(b); return x < y ? -1 : x > y ? 1 : 0; });
        }
        if (!ts.length) { list.innerHTML = '<div class="t-bm c-var" style="padding:16px">' + (natTab ? 'Milli takım listesi henüz yok.' : 'Bu ligin takım listesi henüz yok.') + '</div>'; return; }
        var s = SS();
        list.innerHTML = M.card(ts.map(function (raw, i) {
          var on = !!(s && s.isTeam(raw));
          return (i > 0 ? '<hr class="dv fv-dv">' : '') + '<div class="fv-prow" role="button" data-pick="' + M.esc(raw) + '">' + M.crest(raw, 34) +
            '<span class="t-tm f1 ell fv-tn">' + M.esc(M.team(raw)) + '</span><span class="fv-ps' + (on ? ' on' : '') + '" aria-label="' + (on ? 'Favorilerden çıkar' : 'Favorilerime ekle') + '">' + M.icon(on ? 'star' : 'starO', 26) + '</span></div>';
        }).join(''));
        if (reset) list.scrollTop = 0;
      }
      M.on(list, 'click', '[data-pick]', function (e, b) {
        var raw = b.getAttribute('data-pick'), s = SS();
        if (navigator.vibrate) try { navigator.vibrate(8); } catch (x) {}
        var star = b.querySelector('.fv-ps'), was = !!(s && s.isTeam(raw));
        toggleTeam(raw, true).then(function (r) {
          if (!r || !ctx.alive()) return;
          var on = !!r.on;
          star.classList.toggle('on', on); star.innerHTML = M.icon(on ? 'star' : 'starO', 26);
          star.setAttribute('aria-label', on ? 'Favorilerden çıkar' : 'Favorilerime ekle');
          count();
        });
        void was;
      });
      M.on(el, 'click', '[data-done]', function () {
        if (onboarding && teams().length) M.toast('Favori takımların kaydedildi: maçları listenin başında, bildirimleri hep açık.');
        M.back();
      });
      watch(ctx, function () { draw(); });
      draw();
      M.json('data/bulletin/ratings.json', { maxAge: 300e3 }).then(function (all) {
        nats = Object.keys(all || {}).filter(function (k) { return all[k] && all[k].n != null; });
      }, function () { nats = []; }).then(function () { if (ctx.alive()) draw(); });
      return M.bulletin.tables().then(function (t) { tables = (t && t.comps) || {}; if (ctx.alive()) draw(); });
    },
  });
})();
