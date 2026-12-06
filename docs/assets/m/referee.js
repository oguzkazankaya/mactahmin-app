// Santra Live mobil site: hakem profili (ui/RefereePage.kt). Adres: #/hakem/<kaynaktaki ad ("Ad Soyad, Ülke")>.
// Veri data/bulletin/referees.json (bülten üreticisi maç dosyalarından derler; ek API isteği yok).
(function () {
  'use strict';
  var M = window.M, esc = M.esc;
  var CARD_Y = '#FFD000', CARD_R = '#E53935';

  /** Ad karşılaştırma anahtarı: baş harf + soyad (Coaches.key / Export.kt refereeKey ile aynı) */
  function key(raw) {
    var s = String(raw || '').split(',')[0].trim().toLowerCase().normalize('NFD').replace(/[̀-ͯ]+/g, '').replace(/ı/g, 'i');
    var p = s.split(/[\s.]+/).filter(Boolean);
    return !p.length ? '' : p.length === 1 ? p[0] : p[0].slice(0, 1) + ' ' + p[p.length - 1];
  }
  M.refereeKey = key;
  function load() { return M.json('data/bulletin/referees.json', { maxAge: 3 * 3600e3 }); }
  function initials(name) {
    var p = String(name || '').split(/[\s.]+/).filter(Boolean);
    return !p.length ? '' : p.length === 1 ? M.upper(p[0].slice(0, 2)) : M.upper(p[0].slice(0, 1) + p[p.length - 1].slice(0, 1));
  }
  function dec(x) { return M.num(x, 1); }
  function avg(a) { return a.reduce(function (s, x) { return s + x; }, 0) / a.length; }
  // bitmiş maç satırı: [tarih, yarışma, ev, dep, ev gol, dep gol, ev sarı, dep sarı, ev kırmızı, dep kırmızı, penaltı, faul]
  function yel(g) { return g[6] != null && g[7] != null ? g[6] + g[7] : null; }
  function red(g) { return g[8] != null && g[9] != null ? g[8] + g[9] : null; }
  function nn(x) { return x != null; }
  /** Turnuvanın bütün hakemlerinde maç başına sarı kart (RefereeBook.yellowAvg) */
  function yellowAvg(book) {
    if (book._ya) return book._ya;
    var by = {};
    Object.keys(book.refs).forEach(function (k) { book.refs[k].m.forEach(function (g) { var y = yel(g); if (y != null) (by[g[1]] = by[g[1]] || []).push(y); }); });
    var out = {};
    Object.keys(by).forEach(function (c) { if (by[c].length >= 10) out[c] = avg(by[c]); });
    return (book._ya = out);
  }

  // ---------------------------------------------------------------- parçalar
  function header(name, country, n) {
    var sub = [MT.nation(country), n ? 'bu sezon ' + n + ' maç' : null].filter(Boolean).join(' · ');
    return '<div class="sc chead"><div class="cband"><span class="cav">' + esc(initials(name)) + '</span><div class="f1 col"><span class="cov">HAKEM</span>' +
      '<span class="cnm">' + esc(name) + '</span>' + (sub ? '<span class="rsub">' + esc(sub) + '</span>' : '') + '</div></div></div>';
  }
  function seasonCard(season, ref, book) {
    var g = ref.m, ys = g.map(yel).filter(nn), rs = g.map(red).filter(nn), ps = g.map(function (x) { return x[10]; }).filter(nn), fs = g.map(function (x) { return x[11]; }).filter(nn);
    // verisi olmayan kutucuk yazılmaz (bilinmeyen veri için hiçbir şey yazılmaz)
    var tiles = (ys.length ? MT.stat('Sarı / maç', dec(avg(ys))) : '') + (rs.length ? MT.stat('Kırmızı / maç', M.num(avg(rs), 2)) : '') +
      (ps.length ? MT.stat('Penaltı / maç', M.num(avg(ps), 2)) : '') + (fs.length ? MT.stat('Faul / maç', dec(avg(fs))) : '');
    var b = tiles ? '<div class="tstats">' + tiles + '</div>' : '';
    // sarı kart: yönettiği turnuvaların ortalamasıyla
    var ya = yellowAvg(book), base = g.filter(function (x) { return yel(x) != null; }).map(function (x) { return ya[x[1]]; }).filter(nn);
    if (ys.length >= 3 && base.length === ys.length) {
      // yalnızca sayılar (kişi hakkında yorum yok)
      var mine = avg(ys), av = avg(base);
      b += '<div class="rcmp">' + esc('Maç başına ' + dec(mine) + ' sarı kart; yönettiği liglerin ortalaması ' + dec(av) + '.') + '</div>';
    }
    // VAR kararları (yalnızca VAR kullanılan turnuvalardaki maçlar), maç başına
    var vs = g.map(function (x) { return x[12]; }).filter(function (v) { return v && v.length === 4; });
    if (vs.length >= 3) {
      var per = function (i) { return M.num(vs.reduce(function (s, v) { return s + v[i]; }, 0) / vs.length, 2); };
      b += '<div class="rcmp">' + esc('VAR kararları: maç başına ' + per(0) + ' (gol iptali ' + per(1) + ' · penaltı ' + per(2) + ' · kart ' + per(3) + ')') + '</div>';
    }
    // sonuç dağılımı
    var sc = g.filter(function (x) { return x[4] != null && x[5] != null; });
    if (sc.length) {
      var h = sc.filter(function (x) { return x[4] > x[5]; }).length, d = sc.filter(function (x) { return x[4] === x[5]; }).length, a = sc.length - h - d;
      var parts = [['Ev sahibi', h, 'h'], ['Beraberlik', d, 'd'], ['Deplasman', a, 'a']];
      b += '<div class="rres"><div class="tt">Maç sonuçları</div><div class="bar">' + parts.filter(function (p) { return p[1] > 0; }).map(function (p) { return '<i class="' + p[2] + '" style="flex:' + p[1] + ' 1 0"></i>'; }).join('') + '</div>' +
        '<div class="lg">' + parts.map(function (p) { return '<span><i class="' + p[2] + '"></i>' + p[0] + ' %' + Math.round(100 * p[1] / sc.length) + '</span>'; }).join('') + '</div></div>';
    }
    return M.section(MT.seasonLabel(season) + ' sezonu', b, { pad: 14, trailing: g.length + ' maç' });
  }
  function upcoming(ref) {
    return M.section('Atandığı maçlar', '<div class="rup">' + ref.u.map(function (u) {
      return '<button type="button" class="rurow" data-d="' + esc(u[0]) + '" data-h="' + esc(u[1]) + '" data-a="' + esc(u[2]) + '"><span class="f1 col"><span class="dd">' +
        esc(M.date.long(u[0] + 'T12:00:00')) + '</span><span class="tm">' + MT.crest(u[1], 16) + MT.name(u[1], 'h') + '<span class="sep">-</span>' + MT.crest(u[2], 16) + MT.name(u[2], 'a') + '</span></span><b>›</b></button>';
    }).join('') + '</div>', { pad: 14, flush: true });
  }
  function cardCount(color, n) { return '<span class="cc"><i style="background:' + color + '"></i>' + n + '</span>'; }
  function gameRow(g) {
    var y = yel(g), r = red(g);
    return '<button type="button" class="rgrow" data-d="' + esc(g[0]) + '" data-h="' + esc(g[2]) + '" data-a="' + esc(g[3]) + '"><span class="dt">' + MT.ddmm(g[0]) + '</span>' +
      MT.name(g[2], 'h') + '<span class="tlg">' + MT.crest(g[2], 14) + '</span><span class="scr">' + (g[4] != null && g[5] != null ? g[4] + '-' + g[5] : '') + '</span>' +
      '<span class="tlg">' + MT.crest(g[3], 14) + '</span>' + MT.name(g[3], 'a') +
      '<span class="cds">' + (y != null ? cardCount(CARD_Y, y) : '') + (r ? cardCount(CARD_R, r) : '') + '</span></button>';
  }
  /** Yönettiği maçlar: turnuva başlıklarıyla (en çok yönettiği turnuva başta), her turnuvada en yeni maç üstte */
  function games(ref) {
    var by = {}, order = [];
    ref.m.forEach(function (g) { if (!by[g[1]]) { by[g[1]] = []; order.push(g[1]); } by[g[1]].push(g); });
    order.sort(function (a, b) { return (by[b].length - by[a].length) || (M.comp(a).ordinal - M.comp(b).ordinal); });
    return MT.head('Yönettiği maçlar').replace('</div>', '<b class="rcnt">' + ref.m.length + ' maç</b></div>') + order.map(function (c) {
      var gs = by[c].slice().sort(function (x, y) { return x[0] < y[0] ? 1 : x[0] > y[0] ? -1 : 0; });
      return '<div class="sc rcomp"><div class="rch"><span class="f1 ell">' + M.compTitle(c) + '</span><span class="n">' + gs.length + ' maç</span></div>' +
        '<div class="rgs">' + gs.map(gameRow).join('') + '</div></div>';
    }).join('');
  }

  // ---------------------------------------------------------------- sayfa
  M.page('hakem', {
    title: function (p) { return String(p.args[0] || 'Hakem').split(',')[0].trim(); },
    render: function (ctx) {
      var el = ctx.el, raw = String(ctx.p.args[0] || ''), shownName = raw.split(',')[0].trim(), country0 = raw.indexOf(',') >= 0 ? raw.slice(raw.indexOf(',') + 1).trim() : null;
      el.innerHTML = '<div class="cpg rpg">' + M.skeleton(2) + '</div>';
      var ready = Promise.all([M.need('team'), M.need('coach')]).then(function () { return MT.lib().then(function () { return M.bulletin.logos().catch(function () {}); }); }).then(function () {
        if (!ctx.alive()) return;
        el.innerHTML = '<div class="cpg rpg">' + header(shownName, country0, 0) + '<div class="cload">' + M.spinner() + '</div></div>';
        return load().catch(function () { return null; }).then(function (book) {
          if (!ctx.alive()) return;
          var ref = book && book.refs ? book.refs[key(raw)] : null;
          var h = '<div class="cpg rpg">' + header(ref ? ref.n : shownName, (ref && ref.c) || country0, ref ? ref.m.length : 0);
          if (!ref || (!ref.m.length && !ref.u.length)) {
            h += MT.info(!book ? 'Hakem bilgisi alınamadı (internet bağlantısını kontrol et).' : 'Bu hakemin bu sezon kayıtlı maçı yok.');
          } else {
            if (ref.m.length) h += seasonCard(book.season, ref, book);
            if (ref.u.length) h += upcoming(ref);
            if (ref.m.length) h += games(ref);
            h += '<div class="cnote">Veriler resmi veri sağlayıcımızın (API-Football) maç kayıtlarından derlenir; kart, penaltı ve VAR kararları maç olaylarından sayılır.</div>';
          }
          el.innerHTML = h + '</div>';
          MT.fit(el);
        });
      });
      // maça dokununca: takımın sezon maçlarında aranır (Türkiye tarihi; eski kayıtta Londra tarihi, bir gün sonrası da aranır)
      el.addEventListener('click', function (e) {
        var t = e.target.closest('button[data-d]'); if (!t || !el.contains(t)) return;
        var d = t.getAttribute('data-d'), home = t.getAttribute('data-h'), away = t.getAttribute('data-a');
        var day = Date.UTC(+d.slice(0, 4), +d.slice(5, 7) - 1, +d.slice(8, 10)) / 864e5;
        MT.seasonMatches(home, MT.cur).catch(function () { return null; }).then(function (ms) {
          var m = (ms || []).filter(function (x) {
            var xd = Date.UTC(+x.date.slice(0, 4), +x.date.slice(5, 7) - 1, +x.date.slice(8, 10)) / 864e5;
            return x.home === home && x.away === away && xd - day >= 0 && xd - day <= 1;
          })[0];
          if (m && ctx.alive()) MT.openMatch(m);
        });
      });
      return ready;
    },
  });
})();
