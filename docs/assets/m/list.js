// Santra Live mobil site: ana sayfa maç listesi (uygulamada ui/MatchesScreen.kt + App.kt'deki liste kısmı).
// Üstte tek satırlık gün şeridi (‹ günler ›), altında: "Canlı (n)" süzgeci, Favoriler bölümü (favori takımların maçları ve
// favori maçlar), lig bölümleri
// (favori ligler başta; başlıkta "bayrak Ülke - Lig" ›, hafta · canlı · maç sayısı, yıldız, aç / kapa oku), maç satırları
// (saat / MS / canlı dakika, iki takım alt alta, skor hapı). Liste yana kaydırılınca önceki / sonraki maç günü; aşağı
// çekince yenilenir. Canlı skorlar ve efektler: live.js (M.live).
(function () {
  'use strict';
  var M = window.M, D = document;
  var KAPALI = 'santra-kapali-ligler';

  // ---------------------------------------------------------------- kalıcı küçük ayarlar (yalnızca bu tarayıcıda)
  function readJson(k, d) { try { var v = JSON.parse(localStorage.getItem(k) || 'null'); return v == null ? d : v; } catch (e) { return d; } }
  function writeJson(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} }

  // ---------------------------------------------------------------- favoriler (assets/sync.js SantraSync; yoksa bu tarayıcı)
  function favTeams() { var S = window.SantraSync; if (S) return S.state.teams || {}; var t = readJson('santra-fav-takim', null); return (t && t.t) || {}; }
  /** tek tek favorilenmiş maç (üyelik gerekmez; SantraSync, yoksa bu tarayıcıdaki liste) */
  function favMatch(k) { var S = window.SantraSync; if (S && S.isMatch) return S.isMatch(k); var l = readJson('santra-fav-mac', []); return Array.isArray(l) && l.indexOf(k) >= 0; }
  function teamFav(m) { var fav = favTeams(); return (m.homeRaw in fav) || (m.awayRaw in fav); }
  /** Favoriler bölümünde mi (FavState.isFav): favori takımın maçı ya da favori maç */
  function isFav(m) { return teamFav(m) || favMatch(m.key); }
  function favComps() { var S = window.SantraSync; if (S) return S.state.comps || []; var l = readJson('santra-fav-ligler', null); return (l && l.c) || []; }
  function toggleComp(code) {
    var S = window.SantraSync;
    if (S) return S.toggleComp(code);
    var c = favComps().slice(), i = c.indexOf(code);
    if (i < 0) c.push(code); else c.splice(i, 1);
    writeJson('santra-fav-ligler', { c: c, at: Date.now() });
    return i < 0;
  }

  // ---------------------------------------------------------------- yardımcılar
  var L = function () { return M.live; };
  function lv(m) { return L() ? L().find(m) : null; }
  function stateOf(m) { var x = lv(m); return x ? L().state(x) : null; }
  function isLiveNow(m) { return stateOf(m) === 'in' && !m.played; }
  // yay (Motion.softSpring: sönüm 0,82, sertlik 400)
  function spring(t, zeta, k) {
    var w = Math.sqrt(k), wd = w * Math.sqrt(1 - zeta * zeta);
    return t <= 0 ? 0 : 1 - Math.exp(-zeta * w * t) * (Math.cos(wd * t) + zeta * w / wd * Math.sin(wd * t));
  }
  function whistle(size) {
    // Components.kt WhistleIcon (standart emoji setinde düdük yok)
    return '<svg class="wh" viewBox="0 0 24 24" width="' + size + '" height="' + size + '" aria-hidden="true">' +
      '<rect x="10.08" y="7.2" width="13.44" height="5.28" rx="1.44" fill="#FFC107"/><circle cx="8.16" cy="14.4" r="7.2" fill="#FFC107"/>' +
      '<circle cx="8.16" cy="14.4" r="2.16" fill="#3A3A3A"/><circle cx="2.4" cy="7.68" r="1.92" fill="none" stroke="#FFC107" stroke-width="1.44"/></svg>';
  }
  function redBadge(n) {
    if (!n) return '';
    return '<i class="rcb' + (n > 1 ? ' n' : '') + '" role="img" aria-label="' + (n > 1 ? n + ' kırmızı kart' : 'Kırmızı kart') + '">' + (n > 1 ? n : '') + '</i>';
  }
  // canlı dakika: sondaki ' işareti yavaşça yanıp söner
  function liveClock(c) {
    var tick = /'$/.test(c);
    return '<span class="lc">' + M.esc(tick ? c.slice(0, -1) : c) + (tick ? '<i>\'</i>' : '') + '</span>';
  }

  // ---------------------------------------------------------------- maç satırı (MatchRow)
  function rowInfo(m) {
    var x = lv(m), s = x ? L().state(x) : null, played = !!m.played;
    var isLive = !played && s === 'in', liveDone = !played && s === 'post';
    var sc = x ? L().score(x) : null;
    var hs = played ? m.hg : (isLive || liveDone) && sc ? sc[0] : null;
    var as = played ? m.ag : (isLive || liveDone) && sc ? sc[1] : null;
    if (hs == null || as == null) hs = as = null;
    var pen = isLive ? L().penalty(x) : null;
    return { x: x, played: played, isLive: isLive, liveDone: liveDone, hs: hs, as: as, postponed: !played && !isLive && s === 'off',
      clock: isLive ? L().clock(x) : '', reds: [isLive || liveDone ? L().reds(x, true) : 0, isLive || liveDone ? L().reds(x, false) : 0], pen: pen };
  }
  function rowSig(m) { var r = rowInfo(m); return [r.isLive, r.liveDone, r.postponed, r.clock, r.hs, r.as, r.reds[0], r.reds[1], r.pen, isFav(m)].join('|'); }
  /** Yan yana düzende bir takım (MatchesScreen.kt TeamLine): ev sahibinde ad sağa yaslı + arma skora bitişik, deplasmanda tersi;
   *  kırmızı kart / penaltı adın skordan uzak yanında */
  function teamLine(raw, name, logo, em, dim, pen, reds, home) {
    var b = (reds ? redBadge(reds) : '') + (pen ? '<span class="pnb">' + whistle(15) + ' Penaltı</span>' : ''), c = M.crest(raw, 22, logo), n = '<span class="nm" data-r="' + M.esc(raw || name) + '">' + M.esc(name) + '</span>';
    return '<span class="mr-tl' + (home ? ' h' : '') + (em ? ' em' : '') + (dim ? ' dim' : '') + '">' + (home ? b + n + c : c + n + b) + '</span>';
  }
  /** TeamNameText kuralı: tam ad tek satırda, sığmazsa kısa ad (takım kütüphanesinden, MT.shortest), o da sığmazsa sonu "…" */
  var shortReady = null, fitT = 0;
  function refit() { clearTimeout(fitT); fitT = setTimeout(function () { if (window.MT && MT.L) fitNames(document); }, 150); }
  window.addEventListener('resize', refit);
  // yazı tipi sonradan yüklenince adlar genişler: yeniden sığdırılır
  if (document.fonts) { if (document.fonts.ready) document.fonts.ready.then(refit); if (document.fonts.addEventListener) document.fonts.addEventListener('loadingdone', refit); }
  // yazının gerçek genişliği kutudan geniş mi (scrollWidth tam sayıya yuvarlanır, yarım piksel taşma "…" gösterir)
  function over(el) {
    var rg = document.createRange(); rg.selectNodeContents(el);
    return rg.getBoundingClientRect().width > el.getBoundingClientRect().width + 0.25;
  }
  function fitNames(root) {
    if (!window.MT || !MT.L || !MT.shortest) {
      if (!shortReady) shortReady = M.need('team').then(function () { return MT.lib(); }).then(function () { fitNames(document); }).catch(function () { shortReady = null; });
      return;
    }
    M.$$('.mr-tl .nm[data-r]', root).forEach(function (el) {
      var full = el.getAttribute('data-f') || el.textContent, short = MT.shortest(el.getAttribute('data-r'));
      el.setAttribute('data-f', full);
      if (!el.offsetParent) return; // gizli bölüm: açılınca sığdırılır
      el.textContent = full;
      if (short && short !== full && over(el)) el.textContent = short;
    });
  }
  function rowInner(m, opt) {
    var r = rowInfo(m), hs = r.hs, as = r.as;
    var finished = (r.played || r.liveDone) && hs != null;
    var homeWon = finished && hs > as, awayWon = finished && as > hs;
    var t;
    if (r.isLive) t = liveClock(r.clock);
    else if (r.played || r.liveDone) t = '<span class="ms">MS</span>';
    else if (r.postponed) t = '<span class="ert">Ert.</span>';
    else t = m.timeTbd ? '' : M.esc(M.date.hm(m.kickoff));
    // ortada skor hapı ya da "v" (MatchesScreen.kt MatchRow)
    var mid;
    if (hs != null) {
      var dig = function (v, win) {
        var cls = (win || r.isLive) ? ' xb' : '';
        if (!r.isLive && finished && !win && hs !== as) cls += ' lo';
        return '<b class="' + cls.trim() + '">' + v + '</b>';
      };
      mid = '<span class="pl">' + dig(hs, hs > as) + '<i> - </i>' + dig(as, as > hs) + '</span>';
    } else mid = '<span class="v">v</span>';
    var h = '<div class="mr-r"><span class="mr-t">' + t + '</span>' +
      teamLine(m.homeRaw, m.home, m.homeLogo, homeWon || (r.isLive && hs != null && hs > as), awayWon, r.isLive && r.pen === true, r.reds[0], true) +
      '<span class="mr-s' + (r.isLive ? ' live' : '') + '">' + mid + '</span>' +
      teamLine(m.awayRaw, m.away, m.awayLogo, awayWon || (r.isLive && hs != null && as > hs), homeWon, r.isLive && r.pen === false, r.reds[1], false);
    // favori yıldızı (MatchRow RowStar; üyelik gerekmez, favori takımın maçında hep dolu)
    h += M.star(isFav(m), 20, ' data-fm="' + M.esc(m.key) + '"').replace('class="star', 'class="star mr-fs');
    h += '</div>';
    var sub = [opt.comp ? String(M.comp(m.comp).title || m.compTitle || '').split(' (')[0] : null, opt.stage ? m.stage : null].filter(Boolean).join(' · ');
    if (sub) h += '<div class="mr-st">' + M.esc(sub) + '</div>';
    return h;
  }
  function rowLabel(m) {
    var r = rowInfo(m), teams = m.home + ' - ' + m.away;
    if (r.isLive) return teams + ', canlı, ' + r.clock + ', skor ' + r.hs + ' - ' + r.as;
    if (r.played || r.liveDone) return teams + ', maç sonu ' + r.hs + ' - ' + r.as;
    if (r.postponed) return teams + ', ertelendi';
    return teams + (m.timeTbd ? ', saati belli değil' : ', saat ' + M.date.hm(m.kickoff));
  }
  function rowHtml(m, opt) {
    return '<div class="mr" role="button" tabindex="0" data-k="' + M.esc(m.key) + '" data-fxk="' + M.esc(m.key) + '" aria-label="' + M.esc(rowLabel(m)) + '">' +
      '<i class="cf"></i><div class="mr-c">' + rowInner(m, opt) + '</div></div>';
  }

  // ---------------------------------------------------------------- bölümler
  // bölüm kodu: yarışma kodu, Avrupa kupasında Türk takımlarının bölümü "TR-<kupa>" (uygulamadaki ListGroup.code)
  function compOf(code) { return code.indexOf('TR-') === 0 ? code.slice(3) : code; }
  function sharedStage(code, list) {
    if (M.comp(compOf(code)).domestic) {
      var cnt = {}, best = null, bn = 0;
      list.forEach(function (m) { if (m.stage) { cnt[m.stage] = (cnt[m.stage] || 0) + 1; if (cnt[m.stage] > bn) { bn = cnt[m.stage]; best = m.stage; } } });
      return best;
    }
    var d = {}; list.forEach(function (m) { d[m.stage == null ? '\u0000' : m.stage] = 1; });
    var k = Object.keys(d);
    return k.length === 1 && k[0] !== '\u0000' ? k[0] : null;
  }
  function leagueSub(code, list) {
    var ln = list.filter(function (m) { return stateOf(m) === 'in'; }).length;
    return [sharedStage(code, list), ln ? ln + ' canlı' : null, list.length + ' maç'].filter(Boolean).join(' · ');
  }
  function favSub(list) {
    var ln = list.filter(function (m) { return stateOf(m) === 'in'; }).length;
    return ln ? ln + ' canlı • ' + list.length + ' maç' : list.length + ' maç';
  }
  function leagueHtml(code, list, closed, canToggle, fav) {
    // Türk takımları bölümü: başlık "UEFA Avrupa Ligi - 🇹🇷 Türk takımları", dokununca kupanın tablosu / ağacı, yıldız yok
    var cc = compOf(code), tr = cc !== code, c = M.comp(cc), ss = sharedStage(code, list);
    var head = '<div class="lgc-h' + (c.domestic ? '' : ' cup') + '">' +
      // hazırlık maçlarının puan durumu yok: bağlantı ve ok yok
      '<button type="button" class="lgc-t"' + (cc !== 'FRI' ? ' data-tbl="' + M.esc(cc) + '"' : '') + '>' + (c.country ? '' : '<span class="lgc-l">' + M.cupLogo(cc, 20) + '</span>') +
      '<span class="lgc-c"><span class="lgc-n"><span class="ell">' + (tr ? M.esc(c.title) + ' - <span class="flag">' + M.comp('T1').flag + '</span> Türk takımları' : M.compTitle(cc)) + '</span>' + (cc !== 'FRI' ? M.icon('right', 18, 'go') : '') + '</span>' +
      '<span class="lgc-s ell" data-sub="' + M.esc(code) + '">' + M.esc(leagueSub(code, list)) + '</span></span></button>' +
      (tr ? '' : M.star(fav, 20, ' data-star="' + M.esc(code) + '"', 'color-mix(in srgb, currentColor 55%, transparent)')) +
      (canToggle ? '<button type="button" class="ib lgc-x' + (closed ? ' closed' : '') + '" data-tg="' + M.esc(code) + '" aria-label="' + (closed ? 'Maçları göster' : 'Maçları gizle') + '" aria-expanded="' + !closed + '">' + M.icon('up') + '</button>'
        : '<span style="width:12px;flex:none"></span>') + '</div>';
    var rows = list.map(function (m, i) { return (i ? '<hr class="mr-dv">' : '') + rowHtml(m, { stage: m.stage != null && m.stage !== ss }); }).join('');
    return '<div class="sc lgc" data-c="' + M.esc(code) + '">' + head + '<div class="lgc-b' + (closed ? ' closed' : '') + '"' + (closed ? ' style="height:0"' : '') + '>' + rows + '</div></div>';
  }
  function favHtml(list) {
    return '<div class="sc lgc fav"><div class="fv-h">' + M.icon('star', 18, 'st') + '<span class="tt">Favoriler</span>' +
      '<span class="n" data-sub="__fav">' + M.esc(favSub(list)) + '</span><button type="button" class="all" data-all aria-label="Bütün favori maçları göster">Tümü ›</button></div>' +
      list.map(function (m, i) { return (i ? '<hr class="mr-dv fv">' : '') + rowHtml(m, { stage: true, comp: true }); }).join('') + '</div>';
  }

  // ---------------------------------------------------------------- sayfa
  M.page('', {
    title: function () { return ''; },
    render: function (ctx) {
      var st = ctx.state, el = ctx.el;
      if (st.onlyLive == null) st.onlyLive = false;
      el.classList.add('ml-page');
      el.innerHTML = '<div class="ml-ptr" aria-hidden="true"><svg viewBox="0 0 40 40"><circle cx="20" cy="20" r="8.5"/></svg></div>' +
        '<div class="ml-bar"><button type="button" class="ml-ar" data-dir="-1" aria-label="Önceki gün">' + M.icon('left') + '</button>' +
        '<div class="ml-strip" role="tablist"></div><button type="button" class="ml-ar" data-dir="1" aria-label="Sonraki gün">' + M.icon('right') + '</button></div>' +
        '<div class="ml-dim"><div class="ml-drag"><div class="ml-list">' + [3, 2, 3].map(function (n) { return M.skeleton(n); }).join('') + '</div></div></div>';
      var strip = M.$('.ml-strip', el), dim = M.$('.ml-dim', el), drag = M.$('.ml-drag', el), listEl = M.$('.ml-list', el), ptr = M.$('.ml-ptr', el);
      var index = null, days = [], all = [], today = M.date.today(), data = null, gen = 0, lastDay = null, structSig = '', sigs = {}, prevRows = {};
      var collapsed = readJson(KAPALI, []);
      var offs = [];
      function alive() { if (ctx.alive()) return true; offs.forEach(function (f) { f(); }); offs = []; return false; }

      // bülten günleri (-2..+7) ve sezonun geçmiş günleri (index.json "past"): gün şeridi uygulamadaki gibi bütün sezon
      function setIndex(ix) {
        index = ix;
        days = ((ix && ix.days) || []).map(function (x) { return x.date; });
        all = ((ix && ix.past) || []).map(function (x) { return x.date; }).filter(function (d) { return days.indexOf(d) < 0; }).concat(days);
      }
      function defaultDay() {
        if (days.indexOf(today) >= 0) return today;
        for (var i = 0; i < days.length; i++) if (days[i] > today) return days[i];
        return days.length ? days[days.length - 1] : today;
      }
      // dünün bitmemiş maçı (MainViewModel.bulletinDay): sürüyor (başlayalı en fazla 4 saat) ya da
      // başlayalı 3 saat olmamış ve bittiği / ertelendiği görülmemiş
      function unfinished(m) {
        if (m.played || m.timeTbd) return false;
        var s = stateOf(m), age = Date.now() - Date.parse(m.kickoff);
        if (s === 'post' || s === 'off') return false;
        return age >= 0 && age < (s === 'in' ? 4 : 3) * 3600e3;
      }
      // gün seçilmemişken açılan gün (kullanıcı kuralı): dünün bütün maçları bitmeden yeni güne geçilmez
      function autoDay() {
        var y = M.date.shift(today, -1), d = defaultDay();
        if (Date.now() - Date.parse(today + 'T00:00:00+03:00') >= 4 * 3600e3 || days.indexOf(y) < 0) return Promise.resolve(d);
        return M.bulletin.day(y).then(function (j) {
          var ms = (j && j.matches) || [];
          return ms.some(unfinished) ? y : d;
        }).catch(function () { return d; });
      }
      // ---------------------------------------------------------- gün şeridi (DateBar, DayChip)
      function drawStrip(anim) {
        var day = st.day;
        strip.innerHTML = all.map(function (d) {
          var on = d === day, td = d === today, n = M.date.noon(d);
          return '<button type="button" class="dc' + (on ? ' on' : '') + (td ? ' td' : '') + '" role="tab" aria-selected="' + on + '" data-d="' + d + '" aria-label="' +
            M.esc((td ? 'Bugün, ' : '') + M.date.dayMonthLong(n) + ' ' + M.date.long(n).split(' ').pop()) + '"><span class="w">' + M.esc(td ? 'Bugün' : M.date.weekday(n)) +
            '</span><span class="d">' + M.esc(M.date.dayMonth(n)) + '</span></button>';
        }).join('');
        placeStrip(anim);
        arrows();
      }
      function arrows() {
        var i = all.indexOf(st.day);
        M.$('[data-dir="-1"]', el).disabled = !(i > 0 || (i < 0 && all.some(function (d) { return d < st.day; })));
        M.$('[data-dir="1"]', el).disabled = !(i >= 0 ? i < all.length - 1 : all.some(function (d) { return d > st.day; }));
      }
      function placeStrip(anim) {
        var i = all.indexOf(st.day);
        if (i < 0) { i = all.findIndex(function (d) { return d > st.day; }); if (i < 0) i = 0; }
        // seçili gün şeridin ortasında (uçlarda şerit kenara dayanır; MatchesScreen.kt DateBar ile aynı)
        var b = strip.children[i];
        if (!b) return;
        strip.scrollTo({ left: Math.max(0, b.offsetLeft - strip.offsetLeft + b.offsetWidth / 2 - strip.clientWidth / 2), behavior: anim ? 'smooth' : 'auto' });
      }
      function step(dir) {
        var i = all.indexOf(st.day), t = null;
        if (i >= 0) t = all[i + dir];
        else t = dir > 0 ? all.filter(function (d) { return d > st.day; })[0] : all.filter(function (d) { return d < st.day; }).pop();
        return t || null;
      }
      function changeDay(d, auto) {
        if (!d) return;
        st.auto = !!auto;
        if (d !== st.day) st.onlyLive = false;
        el.scrollTop = 0;
        go(d);
      }

      // ---------------------------------------------------------- veri
      function carries(d) {
        var y = M.date.shift(today, -1);
        return d !== y && (d === today || (days.indexOf(today) < 0 && d === defaultDay())) && days.indexOf(y) >= 0;
      }
      function go(d, quiet) {
        var g = ++gen;
        var prevDay = st.day;
        st.day = d;
        drawStrip(true);
        // önceki liste yeni gün hazırlanana kadar soluk (boş ekran / dönen simge yerine)
        if (data && data.day !== d) dim.classList.add('stale');
        var y = M.date.shift(today, -1);
        var opt = quiet ? { maxAge: 0 } : null;
        // bültende olmayan gün: maç yok (uygulamada takvimde olmayan gün)
        var p1 = all.indexOf(d) < 0 ? Promise.resolve({ matches: [] }) : quiet ? M.json('data/bulletin/' + d + '.json', opt) : M.bulletin.day(d);
        var p2 = carries(d) ? (quiet ? M.json('data/bulletin/' + y + '.json', opt) : M.bulletin.day(y)).catch(function () { return null; }) : Promise.resolve(null);
        return Promise.all([p1, p2]).then(function (r) {
          if (g !== gen || !alive()) return;
          var ms = (r[0] && r[0].matches) || [];
          ms.forEach(function (m) { m.__day = d; });
          var cy = ((r[1] && r[1].matches) || []).filter(function (m) { return !m.played; });
          cy.forEach(function (m) { m.__day = y; });
          var old = data;
          data = { day: d, matches: ms, carry: cy };
          ms.concat(cy).forEach(function (m) { if (L()) L().find(m); });
          dim.classList.remove('stale');
          var dir = old && old.day !== d ? (d > old.day ? 1 : -1) : 0;
          render(true);
          if (dir) appear(dir);
          noteCheck(g);
        }).catch(function (e) {
          if (g !== gen || !alive()) return;
          console.error(e);
          dim.classList.remove('stale');
          if (!data || data.day !== d) { data = null; listEl.innerHTML = M.failHtml().replace(/^<div class="list">|<\/div>$/g, ''); }
        });
      }
      // gün geçişi: yeni liste gidilen yönden kayarak belirir (Motion.PAGE_IN, EmphasizedDecelerate)
      function appear(dir) {
        if (!listEl.animate) return;
        listEl.animate([{ transform: 'translateX(' + (dir * 56) + 'px)', opacity: 0.25 }, { transform: 'none', opacity: 1 }],
          { duration: 420, easing: 'cubic-bezier(.05,.7,.1,1)' });
      }
      // lig fikstürleri yalnızca birkaç gün sonrasına kadar: bu günde ve sonrasında lig maçı yoksa not
      function noteCheck(g) {
        var d = st.day;
        if (!data || data.matches.some(function (m) { return M.comp(m.comp).domestic; })) return;
        var later = days.filter(function (x) { return x > d; });
        Promise.all(later.map(function (x) { return M.bulletin.day(x).catch(function () { return null; }); })).then(function (r) {
          if (g !== gen || !alive() || st.day !== d) return;
          var any = r.some(function (f) { return f && f.matches.some(function (m) { return M.comp(m.comp).domestic; }); });
          var past = days.filter(function (x) { return x < d; });
          if (!any && past.length && !M.$('.ml-note', listEl)) {
            listEl.insertAdjacentHTML('beforeend', '<div class="ml-note t-bs c-var">Lig fikstürleri veri kaynağında yalnızca önümüzdeki birkaç gün için yayınlanır; bu tarihte şimdilik yalnızca kupa maçları görünür.</div>');
            st.note = d;
          }
        });
      }

      // ---------------------------------------------------------- liste
      function view() {
        var fc = favComps();
        var isTeam = isFav;
        var carried = data.carry.filter(function (m) { return stateOf(m) === 'in'; });
        var all = carried.concat(data.matches);
        var liveTotal = all.filter(isLiveNow).length;
        var only = st.onlyLive && liveTotal > 0;
        var favList = all.filter(function (m) { return isTeam(m) && (!only || isLiveNow(m)); })
          .sort(function (a, b) { return new Date(a.kickoff) - new Date(b.kickoff); });
        var by = {}, order = [];
        // sıra: Avrupa kupalarındaki Türk takımları (kupa başına ayrı başlık), Avrupa kupaları, favori ligler, diğerleri
        all.forEach(function (m) {
          if (isTeam(m)) return;
          var g = m.tr && M.comp(m.comp).euro ? 'TR-' + m.comp : m.comp;
          if (!by[g]) { by[g] = []; order.push(g); } by[g].push(m);
        });
        function rank(g) { var c = M.comp(compOf(g)); return [g === c.code ? 1 : 0, c.euro ? 0 : 1, fc.indexOf(c.code) < 0 ? 1 : 0, c.ordinal]; }
        order.sort(function (a, b) { var x = rank(a), y = rank(b); for (var i = 0; i < 4; i++) if (x[i] !== y[i]) return x[i] - y[i]; return 0; });
        var groups = order.map(function (c) { return [c, only ? by[c].filter(isLiveNow) : by[c]]; }).filter(function (g) { return g[1].length; });
        return { liveTotal: liveTotal, only: only, favList: favList, groups: groups, fc: fc };
      }
      function sigOf(v) {
        return [v.liveTotal > 0, v.only, v.fc.join(','), v.favList.map(function (m) { return m.key; }).join(','),
          v.groups.map(function (g) { return g[0] + ':' + g[1].map(function (m) { return m.key; }).join(','); }).join(';')].join('#');
      }
      function render(force) {
        if (!data) return;
        var v = view(), sig = sigOf(v) + '#' + collapsed.join(',');
        if (!force && sig === structSig) return patch(v);
        structSig = sig;
        var top = el.scrollTop;
        var h = '';
        if (!v.groups.length && !v.favList.length) {
          h = M.empty('date', 'Bu tarihte maç yok', 'Başka bir güne geçmek için üstteki günlere dokun ya da listeyi yana kaydır. Bugüne dönmek için en üstteki logoya dokun.');
        } else {
          if (v.liveTotal > 0) h += '<div class="ml-tools">' + M.chip('Canlı (' + v.liveTotal + ')', { on: v.only, lead: '<i class="ldot"></i>', attrs: ' data-live' }) + '</div>';
          if (v.favList.length) h += favHtml(v.favList);
          v.groups.forEach(function (g) {
            var closed = collapsed.indexOf(g[0]) >= 0 && !v.only;
            h += leagueHtml(g[0], g[1], closed, !v.only, v.fc.indexOf(g[0]) >= 0);
          });
        }
        listEl.innerHTML = h;
        fitNames(listEl);
        if (st.note === st.day) noteCheck(gen);
        sigs = {};
        data.matches.concat(data.carry).forEach(function (m) { sigs[m.key] = rowSig(m); });
        M.$$('.mr', listEl).forEach(function (r) { r._sig = sigs[r.getAttribute('data-k')]; });
        // liste olduğu yerde kalır (lig favoriye eklenip çıkarılınca bölüm animasyonsuz yerine geçer)
        el.scrollTop = top;
      }
      // canlı skor: yalnızca değişen satırlar ve başlık sayıları yerinde güncellenir (efekt katmanları bozulmaz)
      function patch(v) {
        var byKey = {};
        data.matches.concat(data.carry).forEach(function (m) { byKey[m.key] = m; });
        M.$$('.mr', listEl).forEach(function (r) {
          var m = byKey[r.getAttribute('data-k')]; if (!m) return;
          var s = rowSig(m);
          if (r._sig === s) return;
          sigs[m.key] = r._sig = s;
          var fav = !!r.closest('.fav');
          var c = r.querySelector('.mr-c');
          var grp = r.closest('.lgc');
          var ss = grp && !fav ? sharedStage(grp.getAttribute('data-c'), v.groups.filter(function (g) { return g[0] === grp.getAttribute('data-c'); }).map(function (g) { return g[1]; })[0] || []) : null;
          c.innerHTML = rowInner(m, fav ? { stage: true, comp: true } : { stage: m.stage != null && m.stage !== ss });
          fitNames(c);
          r.setAttribute('aria-label', rowLabel(m));
        });
        v.groups.forEach(function (g) { var s = M.$('[data-sub="' + g[0] + '"]', listEl); if (s) s.textContent = leagueSub(g[0], g[1]); });
        var fs = M.$('[data-sub="__fav"]', listEl); if (fs) fs.textContent = favSub(v.favList);
        var ch = M.$('[data-live] span', listEl); if (ch) ch.textContent = 'Canlı (' + v.liveTotal + ')';
      }
      // yeni kart: satır kartın renginde üç kez yanıp söner (her kart için)
      function flashCards(r, list) {
        var cf = r.querySelector('.cf'); if (!cf || !cf.animate) return;
        var i = 0;
        (function nextCard() {
          if (i >= list.length || !cf.isConnected) return;
          cf.style.background = list[i++] ? 'rgba(229,57,53,.45)' : 'rgba(255,208,0,.45)';
          var a = cf.animate([{ opacity: 0, offset: 0 }, { opacity: 1, offset: 0.1222 }, { opacity: 0, offset: 0.3333 }, { opacity: 1, offset: 0.4556 }, { opacity: 0, offset: 0.6667 }, { opacity: 1, offset: 0.7889 }, { opacity: 0, offset: 1 }],
            { duration: 1800, easing: 'linear' });
          a.onfinish = nextCard;
        })();
      }
      function onLive(info) {
        if (!alive() || !data) return;
        (info && info.changed || []).forEach(function (k) {
          var m = null;
          data.matches.concat(data.carry).some(function (x) { if (x.key === k) { m = x; return true; } return false; });
          if (!m) return;
          var row = lv(m), prev = prevRows[k];
          prevRows[k] = row;
          var c = prev && row ? L().cards(prev, row) : null;
          if (c && L().state(row) === 'in') M.$$('.mr', listEl).forEach(function (r) { if (r.getAttribute('data-k') === k) flashCards(r, c); });
        });
        render(false);
      }

      // ---------------------------------------------------------- dokunma
      M.on(el, 'click', '.dc', function (e, b) { changeDay(b.getAttribute('data-d')); });
      M.on(el, 'click', '.ml-ar', function (e, b) { changeDay(step(+b.getAttribute('data-dir'))); });
      M.on(listEl, 'click', '[data-live]', function () { st.onlyLive = !st.onlyLive; render(true); });
      M.on(listEl, 'click', '[data-all]', function () { M.go('favori-maclar'); });
      M.on(listEl, 'click', '[data-tbl]', function (e, b) { M.go('puan', b.getAttribute('data-tbl')); });
      M.on(listEl, 'click', '[data-star]', function (e, b) {
        e.stopPropagation();
        var code = b.getAttribute('data-star');
        toggleComp(code);
        if (navigator.vibrate) try { navigator.vibrate(12); } catch (x) {}
        render(true);
        var nb = M.$('[data-star="' + code + '"]', listEl);
        if (nb) { nb.classList.remove('pop'); void nb.offsetWidth; nb.classList.add('pop'); }
      });
      M.on(listEl, 'click', '[data-tg]', function (e, b) {
        var code = b.getAttribute('data-tg'), i = collapsed.indexOf(code), closing = i < 0;
        if (closing) collapsed.push(code); else collapsed.splice(i, 1);
        writeJson(KAPALI, collapsed);
        structSig = structSig.replace(/#[^#]*$/, '#' + collapsed.join(','));
        b.classList.toggle('closed', closing);
        b.setAttribute('aria-label', closing ? 'Maçları göster' : 'Maçları gizle');
        b.setAttribute('aria-expanded', String(!closing));
        var body = b.closest('.lgc').querySelector('.lgc-b');
        toggleBody(body, closing);
        if (!closing) fitNames(body);
      });
      // maç yıldızı: satırın açılmasından önce (aynı dinleyicide sonraki işleyici çalışmaz)
      M.on(listEl, 'click', '[data-fm]', function (e, b) {
        e.stopImmediatePropagation();
        var k = b.getAttribute('data-fm'), m = null;
        data.matches.concat(data.carry).some(function (x) { if (x.key === k) { m = x; return true; } return false; });
        if (!m) return;
        M.toggleMatchFav(m).then(function () { render(true); var nb = M.$('.fav [data-fm="' + k + '"]', listEl) || M.$('[data-fm="' + k + '"]', listEl); if (nb) M.setStar(nb, isFav(m)); });
      });
      M.on(listEl, 'click', '.mr', function (e, r) {
        var k = r.getAttribute('data-k'), m = null;
        data.matches.concat(data.carry).some(function (x) { if (x.key === k) { m = x; return true; } return false; });
        if (m) M.go('mac', m.__day, m.key);
      });
      listEl.addEventListener('keydown', function (e) {
        if ((e.key === 'Enter' || e.key === ' ') && e.target.classList && e.target.classList.contains('mr')) { e.preventDefault(); e.target.click(); }
      });
      // lig bölümü yumuşakça açılıp kapanır (expandVertically yay + fadeIn; shrinkVertically 260 ms + fadeOut 140 ms)
      function toggleBody(body, closing) {
        var h = body.scrollHeight;
        body.getAnimations && body.getAnimations().forEach(function (a) { a.cancel(); });
        body.classList.toggle('closed', closing);
        if (!body.animate) { body.style.height = closing ? '0' : ''; return; }
        if (closing) {
          body.style.height = '0';
          body.animate([{ height: h + 'px' }, { height: '0px' }], { duration: 260, easing: 'cubic-bezier(.2,0,0,1)' });
          body.animate([{ opacity: 1 }, { opacity: 0 }], { duration: 140, fill: 'none' });
        } else {
          body.style.height = '';
          // yay (sönüm 0,82): hafif aşarak yerine oturur
          var fr = [];
          for (var i = 0; i <= 24; i++) { var t = i / 24 * 0.45; fr.push({ height: (h * spring(t, 0.82, 400)) + 'px', offset: i / 24 }); }
          fr[fr.length - 1].height = h + 'px';
          body.animate(fr, { duration: 450, easing: 'linear' });
          body.animate([{ opacity: 0 }, { opacity: 0, offset: 0.13 }, { opacity: 1 }], { duration: 300 });
        }
      }

      // yana sürükleyince önceki / sonraki maç günü (parmağı yarı hızla izler, en fazla ekranın beşte biri);
      // en üstteyken aşağı çekince yenilenir (PullToRefresh)
      (function gestures() {
        var sx = 0, sy = 0, axis = null, total = 0, dx = 0, pull = 0, active = false, refreshing = false, raf = 0;
        var LIMIT = 72, TH = 80;
        function setDrag(x) {
          var w = Math.max(1, el.clientWidth);
          drag.style.transform = x ? 'translateX(' + x + 'px)' : '';
          drag.style.opacity = x ? String(1 - Math.abs(x) / w * 0.8) : '';
        }
        function back(from) {
          cancelAnimationFrame(raf);
          var t0 = performance.now();
          (function f(now) {
            var t = (now - t0) / 1000, v = from * (1 - spring(t, 0.82, 400));
            if (t > 0.6) { setDrag(0); return; }
            setDrag(v); raf = requestAnimationFrame(f);
          })(t0);
        }
        function setPull(d, anim) {
          ptr.style.transition = anim ? 'transform .3s cubic-bezier(.2,0,0,1), opacity .3s' : 'none';
          var p = Math.min(d / TH, 1.6);
          ptr.style.transform = 'translate(-50%,' + (Math.min(d, TH * 1.4) - 40) + 'px)';
          ptr.style.opacity = d > 0 ? '1' : '0';
          var c = ptr.querySelector('circle'), len = 2 * Math.PI * 8.5;
          c.style.strokeDasharray = (Math.min(p, 1) * 0.8 * len) + ' ' + len;
          c.style.transform = 'rotate(' + (p * 180 - 90) + 'deg)';
        }
        el.addEventListener('touchstart', function (e) {
          if (e.touches.length !== 1 || refreshing) return;
          var t = e.touches[0];
          if (e.target.closest('.ml-bar') || t.clientX <= 24 && M.stack.length > 1) { active = false; return; }
          sx = t.clientX; sy = t.clientY; axis = null; total = 0; dx = 0; pull = 0; active = true;
          cancelAnimationFrame(raf);
        }, { passive: true });
        el.addEventListener('touchmove', function (e) {
          if (!active) return;
          var t = e.touches[0], mx = t.clientX - sx, my = t.clientY - sy;
          if (!axis) {
            if (Math.abs(mx) > 10 && Math.abs(mx) > Math.abs(my)) axis = 'x';
            else if (Math.abs(my) > 10) axis = my > 0 && el.scrollTop <= 0 ? 'y' : 'n';
            else return;
          }
          if (axis === 'x') {
            if (e.cancelable) e.preventDefault();
            total = mx;
            var w = el.clientWidth / 5;
            dx = Math.max(-w, Math.min(w, total * 0.45));
            setDrag(dx);
          } else if (axis === 'y') {
            if (el.scrollTop > 0) return;
            if (e.cancelable) e.preventDefault();
            pull = Math.max(0, my * 0.5);
            setPull(pull, false);
          }
        }, { passive: false });
        function end() {
          if (!active) return;
          active = false;
          if (axis === 'x') {
            var target = total <= -LIMIT ? step(1) : total >= LIMIT ? step(-1) : null;
            if (target) changeDay(target);
            back(dx);
          } else if (axis === 'y') {
            if (pull >= TH) {
              refreshing = true;
              setPull(TH, true); ptr.classList.add('spin');
              var t0 = Date.now();
              refresh().then(function () {
                setTimeout(function () { refreshing = false; ptr.classList.remove('spin'); setPull(0, true); }, Math.max(0, 600 - (Date.now() - t0)));
              });
            } else setPull(0, true);
          }
          axis = null;
        }
        el.addEventListener('touchend', end);
        el.addEventListener('touchcancel', end);
      })();

      // veriler: aşağı çekince ve 5 dakikada bir (uygulamada checkDataUpdate) sessizce yenilenir
      function refresh() {
        var d = st.day;
        return Promise.all([
          M.json('data/bulletin/index.json', { maxAge: 0 }).then(function (ix) { if (ix && ix.days) setIndex(ix); }).catch(function () {}),
          L() ? L().refresh() : null,
        ]).then(function () { if (alive() && st.day === d) { drawStrip(false); return go(d, true); } });
      }
      var dataTimer = setInterval(function () {
        if (!alive()) { clearInterval(dataTimer); return; }
        if (D.hidden) return;
        // gece yarısı geçtiyse: bugün seçiliyse (ya da gün kendiliğinden seçildiyse) yeni gün seçilir; dünün maçları sürüyorsa dünde kalınır
        var now = M.date.today();
        if (now !== today) { var was = st.day === today; today = now; if (was || st.auto) { M.bulletin.index().then(function (ix) { setIndex(ix); return autoDay(); }).then(function (d) { if (alive()) changeDay(d, true); }); return; } drawStrip(false); }
        // dünde bekleniyorsa: son maç bitince bugüne geçilir
        if (st.auto && data && data.day === st.day && st.day === M.date.shift(today, -1) && !data.matches.some(unfinished)) changeDay(defaultDay(), true);
        if (Date.now() - (st.dataAt || 0) >= 300e3) { st.dataAt = Date.now(); refresh(); }
      }, 30e3);

      // ---------------------------------------------------------- olaylar
      offs.push(M.sub('today', function () {
        // logoya dokununca: bugünün maçları ve listenin en üstü
        if (!alive()) return;
        st.onlyLive = false;
        autoDay().then(function (d) {
          if (!alive()) return;
          if (d !== st.day) changeDay(d, true);
          else { st.auto = true; render(true); el.scrollTo({ top: 0, behavior: 'smooth' }); }
        });
      }));
      offs.push(M.sub('day', function (d) { if (alive() && d && d !== st.day) changeDay(d); }));
      offs.push(M.sub('account', function () { if (alive()) render(false); }));

      return M.need('live').then(function () {
        if (!alive()) return;
        L().start();
        offs.push(L().on(onLive));
        return M.bulletin.index();
      }).then(function (ix) {
        if (!alive()) return;
        setIndex(ix);
        var first = M.initialDay; M.initialDay = null;
        st.dataAt = Date.now();
        if (window.SantraSync && window.SantraSync.on) window.SantraSync.on(function () { if (alive()) render(false); });
        if (first || st.day) go(first || st.day);
        else autoDay().then(function (d) { if (alive()) { st.auto = true; go(d); } });
      });
    },
  });
})();
