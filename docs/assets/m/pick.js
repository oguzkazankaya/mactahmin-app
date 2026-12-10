// Forumda paylaşılan maç tahmini: maçta oranı açılan ve sonucu resmi veriden hesaplanabilen bütün pazarlar (uygulamada
// data/ForumPick.kt, sunucuda supabase/forum_v59.sql ile aynı kodlar ve adlar).
// Mobil kopyada forum.js, masaüstünde yorumlarim sayfası kullanır (window.SantraPick).
// Üye dilediği tahmini paylaşır (kullanıcı kuralı): seçenekler ve oyuncu tahminleri dilediği gibi birleşir, her gruptan bir,
// en çok MAX_PARTS parça, birlikte gerçekleşebilecek olanlar. Seçicide yalnızca maçta oranı açılmış olanlar görünür (forum.js).
// Sonucu sunucu yazar (pick_hit: 1 tuttu, 0 tutmadı, 2 iade); yazmadıysa skorla belli olan seçenekte 90 dakika skorundan (judge).
(function () {
  'use strict';
  // o: [kod, başlık (yorumda), düğme (seçicide; yoksa başlık), sınama (yalnızca 90 dk skoruyla belli olanda),
  //     koşul (skorla belli olmayanda 90 dk skorunun sağlaması gereken: birleşimde olamayacak seçim kalmasın)]
  function O(code, label, chip, test, need) { return { code: code, label: label, chip: chip || label, test: test || null, need: need || null }; }
  function G(title, options) { return { title: title, options: options }; }
  function line(x) { return String(x).replace('.', ','); }
  /** from,5 .. to,5 çizgileri */
  function L(from, to) { var o = []; for (var i = from; i <= to; i++) o.push(i + 0.5); return o; }
  // alt / üst: [total] 90 dk skorundan değer (skorla belli olanda), [over] üst için 90 dk skorunda en az o kadar olması gereken
  function ou(prefix, lp, lines, total, over) {
    var out = [];
    lines.forEach(function (l) {
      var n = line(l);
      out.push(O(prefix + 'U' + l, lp + n + ' ALT', n + ' ALT', total ? function (h, a) { return total(h, a) < l; } : null));
      out.push(O(prefix + 'O' + l, lp + n + ' ÜST', n + ' ÜST', total ? function (h, a) { return total(h, a) > l; } : null,
        over ? function (h, a) { return over(h, a) > l; } : null));
    });
    return out;
  }
  function sum(h, a) { return h + a; }
  function home(h) { return h; }
  function away(h, a) { return a; }
  var R3 = ['1', 'X', '2'];
  var DC = [['1X', '1-X'], ['12', '1-2'], ['X2', 'X-2']];
  function res(r, h, a) { return r === '1' ? h > a : r === 'X' ? h === a : h < a; }
  /** handikaplı sonuç: [p] kod öneki, [lp] başlık öneki, [tt] grup başlığı; [score] yalnızca maç skoru handikabında */
  function hc(p, lp, tt, x, y, score) {
    return G(tt + ' (' + x + ':' + y + ')', R3.map(function (r) {
      return O(p + x + y + '.' + r, lp + ' (' + x + ':' + y + ') ' + r, r, score ? function (h, a) { return res(r, h + x, a + y); } : null);
    }));
  }
  function hcs(p, lp, tt, lines, score) { return lines.map(function (q) { return hc(p, lp, tt, q[0], q[1], score); }); }
  /** skorlar 0-0 .. [max]-[max], önce küçük skorlar */
  function scores(max) {
    var s = [];
    for (var h = 0; h <= max; h++) for (var a = 0; a <= max; a++) s.push([h, a]);
    return s.sort(function (p, q) { return (Math.max(p[0], p[1]) - Math.max(q[0], q[1])) || (Math.min(p[0], p[1]) - Math.min(q[0], q[1])) || (q[0] - p[0]); });
  }
  function score(p) { return O('S' + p[0] + '-' + p[1], 'Skor ' + p[0] + '-' + p[1], p[0] + '-' + p[1], function (h, a) { return h === p[0] && a === p[1]; }); }
  function halfScore(pre, lp, p) {
    return O(pre + p[0] + '-' + p[1], lp + ' skor ' + p[0] + '-' + p[1], p[0] + '-' + p[1], null, function (h, a) { return h >= p[0] && a >= p[1]; });
  }
  /** tam sayı (0..[max]): [total] skorla belli olanda değer, [need] değilse 90 dk skorundaki en az değer */
  function exact(p, lp, max, total, need) {
    var o = [];
    for (var n = 0; n <= max; n++) (function (n) {
      o.push(O(p + n, lp + n, String(n), total ? function (h, a) { return total(h, a) === n; } : null, need ? function (h, a) { return need(h, a) >= n; } : null));
    })(n);
    return o;
  }
  function oddEven(p, lp, total) {
    return [O(p + 'TEK', lp + 'tek', 'Tek', total ? function (h, a) { return total(h, a) % 2 === 1; } : null),
      O(p + 'CIFT', lp + 'çift', 'Çift', total ? function (h, a) { return total(h, a) % 2 === 0; } : null)];
  }
  function yesNo(p, yes, no, needYes) { return [O(p + '1', yes, 'Evet', null, needYes), O(p + '0', no, 'Hayır')]; }
  function minute(n) {
    return G('İLK ' + n + ' DAKİKA SONUCU', R3.map(function (r) {
      return O('D' + n + '.' + r, 'İlk ' + n + ' dk ' + r, r, null, r === '1' ? function (h) { return h > 0; } : r === '2' ? function (h, a) { return a > 0; } : null);
    }));
  }
  /** maç istatistiği pazarları: toplam alt / üst, takımların alt / üstü, en çok olan takım ([p] öneki, [lp] başlık, [gt] grup) */
  function stat(p, lp, lo, gt, total, team) {
    return [G('TOPLAM ' + gt + ' ALT / ÜST', ou(p, lp + ' ', total, null)),
      G('%E ' + gt + ' ALT / ÜST', ou('E' + p, 'Ev ' + lo + ' ', team, null)),
      G('%D ' + gt + ' ALT / ÜST', ou('D' + p, 'Dep ' + lo + ' ', team, null)),
      G('DAHA ÇOK ' + gt + ' HANGİ TAKIMDA', teams3(p + 'R', 'Daha çok ' + lo + ' ev sahibinin', lp + ' sayıları eşit', 'Daha çok ' + lo + ' deplasmanın'))];
  }
  function teams3(p, l1, lx, l2, cx) { return [O(p + '.1', l1, '%E'), O(p + '.X', lx, cx || 'Eşit'), O(p + '.2', l2, '%D')]; }
  function halfMost(p, who) {
    return [O(p + '.1', who + ' en çok golü 1. yarıda atar', '1. yarı'), O(p + '.X', who + ' yarılarda eşit gol atar', 'Eşit'),
      O(p + '.2', who + ' en çok golü 2. yarıda atar', '2. yarı')];
  }

  var CATEGORIES = [
    { title: 'Genel', groups: [
      G('MAÇ SONUCU', R3.map(function (r) { return O(r, 'MS ' + r, null, function (h, a) { return res(r, h, a); }); })),
      G('ÇİFTE ŞANS', [
        O('1X', 'ÇŞ 1-X', null, function (h, a) { return h >= a; }), O('12', 'ÇŞ 1-2', null, function (h, a) { return h !== a; }),
        O('X2', 'ÇŞ X-2', null, function (h, a) { return h <= a; })]),
      G('TOPLAM GOL ALT / ÜST', ou('', '', L(0, 9), sum)),
      G('KARŞILIKLI GOL', [
        O('BY', 'KG VAR', null, function (h, a) { return h > 0 && a > 0; }), O('BN', 'KG YOK', null, function (h, a) { return h === 0 || a === 0; })]),
      G('BERABERLİKTE İADE', [O('DNB.1', 'MS 1 (beraberlikte iade)', '%E', null, function (h, a) { return h > a; }),
        O('DNB.2', 'MS 2 (beraberlikte iade)', '%D', null, function (h, a) { return a > h; })]),
      G('GOLLÜ BERABERLİK', [O('SD.1', 'Gollü beraberlik', 'Var', function (h, a) { return h === a && h > 0; }),
        O('SD.0', 'Gollü beraberlik olmaz', 'Yok', function (h, a) { return !(h === a && h > 0); })]),
    ] },
    { title: 'Yarılar', groups: [
      G('İLK YARI SONUCU', R3.map(function (r) { return O('IY.' + r, 'İY ' + r, null, null, r === '1' ? function (h) { return h > 0; } : r === '2' ? function (h, a) { return a > 0; } : null); })),
      G('İLK YARI ÇİFTE ŞANS', DC.map(function (x) { return O('IYC.' + x[0], 'İY ÇŞ ' + x[1], x[1]); })),
      G('İLK YARI / MAÇ SONUCU', [].concat.apply([], R3.map(function (a) { return R3.map(function (b) { return O('IM.' + a + b, 'İY/MS ' + a + '/' + b, a + '/' + b, null, function (h, x) { return res(b, h, x); }); }); }))),
      G('İKİNCİ YARI SONUCU', R3.map(function (r) { return O('2Y.' + r, '2Y ' + r); })),
      G('İLK YARI ALT / ÜST', ou('I', 'İY ', L(0, 5), null, sum)),
      G('İLK YARI KARŞILIKLI GOL', [O('IKG.1', 'İY KG VAR', 'Var', null, function (h, a) { return h > 0 && a > 0; }), O('IKG.0', 'İY KG YOK', 'Yok')]),
      G('İLK YARI SKORU', scores(5).map(function (p) { return halfScore('IS', 'İY', p); })),
      G('İKİNCİ YARI ALT / ÜST', ou('2', '2Y ', L(0, 5), null, sum)),
      G('EN ÇOK GOL OLACAK YARI', [
        O('CY.1', 'En çok gol 1. yarıda', '1. yarı'), O('CY.X', 'Yarılarda eşit gol', 'Eşit'), O('CY.2', 'En çok gol 2. yarıda', '2. yarı')]),
      G('%E YARI KAZANIR', [O('YK.E1', 'Ev sahibi yarı kazanır', 'Evet'), O('YK.E0', 'Ev sahibi yarı kazanamaz', 'Hayır')]),
      G('%D YARI KAZANIR', [O('YK.D1', 'Deplasman yarı kazanır', 'Evet'), O('YK.D0', 'Deplasman yarı kazanamaz', 'Hayır')]),
      G('%E HER İKİ YARIYI KAZANIR', [O('HY.E1', 'Ev sahibi iki yarıyı da kazanır', 'Evet', null, function (h, a) { return h > a && h >= 2; }), O('HY.E0', 'Ev sahibi iki yarıyı da kazanamaz', 'Hayır')]),
      G('%D HER İKİ YARIYI KAZANIR', [O('HY.D1', 'Deplasman iki yarıyı da kazanır', 'Evet', null, function (h, a) { return a > h && a >= 2; }), O('HY.D0', 'Deplasman iki yarıyı da kazanamaz', 'Hayır')]),
      G('İLK YARI BERABERLİKTE İADE', [O('IDNB.1', 'İY 1 (beraberlikte iade)', '%E', null, home), O('IDNB.2', 'İY 2 (beraberlikte iade)', '%D', null, away)]),
      G('İLK YARI TEK / ÇİFT', oddEven('I', 'İY gol ', null)),
      G('İLK YARI GOL SAYISI', exact('ITG', 'İY toplam gol ', 4, null, sum)),
      G('İLK YARIDA İLK GOLÜ ATAN', [O('IIG.1', 'İY ilk gol ev sahibinin', '%E', null, home), O('IIG.0', 'İY gol olmaz', 'Gol yok'),
        O('IIG.2', 'İY ilk gol deplasmanın', '%D', null, away)]),
      G('%E İLK YARI ALT / ÜST', ou('IE', 'Ev İY ', L(0, 4), null, home)),
      G('%D İLK YARI ALT / ÜST', ou('ID', 'Dep İY ', L(0, 4), null, away)),
      G('İKİNCİ YARI ÇİFTE ŞANS', DC.map(function (x) { return O('2YC.' + x[0], '2Y ÇŞ ' + x[1], x[1]); })),
      G('İKİNCİ YARI BERABERLİKTE İADE', [O('2DNB.1', '2Y 1 (beraberlikte iade)', '%E', null, home), O('2DNB.2', '2Y 2 (beraberlikte iade)', '%D', null, away)]),
      G('İKİNCİ YARI KARŞILIKLI GOL', [O('2KG.1', '2Y KG VAR', 'Var', null, function (h, a) { return h > 0 && a > 0; }), O('2KG.0', '2Y KG YOK', 'Yok')]),
      G('İKİNCİ YARI TEK / ÇİFT', oddEven('2', '2Y gol ', null)),
      G('İKİNCİ YARI GOL SAYISI', exact('2TG', '2Y toplam gol ', 4, null, sum)),
      G('İKİNCİ YARI SKORU', scores(5).map(function (p) { return halfScore('2S', '2Y', p); })),
      G('%E İKİNCİ YARI ALT / ÜST', ou('2E', 'Ev 2Y ', L(0, 4), null, home)),
      G('%D İKİNCİ YARI ALT / ÜST', ou('2D', 'Dep 2Y ', L(0, 4), null, away)),
      G('%E EN ÇOK GOLÜ HANGİ YARIDA ATAR', halfMost('ECY', 'Ev sahibi')),
      G('%D EN ÇOK GOLÜ HANGİ YARIDA ATAR', halfMost('DCY', 'Deplasman')),
      G('İKİ YARIDA DA GOL OLUR', yesNo('IYG.', 'İki yarıda da gol olur', 'İki yarıda da gol olmaz', function (h, a) { return h + a >= 2; })),
      G('%E İKİ YARIDA DA GOL ATAR', yesNo('TYG.E', 'Ev sahibi iki yarıda da gol atar', 'Ev sahibi iki yarıda da gol atamaz', function (h) { return h >= 2; })),
      G('%D İKİ YARIDA DA GOL ATAR', yesNo('TYG.D', 'Deplasman iki yarıda da gol atar', 'Deplasman iki yarıda da gol atamaz', function (h, a) { return a >= 2; })),
      G('İKİ YARIDA DA KARŞILIKLI GOL', yesNo('KGY.', 'İki yarıda da KG var', 'İki yarıda da KG yok', function (h, a) { return h >= 2 && a >= 2; })),
    ] },
    { title: 'Goller', groups: [
      G('%E ALT / ÜST', ou('E', 'Ev ', L(0, 6), home)),
      G('%D ALT / ÜST', ou('D', 'Dep ', L(0, 6), away)),
      G('%E GOL YEMEDEN KAZANIR', [
        O('GY.E1', 'Ev sahibi gol yemeden kazanır', 'Evet', function (h, a) { return h > a && a === 0; }),
        O('GY.E0', 'Ev sahibi gol yemeden kazanamaz', 'Hayır', function (h, a) { return !(h > a && a === 0); })]),
      G('%D GOL YEMEDEN KAZANIR', [
        O('GY.D1', 'Deplasman gol yemeden kazanır', 'Evet', function (h, a) { return a > h && h === 0; }),
        O('GY.D0', 'Deplasman gol yemeden kazanamaz', 'Hayır', function (h, a) { return !(a > h && h === 0); })]),
      G('%E KALESİNİ GOLE KAPATIR', [
        O('KS.E1', 'Ev sahibi gol yemez', 'Evet', function (h, a) { return a === 0; }), O('KS.E0', 'Ev sahibi gol yer', 'Hayır', function (h, a) { return a > 0; })]),
      G('%D KALESİNİ GOLE KAPATIR', [
        O('KS.D1', 'Deplasman gol yemez', 'Evet', function (h) { return h === 0; }), O('KS.D0', 'Deplasman gol yer', 'Hayır', function (h) { return h > 0; })]),
      G('TOPLAM GOL ARALIĞI', [
        O('TA01', 'Gol 0-1', '0-1', function (h, a) { return h + a <= 1; }), O('TA23', 'Gol 2-3', '2-3', function (h, a) { return h + a >= 2 && h + a <= 3; }),
        O('TA45', 'Gol 4-5', '4-5', function (h, a) { return h + a >= 4 && h + a <= 5; }), O('TA6', 'Gol 6+', '6+', function (h, a) { return h + a >= 6; }),
        O('TA4', 'Gol 4+', '4+', function (h, a) { return h + a >= 4; })]),
      G('TOPLAM GOL SAYISI', exact('TG', 'Toplam gol ', 6, sum)),
      G('TOPLAM GOL TEK / ÇİFT', [
        O('TEK', 'Gol tek', 'Tek', function (h, a) { return (h + a) % 2 === 1; }), O('CIFT', 'Gol çift', 'Çift', function (h, a) { return (h + a) % 2 === 0; })]),
      G('%E GOL SAYISI', exact('ETG', 'Ev gol ', 3, home)),
      G('%D GOL SAYISI', exact('DTG', 'Dep gol ', 3, away)),
      G('%E GOL TEK / ÇİFT', oddEven('E', 'Ev gol ', home)),
      G('%D GOL TEK / ÇİFT', oddEven('D', 'Dep gol ', away)),
      G('İLK GOLÜ ATAN TAKIM', [
        O('IG.1', 'İlk gol ev sahibinin', '%E', null, home), O('IG.0', 'Gol olmaz', 'Gol yok', function (h, a) { return h + a === 0; }), O('IG.2', 'İlk gol deplasmanın', '%D', null, away)]),
      G('SON GOLÜ ATAN TAKIM', [
        O('SG.1', 'Son gol ev sahibinin', '%E', null, home), O('SG.0', 'Son gol: gol olmaz', 'Gol yok', function (h, a) { return h + a === 0; }), O('SG.2', 'Son gol deplasmanın', '%D', null, away)]),
      G('HANGİ TAKIM KAÇ FARKLA KAZANIR', [
        O('FK.E3', 'Ev 3+ farkla', 'Ev 3+', function (h, a) { return h - a >= 3; }), O('FK.E2', 'Ev 2 farkla', 'Ev 2', function (h, a) { return h - a === 2; }),
        O('FK.E1', 'Ev 1 farkla', 'Ev 1', function (h, a) { return h - a === 1; }), O('FK.0', 'Beraberlik', 'Berabere', function (h, a) { return h === a; }),
        O('FK.D1', 'Dep 1 farkla', 'Dep 1', function (h, a) { return a - h === 1; }), O('FK.D2', 'Dep 2 farkla', 'Dep 2', function (h, a) { return a - h === 2; }),
        O('FK.D3', 'Dep 3+ farkla', 'Dep 3+', function (h, a) { return a - h >= 3; })]),
      G('FARK (3 / 4+)', [
        O('FM.E4', 'Ev 4+ farkla', 'Ev 4+', function (h, a) { return h - a >= 4; }), O('FM.E3', 'Ev tam 3 farkla', 'Ev 3', function (h, a) { return h - a === 3; }),
        O('FM.D3', 'Dep tam 3 farkla', 'Dep 3', function (h, a) { return a - h === 3; }), O('FM.D4', 'Dep 4+ farkla', 'Dep 4+', function (h, a) { return a - h >= 4; })]),
      G('GERİDEN GELİP KAZANAN', [
        O('GB.E', 'Ev sahibi geriden gelip kazanır', '%E', null, function (h, a) { return h > a && a > 0; }),
        O('GB.D', 'Deplasman geriden gelip kazanır', '%D', null, function (h, a) { return a > h && h > 0; })]),
      G('KENDİ KALESİNE GOL', [O('OG.1', 'Kendi kalesine gol olur', 'Var', null, function (h, a) { return h + a > 0; }), O('OG.0', 'Kendi kalesine gol olmaz', 'Yok')]),
      G('PENALTI', [O('PN.1', 'Penaltı olur', 'Var'), O('PN.0', 'Penaltı olmaz', 'Yok')]),
      G('%E PENALTIDAN GOL ATAR', [O('PNG.E', 'Ev sahibi penaltıdan gol atar', 'Evet', null, home)]),
      G('%D PENALTIDAN GOL ATAR', [O('PNG.D', 'Deplasman penaltıdan gol atar', 'Evet', null, away)]),
      G('%E PENALTI KAÇIRIR', [O('PNK.E', 'Ev sahibi penaltı kaçırır', 'Evet')]),
      G('%D PENALTI KAÇIRIR', [O('PNK.D', 'Deplasman penaltı kaçırır', 'Evet')]),
    ] },
    { title: 'Dakika', groups: [minute(10), minute(15), minute(30), minute(60), minute(75)] },
    { title: 'Handikap', groups: [].concat(
      hcs('HC', 'Handikap', 'HANDİKAPLI MAÇ SONUCU', [[0, 1], [0, 2], [0, 3], [0, 4], [1, 0], [2, 0], [3, 0], [4, 0]], true),
      hcs('IHC', 'İY handikap', 'İLK YARI HANDİKAPLI SONUÇ', [[0, 1], [0, 2], [0, 3], [1, 0], [2, 0], [3, 0]]),
      hcs('2HC', '2Y handikap', 'İKİNCİ YARI HANDİKAPLI SONUÇ', [[0, 1], [0, 2], [1, 0], [2, 0]])) },
    { title: 'Skor', groups: [
      G('%E KAZANIR', scores(9).filter(function (p) { return p[0] > p[1]; }).map(score)),
      G('BERABERLİK', scores(9).filter(function (p) { return p[0] === p[1]; }).map(score)),
      G('%D KAZANIR', scores(9).filter(function (p) { return p[0] < p[1]; }).map(score)),
    ] },
    { title: 'Korner', groups: [].concat([
      G('TOPLAM KORNER ALT / ÜST', ou('C', 'Korner ', L(3, 19), null)),
      G('EN ÇOK KORNER KULLANAN TAKIM', teams3('CR', 'Daha çok korner ev sahibinin', 'Kornerler eşit', 'Daha çok korner deplasmanın')),
      G('KORNER ÇİFTE ŞANS', DC.map(function (x) { return O('CRC.' + x[0], 'Korner ÇŞ ' + x[1], x[1]); })),
      G('%E KORNER ALT / ÜST', ou('EC', 'Ev korner ', L(0, 12), null)),
      G('%D KORNER ALT / ÜST', ou('DC', 'Dep korner ', L(0, 12), null)),
      G('KORNER ARALIĞI', [O('CA05', 'Korner 0-5', '0-5'), O('CA68', 'Korner 6-8', '6-8'), O('CA911', 'Korner 9-11', '9-11'),
        O('CA1214', 'Korner 12-14', '12-14'), O('CA15', 'Korner 15+', '15+')]),
      G('TOPLAM KORNER SAYISI', exact('CE', 'Korner sayısı ', 20)),
      G('KORNER TEK / ÇİFT', oddEven('C', 'Korner ', null)),
    ], hcs('CHC', 'Korner handikap', 'KORNER HANDİKAPLI SONUÇ', [[0, 1], [0, 2], [0, 3], [1, 0], [2, 0], [3, 0]])) },
    { title: 'Kart', groups: [].concat([
      G('TOPLAM KART ALT / ÜST', ou('K', 'Kart ', L(0, 9), null)),
      G('%E KART ALT / ÜST', ou('EK', 'Ev kart ', L(0, 6), null)),
      G('%D KART ALT / ÜST', ou('DK', 'Dep kart ', L(0, 6), null)),
      G('%E SARI KART ALT / ÜST', ou('ESK', 'Ev sarı kart ', L(0, 5), null)),
      G('%D SARI KART ALT / ÜST', ou('DSK', 'Dep sarı kart ', L(0, 5), null)),
      G('EN ÇOK SARI KART GÖREN TAKIM', teams3('SKR', 'Daha çok sarı kart ev sahibine', 'Sarı kartlar eşit', 'Daha çok sarı kart deplasmana')),
      G('İKİ TAKIM DA KART GÖRÜR', yesNo('KKG.', 'İki takım da kart görür', 'İki takım da kart görmez')),
      G('İKİ TAKIM DA 2+ KART GÖRÜR', yesNo('KK2.', 'İki takım da 2+ kart görür', 'İki takım da 2+ kart görmez')),
      G('İLK KARTI GÖREN TAKIM', [O('IK.1', 'İlk kart ev sahibine', '%E'), O('IK.0', 'Kart çıkmaz', 'Kart yok'), O('IK.2', 'İlk kart deplasmana', '%D')]),
      G('KIRMIZI KART', [O('KK.1', 'Kırmızı kart çıkar', 'Var'), O('KK.0', 'Kırmızı kart çıkmaz', 'Yok')]),
    ], hcs('KHC', 'Kart handikap', 'KART HANDİKAPLI SONUÇ', [[0, 1], [0, 2], [1, 0], [2, 0]])) },
    { title: 'İstatistik', groups: [].concat(
      stat('ST', 'Şut', 'şut', 'ŞUT', L(10, 40), L(2, 25)),
      stat('SO', 'İsabetli şut', 'isabetli şut', 'İSABETLİ ŞUT', L(1, 15), L(0, 10)),
      stat('FL', 'Faul', 'faul', 'FAUL', L(10, 35), L(4, 20)),
      stat('OF', 'Ofsayt', 'ofsayt', 'OFSAYT', L(0, 9), L(0, 6)),
      stat('SV', 'Kurtarış', 'kurtarış', 'KURTARIŞ', L(0, 12), L(0, 8))) },
  ];
  // forum_v54.sql'in seçenekleri (sunucu v58'siz de kabul eder)
  var BASIC = ['1', 'X', '2', '1X', '12', 'X2', 'U1.5', 'O1.5', 'U2.5', 'O2.5', 'U3.5', 'O3.5', 'BY', 'BN'];
  /** forum_v58.sql'in bildiği seçenekler (sunucu v59'suz yalnızca bunlar; forum_pick_single v58 ile aynı) */
  var V58 = ['1', 'X', '2', '1X', '12', 'X2', 'BY', 'BN', 'TEK', 'CIFT', 'TA01', 'TA23', 'TA45', 'TA6',
    'CY.1', 'CY.X', 'CY.2', 'IG.1', 'IG.0', 'IG.2', 'KK.1', 'KK.0', 'PN.1', 'PN.0',
    'YK.E1', 'YK.E0', 'YK.D1', 'YK.D0', 'HY.E1', 'HY.E0', 'HY.D1', 'HY.D0',
    'FK.E3', 'FK.E2', 'FK.E1', 'FK.0', 'FK.D1', 'FK.D2', 'FK.D3', 'IKG.1', 'IKG.0',
    'GY.E1', 'GY.E0', 'GY.D1', 'GY.D0', 'KS.E1', 'KS.E0', 'KS.D1', 'KS.D0', 'CR.1', 'CR.X', 'CR.2'];
  var V58RE = /^([OU][0-6]\.5|I[OU][0-2]\.5|2[OU][0-2]\.5|[ED][OU][0-3]\.5|IS(0-0|1-0|0-1|1-1|2-0|0-2|2-1|1-2|2-2)|(IY|2Y)\.[1X2]|IYC\.(1X|12|X2)|IM\.[1X2][1X2]|HC(01|02|03|10|20|30)\.[1X2]|S[0-4]-[0-4]|C[OU]([7-9]|1[01])\.5|K[OU][2-5]\.5)$/;
  function known58(c) { return V58.indexOf(c) >= 0 || V58RE.test(c) || /^[GK][0-9]{1,10}:[^:&]{2,32}$/.test(c); }
  /** bir tahminde en çok bu kadar parça (ForumPick.kt MAX_PARTS, forum_v59.sql) */
  var MAX_PARTS = 8;
  // seçeneğin grubu (her gruptan bir) ve katalogdaki sırası (birleşik kod bu sırayla)
  var BY = {}, GROUP = {}, RANK = {}, gi = 0, ri = 0;
  CATEGORIES.forEach(function (c) { c.groups.forEach(function (g) { g.options.forEach(function (o) { BY[o.code] = o; GROUP[o.code] = gi; RANK[o.code] = ri++; }); gi++; }); });

  // oyuncu tahminleri (forum_v55.sql G / K, forum_v59.sql P…): tür -> [seçicideki ad, başlıktaki eki, eşikli mi]
  var PLAYER_TYPES = [
    ['G', 'Gol atar', 'gol atar'], ['PF', 'İlk golü atar', 'ilk golü atar'], ['PL', 'Son golü atar', 'son golü atar'],
    ['PA', 'Asist yapar', 'asist yapar'], ['PB', 'Gol veya asist', 'gol veya asist yapar'], ['K', 'Kart görür', 'kart görür'],
    ['PS', 'Şut', 'şut çeker', 1], ['PT', 'İsabetli şut', 'isabetli şut çeker', 1], ['PU', 'Faul', 'faul yapar', 1], ['PV', 'Kurtarış', 'kurtarış yapar', 1],
  ];
  var PT = {}; PLAYER_TYPES.forEach(function (t) { PT[t[0]] = t; });
  /** oyuncu tahmini kodu: "G<kimlik>:<ad>", "K<kimlik>:<ad>", "PF.<kimlik>:<ad>", "PS3.<kimlik>:<ad>" (eşik 3+) */
  function playerCode(type, n, id, name) {
    return (type === 'G' || type === 'K' ? type : type + (PT[type] && PT[type][3] ? n : '') + '.') + id + ':' + name;
  }
  /** oyuncu tahmini: {type, n (eşik), id, name, code, label, goal (eski alan)} */
  function player(code) {
    var x = /^([GK])([0-9]{1,10}):([^:&]{2,32})$/.exec(code || '');
    if (x) return { type: x[1], n: 0, id: x[2], name: x[3], code: code, goal: x[1] === 'G', label: x[3] + ' ' + PT[x[1]][2] };
    x = /^(P[FLABSTUV])([1-9]?)\.([0-9]{1,10}):([^:&]{2,32})$/.exec(code || '');
    if (!x) return null;
    var t = PT[x[1]];
    if (!!t[3] !== !!x[2]) return null;
    return { type: x[1], n: x[2] ? +x[2] : 0, id: x[3], name: x[4], code: code, goal: false, label: x[4] + ' ' + (x[2] ? x[2] + '+ ' : '') + t[2] };
  }
  /** maçın açık seçenek listesindeki ("pk") oyuncu belirteci: "G123", "K123", "PF.123", "PS2.123" -> {type, n, id} */
  function playerToken(t) {
    var x = /^([GK])([0-9]{1,10})$/.exec(t);
    if (x) return { type: x[1], n: 0, id: x[2] };
    x = /^(P[FLABSTUV])([1-9]?)\.([0-9]{1,10})$/.exec(t);
    if (!x || !PT[x[1]] || !!PT[x[1]][3] !== !!x[2]) return null;
    return { type: x[1], n: x[2] ? +x[2] : 0, id: x[3] };
  }
  /** tahminin bir parçası: katalogdaki seçenek ya da oyuncu tahmini (ForumPick.kt Part) */
  function part(x) {
    var o = BY[x]; if (o) return { code: o.code, label: o.label, test: o.test, need: o.test || o.need, group: 'g' + GROUP[x] };
    var pl = player(x); return pl ? { code: pl.code, label: pl.label, test: null, group: 'p' + pl.type + pl.id } : null;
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
    CATEGORIES: CATEGORIES, BASIC: BASIC, MAX_PARTS: MAX_PARTS, PLAYER_TYPES: PLAYER_TYPES, option: function (c) { return BY[c] || null; },
    parts: parts, player: player, playerCode: playerCode, playerToken: playerToken, label: label, known58: known58,
    valid: function (c) { return !!parts(c); }, basic: basic, possible: possible, toggle: toggle, judge: judge, named: named,
  };
})();
