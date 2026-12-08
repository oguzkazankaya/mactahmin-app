// Santra Live mobil site: Tahmin karnesi (ui/RecordPage.kt) ve tahmin türünün öneri geçmişi (ui/RecordHistoryPage.kt).
// Sitede motor çalışmaz: karnenin sayıları bülten üreticisinin karnesinden (data/bulletin/karne.json; türler öneri
// geçmişiyle aynı kayıttan), yoksa bültenin oynanmış günlerinden ve öneri geçmişinden (data/bulletin/record_list.json)
// hesaplanır; canlı skorda biten maçlar veri güncellenmeden hemen sayılır (detail.js M.liveJudge). Maçın olasılık yüzdesi ve oran hiç gösterilmez; yalnızca isabet (kaçı tuttu).
(function () {
  'use strict';

  // ---------------------------------------------------------------- tahmin türleri (RecordHistoryPage.kt TrackKind)
  // adres parçası (M.href('gecmis', 'altin')) -> record_list.json anahtarı, başlık, kart görünümü
  var KINDS = [
    { slug: 'altin', key: 'gold', title: 'Altın tahminler', cls: 'gold', icon: 'seal' },
    { slug: 'ideal', key: 'ideal', title: 'İdeal tahminler', cls: 'ideal', icon: 'target' },
    { slug: 'surpriz', key: 'surprise', title: 'Sürpriz tahminler', cls: 'surprise', icon: 'bolt' },
    { slug: 'joker', key: 'joker', title: 'Jokerler', cls: 'joker', icon: 'sparkle' },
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
  function share(t) { return t.total === 0 ? '' : '%' + Math.round(100 * t.hit / t.total); }
  function tally() { return { hit: 0, total: 0 }; }
  function add(t, h) { if (h == null) return; t.total++; if (h) t.hit++; }
  function plus(a, b) { a.hit += b.hit; a.total += b.total; }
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
  /** Tutma çubuğu (HitBar): ilk çizimde boş, sonra 420 ms'de dolar */
  function hitBar(t, h) {
    var f = t.total === 0 ? 0 : t.hit / t.total;
    return '<div class="rk-bar" style="height:' + h + 'px"><i data-f="' + f + '"></i></div>';
  }
  function fillBars(el) {
    requestAnimationFrame(function () { requestAnimationFrame(function () {
      M.$$('.rk-bar > i[data-f]', el).forEach(function (b) { b.style.width = (100 * +b.getAttribute('data-f')) + '%'; b.removeAttribute('data-f'); });
    }); });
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
      return out;
    }).catch(function () { return null; });
  }
  /** Bültenin bugüne kadarki günleri (en yeniden eskiye): [{date, matches}] */
  /** Bülten üreticisinin yazdığı karne (data/bulletin/karne.json): son 14 gün, uygulamanın karnesiyle aynı sayım */
  function loadKarne() {
    return M.json('data/bulletin/karne.json', { maxAge: 900e3 }).then(function (k) {
      return k && Array.isArray(k.days) ? k : null;
    }).catch(function () { return null; });
  }
  function fromKarne(d) {
    function t(x) { return x ? { hit: x[0] | 0, total: x[1] | 0 } : tally(); }
    var r = { day: d.date, gold: t(d.gold), ideal: t(d.ideal), surprise: t(d.surprise), joker: t(d.joker), best: t(d.best), result: t(d.result), goals: t(d.goals), byComp: {} };
    Object.keys(d.byComp || {}).forEach(function (c) { r.byComp[c] = t(d.byComp[c]); });
    return r;
  }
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
  /** Bir günün karnesi (RecordPage.kt recordOf): en güçlü tahmin, maç sonucu, 2,5 gol, türler, liglere göre */
  function dayRecord(d) {
    var r = { day: d.date, gold: tally(), ideal: tally(), surprise: tally(), joker: tally(), best: tally(), result: tally(), goals: tally(), byComp: {} };
    d.matches.forEach(function (m) {
      if (!m.played || m.limited || m.predictable === false || m.hg == null || m.ag == null) return;
      var rk = kindRecs(m);
      KINDS.forEach(function (k) { if (rk[k.key]) add(r[k.key], rk[k.key].hit); });
      var best = m.recs && m.recs[0] ? m.recs[0].hit : null;
      add(r.best, best);
      if (best != null) { r.byComp[m.comp] = r.byComp[m.comp] || tally(); add(r.byComp[m.comp], best); }
      // maç sonucu (en olası 1 / X / 2) ve 2,5 gol: olasılıklar yalnızca burada, isabeti bulmak için okunur (gösterilmez)
      var p = m.pred || {};
      if (p.h != null && p.d != null && p.a != null) {
        var pick = p.h >= p.d && p.h >= p.a ? 1 : p.a > p.d ? 2 : 0;
        var actual = m.hg > m.ag ? 1 : m.hg < m.ag ? 2 : 0;
        add(r.result, pick === actual);
      }
      if (p.over25 != null) add(r.goals, (p.over25 >= 50) === (m.hg + m.ag >= 3));
    });
    return r;
  }

  /**
   * Veride henüz oynanmamış ama canlı skorda biten maçlar (RecordPage.kt recordOf, canlı kısım): bugün ve önceki iki gün,
   * gün gün karne. Öneri geçmişinde sonucu zaten olan maçın türleri yeniden sayılmaz ([judged]). Dönüş: {gün: kayıt}, imza
   */
  function liveRecords(days, history, today, karne) {
    var J = M.liveJudge, out = {}, sig = [];
    if (!J) return { days: out, sig: '' };
    var judged = {}, pend = {};
    if (history) KINDS.forEach(function (k) { history[k.key].forEach(function (h) { (h.hit != null ? judged : pend)[h.comp + '|' + h.home + '|' + h.away] = 1; }); });
    var from = M.date.shift(today, -2);
    days.forEach(function (d) {
      if (d.date < from || d.date > today) return;
      d.matches.forEach(function (m) {
        if (m.limited || m.predictable === false) return;
        var hk = m.comp + '|' + m.home + '|' + m.away;
        // bülten karneden yeni: oynanmış maç karnede henüz yok (geçmişte hâlâ bekliyor), bültendeki sonuçla eklenir
        var fresh = m.played && karne && pend[hk] && !judged[hk] && m.hg != null && m.ag != null;
        if (m.played && !fresh) return;
        // karne.json öneri geçmişiyle aynı çalışmadan: geçmişte sonucu olan maç orada bütün sayılarıyla zaten var
        if (karne && judged[hk]) return;
        var L = fresh ? null : J.of(m);
        if (!fresh && !L) return;
        sig.push(m.key);
        var r = out[d.date] || (out[d.date] = { day: d.date, gold: tally(), ideal: tally(), surprise: tally(), joker: tally(), best: tally(), result: tally(), goals: tally(), byComp: {} });
        var hit = function (x) { return !x ? null : fresh ? (x.hit == null ? null : !!x.hit) : J.rec(x, m, L); };
        if (!judged[hk]) {
          var rk = kindRecs(m);
          KINDS.forEach(function (k) { if (rk[k.key]) add(r[k.key], hit(rk[k.key])); });
        }
        var best = m.recs && m.recs[0] ? hit(m.recs[0]) : null;
        add(r.best, best);
        if (best != null) { r.byComp[m.comp] = r.byComp[m.comp] || tally(); add(r.byComp[m.comp], best); }
        var sc = fresh ? [m.hg, m.ag] : J.score(L), p = m.pred || {};
        if (!sc) return;
        if (p.h != null && p.d != null && p.a != null) {
          var pick = p.h >= p.d && p.h >= p.a ? 1 : p.a > p.d ? 2 : 0;
          add(r.result, pick === (sc[0] > sc[1] ? 1 : sc[0] < sc[1] ? 2 : 0));
        }
        if (p.over25 != null) add(r.goals, (p.over25 >= 50) === (sc[0] + sc[1] >= 3));
      });
    });
    return { days: out, sig: sig.sort().join(',') };
  }

  // ---------------------------------------------------------------- Tahmin karnesi
  M.page('karne', {
    title: function () { return 'Tahmin karnesi'; },
    render: function (ctx) {
      var st = ctx.state, el = ctx.el, today = M.date.today();
      if (st.span == null) st.span = 7;
      el.innerHTML = '<div class="list rk-list"><div class="rk-tabs"></div><div class="rk-body"></div></div>';
      var spans = [7, 14];
      var tabs = M.tabs(spans.map(function (n) { return 'Son ' + n + ' gün'; }), spans.indexOf(st.span), function (i) { st.span = spans[i]; draw(); }, { fixed: true });
      el.querySelector('.rk-tabs').appendChild(tabs);
      var body = el.querySelector('.rk-body');
      var data = null, liveSig = '';

      function draw() {
        if (!data) {
          body.innerHTML = progress() + KINDS.map(function (k) { return tallyCard(k, tally()); }).join('') + note();
          return;
        }
        var from = M.date.shift(today, -(st.span - 1));
        var have = {};
        var list = [];
        if (data.karne) data.karne.days.forEach(function (d) {
          if (d.date < from || d.date > today) return;
          have[d.date] = 1;
          list.push(fromKarne(d));
        });
        else data.days.forEach(function (d) {
          if (d.date < from || d.date > today) return;
          var r = dayRecord(d);
          have[d.date] = 1;
          if (r.best.total + r.result.total + r.gold.total + r.surprise.total + r.joker.total + r.ideal.total > 0) list.push(r);
        });
        // canlı skorda biten maçlar (veri güncellenmeden): o günün kaydına eklenir
        var lv = liveRecords(data.days, data.history, today, data.karne);
        liveSig = lv.sig;
        Object.keys(lv.days).forEach(function (d) {
          if (d < from) return;
          var x = lv.days[d], r = null;
          list.forEach(function (y) { if (y.day === d) r = y; });
          if (!r) { r = { day: d, gold: tally(), ideal: tally(), surprise: tally(), joker: tally(), best: tally(), result: tally(), goals: tally(), byComp: {} }; list.push(r); }
          ['gold', 'ideal', 'surprise', 'joker', 'best', 'result', 'goals'].forEach(function (k) { plus(r[k], x[k]); });
          Object.keys(x.byComp).forEach(function (c) { r.byComp[c] = r.byComp[c] || tally(); plus(r.byComp[c], x.byComp[c]); });
        });
        list.sort(function (a, b) { return a.day < b.day ? 1 : a.day > b.day ? -1 : 0; });
        var sum = { gold: tally(), ideal: tally(), surprise: tally(), joker: tally(), best: tally(), result: tally(), goals: tally() }, comps = {};
        list.forEach(function (r) {
          ['gold', 'ideal', 'surprise', 'joker', 'best', 'result', 'goals'].forEach(function (k) { plus(sum[k], r[k]); });
          Object.keys(r.byComp).forEach(function (c) { comps[c] = comps[c] || tally(); plus(comps[c], r.byComp[c]); });
        });
        // bültende olmayan günler (bülten yalnızca son 2 günü tutar): türlerin isabeti öneri geçmişinden
        if (data.history && !data.karne) KINDS.forEach(function (k) {
          data.history[k.key].forEach(function (h) { if (h.date >= from && h.date <= today && !have[h.date]) add(sum[k.key], h.hit); });
        });
        var h = '';
        h += KINDS.map(function (k) { return tallyCard(k, sum[k.key]); }).join('');
        // en güçlü tahmin
        var skipped = sum.result.total - sum.best.total;
        h += M.card('<div class="rk-sum"><div class="t-ts w6">En güçlü tahmin</div><div class="rk-big"><span class="v c-pri">' + share(sum.best) + '</span>' +
          '<span class="s t-bm c-var">' + (sum.best.total === 0 ? 'Henüz sonuç yok' : sum.best.total + ' maçın ' + sum.best.hit + "'" + suffix(sum.best.hit) + ' tuttu') + '</span></div>' +
          '<div class="sp8"></div>' + hitBar(sum.best, 10) +
          (skipped > 0 ? '<div class="sp8"></div><div class="t-ls c-var">' + skipped + ' maç sayılmadı: korner / kart verisi henüz gelmedi ya da yeterince güçlü tahmin çıkmadı.</div>' : '') + '</div>');
        h += '<div class="rk-pair">' + mini('Maç sonucu', 'En olası 1 / X / 2', sum.result) + mini('2,5 gol', 'Üst mü alt mı', sum.goals) + '</div>';
        var cs = Object.keys(comps).sort(function (a, b) { return comps[b].total - comps[a].total; });
        if (cs.length) h += M.sectionCard('Liglere göre en güçlü tahmin', cs.map(function (c, i) {
          var t = comps[c];
          return (i > 0 ? '<hr class="dv rk-dv">' : '') + '<div class="rk-crow"><span class="f1 ell t-bm">' + M.compTitle(c) + '</span><span class="t-bm c-var rk-ht">' + t.hit + '/' + t.total + '</span><span class="t-bm w7 rk-sh">' + share(t) + '</span></div>';
        }).join(''));
        if (list.length) h += '<div class="t-ts w6 rk-dt">Günlere göre</div>';
        h += list.map(function (r) {
          return M.card('<div class="rk-day"><div class="f1"><div class="t-bm w6">' + M.esc(dayTitle(r.day, today)) + '</div><div class="t-ls c-var">' + r.result.total + ' maç</div></div>' +
            '<div class="rk-dr"><div class="t-tm w7 c-pri">' + share(r.best) + '</div><div class="t-ls c-var">' + r.best.hit + '/' + r.best.total + ' tuttu</div></div></div>', { tap: true, attrs: ' data-day="' + r.day + '" role="button"' });
        }).join('');
        if (!list.length) h += M.empty('checkCircle', 'Henüz sonuç yok', 'Bu dönemde sonucu belli olan maç yok. Maçlar oynandıkça tahminlerin tutup tutmadığı burada görünür.');
        h += note();
        body.innerHTML = h;
        fillBars(body);
      }
      function note() { return '<div class="t-ls c-var rk-note">Tahmin motorumuzun yalnızca maç öncesi verilerle yaptığı tahminler. Tahmin yapılmayan kupa maçları (alt lig takımları) dahil değildir.</div>'; }
      function mini(title, sub, t) {
        return M.card('<div class="rk-mini"><div class="t-ts w6 ell">' + M.esc(title) + '</div><div class="t-ls c-var ell">' + M.esc(sub) + '</div><div class="sp8"></div>' +
          '<div class="t-hs w7 c-pri">' + share(t) + '</div><div class="t-ls c-var">' + t.hit + '/' + t.total + ' tuttu</div><div class="sp8"></div>' + hitBar(t, 6) + '</div>');
      }

      M.on(body, 'click', '[data-kind]', function (e, b) { M.go('gecmis', b.getAttribute('data-kind')); });
      M.on(body, 'click', '[data-day]', function (e, b) { openDay(b.getAttribute('data-day')); });
      draw();
      // maç bittikçe karne kendini yeniler (canlı skor; biten maçların kümesi değişince); sayfa doğrudan açılsa da yüklenir
      M.need('live').then(function () {
        if (!M.live || !M.live.on || !ctx.alive()) return;
        M.live.start();
        var off = M.live.on(function () {
          if (!ctx.alive()) { off(); return; }
          if (data && liveRecords(data.days, data.history, today, data.karne).sig !== liveSig) draw();
        });
        if (data) draw();
      }).catch(function () {});
      return Promise.all([loadDays(today), loadHistory(), loadKarne(), M.need('detail').catch(function () {})]).then(function (r) {
        if (!ctx.alive()) return;
        data = { days: r[0], history: r[1], karne: r[2] };
        draw();
      });
    },
  });

  /** Altın / ideal / sürpriz / joker karnesi (RecordPage.kt TallyCard): dokununca öneri geçmişi */
  function tallyCard(k, t) {
    return '<div class="rk-card ' + k.cls + ' tap" role="button" data-kind="' + k.slug + '"><div class="rk-in">' +
      '<div class="rk-hd">' + kindIcon(k, 13) + '<span class="tt f1 ell">' + M.esc(M.upper(k.title)) + '</span><span class="gm">Geçmiş ›</span></div>' +
      '<div class="rk-big"><span class="v">' + share(t) + '</span><span class="s">' + (t.total === 0 ? 'Henüz sonuç yok' : t.total + ' tahminin ' + t.hit + "'" + suffix(t.hit) + ' tuttu') + '</span></div>' +
      '<div class="rk-ft">Seçili dönemde. Son ve sıradaki tahminler için dokun.</div></div></div>';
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
      el.innerHTML = '<div class="list rk-hl">' + head(null) + progress() + '</div>';
      function head(list) {
        var judged = 0, hits = 0;
        (list || []).forEach(function (h) { if (h.hit != null) { judged++; if (h.hit) hits++; } });
        return '<div class="rk-card ' + k.cls + '"><div class="rk-in"><div class="rk-hd">' + kindIcon(k, 13) + '<span class="tt">' + M.esc(M.upper(k.title)) + '</span></div>' +
          (judged === 0 ? '' : '<div class="sp4" style="height:6px"></div><div class="rk-hv">%' + Math.round(100 * hits / judged) + '</div>') +
          '<div class="rk-hs">' + (judged === 0 ? 'Son 7 günde henüz sonuç yok' : 'Son 7 günde ' + judged + ' tahminin ' + hits + ' tanesi tuttu.') + '</div></div></div>';
      }
      var raw = null, failed = false, liveSig = '';
      /** canlı skorda biten maçın önerisi (veri güncellenmeden): {indeks: tuttu mu}; imza biten maçların kümesi */
      function liveHits() {
        var J = M.liveJudge, out = {}, sig = [], now = nowIst(), days = st.days || [];
        if (!J || !raw) return { hits: out, sig: '' };
        raw.forEach(function (h, i) {
          if (h.hit != null || kickOf(h) > now) return;
          var m = null;
          days.forEach(function (d) { if (d.date === h.date) d.matches.forEach(function (y) { if (!m && y.comp === h.comp && y.home === h.home && y.away === h.away) m = y; }); });
          if (!m) return;
          var r = kindRecs(m)[k.key];
          if (!r || r.label !== h.label) return;
          // bülten öneri geçmişinden yeniyse (maç oynanmış) sonuç bültenden, değilse canlı skordan
          var L = m.played ? null : J.of(m);
          if (!m.played && !L) return;
          var v = m.played ? (r.hit == null ? null : !!r.hit) : J.rec(r, m, L);
          if (v == null) return;
          out[i] = v; sig.push(i + ':' + v);
        });
        return { hits: out, sig: sig.join(',') };
      }
      function draw() {
        var lh = liveHits();
        liveSig = lh.sig;
        var list = (raw || []).map(function (h, i) { return i in lh.hits ? Object.assign({}, h, { hit: lh.hits[i] }) : h; });
        var tie = function (a, b) { return a.comp < b.comp ? -1 : a.comp > b.comp ? 1 : a.home < b.home ? -1 : a.home > b.home ? 1 : 0; };
        var up = list.filter(function (h) { return h.hit == null; }).sort(function (a, b) { return kickOf(a) < kickOf(b) ? -1 : kickOf(a) > kickOf(b) ? 1 : tie(a, b); });
        var rec = list.filter(function (h) { return h.hit != null; }).sort(function (a, b) { return kickOf(a) > kickOf(b) ? -1 : kickOf(a) < kickOf(b) ? 1 : tie(a, b); });
        var now = nowIst(), shown = [];
        var h = head(rec);
        if (!list.length) h += M.infoCard(failed ? 'Öneri geçmişi yüklenemedi. İnternet bağlantısını kontrol edip sayfayı yeniden açabilirsin.' : 'Son 7 günde ve önümüzdeki günlerde bu türde öneri yok.');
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
          draw();
        });
        M.on(el.firstChild, 'click', '[data-more]', function (e, b) {
          if (b.getAttribute('data-more') === 'up') st.allUp = !st.allUp; else st.allRec = !st.allRec;
          draw();
        });
      }
      // maç bittikçe bitmemiş öneriler canlı sonuca göre sonuçlanır (canlı skor güncellemesinde imza değişince)
      M.need('live').then(function () {
        if (!M.live || !M.live.on || !ctx.alive()) return;
        M.live.start();
        var off = M.live.on(function () {
          if (!ctx.alive()) { off(); return; }
          if (raw && liveHits().sig !== liveSig) draw();
        });
        if (raw) draw();
      }).catch(function () {});
      return Promise.all([loadHistory(), loadDays(today).catch(function () { return []; }), M.need('detail').catch(function () {})]).then(function (r) {
        if (!ctx.alive()) return;
        var hist = r[0], days = r[1];
        st.days = days;
        var all = hist || (days.length ? historyFromDays(days, today) : null);
        raw = all ? all[k.key] : [];
        failed = !all;
        draw();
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
