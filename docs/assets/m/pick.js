// Forumda paylaşılan maç tahmini: İddaa'nın maç pazarları (uygulamada data/ForumPick.kt, sunucuda supabase/forum_v58.sql
// ile aynı kodlar ve adlar). Mobil kopyada forum.js, masaüstünde yorumlarim sayfası kullanır (window.SantraPick).
// Üye dilediği tahmini paylaşır (kullanıcı kuralı): seçenekler ve oyuncu tahminleri dilediği gibi birleşir, her gruptan bir,
// en çok MAX_PARTS parça, birlikte gerçekleşebilecek olanlar.
// Sonucu sunucu yazar (pick_hit: 1 tuttu, 0 tutmadı, 2 iade); yazmadıysa skorla belli olan seçenekte 90 dakika skorundan (judge).
(function () {
  'use strict';
  // o: [kod, başlık (yorumda), düğme (seçicide; yoksa başlık), sınama (yalnızca 90 dk skoruyla belli olanda),
  //     koşul (skorla belli olmayanda 90 dk skorunun sağlaması gereken: birleşimde olamayacak seçim kalmasın)]
  function O(code, label, chip, test, need) { return { code: code, label: label, chip: chip || label, test: test || null, need: need || null }; }
  function line(x) { return String(x).replace('.', ','); }
  // [half]: yarı alt/üst (üst için maçta da en az o kadar gol olmalı)
  function ou(prefix, lp, lines, total, half) {
    var out = [];
    lines.forEach(function (l) {
      var n = line(l);
      out.push(O(prefix + 'U' + l, lp + n + ' ALT', n + ' ALT', total ? function (h, a) { return total(h, a) < l; } : null));
      out.push(O(prefix + 'O' + l, lp + n + ' ÜST', n + ' ÜST', total ? function (h, a) { return total(h, a) > l; } : null,
        half ? function (h, a) { return h + a > l; } : null));
    });
    return out;
  }
  var R3 = ['1', 'X', '2'];
  function res(r, h, a) { return r === '1' ? h > a : r === 'X' ? h === a : h < a; }
  function hc(x, y) {
    return { title: 'HANDİKAPLI MAÇ SONUCU (' + x + ':' + y + ')', options: R3.map(function (r) {
      return O('HC' + x + y + '.' + r, 'Handikap (' + x + ':' + y + ') ' + r, r, function (h, a) { return res(r, h + x, a + y); });
    }) };
  }
  var SCORES = [];
  for (var s = 0; s <= 8; s++) for (var hh = s; hh >= 0; hh--) { var aa = s - hh; if (hh <= 4 && aa <= 4) SCORES.push([hh, aa]); }
  SCORES.sort(function (p, q) { return (Math.max(p[0], p[1]) - Math.max(q[0], q[1])) || (Math.min(p[0], p[1]) - Math.min(q[0], q[1])); });
  function score(p) { return O('S' + p[0] + '-' + p[1], 'Skor ' + p[0] + '-' + p[1], p[0] + '-' + p[1], function (h, a) { return h === p[0] && a === p[1]; }); }
  function totalGoals(h, a) { return h + a; }

  var CATEGORIES = [
    { title: 'Genel', groups: [
      { title: 'MAÇ SONUCU', options: R3.map(function (r) { return O(r, 'MS ' + r, null, function (h, a) { return res(r, h, a); }); }) },
      { title: 'ÇİFTE ŞANS', options: [
        O('1X', 'ÇŞ 1-X', null, function (h, a) { return h >= a; }), O('12', 'ÇŞ 1-2', null, function (h, a) { return h !== a; }),
        O('X2', 'ÇŞ X-2', null, function (h, a) { return h <= a; })] },
      { title: 'TOPLAM GOL ALT / ÜST', options: ou('', '', [0.5, 1.5, 2.5, 3.5, 4.5, 5.5, 6.5], totalGoals) },
      { title: 'KARŞILIKLI GOL', options: [
        O('BY', 'KG VAR', null, function (h, a) { return h > 0 && a > 0; }), O('BN', 'KG YOK', null, function (h, a) { return h === 0 || a === 0; })] },
    ] },
    { title: 'Yarılar', groups: [
      { title: 'İLK YARI SONUCU', options: R3.map(function (r) { return O('IY.' + r, 'İY ' + r, null, null, r === '1' ? function (h) { return h > 0; } : r === '2' ? function (h, a) { return a > 0; } : null); }) },
      { title: 'İLK YARI ÇİFTE ŞANS', options: [['1X', '1-X'], ['12', '1-2'], ['X2', 'X-2']].map(function (x) { return O('IYC.' + x[0], 'İY ÇŞ ' + x[1], x[1]); }) },
      { title: 'İLK YARI / MAÇ SONUCU', options: [].concat.apply([], R3.map(function (a) { return R3.map(function (b) { return O('IM.' + a + b, 'İY/MS ' + a + '/' + b, a + '/' + b, null, function (h, x) { return res(b, h, x); }); }); })) },
      { title: 'İKİNCİ YARI SONUCU', options: R3.map(function (r) { return O('2Y.' + r, '2Y ' + r); }) },
      { title: 'İLK YARI ALT / ÜST', options: ou('I', 'İY ', [0.5, 1.5, 2.5], null, true) },
      { title: 'İLK YARI KARŞILIKLI GOL', options: [O('IKG.1', 'İY KG VAR', 'Var', null, function (h, a) { return h > 0 && a > 0; }), O('IKG.0', 'İY KG YOK', 'Yok')] },
      { title: 'İLK YARI SKORU', options: [[0, 0], [1, 0], [0, 1], [1, 1], [2, 0], [0, 2], [2, 1], [1, 2], [2, 2]].map(function (p) {
        return O('IS' + p[0] + '-' + p[1], 'İY skor ' + p[0] + '-' + p[1], p[0] + '-' + p[1], null, function (h, a) { return h >= p[0] && a >= p[1]; }); }) },
      { title: 'İKİNCİ YARI ALT / ÜST', options: ou('2', '2Y ', [0.5, 1.5, 2.5], null, true) },
      { title: 'EN ÇOK GOL OLACAK YARI', options: [
        O('CY.1', 'En çok gol 1. yarıda', '1. yarı'), O('CY.X', 'Yarılarda eşit gol', 'Eşit'), O('CY.2', 'En çok gol 2. yarıda', '2. yarı')] },
      { title: '%E YARI KAZANIR', options: [O('YK.E1', 'Ev sahibi yarı kazanır', 'Evet'), O('YK.E0', 'Ev sahibi yarı kazanamaz', 'Hayır')] },
      { title: '%D YARI KAZANIR', options: [O('YK.D1', 'Deplasman yarı kazanır', 'Evet'), O('YK.D0', 'Deplasman yarı kazanamaz', 'Hayır')] },
      { title: '%E HER İKİ YARIYI KAZANIR', options: [O('HY.E1', 'Ev sahibi iki yarıyı da kazanır', 'Evet', null, function (h, a) { return h > a && h >= 2; }), O('HY.E0', 'Ev sahibi iki yarıyı da kazanamaz', 'Hayır')] },
      { title: '%D HER İKİ YARIYI KAZANIR', options: [O('HY.D1', 'Deplasman iki yarıyı da kazanır', 'Evet', null, function (h, a) { return a > h && a >= 2; }), O('HY.D0', 'Deplasman iki yarıyı da kazanamaz', 'Hayır')] },
    ] },
    { title: 'Goller', groups: [
      { title: '%E ALT / ÜST', options: ou('E', 'Ev ', [0.5, 1.5, 2.5, 3.5], function (h) { return h; }) },
      { title: '%D ALT / ÜST', options: ou('D', 'Dep ', [0.5, 1.5, 2.5, 3.5], function (h, a) { return a; }) },
      { title: '%E GOL YEMEDEN KAZANIR', options: [
        O('GY.E1', 'Ev sahibi gol yemeden kazanır', 'Evet', function (h, a) { return h > a && a === 0; }),
        O('GY.E0', 'Ev sahibi gol yemeden kazanamaz', 'Hayır', function (h, a) { return !(h > a && a === 0); })] },
      { title: '%D GOL YEMEDEN KAZANIR', options: [
        O('GY.D1', 'Deplasman gol yemeden kazanır', 'Evet', function (h, a) { return a > h && h === 0; }),
        O('GY.D0', 'Deplasman gol yemeden kazanamaz', 'Hayır', function (h, a) { return !(a > h && h === 0); })] },
      { title: '%E KALESİNİ GOLE KAPATIR', options: [
        O('KS.E1', 'Ev sahibi gol yemez', 'Evet', function (h, a) { return a === 0; }), O('KS.E0', 'Ev sahibi gol yer', 'Hayır', function (h, a) { return a > 0; })] },
      { title: '%D KALESİNİ GOLE KAPATIR', options: [
        O('KS.D1', 'Deplasman gol yemez', 'Evet', function (h) { return h === 0; }), O('KS.D0', 'Deplasman gol yer', 'Hayır', function (h) { return h > 0; })] },
      { title: 'TOPLAM GOL ARALIĞI', options: [
        O('TA01', 'Gol 0-1', '0-1', function (h, a) { return h + a <= 1; }), O('TA23', 'Gol 2-3', '2-3', function (h, a) { return h + a >= 2 && h + a <= 3; }),
        O('TA45', 'Gol 4-5', '4-5', function (h, a) { return h + a >= 4 && h + a <= 5; }), O('TA6', 'Gol 6+', '6+', function (h, a) { return h + a >= 6; })] },
      { title: 'TOPLAM GOL TEK / ÇİFT', options: [
        O('TEK', 'Gol tek', 'Tek', function (h, a) { return (h + a) % 2 === 1; }), O('CIFT', 'Gol çift', 'Çift', function (h, a) { return (h + a) % 2 === 0; })] },
      { title: 'İLK GOLÜ ATAN TAKIM', options: [
        O('IG.1', 'İlk gol ev sahibinin', '%E', null, function (h) { return h > 0; }), O('IG.0', 'Gol olmaz', 'Gol yok', function (h, a) { return h + a === 0; }), O('IG.2', 'İlk gol deplasmanın', '%D', null, function (h, a) { return a > 0; })] },
      { title: 'HANGİ TAKIM KAÇ FARKLA KAZANIR', options: [
        O('FK.E3', 'Ev 3+ farkla', 'Ev 3+', function (h, a) { return h - a >= 3; }), O('FK.E2', 'Ev 2 farkla', 'Ev 2', function (h, a) { return h - a === 2; }),
        O('FK.E1', 'Ev 1 farkla', 'Ev 1', function (h, a) { return h - a === 1; }), O('FK.0', 'Beraberlik', 'Berabere', function (h, a) { return h === a; }),
        O('FK.D1', 'Dep 1 farkla', 'Dep 1', function (h, a) { return a - h === 1; }), O('FK.D2', 'Dep 2 farkla', 'Dep 2', function (h, a) { return a - h === 2; }),
        O('FK.D3', 'Dep 3+ farkla', 'Dep 3+', function (h, a) { return a - h >= 3; })] },
    ] },
    { title: 'Handikap', groups: [hc(0, 1), hc(0, 2), hc(0, 3), hc(1, 0), hc(2, 0), hc(3, 0)] },
    { title: 'Skor', groups: [
      { title: '%E KAZANIR', options: SCORES.filter(function (p) { return p[0] > p[1]; }).map(score) },
      { title: 'BERABERLİK', options: SCORES.filter(function (p) { return p[0] === p[1]; }).map(score) },
      { title: '%D KAZANIR', options: SCORES.filter(function (p) { return p[0] < p[1]; }).map(score) },
    ] },
    { title: 'Korner / Kart', groups: [
      { title: 'TOPLAM KORNER ALT / ÜST', options: ou('C', 'Korner ', [7.5, 8.5, 9.5, 10.5, 11.5], null) },
      { title: 'EN ÇOK KORNER KULLANAN TAKIM', options: [
        O('CR.1', 'Daha çok korner ev sahibinin', '%E'), O('CR.X', 'Kornerler eşit', 'Eşit'), O('CR.2', 'Daha çok korner deplasmanın', '%D')] },
      { title: 'TOPLAM KART ALT / ÜST', options: ou('K', 'Kart ', [2.5, 3.5, 4.5, 5.5], null) },
      { title: 'KIRMIZI KART', options: [O('KK.1', 'Kırmızı kart çıkar', 'Var'), O('KK.0', 'Kırmızı kart çıkmaz', 'Yok')] },
      { title: 'PENALTI', options: [O('PN.1', 'Penaltı olur', 'Var'), O('PN.0', 'Penaltı olmaz', 'Yok')] },
    ] },
  ];
  // forum_v54.sql'in seçenekleri (sunucu v58'siz de kabul eder)
  var BASIC = ['1', 'X', '2', '1X', '12', 'X2', 'U1.5', 'O1.5', 'U2.5', 'O2.5', 'U3.5', 'O3.5', 'BY', 'BN'];
  /** bir tahminde en çok bu kadar parça (ForumPick.kt MAX_PARTS, forum_v58.sql) */
  var MAX_PARTS = 8;
  // seçeneğin grubu (her gruptan bir) ve katalogdaki sırası (birleşik kod bu sırayla)
  var BY = {}, GROUP = {}, RANK = {}, gi = 0, ri = 0;
  CATEGORIES.forEach(function (c) { c.groups.forEach(function (g) { g.options.forEach(function (o) { BY[o.code] = o; GROUP[o.code] = gi; RANK[o.code] = ri++; }); gi++; }); });

  /** maça özel oyuncu tahmini (forum_v55.sql): "G<kimlik>:<kısa ad>" gol atar, "K<kimlik>:<kısa ad>" kart görür */
  function player(code) {
    var x = /^([GK])([0-9]{1,10}):([^:&]{2,32})$/.exec(code || '');
    return x ? { goal: x[1] === 'G', id: x[2], name: x[3], code: code, label: x[3] + (x[1] === 'G' ? ' gol atar' : ' kart görür') } : null;
  }
  /** tahminin bir parçası: katalogdaki seçenek ya da oyuncu tahmini (ForumPick.kt Part) */
  function part(x) {
    var o = BY[x]; if (o) return { code: o.code, label: o.label, test: o.test, need: o.test || o.need, group: 'g' + GROUP[x] };
    var pl = player(x); return pl ? { code: pl.code, label: pl.label, test: null, group: 'p' + pl.code } : null;
  }
  /** parçalar birlikte gerçekleşebilir mi: 90 dk skorunun sağlaması gerekenlerle (ör. "1,5 ALT & KG VAR", "MS 2 & İY/MS 2/1" olamaz) */
  function possible(ps) {
    var t = ps.filter(function (x) { return x.need; });
    if (!t.length) return true;
    for (var h = 0; h <= 10; h++) for (var a = 0; a <= 10; a++) if (t.every(function (x) { return x.need(h, a); })) return true;
    return false;
  }
  function parts(code) {
    if (!code) return null;
    var p = String(code).split('&').map(part), seen = {};
    if (!p.length || p.length > MAX_PARTS || p.some(function (x) { return !x || seen[x.group] || !(seen[x.group] = 1); })) return null;
    return possible(p) ? p : null;
  }
  function label(code) { var p = parts(code); return p ? p.map(function (x) { return x.label; }).join(' & ') : null; }
  /** dokununca yeni seçim (ForumPick.kt toggle): seçili olan kalkar; yoksa eklenir, aynı gruptaki ve onunla olamayanlar bırakılır */
  function toggle(cur, code) {
    if (cur.indexOf(code) >= 0) return cur.filter(function (x) { return x !== code; });
    var p = part(code); if (!p) return cur;
    var kept = [p];
    for (var i = cur.length - 1; i >= 0 && kept.length < MAX_PARTS; i--) {
      var q = part(cur[i]);
      if (!q || kept.some(function (x) { return x.group === q.group; })) continue;
      if (possible(kept.concat([q]))) kept.push(q);
    }
    return kept.sort(function (x, y) {
      var a = RANK[x.code] == null ? Infinity : RANK[x.code], b = RANK[y.code] == null ? Infinity : RANK[y.code];
      return a !== b ? (a < b ? -1 : 1) : x.code < y.code ? -1 : x.code > y.code ? 1 : 0;
    }).map(function (x) { return x.code; });
  }
  /** 90 dakika skoruna göre tuttu mu (yalnızca bütün parçaları skorla belli olanda; ötekilerde null) */
  function judge(code, h, a) {
    var p = parts(code);
    if (!p || p.some(function (x) { return !x.test; })) return null;
    return p.every(function (x) { return x.test(h, a); });
  }
  function named(t, home, away) { return String(t).replace('%E', home).replace('%D', away); }
  function basic(code) { var p = parts(code); return !!p && p.every(function (x) { return BASIC.indexOf(x.code) >= 0; }); }

  window.SantraPick = {
    CATEGORIES: CATEGORIES, BASIC: BASIC, MAX_PARTS: MAX_PARTS, option: function (c) { return BY[c] || null; }, parts: parts, player: player, label: label,
    valid: function (c) { return !!parts(c); }, basic: basic, possible: possible, toggle: toggle, judge: judge, named: named,
  };
})();
