// Santra Live mobil site: Tahmin karnesi (ui/RecordPage.kt) ve tahmin türünün öneri geçmişi (ui/RecordHistoryPage.kt).
// Bir türün yüzdesi her yerde aynı (kullanıcı kuralı): maç kartlarındaki halkayla aynı sayaç (data/bulletin/record.json,
// 1 Aralık 2026'dan bu yana). Karnede altında tahminlerin başladığı günden bu yana gün gün tür sayımı (record_list.json "days", yüzdesiz); canlı skorda
// biten maçlar veri güncellenmeden hemen sayılır (detail.js M.liveJudge). Maçın olasılık yüzdesi ve oran hiç gösterilmez.
(function () {
  'use strict';

  // ---------------------------------------------------------------- tahmin türleri (RecordHistoryPage.kt TrackKind)
  // adres parçası (M.href('gecmis', 'altin')) -> record_list.json anahtarı, başlık, kart görünümü
  var KINDS = [
    { slug: 'altin', key: 'gold', title: 'Altın tahminler', cls: 'gold', icon: 'seal', fb: 0.50 },
    { slug: 'ideal', key: 'ideal', title: 'İdeal tahminler', cls: 'ideal', icon: 'target', fb: 0.59 },
    { slug: 'surpriz', key: 'surprise', title: 'Sürpriz tahminler', cls: 'surprise', icon: 'bolt', fb: 0.44 },
    { slug: 'joker', key: 'joker', title: 'Jokerler', cls: 'joker', icon: 'sparkle', fb: 0.27 },
  ];
  function kindOf(slug) {
    for (var i = 0; i < KINDS.length; i++) if (KINDS[i].slug === slug || KINDS[i].key === slug) return KINDS[i];
    return KINDS[0];
  }
  // PredictionCards.kt SealIcon / TargetIcon / BoltIcon / SparkleIcon (100 birimlik çizim)
  var KIND_SVG = {
    seal: '<path d="M14 53 40 78 88 24" fill="none" stroke="currentColor" stroke-width="17" stroke-linecap="round" stroke-linejoin="round"/>',
    target: '<circle cx="50" cy="50" r="43" fill="none" stroke="currentColor" stroke-width="11"/><circle cx="50" cy="50" r="24" fill="none" stroke="currentColor" stroke-width="11"/><circle cx="50" cy="50" r="8" fill="currentColor"/>',
    bolt: '<path d="M62 0 12 58h34l-10 42 52-60H54z" fill="currentColor"/>',
    sparkle: '<path d="M50 0Q58 42 100 50 58 58 50 100 42 58 0 50 42 42 50 0z" fill="currentColor"/>',
  };
  function kindIcon(k, size) {
    return '<span class="rk-badge"><svg viewBox="0 0 100 100" width="' + size + '" height="' + size + '" aria-hidden="true">' + KIND_SVG[k.icon] + '</svg></span>';
  }
  M.recordKinds = KINDS;

  // ---------------------------------------------------------------- yardımcılar
  function tally() { return { hit: 0, total: 0 }; }
  function add(t, h) { if (h == null) return; t.total++; if (h) t.hit++; }
  /** Türün yüzdesi: maç kartındaki halkayla aynı hesap (detail.js predCard; sayaç yoksa ilk sayım) */
  function pct(k, rec) { var t = rec && rec[k.key]; return '%' + Math.round(100 * (t && t.n > 0 ? t.hit / t.n : k.fb)); }
  /** "102 tahminin 71'inde tuttu" (sayaç yoksa boş) */
  function count(k, rec) { var t = rec && rec[k.key]; return t && t.n > 0 ? t.n + ' tahminin ' + t.hit + "'" + suffix(t.hit) + ' tuttu' : ''; }
  var MONTHS = ['Ocak', 'Şubat', 'Mart', 'Nisan', 'Mayıs', 'Haziran', 'Temmuz', 'Ağustos', 'Eylül', 'Ekim', 'Kasım', 'Aralık'];
  /** "1 Aralık 2026'dan" (PredictionCards.kt sinceText; ek detail.js'teki gibi) */
  function since(rec) {
    var d = /^\d{4}-\d{2}-\d{2}$/.test(rec && rec.since || '') ? rec.since : '2026-12-01', y = +d.slice(0, 4);
    var u = ['sıfır', 'bir', 'iki', 'üç', 'dört', 'beş', 'altı', 'yedi', 'sekiz', 'dokuz'], t = ['', 'on', 'yirmi', 'otuz', 'kırk', 'elli', 'altmış', 'yetmiş', 'seksen', 'doksan'];
    var w = y % 10 ? u[y % 10] : Math.floor(y / 10) % 10 ? t[Math.floor(y / 10) % 10] : y % 1000 ? 'yüz' : 'bin';
    var v = 'a'; for (var i = w.length - 1; i >= 0; i--) if ('aeıioöuü'.indexOf(w[i]) >= 0) { v = w[i]; break; }
    return (+d.slice(8, 10)) + ' ' + MONTHS[+d.slice(5, 7) - 1] + ' ' + y + "'" + ('fstkçşhp'.indexOf(w.charAt(w.length - 1)) >= 0 ? 't' : 'd') + ('aıou'.indexOf(v) >= 0 ? 'an' : 'en');
  }
  /** "77'si" / "64'ü" + bulunma eki: RecordPage.kt suffix ("74 maçın 53'ünde tuttu") */
  function suffix(n) {
    var last;
    if (n === 0) last = 'sıfır';
    else if (n % 10 !== 0) last = ['', 'bir', 'iki', 'üç', 'dört', 'beş', 'altı', 'yedi', 'sekiz', 'dokuz'][n % 10];
    else if (n % 100 !== 0) last = ['', 'on', 'yirmi', 'otuz', 'kırk', 'elli', 'altmış', 'yetmiş', 'seksen', 'doksan'][Math.floor(n / 10) % 10];
    else if (n % 1000 !== 0) last = 'yüz';
    else last = 'bin';
    var vow = 'aeıioöuü', v = '';
    for (var i = last.length - 1; i >= 0; i--) if (vow.indexOf(last[i]) >= 0) { v = last[i]; break; }
    var x = v === 'a' || v === 'ı' ? 'ı' : v === 'e' || v === 'i' ? 'i' : v === 'o' || v === 'u' ? 'u' : 'ü';
    return (vow.indexOf(last.charAt(last.length - 1)) >= 0 ? 's' : '') + x + (x === 'ı' || x === 'u' ? 'nda' : 'nde');
  }
  function cap(s) { return s ? M.upper(s.charAt(0)) + s.slice(1) : s; }
  function dayTitle(d, today) {
    if (d === today) return 'Bugün';
    if (d === M.date.shift(today, -1)) return 'Dün';
    return cap(M.date.long(M.date.noon(d)));
  }
  function progress() { return '<div class="rk-prog" role="progressbar" aria-label="Yükleniyor"><i></i></div>'; }
  function hitIcon(hit, size) {
    return '<span class="rk-hit ' + (hit ? 'y' : 'n') + '" aria-label="' + (hit ? 'Tuttu' : 'Tutmadı') + '">' + M.icon(hit ? 'check' : 'close', size) + '</span>';
  }

  // ---------------------------------------------------------------- veri
  /** Öneri geçmişi (record_list.json): {gold: [[tarih, yarışma, ev, dep, öneri, 1|0|null, başlama], ...], ...}; yoksa null */
  function loadHistory() {
    return M.json('data/bulletin/record_list.json', { maxAge: 900e3 }).then(function (o) {
      if (!o || typeof o !== 'object') return null;
      var out = {};
      KINDS.forEach(function (k) {
        // tür listesi + önümüzdeki günler ("next": eski sürümler görmesin diye ayrı alanda)
        var nx = o.next && Array.isArray(o.next[k.key]) ? o.next[k.key] : [];
        out[k.key] = (Array.isArray(o[k.key]) ? o[k.key] : []).concat(nx).filter(function (r) { return Array.isArray(r) && r.length >= 5; }).map(function (r) {
          return { date: String(r[0]), comp: String(r[1]), home: String(r[2]), away: String(r[3]), label: String(r[4]), hit: r[5] == null ? null : r[5] === 1 || r[5] === true, kick: r[6] ? String(r[6]).slice(0, 16) : null };
        });
      });
      // gün gün tür sayımı (karne): {gün: {gold: [tutan, sayılan], ...}}
      out.days = {};
      (Array.isArray(o.days) ? o.days : []).forEach(function (d) { if (d && d.date) out.days[String(d.date)] = d; });
      return out;
    }).catch(function () { return null; });
  }
  /** Bültenin bugüne kadarki günleri (en yeniden eskiye): [{date, matches}] */
  function loadDays(today) {
    return M.bulletin.index().then(function (idx) {
      var days = (idx && idx.days || []).map(function (d) { return d.date; }).filter(function (d) { return d <= today; }).sort().reverse();
      return Promise.all(days.map(function (d) {
        return M.bulletin.day(d).then(function (x) { return { date: d, matches: (x && x.matches) || [] }; }).catch(function () { return { date: d, matches: [] }; });
      }));
    });
  }
  /** Bir maçın türlere göre önerisi: [altın, ideal, sürpriz, joker] (yoksa null) */
  function kindRecs(m) {
    var gold = null;
    (m.recs || []).some(function (r) { if (r.sure) { gold = r; return true; } return false; });
    return { gold: gold, ideal: m.ideal || null, surprise: m.surprise || null, joker: m.joker || null };
  }
  /** Bültendeki günlerden öneri geçmişi (record_list.json henüz yoksa): bitmiş maçlar + bugünün bitmemişleri */
  function historyFromDays(days, today) {
    var from = M.date.shift(today, -6), out = {};
    KINDS.forEach(function (k) { out[k.key] = []; });
    days.forEach(function (d) {
      if (d.date < from) return;
      d.matches.slice().sort(function (a, b) { return a.kickoff < b.kickoff ? 1 : a.kickoff > b.kickoff ? -1 : a.key < b.key ? -1 : 1; }).forEach(function (m) {
        if (m.limited || m.predictable === false) return;
        var day = m.kickoff ? M.date.ymd(m.kickoff) : d.date;
        if (!m.played && day !== today) return;
        var rk = kindRecs(m);
        KINDS.forEach(function (k) {
          var r = rk[k.key]; if (!r) return;
          out[k.key].push({ date: day, comp: m.comp, home: m.home, away: m.away, label: r.label, hit: m.played ? (r.hit == null ? null : !!r.hit) : null, key: m.key });
        });
      });
    });
    KINDS.forEach(function (k) { out[k.key].sort(function (a, b) { return a.date < b.date ? 1 : a.date > b.date ? -1 : 0; }); });
    return out;
  }
  /**
   * Öneri geçmişinde sonucu olmayan, başlamış önerilerin canlı sonucu (RecordHistoryPage.kt judgeHistoryLive): maç canlı skorda
   * bittiyse canlı sonuca göre, bülten öneri geçmişinden yeniyse (maç oynanmış) bültendeki sonuçla. Dönüş: {indeks: tuttu mu}, imza
   */
  function judgeLive(raw, key, days) {
    var J = M.liveJudge, out = {}, sig = [], now = nowIst();
    if (!J || !raw) return { hits: out, sig: '' };
    raw.forEach(function (h, i) {
      if (h.hit != null || kickOf(h) > now) return;
      var m = null;
      (days || []).forEach(function (d) { if (d.date === h.date) d.matches.forEach(function (y) { if (!m && y.comp === h.comp && y.home === h.home && y.away === h.away) m = y; }); });
      if (!m) return;
      var r = kindRecs(m)[key];
      if (!r || r.label !== h.label) return;
      var L = m.played ? null : J.of(m);
      if (!m.played && !L) return;
      var v = m.played ? (r.hit == null ? null : !!r.hit) : J.rec(r, m, L);
      if (v == null) return;
      out[i] = v; sig.push(key + i + ':' + v);
    });
    return { hits: out, sig: sig.join(',') };
  }

  /**
   * Sayfa yeniden çizilirken kaydırma yeri korunur: iPhone Safari'de dokunulan düğme silinip içerik yeniden yazılınca sayfa
   * en üste atlıyordu. [anchor] verilirse o öğe ekranda aynı yerde kalır; yoksa kaydırma aynı kalır. Safari sıfırlamayı
   * sonradan yapabildiği için bir sonraki karede de bakılır.
   */
  function keepScroll(el, anchor, draw) {
    var sc = el.closest('.m-page');
    if (!sc) { draw(); return; }
    var top = sc.scrollTop, a = anchor && el.querySelector(anchor), y = a ? a.getBoundingClientRect().top : 0;
    if (document.activeElement && el.contains(document.activeElement)) document.activeElement.blur();
    draw();
    var b = anchor && el.querySelector(anchor), want = b ? top + b.getBoundingClientRect().top - y : top;
    sc.scrollTop = want;
    var got = sc.scrollTop;
    requestAnimationFrame(function () { if (sc.scrollTop !== got && sc.scrollTop < 2) sc.scrollTop = want; });
  }

  // ---------------------------------------------------------------- Tahmin karnesi
  M.page('karne', {
    title: function () { return 'Tahmin karnesi'; },
    render: function (ctx) {
      var el = ctx.el, today = M.date.today();
      el.innerHTML = '<div class="list rk-list"><div class="rk-body"></div></div>';
      var body = el.querySelector('.rk-body');
      var rec = null, hist = null, days = [], loaded = false, liveSig = '';

      function draw() {
        // türler: maç kartlarındaki halkayla aynı sayı
        var h = KINDS.map(function (k) { return tallyCard(k, rec); }).join('');
        if (!loaded) { body.innerHTML = h + progress() + note(); return; }
        // gün gün tür sayımı (1 Aralık 2026'dan bu yana) + canlı skorda biten maçlar
        var from = /^\d{4}-\d{2}-\d{2}$/.test(rec && rec.since || '') ? rec.since : '2026-12-01', per = {};
        function slot(d) { return per[d] || (per[d] = { gold: tally(), ideal: tally(), surprise: tally(), joker: tally() }); }
        Object.keys(hist && hist.days || {}).forEach(function (d) {
          if (d < from || d > today) return;
          var x = hist.days[d], r = slot(d);
          KINDS.forEach(function (k) { var c = x[k.key]; if (Array.isArray(c) && c.length >= 2) { r[k.key].hit += c[0] | 0; r[k.key].total += c[1] | 0; } });
        });
        var sig = [];
        if (hist) KINDS.forEach(function (k) {
          var raw = hist[k.key], lv = judgeLive(raw, k.key, days);
          sig.push(lv.sig);
          Object.keys(lv.hits).forEach(function (i) { var x = raw[i]; if (x.date >= from && x.date <= today) add(slot(x.date)[k.key], lv.hits[i]); });
        });
        liveSig = sig.join('|');
        var list = Object.keys(per).filter(function (d) { return KINDS.some(function (k) { return per[d][k.key].total > 0; }); }).sort().reverse();
        if (list.length) h += '<div class="t-ts w6 rk-dt">Günlere göre</div>';
        h += list.map(function (d) {
          var r = per[d];
          return M.card('<div class="rk-day"><div class="rk-dh"><span class="f1 ell t-bm w6">' + M.esc(dayTitle(d, today)) + '</span>' + M.icon('right', 20) + '</div>' +
            '<div class="rk-dk">' + KINDS.map(function (k) {
              var t = r[k.key];
              return '<span class="' + k.cls + '">' + (t.total > 0 ? kindIcon(k, 12) + '<b>' + t.hit + '/' + t.total + '</b>' : '') + '</span>';
            }).join('') + '</div></div>', { tap: true, attrs: ' data-day="' + d + '" role="button"' });
        }).join('');
        body.innerHTML = h + note();
      }
      function note() { return '<div class="t-ls c-var rk-note">Tahmin motorumuzun yalnızca maç öncesi verilerle yaptığı tahminler. Tahmin yapılmayan kupa maçları (alt lig takımları) dahil değildir.</div>'; }

      M.on(body, 'click', '[data-kind]', function (e, b) { M.go('gecmis', b.getAttribute('data-kind')); });
      M.on(body, 'click', '[data-day]', function (e, b) { openDay(b.getAttribute('data-day')); });
      draw();
      // maç bittikçe günlerin sayımı kendini yeniler (canlı skor; biten maçların kümesi değişince)
      M.need('live').then(function () {
        if (!M.live || !M.live.on || !ctx.alive()) return;
        M.live.start();
        var off = M.live.on(function () {
          if (!ctx.alive()) { off(); return; }
          if (loaded && hist && KINDS.map(function (k) { return judgeLive(hist[k.key], k.key, days).sig; }).join('|') !== liveSig) keepScroll(el, null, draw);
        });
        if (loaded) keepScroll(el, null, draw);
      }).catch(function () {});
      return Promise.all([M.bulletin.record().catch(function () { return null; }), loadHistory(), loadDays(today).catch(function () { return []; }), M.need('detail').catch(function () {})]).then(function (r) {
        if (!ctx.alive()) return;
        rec = r[0] && r[0].gold ? r[0] : null; hist = r[1]; days = r[2]; loaded = true;
        keepScroll(el, null, draw);
      });
    },
  });

  /** Altın / ideal / sürpriz / joker karnesi (RecordPage.kt TallyCard): yüzde maç kartlarıyla aynı, dokununca öneri geçmişi */
  function tallyCard(k, rec) {
    return '<div class="rk-card ' + k.cls + ' tap" role="button" data-kind="' + k.slug + '"><div class="rk-in">' +
      '<div class="rk-hd">' + kindIcon(k, 13) + '<span class="tt f1 ell">' + M.esc(M.upper(k.title)) + '</span><span class="gm">Geçmiş ›</span></div>' +
      '<div class="rk-big"><span class="v">' + pct(k, rec) + '</span><span class="s ell">' + count(k, rec) + '</span></div>' +
      '<div class="rk-ft">' + M.esc(since(rec)) + ' itibaren.</div></div></div>';
  }

  /** Bir güne dokununca o günün maç listesi: ana sayfaya dönülür ve gün seçilir (App.kt onDay) */
  function openDay(d) {
    var n = M.stack.length - 1;
    M.initialDay = d;
    if (n <= 0) { M.emit('day', d); return; }
    var once = function () { window.removeEventListener('hashchange', once); setTimeout(function () { M.emit('day', d); }, 0); };
    window.addEventListener('hashchange', once);
    history.go(-n);
  }

  // ---------------------------------------------------------------- Öneri geçmişi (RecordHistoryPage.kt)
  /** Bölümde ilk açılışta gösterilen tahmin sayısı (kalanı "Tümünü gör" ile; SECTION_FIRST) */
  var SECTION_FIRST = 5;
  function kickOf(x) { return x.kick || (x.date + 'T00:00'); }
  /** Türkiye saatiyle şimdi, "2026-12-07T20:00" biçiminde (kickOf ile karşılaştırmak için) */
  function nowIst() {
    var p = {};
    new Intl.DateTimeFormat('en-GB', { timeZone: 'Europe/Istanbul', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
      .formatToParts(new Date()).forEach(function (q) { p[q.type] = q.value; });
    return p.year + '-' + p.month + '-' + p.day + 'T' + p.hour + ':' + p.minute;
  }
  M.page('gecmis', {
    title: function (p) { return kindOf(p.args[0]).title; },
    render: function (ctx) {
      var k = kindOf(ctx.p.args[0]), el = ctx.el, today = M.date.today(), st = ctx.state;
      var rec = null;
      el.innerHTML = '<div class="list rk-hl">' + head() + progress() + '</div>';
      // maç kartlarındaki ve karnedeki yüzdeyle aynı sayı (1 Aralık 2026'dan bu yana; kullanıcı kuralı)
      function head() {
        var c = count(k, rec);
        return '<div class="rk-card ' + k.cls + '"><div class="rk-in"><div class="rk-hd">' + kindIcon(k, 13) + '<span class="tt">' + M.esc(M.upper(k.title)) + '</span></div>' +
          '<div class="sp4" style="height:6px"></div><div class="rk-hv">' + pct(k, rec) + '</div>' +
          '<div class="rk-hs">' + M.esc(since(rec) + ' itibaren' + (c ? ' ' + c + '.' : '.')) + '</div></div></div>';
      }
      var raw = null, failed = false, liveSig = '';
      function liveHits() { return judgeLive(raw, k.key, st.days); }
      /**
       * Yeniden çizimde kaydırma yeri korunur (içerik bir an boşalınca tarayıcı sayfayı en üste atıyordu). [anchor] verilirse
       * o öğe ekranda aynı yerde kalır (bölüm başlığı daraltılınca, "Daha az göster"de düğme); yoksa kaydırma aynı kalır.
       */
      function redraw(anchor) { keepScroll(el, anchor, draw); }
      function draw() {
        var lh = liveHits();
        liveSig = lh.sig;
        var list = (raw || []).map(function (h, i) { return i in lh.hits ? Object.assign({}, h, { hit: lh.hits[i] }) : h; });
        var tie = function (a, b) { return a.comp < b.comp ? -1 : a.comp > b.comp ? 1 : a.home < b.home ? -1 : a.home > b.home ? 1 : 0; };
        var up = list.filter(function (h) { return h.hit == null; }).sort(function (a, b) { return kickOf(a) < kickOf(b) ? -1 : kickOf(a) > kickOf(b) ? 1 : tie(a, b); });
        var rec = list.filter(function (h) { return h.hit != null; }).sort(function (a, b) { return kickOf(a) > kickOf(b) ? -1 : kickOf(a) < kickOf(b) ? 1 : tie(a, b); });
        var now = nowIst(), shown = [];
        var h = head();
        if (!list.length) h += M.infoCard(failed ? 'Öneri geçmişi yüklenemedi. İnternet bağlantısını kontrol edip sayfayı yeniden açabilirsin.' : 'Bu türde henüz öneri yok.');
        [['rec', 'Geçmiş tahminler', rec, st.allRec], ['up', 'Gelecek tahminler', up, st.allUp]].forEach(function (sec) {
          var items = sec[2];
          if (!items.length) return;
          // başlığa dokununca bölüm daralır / açılır: soldaki çizgi açıkken "−", kapalıyken "+" (RecordHistoryPage.kt HistorySectionTitle)
          var fold = !!(st.fold && st.fold[sec[0]]);
          h += '<button type="button" class="rk-sec' + (fold ? ' fold' : '') + '" data-fold="' + sec[0] + '" aria-expanded="' + !fold + '"><i></i><span class="tt">' + M.esc(M.upper(sec[1])) + '</span><span class="tr">' + items.length + '</span></button>';
          if (fold) return;
          var vis = sec[3] ? items : items.slice(0, SECTION_FIRST);
          vis.forEach(function (x, i) {
            var first = i === 0 || vis[i - 1].date !== x.date, n = shown.length;
            shown.push(x);
            var right = x.hit != null ? hitIcon(x.hit, 22) : '<span class="t-ls w7 c-var">' + (x.kick && x.kick > now ? x.kick.slice(11, 16) : 'Bekliyor') + '</span>';
            h += '<div class="rk-item">' + (first ? '<div class="rk-date' + (i === 0 ? ' first' : '') + '">' + M.esc(histDay(x.date)) + '</div>' : '') +
              M.card('<div class="rk-row"><div class="f1"><div class="t-ls c-var ell">' + M.compTitle(x.comp) + '</div>' +
                '<div class="t-bm w6 rk-teams">' + M.esc(x.home + ' - ' + x.away) + '</div><div class="sp4"></div><span class="rk-lbl">' + M.esc(x.label) + '</span></div>' +
                right + '</div>', { tap: true, attrs: ' role="button" data-i="' + n + '"' }) + '</div>';
          });
          // her bölümün kendi düğmesi, adıyla (RecordHistoryPage.kt SectionMoreButton)
          if (items.length > SECTION_FIRST) h += '<button type="button" class="rk-more" data-more="' + sec[0] + '"><span class="ell">' + (sec[3] ? 'Daha az göster' : 'Tüm ' + (sec[0] === 'up' ? 'gelecek' : 'geçmiş') + ' tahminleri gör (' + items.length + ')') + '</span>' + M.icon(sec[3] ? 'up' : 'down', 20) + '</button>';
        });
        el.innerHTML = '<div class="list rk-hl">' + h + '</div>';
        M.on(el.firstChild, 'click', '[data-i]', function (e, b) { openMatch(shown[+b.getAttribute('data-i')]); });
        M.on(el.firstChild, 'click', '[data-fold]', function (e, b) {
          st.fold = st.fold || {};
          var f = b.getAttribute('data-fold');
          st.fold[f] = !st.fold[f];
          redraw('[data-fold="' + f + '"]');
        });
        M.on(el.firstChild, 'click', '[data-more]', function (e, b) {
          var f = b.getAttribute('data-more'), open = f === 'up' ? st.allUp : st.allRec;
          if (f === 'up') st.allUp = !st.allUp; else st.allRec = !st.allRec;
          // açınca kaydırma yerinde kalır (yeni satırlar aşağıda); kapatınca düğme parmağın altında kalır
          redraw(open ? '[data-more="' + f + '"]' : null);
        });
      }
      // maç bittikçe bitmemiş öneriler canlı sonuca göre sonuçlanır (canlı skor güncellemesinde imza değişince)
      M.need('live').then(function () {
        if (!M.live || !M.live.on || !ctx.alive()) return;
        M.live.start();
        var off = M.live.on(function () {
          if (!ctx.alive()) { off(); return; }
          if (raw && liveHits().sig !== liveSig) redraw();
        });
        if (raw) redraw();
      }).catch(function () {});
      return Promise.all([loadHistory(), loadDays(today).catch(function () { return []; }), M.need('detail').catch(function () {}), M.bulletin.record().catch(function () { return null; })]).then(function (r) {
        if (!ctx.alive()) return;
        var hist = r[0], days = r[1];
        rec = r[3] && r[3].gold ? r[3] : null;
        st.days = days;
        var all = hist || (days.length ? historyFromDays(days, today) : null);
        raw = all ? all[k.key] : [];
        failed = !all;
        redraw();
      });
      // maça dokununca: bültende varsa maç sayfası (App.kt: motorun verisindeyse açılır)
      function openMatch(x) {
        var days = st.days || [], m = null;
        days.forEach(function (d) { d.matches.forEach(function (y) { if (!m && y.comp === x.comp && y.home === x.home && y.away === x.away && (!y.kickoff || M.date.ymd(y.kickoff) === x.date)) m = { d: d.date, k: y.key }; }); });
        if (m) return M.go('mac', m.d, m.k);
        // bültende yok (daha eski / ileri gün): maç anahtarı ham adlarla kurulur
        var raw2 = rawNames();
        M.go('mac', x.date, x.comp + '|' + x.date + '|' + (raw2[x.home] || x.home) + '|' + (raw2[x.away] || x.away));
      }
    },
  });
  var HIST_FMT = new Intl.DateTimeFormat('tr-TR', { timeZone: 'Europe/Istanbul', day: 'numeric', month: 'long', year: 'numeric' });
  /** "6 Aralık 2026, Pazar" */
  function histDay(d) {
    var t = M.date.noon(d);
    return HIST_FMT.format(t) + ', ' + cap(new Intl.DateTimeFormat('tr-TR', { timeZone: 'Europe/Istanbul', weekday: 'long' }).format(t));
  }
  var RAW = null;
  /** gösterilen ad -> veri adı (core/Names.kt DISPLAY tersi) */
  function rawNames() {
    if (RAW) return RAW;
    RAW = {};
    var n = (M.meta && M.meta.names) || {};
    Object.keys(n).forEach(function (r) { if (!(n[r] in RAW)) RAW[n[r]] = r; });
    return RAW;
  }
})();
