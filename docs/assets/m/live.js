// Santra Live mobil site: ortak canlı skor modülü (uygulamada data/LiveService.kt, MainViewModel.refreshLive / applyLive,
// ui/GoalToast.kt). Sunucudaki live_fx_v tablosundan changed_at ile yalnızca değişen satırlar alınır (anon anahtar).
//
// ARAYÜZ (başka ekranlar da kullanır):
//   M.need('live').then(...)       yükler
//   M.live.start()                 idempotent: canlı yoklamayı başlatır (ekran öndeyken 10 sn'de bir, yalnızca yoklanması
//                                  gereken maç varken ağ isteği; ilk yoklamada bütün satırlar, sonra changed_at ile değişenler,
//                                  3 dakikada bir bütün liste)
//   M.live.find(m)                 bülten maç nesnesi m için canlı satır (live_fx_v'nin ham satırı: LIVE_COLS alanları) ya da
//                                  null. Maçı izlenenlere ekler (günü sorguya girer; satır gelince on() aboneleri çağrılır)
//   M.live.on(fn)                  her güncellemede fn({changed: [maç anahtarları]}) çağrılır; dönüş: aboneliği bırakan işlev
//   M.live.fx(el, m, prev, row)    GoalToast efektleri: prev -> row farkı gol / kırmızı kart / penaltı / kaçan penaltı / iptal
//                                  edilen penaltıysa el (skor alanı) içinde oynatır; dönüş: {kind, home} ya da null.
//                                  el alçaksa (< 120px) maç satırı / küçük skor kartı düzeni, değilse büyük skor kartı düzeni.
// Ek yardımcılar:
//   M.live.state(row)  'pre' | 'in' | 'post' | 'off' (ertelendi / iptal)    M.live.clock(row)  "67'", "45'+2'", "İY", "MS" ...
//   M.live.score(row)  [ev, dep] ya da null      M.live.reds(row, home)  kırmızı kart sayısı
//   M.live.penalty(row) bekleyen penaltı (true ev sahibi, false deplasman, null yok)
//   M.live.detect(prev, row) efekt türü {kind: 'goal'|'red'|'pen'|'kp'|'pi', home, player} ya da null
//   M.live.cards(prev, row)  yeni kartlar ([true = kırmızı, false = sarı]) ya da null (maç satırındaki kart yanıp sönmesi)
//   M.live.play(el, m, row, kind, home)  efekti doğrudan oynatır (deneme / ekran görüntüsü)
//   M.live.toast(m, row, home)  alttan gol tabelası (GoalBoard)
//   M.live.refresh()           hemen yoklar (aşağı çekip yenileme)
// Kendiliğinden efekt: bir öğeye data-fxk="<maç anahtarı>" verilirse o maçın efekti, öğe ekrandaysa orada kendiliğinden
// oynar (uygulamadaki OnScreen / markOnScreen). Golde maç ekranda değilse (ne data-fxk öğesi ne fx() çağrısı) ekranın
// altından gol tabelası çıkar (uygulamadaki GoalToast). Aynı olay aynı öğede iki kez oynamaz.
(function () {
  'use strict';
  var M = window.M, D = document;
  var SB_URL = 'https://pvthsrzrurautohnwhnn.supabase.co', SB_KEY = 'sb_publishable_l12kiNmhEIgm8R8c6f3iIw_ArDiXGBJ';
  var LIVE_COLS = 'id,comp,state,status,elapsed,extra,home_id,away_id,home_name,away_name,home_score,away_score,pen_home,pen_away,kickoff,events,home_stats,away_stats,ended_at';
  var NOT_PLAYED = /^(PST|CANC|ABD|AWD|WO|TBD)$/;

  // ---------------------------------------------------------------- satır yorumlama (LiveService.liveOf)
  function state(x) {
    if (!x) return null;
    if (NOT_PLAYED.test(String(x.status || '').toUpperCase())) return 'off';
    return x.state || 'pre';
  }
  function clock(x) {
    if (!x) return '';
    var s = state(x), st = String(x.status || '').toUpperCase();
    if (s === 'post') return 'MS';
    if (st === 'HT') return 'İY';
    if (st === 'BT') return 'Ara';
    if (st === 'P') return 'Pen.';
    if (s === 'in' && x.elapsed != null) return x.elapsed + "'" + (x.extra > 0 ? '+' + x.extra + "'" : '');
    if (s === 'in') return 'Canlı';
    return '';
  }
  function score(x) {
    if (!x || state(x) === 'off' || x.home_score == null || x.away_score == null) return null;
    return [+x.home_score, +x.away_score];
  }
  function evs(x) { return (x && Array.isArray(x.events)) ? x.events : []; }
  function reds(x, home) { return evs(x).filter(function (e) { return e.k === 'kirmizi' && !!e.h === home; }).length; }
  // VAR'ın verdiği, henüz kullanılmamış penaltı (LiveService.pendingPenalty)
  function penalty(x) {
    if (!x || state(x) !== 'in') return null;
    var evs0 = evs(x);
    return (function (evs) {
    // Kural: "Penalty confirmed" kararından sonra gelen ilk yeni olay (gol, kaçan penaltı, kart, değişiklik) penaltının
    // kullanıldığını gösterir; yazı kalkar. Tek istisna: penaltıya sebep olan faul için rakibe aynı dakikada gösterilen kart.
    // Aynı takımın aynı ya da sonraki dakikadaki golü listede karardan önce yazılmışsa da penaltı kullanılmış sayılır.
    var p = null, pm = -1, pi = -1, list = evs || [];
    function mn(e) { var x = /^(\d+)'?(?:\+(\d+))?/.exec(String(e.m || '')); return x ? +x[1] + (x[2] ? +x[2] / 100 : 0) : -1; }
    list.forEach(function (e, i) {
      var d = String(e.d || '').toLowerCase(), side = !!e.h;
      if (e.k === 'var') {
        if (d.indexOf('penalty confirmed') >= 0) { p = side; pm = mn(e); pi = i; }
        else if (d.indexOf('penalty cancelled') >= 0 && p === side) p = null;
        return;
      }
      if (p === null) return;
      if ((e.k === 'sari' || e.k === 'kirmizi') && side !== p && mn(e) <= pm) return;
      p = null;
    });
    if (p !== null && list.some(function (e, i) { return i < pi && !!e.h === p && (e.k === 'gol' || e.k === 'pen' || e.k === 'kp') && mn(e) >= pm; })) p = null;
    return p;
    })(evs0);
  }
  function cardList(x) { return evs(x).filter(function (e) { return e.k === 'sari' || e.k === 'kirmizi'; }); }
  function kps(x) { return evs(x).filter(function (e) { return e.k === 'kp'; }); }
  function pis(x) { return evs(x).filter(function (e) { return e.k === 'var' && String(e.d || '').toLowerCase().indexOf('penalty cancelled') >= 0; }); }

  /** Yeni kartlar (MainViewModel.applyLive newCards): [kırmızı mı] */
  function cards(prev, row) {
    if (!prev || !row) return null;
    var b = cardList(prev), a = cardList(row);
    if (a.length <= b.length) return null;
    var added = a.filter(function (e) { return !b.some(function (o) { return o.m === e.m && o.p === e.p && o.k === e.k; }); });
    if (!added.length) added = a.slice(b.length);
    return added.map(function (e) { return e.k === 'kirmizi'; });
  }
  /** Efekt türü (applyLive: gol önce; sonra kaçan penaltı, iptal edilen penaltı, kırmızı kart, yeni penaltı kararı) */
  function detect(prev, row) {
    if (!prev || !row) return null;
    var o = score(prev), n = score(row);
    if (state(row) === 'in' && o && n) {
      if (n[0] > o[0]) return { kind: 'goal', home: true };
      if (n[1] > o[1]) return { kind: 'goal', home: false };
    }
    if (state(row) !== 'in' || !Array.isArray(row.events) || !Array.isArray(prev.events)) return null;
    var ka = kps(row), kb = kps(prev);
    if (ka.length > kb.length) { var k = ka[ka.length - 1]; return { kind: 'kp', home: !!k.h, player: k.p || null }; }
    var ia = pis(row), ib = pis(prev);
    if (ia.length > ib.length) return { kind: 'pi', home: !!ia[ia.length - 1].h };
    var c = cards(prev, row);
    if (c && c.indexOf(true) >= 0) {
      var rs = cardList(row).filter(function (e) { return e.k === 'kirmizi'; }), r = rs[rs.length - 1];
      return { kind: 'red', home: !!(r && r.h), player: r && r.p || null };
    }
    var pa = penalty(row), pb = penalty(prev);
    if (pa !== null && pb === null) return { kind: 'pen', home: pa };
    return null;
  }

  // ---------------------------------------------------------------- maç eşleştirme (LiveMatcher; masaüstü findRow)
  var STOP = { fc: 1, cf: 1, ac: 1, as: 1, sc: 1, afc: 1, cd: 1, ud: 1, ss: 1, us: 1, club: 1, de: 1, the: 1, sv: 1, vfb: 1, vfl: 1, tsg: 1, rc: 1, ogc: 1, stade: 1, olympique: 1, calcio: 1, sk: 1, fk: 1, '1': 1 };
  function toks(s) {
    return String(s || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/ı/g, 'i').replace(/[^a-z0-9 ]/g, ' ')
      .split(' ').filter(function (t) { return t && !STOP[t]; });
  }
  function sim(a, b) {
    var ta = toks(a), tb = toks(b);
    if (!ta.length || !tb.length) return 0;
    var hit = ta.filter(function (t) { return tb.some(function (u) { return u === t || (Math.min(u.length, t.length) >= 4 && u.slice(0, 4) === t.slice(0, 4)); }); }).length;
    return hit / Math.min(ta.length, tb.length);
  }
  function findRow(m, rows) {
    var ko = new Date(m.kickoff).getTime(), best = null, bs = 0;
    rows.forEach(function (x) {
      if (x.comp !== m.comp) return;
      var gap = Math.abs(new Date(x.kickoff).getTime() - ko);
      if (m.ha && m.aa && x.home_id === m.ha && x.away_id === m.aa && gap <= 2 * 864e5) { best = x; bs = 9; return; }
      if (bs >= 9 || gap > 3 * 3600e3) return;
      var sh = Math.max(sim(x.home_name, m.homeRaw), sim(x.home_name, m.home)), sa = Math.max(sim(x.away_name, m.awayRaw), sim(x.away_name, m.away));
      if (sh >= 0.4 && sa >= 0.4 && sh + sa > bs) { best = x; bs = sh + sa; }
    });
    return best;
  }

  // ---------------------------------------------------------------- yoklama
  var rows = {};          // id -> satır (en son)
  var want = {};          // maç anahtarı -> {m, id}
  var subs = [];
  var started = false, timer = null, busy = null, snap = null, deltaOk = true, coldDone = {}, lastQ = '';
  var endSeen = {}, lastFetch = {};
  function kickDay(m) { return M.date.ymd(m.kickoff); }
  function allRows() { return Object.keys(rows).map(function (k) { return rows[k]; }); }

  /** Bu turda yoklanmalı mı (MainViewModel.due): canlı / başlamak üzere her turda; biten maç 10 dk her turda, 2 saate
   *  kadar 30 dk'da bir, sonra 4 saatte bir; 2 günden eski maç hiç */
  function due(w, now) {
    var m = w.m, ko = new Date(m.kickoff).getTime(), x = w.id != null ? rows[w.id] : null;
    if (now - ko > 48 * 3600e3) return false;
    if (m.played) return !x;
    if (ko - now > 15 * 60e3) return false;
    var s = state(x);
    if (s === 'off') return now - (lastFetch[m.key] || 0) >= 30 * 60e3;
    if (s !== 'post') return now - ko < 4 * 3600e3;
    var end = endSeen[m.key] || (endSeen[m.key] = Math.min(now, x.ended_at ? Date.parse(x.ended_at) : ko + 115 * 60e3));
    var age = now - end;
    if (age < 10 * 60e3) return true;
    return now - (lastFetch[m.key] || 0) >= (age < 2 * 3600e3 ? 30 * 60e3 : 4 * 3600e3);
  }

  function get(q, extra) {
    return fetch(SB_URL + '/rest/v1/live_fx_v?select=' + LIVE_COLS + (extra || '') + q, { headers: { apikey: SB_KEY }, cache: 'no-store' });
  }
  // sıcak günler (dün, bugün, yarın ve izlenen maçların yakın günleri) her turda; daha eski günler (en çok 14 gün) bir kez
  function dayQuery() {
    var now = Date.now(), today = M.date.today(), hot = {}, cold = {};
    [-1, 0, 1].forEach(function (n) { hot[M.date.shift(today, n)] = 1; });
    Object.keys(want).forEach(function (k) {
      var m = want[k].m, ko = new Date(m.kickoff).getTime(), d = kickDay(m);
      if (now - ko > 14 * 864e5 || ko - now > 3 * 864e5) return;
      var tgt = now - ko > 48 * 3600e3 ? cold : hot;
      [-1, 0, 1].forEach(function (n) { tgt[M.date.shift(d, n)] = 1; });
    });
    Object.keys(hot).forEach(function (d) { delete cold[d]; });
    return { hot: Object.keys(hot).sort(), cold: Object.keys(cold).sort().filter(function (d) { return !coldDone[d]; }) };
  }
  async function pull(force) {
    var now = Date.now(), dq = dayQuery(), changedIds = {};
    var q = '&day=in.(' + dq.hot.join(',') + ')';
    var needHot = force || !snap || snap.q !== q || Object.keys(want).some(function (k) { return due(want[k], now); });
    function take(list) { (list || []).forEach(function (x) { if (x && x.id != null) { var o = rows[x.id]; rows[x.id] = x; if (!o || JSON.stringify(o) !== JSON.stringify(x)) changedIds[x.id] = o || null; } }); }
    if (needHot) {
      Object.keys(want).forEach(function (k) { if (due(want[k], now)) lastFetch[k] = now; });
      if (deltaOk && snap && snap.q === q && snap.mark && now - snap.at < 180e3) {
        var since = new Date(Date.parse(snap.mark) - 20e3).toISOString();
        var d = await get(q + '&changed_at=gt.' + encodeURIComponent(since), ',changed_at');
        if (d.ok) {
          var dl = await d.json();
          dl.forEach(function (x) { if (x.changed_at && Date.parse(x.changed_at) > Date.parse(snap.mark)) snap.mark = x.changed_at; });
          take(dl);
        }
      } else {
        var r = await get(q, deltaOk ? ',changed_at' : '');
        // sunucuda changed_at yoksa (veritabanı güncellemesi uygulanmadıysa) her seferinde bütün liste
        if (r.status === 400 && deltaOk) { deltaOk = false; r = await get(q); }
        if (r.ok) {
          var all = await r.json(), mk = null;
          all.forEach(function (x) { if (x.changed_at && (!mk || Date.parse(x.changed_at) > Date.parse(mk))) mk = x.changed_at; });
          take(all);
          snap = { q: q, mark: mk, at: now };
        }
      }
    }
    if (dq.cold.length) {
      var c = await get('&day=in.(' + dq.cold.join(',') + ')');
      if (c.ok) { take(await c.json()); dq.cold.forEach(function (d) { coldDone[d] = 1; }); }
    }
    return changedIds;
  }
  // değişen satırlar: izlenen maçlara bağlanır, efektler bulunur, aboneler çağrılır
  var handled = {};
  // ekran kapalıyken (sekme / uygulama arka plandayken) olan gol, kart, penaltı efekt olarak gösterilmez:
  // geri dönüldükten sonraki ilk tur yalnızca skorları günceller (uygulamadaki MainViewModel fxQuiet)
  var quiet = D.hidden;
  function apply(changedIds) {
    var list = allRows(), changed = [], fxs = [], q = quiet || D.hidden;
    if (!D.hidden) quiet = false;
    Object.keys(want).forEach(function (k) {
      var w = want[k];
      if (w.id == null || !rows[w.id]) {
        var x = findRow(w.m, list);
        if (x) { w.id = x.id; changed.push(k); }
        return;
      }
      if (w.id in changedIds) {
        changed.push(k);
        var prev = changedIds[w.id], row = rows[w.id], ev = detect(prev, row);
        if (ev && !q) fxs.push({ k: k, m: w.m, prev: prev, row: row, ev: ev, sig: sigOf(row, ev) });
      }
    });
    // ekrandaki data-fxk öğelerinde kendiliğinden
    fxs.forEach(function (f) {
      M.$$('[data-fxk]').forEach(function (el) {
        if (el.getAttribute('data-fxk') !== f.k || !visible(el)) return;
        if (playOn(el, f.m, f.row, f.ev, f.sig)) handled[f.k + '|' + f.sig] = 1;
      });
    });
    if (changed.length) subs.slice().forEach(function (fn) { try { fn({ changed: changed }); } catch (e) { console.error(e); } });
    // golde maç ekranda değilse (abone ekranlar fx() çağırmadıysa) alttan gol tabelası
    fxs.forEach(function (f) {
      if (f.ev.kind !== 'goal' || handled[f.k + '|' + f.sig]) return;
      toast(f.m, f.row, f.ev.home);
    });
  }
  function sigOf(row, ev) { var s = score(row) || []; return ev.kind + ':' + (ev.home ? 1 : 0) + ':' + s.join('-') + ':' + evs(row).length; }
  async function tick(force) {
    if (busy) return busy;
    busy = (async function () {
      try { apply(await pull(force)); } catch (e) { /* bağlantı yok: sonraki turda yeniden */ }
      finally { busy = null; }
    })();
    return busy;
  }
  function arm() {
    clearTimeout(timer);
    timer = setTimeout(function () { if (!D.hidden) tick().then(arm); else arm(); }, 10000);
  }
  var soon = null;
  function kick() { clearTimeout(soon); soon = setTimeout(function () { tick(); }, 60); }

  function start() {
    if (started) return;
    started = true;
    tick(true).then(arm);
    // uygulama ön plana gelince (sekmeye dönülünce) beklemeden
    D.addEventListener('visibilitychange', function () { if (D.hidden) quiet = true; else { tick(); arm(); } });
  }
  function find(m) {
    if (!m || !m.key) return null;
    var w = want[m.key];
    if (!w) {
      w = want[m.key] = { m: m, id: null };
      var x = findRow(m, allRows());
      if (x) w.id = x.id;
      if (!started) start(); else if (!x) kick();
    } else if (w.m !== m) w.m = m;
    return w.id != null && rows[w.id] ? rows[w.id] : null;
  }
  function on(fn) { subs.push(fn); return function () { subs = subs.filter(function (g) { return g !== fn; }); }; }

  // ---------------------------------------------------------------- efektler (GoalToast.kt)
  var SPARK = '#FFD54F', RED_CARD = '#D32F2F', PEN_WHITE = '#FFFFFF', PEN_INK = '#16202B';
  var CONFETTI = ['#FFD54F', '#FFFFFF', '#B7F0CB', '#7BE0A5', '#FFB74D'];
  var SPLASH_MS = 900, SHOW_MS = 3500;
  var WORDS = { goal: ['GOL!', SPARK, '#0B3A21'], red: ['KIRMIZI KART!', RED_CARD, '#fff'], pen: ['PENALTI!', PEN_WHITE, PEN_INK],
    kp: ['PENALTI KAÇTI!', PEN_WHITE, PEN_INK], pi: ['PENALTI İPTAL!', PEN_WHITE, PEN_INK] };
  var SAY = { goal: 'Gol!', red: 'Kırmızı kart!', pen: 'Penaltı!', kp: 'Penaltı kaçtı!', pi: 'Penaltı iptal!' };
  function visible(el) {
    if (!el.isConnected || el.closest('.m-page.below')) return false;
    var r = el.getBoundingClientRect();
    return r.width > 0 && r.height > 0 && r.bottom > 0 && r.top < innerHeight && r.right > 0 && r.left < innerWidth;
  }
  // yay (Compose spring, kütle 1, ilk hız 0): 0'dan 1'e
  function spring(t, zeta, k) {
    var w = Math.sqrt(k);
    if (t <= 0) return 0;
    if (zeta < 1) { var wd = w * Math.sqrt(1 - zeta * zeta); return 1 - Math.exp(-zeta * w * t) * (Math.cos(wd * t) + zeta * w / wd * Math.sin(wd * t)); }
    return 1 - Math.exp(-w * t) * (1 + w * t);
  }
  function clamp(x, a, b) { return Math.max(a, Math.min(b, x)); }
  // tohumlu rastgele (aynı gol hep aynı desen)
  function rng(seed) { var s = (seed % 2147483647) || 1; return function () { s = s * 16807 % 2147483647; return (s - 1) / 2147483646; }; }
  function confetti(cv, ox, oy, t, seed, count, spread) {
    var dpr = window.devicePixelRatio || 1, w = cv.clientWidth, h = cv.clientHeight;
    if (cv.width !== Math.round(w * dpr) || cv.height !== Math.round(h * dpr)) { cv.width = Math.round(w * dpr); cv.height = Math.round(h * dpr); }
    var g = cv.getContext('2d');
    g.setTransform(dpr, 0, 0, dpr, 0, 0); g.clearRect(0, 0, w, h);
    if (t <= 0 || t >= 1) return;
    var rnd = rng(seed), secs = t * 1.1;
    for (var i = 0; i < count; i++) {
      var ang = (-90 + (rnd() - 0.5) * 220) * Math.PI / 180, speed = (140 + Math.floor(rnd() * 170)) * spread, grav = 420;
      var x = ox + Math.cos(ang) * speed * secs, y = oy + Math.sin(ang) * speed * secs + 0.5 * grav * secs * secs;
      var pw = 3 + Math.floor(rnd() * 3), rot = Math.floor(rnd() * 360) + t * 540;
      g.save(); g.translate(x, y); g.rotate(rot * Math.PI / 180);
      g.globalAlpha = (1 - t) * 0.95; g.fillStyle = CONFETTI[i % CONFETTI.length];
      g.fillRect(-pw / 2, -pw, pw, pw * 2); g.restore();
    }
  }
  function crest(raw, logo, size) { return M.crest(raw, size, logo); }
  function scorerOf(row, home) {
    var l = evs(row).filter(function (e) { return e.k === 'gol' || e.k === 'pen' || e.k === 'kk'; }), e = l[l.length - 1];
    if (!e || !(e.k === 'kk' || !!e.h === home) || !e.p) return null;
    return e.p + (e.k === 'pen' ? ' (P)' : e.k === 'kk' ? ' (K.K)' : '');
  }
  function digits(s, home, sz) {
    var hs = s ? s[0] : '', as = s ? s[1] : ''; // skor bilinmiyorsa hiçbir şey yazılmaz (GoalToast.kt)
    return '<span class="lv-sc' + (sz > 24 ? ' big' : '') + '" style="--sz:' + sz + 'px"><b class="d' + (home ? ' on' : '') + '">' + hs + '</b><i>' + (sz === 19 ? '-' : ' - ') + '</i><b class="d' + (home ? '' : ' on') + '">' + as + '</b></span>';
  }
  function splashHtml(kind) { var w = WORDS[kind]; return '<div class="lv-splash" style="background:' + w[1] + ';color:' + w[2] + '"><span>' + w[0] + '</span></div>'; }
  function sizeSplash(box, kind) {
    var w = box.clientWidth, h = box.clientHeight, word = WORDS[kind][0], sp = box.querySelector('.lv-splash span');
    var fs = Math.min(h * 0.72, w / (word.length * 0.78 + 0.2));
    sp.style.fontSize = fs + 'px'; sp.style.lineHeight = fs + 'px';
  }
  // canlandırma değerleri (rememberGoalFx): t ms
  function frame(o, t) {
    var goal = o.kind === 'goal';
    // büyük yazı
    var sp = clamp(t / SPLASH_MS, 0, 1), inP = clamp(sp / 0.22, 0, 1), outP = clamp((sp - 0.72) / 0.28, 0, 1), ease = 1 - Math.pow(1 - inP, 3);
    if (o.splash) {
      o.splash.style.display = sp > 0 && sp < 1 ? '' : 'none';
      o.splash.style.opacity = Math.min(1, inP * 2) * (1 - outP);
      o.splash.firstChild.style.transform = 'scale(' + (1.6 - 0.6 * ease + 0.4 * outP) + ')';
    }
    if (!goal) return;
    // sayı büyüyüp yerine oturur, konfeti, yanıp sönme
    var pt = (t - (SPLASH_MS - 150)) / 1000, pop = pt <= 0 ? 0 : spring(pt, 0.45, 380);
    var s = 1 + 0.6 * (1 - clamp(pop, 0, 1)) + 0.08 * Math.max(pop - 1, 0);
    o.root.querySelectorAll('.d.on').forEach(function (d) { d.style.transform = 'scale(' + s + ')'; });
    if (o.cv) {
      var bt = clamp((t - (SPLASH_MS - 150)) / 1100, 0, 1), r = o.cv.getBoundingClientRect(), br = o.root.getBoundingClientRect();
      confetti(o.cv, o.ox(br.width, br.height) + (br.left - r.left), o.oy(br.width, br.height) + (br.top - r.top), bt, o.seed, o.count, o.spread);
    }
    if (o.blink) {
      var bl = t - SPLASH_MS, endB = SHOW_MS - 520, v = 0;
      if (bl > 0 && bl < endB + 520) {
        var cyc = Math.floor(bl / 520), ph = bl % 520;
        if (cyc * 520 < endB) v = ph < 260 ? ph / 260 : 1 - (ph - 260) / 260;
      }
      o.blink.style.opacity = v * 0.3;
    }
  }
  function run(o, total, done) {
    var t0 = performance.now();
    function step(now) {
      if (!o.root.isConnected) { if (done) done(); return; }
      var t = now - t0;
      frame(o, t);
      if (t < total) requestAnimationFrame(step);
      else if (done) done();
    }
    requestAnimationFrame(step);
  }
  /** Skor alanındaki efekt (GoalOverlay) */
  function play(el, m, row, kind, home) {
    if (!el || !WORDS[kind]) return;
    var old = el.querySelector(':scope > .lv-ov'); if (old) old.remove();
    if (getComputedStyle(el).position === 'static') el.style.position = 'relative';
    var h = el.clientHeight, compact = h < 120, goal = kind === 'goal', s = score(row);
    var ov = D.createElement('div');
    ov.className = 'lv-ov' + (compact ? ' cmp' : ' big') + (goal ? ' goal' : '');
    ov.setAttribute('role', 'status'); ov.setAttribute('aria-live', 'polite');
    var hn = m.home, an = m.away, ck = clock(row);
    ov.setAttribute('aria-label', goal ? SAY[kind] + ' ' + hn + ' ' + (s ? s[0] : '') + ' - ' + (s ? s[1] : '') + ' ' + an : SAY[kind] + ' ' + (home ? hn : an));
    var inner = '';
    if (goal) {
      var body;
      if (compact && h < 50) {
        // tek satırda iki ad sığmaz: logolar skorun yanında, kalan yerde golü atan takım
        body = '<div class="lv-r1">' + crest(m.homeRaw, m.homeLogo, 22) + digits(s, home, 18) + crest(m.awayRaw, m.awayLogo, 22) +
          '<span class="lv-who">' + M.esc(home ? hn : an) + '</span>' + (ck ? '<span class="lv-ck m">' + M.esc(ck) + '</span>' : '') + '</div>';
      } else if (compact) {
        body = '<div class="lv-r2">' + crest(m.homeRaw, m.homeLogo, 24) + '<span class="lv-tn' + (home ? ' on' : '') + '">' + M.esc(hn) + '</span>' +
          '<span class="lv-mid">' + digits(s, home, 20) + (ck ? '<span class="lv-ck">' + M.esc(ck) + '</span>' : '') + '</span>' +
          '<span class="lv-tn r' + (home ? '' : ' on') + '">' + M.esc(an) + '</span>' + crest(m.awayRaw, m.awayLogo, 24) + '</div>';
      } else {
        var sc = scorerOf(row, home);
        body = '<div class="lv-bg"><div class="lv-r3"><span class="lv-side' + (home ? ' on' : '') + '">' + crest(m.homeRaw, m.homeLogo, 44) + '<span>' + M.esc(hn) + '</span></span>' +
          '<span class="lv-mid">' + digits(s, home, 32) + (ck ? '<span class="lv-ck l">' + M.esc(ck) + '</span>' : '') + '</span>' +
          '<span class="lv-side' + (home ? '' : ' on') + '">' + crest(m.awayRaw, m.awayLogo, 44) + '<span>' + M.esc(an) + '</span></span></div>' +
          (sc ? '<div class="lv-scorer">⚽ ' + M.esc(sc) + '</div>' : '') + '</div>';
      }
      inner = '<div class="lv-board">' + body + '</div><canvas class="lv-cv"></canvas><div class="lv-blink"></div>';
    }
    ov.innerHTML = inner + splashHtml(kind);
    el.appendChild(ov);
    sizeSplash(ov, kind);
    var o = { root: ov, kind: kind, splash: ov.querySelector('.lv-splash'), cv: ov.querySelector('.lv-cv'), blink: ov.querySelector('.lv-blink'),
      seed: Date.now() & 0x7fffffff, count: compact ? 18 : 26, spread: compact ? 0.55 : 0.9,
      ox: function (w) { return w / 2 + (home ? -1 : 1) * (compact ? 14 : 20); }, oy: function (w, hh) { return hh * 0.5; } };
    frame(o, 0);
    // görünme 120 ms, bitince 260 ms'de kaybolur
    run(o, goal ? SPLASH_MS + SHOW_MS : SPLASH_MS, function () {
      ov.classList.add('out');
      setTimeout(function () { ov.remove(); }, 270);
    });
    if (goal && navigator.vibrate) try { navigator.vibrate(30); } catch (e) {}
  }
  function playOn(el, m, row, ev, sig) {
    if (el._lvSig === sig) return true;
    el._lvSig = sig;
    play(el, m, row, ev.kind, ev.home);
    return true;
  }
  function fx(el, m, prev, row) {
    var ev = detect(prev, row);
    if (!ev || !el || !m) return null;
    var sig = sigOf(row, ev);
    handled[m.key + '|' + sig] = 1;
    playOn(el, m, row, ev, sig);
    return ev;
  }

  // ---------------------------------------------------------------- alttan gol tabelası (GoalToast / GoalBoard)
  var queue = [], showing = false;
  function toast(m, row, home) {
    queue.push({ m: m, row: row, home: home, at: Date.now() });
    if (!showing) next();
  }
  function next() {
    // başka sayfadayken olmuş eski goller sonradan gösterilmez
    while (queue.length && Date.now() - queue[0].at > 20000) queue.shift();
    var q = queue.shift();
    if (!q) { showing = false; return; }
    showing = true;
    var m = q.m, s = score(q.row), ck = clock(q.row), home = q.home;
    var w = D.createElement('div');
    w.className = 'lv-toast';
    var side = function (raw, logo, name, on) { return '<span class="lv-tside' + (on ? ' on' : '') + '">' + crest(raw, logo, 22) + '<span>' + M.esc(name) + '</span></span>'; };
    w.innerHTML = '<div class="lv-tb" role="status" aria-live="polite" aria-label="' + M.esc('Gol! ' + m.home + ' ' + (s ? s[0] : '') + ' - ' + (s ? s[1] : '') + ' ' + m.away) + '">' +
      '<div class="lv-th"><span class="lv-tc">' + M.compTitle(m.comp) + '</span>' + (ck ? '<span class="lv-ck">' + M.esc(ck) + '</span>' : '') + '</div>' +
      '<div class="lv-tr">' + side(m.homeRaw, m.homeLogo, m.home, home) + '<span class="lv-tmid">' + digits(s, home, 19) + '</span>' + side(m.awayRaw, m.awayLogo, m.away, !home) + '</div>' +
      '<div class="lv-blink"></div>' + splashHtml('goal') + '</div><canvas class="lv-cv"></canvas>';
    (D.getElementById('mroot') || D.body).appendChild(w);
    var tb = w.querySelector('.lv-tb');
    sizeSplash(tb, 'goal');
    tb.addEventListener('click', function () {
      var day = m.__day || String(m.key).split('|')[1];
      M.go('mac', day, m.key);
    });
    var o = { root: w, kind: 'goal', splash: tb.querySelector('.lv-splash'), cv: w.querySelector('.lv-cv'), blink: tb.querySelector('.lv-blink'),
      seed: q.at & 0x7fffffff, count: 20, spread: 0.75,
      ox: function (bw) { return bw / 2 + (home ? -1 : 1) * 16; }, oy: function () { return 44; } };
    if (navigator.vibrate) try { navigator.vibrate(40); } catch (e) {}
    var t0 = performance.now(), hh = tb.offsetHeight + 60, total = SPLASH_MS + SHOW_MS;
    function step(now) {
      var t = now - t0, slide;
      if (t < total) slide = 1 - spring(t / 1000, 0.72, 420);
      else slide = Math.pow(clamp((t - total) / 260, 0, 1), 1.7); // FastOutLinearIn (hızlanarak iner)
      w.style.transform = 'translateY(' + (slide * hh) + 'px)'; w.style.opacity = 1 - slide * 0.4;
      frame(o, Math.min(t, total));
      if (t < total + 260) requestAnimationFrame(step);
      else { w.remove(); next(); }
    }
    requestAnimationFrame(step);
  }

  M.live = {
    start: start, find: find, on: on, fx: fx, play: play, toast: toast, detect: detect, cards: cards,
    refresh: function () { return tick(true); },
    state: state, clock: clock, score: score, reds: reds, penalty: penalty, events: evs,
  };
})();
