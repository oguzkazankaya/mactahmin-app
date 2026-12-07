// Santra Live mobil site: oyuncu sayfası (ui/PlayerPage.kt + PlayerPhoto.kt + BallIcon.kt). Adres:
// #/oyuncu/<API oyuncu kimliği>[/<sezon>[/<takım kimliği>]]. Takım kimliği verilmezse oyuncu dizininden
// (players/<sezon>/index.csv) bulunur. Veri takım sayfasıyla ortak katmandan (window.MT, team.js).
(function () {
  'use strict';
  var M = window.M;
  var WIN = '#2E9D5B', DRAW = '#9E9E9E', LOSS = '#D65151', VALUE = '#E0A100', BAND_INK = '#0B4D2C';
  var BALL_GOAL = '#1B1B1B', BALL_ASSIST = '#17A34A';

  function fmt1(x) { return x.toFixed(1).replace('.', ','); }
  var MON = ['Oca', 'Şub', 'Mar', 'Nis', 'May', 'Haz', 'Tem', 'Ağu', 'Eyl', 'Eki', 'Kas', 'Ara'];
  var MONL = ['Ocak', 'Şubat', 'Mart', 'Nisan', 'Mayıs', 'Haziran', 'Temmuz', 'Ağustos', 'Eylül', 'Ekim', 'Kasım', 'Aralık'];
  var DAYS = ['Pazar', 'Pazartesi', 'Salı', 'Çarşamba', 'Perşembe', 'Cuma', 'Cumartesi'];
  /** "d MMM yyyy" (23 Kas 1996) */
  function dShort(ymd) { return +ymd.slice(8, 10) + ' ' + MON[+ymd.slice(5, 7) - 1] + ' ' + ymd.slice(0, 4); }
  /** "d MMMM EEEE" (6 Aralık Pazar) */
  function dLong(ymd) { var d = new Date(Date.UTC(+ymd.slice(0, 4), +ymd.slice(5, 7) - 1, +ymd.slice(8, 10))); return +ymd.slice(8, 10) + ' ' + MONL[+ymd.slice(5, 7) - 1] + ' ' + DAYS[d.getUTCDay()]; }
  function epochDay(ymd) { return Date.UTC(+ymd.slice(0, 4), +ymd.slice(5, 7) - 1, +ymd.slice(8, 10)) / 864e5; }

  // ---------------------------------------------------------------- futbol topu (BallIcon.kt SoccerBall)
  var ballCache = {};
  /** Çizilmiş top: beyaz zemin, ortada beşgen yama, kenarda yarım yamalar ve dikişler (patch renginde) */
  function ballSvg(size, patch) {
    var k = size + patch; if (ballCache[k]) return ballCache[k];
    var r = 12, c = 12, up = -Math.PI / 2, step = 2 * Math.PI / 5, inner = r * 0.34, id = 'bc' + Math.random().toString(36).slice(2, 8);
    function f(n) { return n.toFixed(2); }
    function pent(cx, cy, rad, rot) {
      var d = '';
      for (var i = 0; i < 5; i++) { var a = rot + i * step; d += (i ? 'L' : 'M') + f(cx + rad * Math.cos(a)) + ' ' + f(cy + rad * Math.sin(a)); }
      return '<path d="' + d + 'Z" fill="' + patch + '"/>';
    }
    function line(x1, y1, x2, y2, w) { return '<line x1="' + f(x1) + '" y1="' + f(y1) + '" x2="' + f(x2) + '" y2="' + f(y2) + '" stroke="' + patch + '" stroke-width="' + f(w) + '"/>'; }
    var g = pent(c, c, inner, up);
    for (var i = 0; i < 5; i++) {
      var a = up + i * step;
      var vx = c + inner * Math.cos(a), vy = c + inner * Math.sin(a), ex = c + r * 0.72 * Math.cos(a), ey = c + r * 0.72 * Math.sin(a);
      g += line(vx, vy, ex, ey, r * 0.10);
      g += pent(c + r * 1.02 * Math.cos(a + step / 2), c + r * 1.02 * Math.sin(a + step / 2), r * 0.30, a + step / 2 + Math.PI);
      g += line(ex, ey, c + r * 0.86 * Math.cos(a + step * 0.28), c + r * 0.86 * Math.sin(a + step * 0.28), r * 0.09);
      g += line(ex, ey, c + r * 0.86 * Math.cos(a - step * 0.28), c + r * 0.86 * Math.sin(a - step * 0.28), r * 0.09);
    }
    return (ballCache[k] = '<svg class="pball" width="' + size + '" height="' + size + '" viewBox="0 0 24 24" aria-hidden="true"><defs><clipPath id="' + id + '"><circle cx="12" cy="12" r="' + f(r * 0.97) + '"/></clipPath></defs>' +
      '<circle cx="12" cy="12" r="12" fill="#fff"/><g clip-path="url(#' + id + ')">' + g + '</g><circle cx="12" cy="12" r="' + f(r * 0.95) + '" fill="none" stroke="' + patch + '" stroke-width="' + f(r * 0.10) + '"/></svg>');
  }
  /** GoalAssistMarks: her gol siyah-beyaz, her asist yeşil-beyaz top; üçten fazlası tek top + sayı */
  function marks(goals, assists, size) {
    if (goals <= 0 && assists <= 0) return '';
    function grp(n, col) {
      if (n <= 0) return '';
      if (n > 3) return ballSvg(size, col) + '<b class="pbn" style="font-size:' + (size * 0.78).toFixed(1) + 'px;line-height:' + size + 'px">' + n + '</b>';
      var s = ''; for (var i = 0; i < n; i++) s += ballSvg(size, col); return s;
    }
    return '<span class="pmarks">' + grp(goals, BALL_GOAL) + (goals > 0 && assists > 0 ? '<i class="pgap"></i>' : '') + grp(assists, BALL_ASSIST) + '</span>';
  }

  // ---------------------------------------------------------------- parçalar
  /** ThemedSection: kart, renkli çizgi + büyük harf başlık, sağda kısa not */
  function section(title, trailing, body, pad, cls) {
    return '<div class="sc psec' + (cls ? ' ' + cls : '') + '"' + (pad ? ' style="padding:' + pad + 'px 0"' : '') + '><div class="psh"><i></i><span class="pst">' + M.esc(M.upper(title)) + '</span>' +
      (trailing ? '<span class="ptr">' + M.esc(trailing) + '</span>' : '') + '</div>' + body + '</div>';
  }
  function tile(label, value, w, accent) {
    return '<div class="ptile" style="flex:' + w + ' 1 0"><b' + (accent ? ' class="acc"' : '') + '>' + M.esc(value) + '</b><span>' + M.esc(label) + '</span></div>';
  }
  function statHeader(cols) { return '<div class="pshd"><span class="f1"></span>' + cols.map(function (c) { return '<span class="pcol">' + M.esc(c) + '</span>'; }).join('') + '</div>'; }
  function statLine(label, vals) { return '<div class="psl"><span class="f1 ell">' + M.esc(label) + '</span>' + vals.map(function (v) { return '<b class="pcol">' + M.esc(v) + '</b>'; }).join('') + '</div>'; }
  function teamOf(id) { return id != null ? MT.L.byId[String(id)] || null : null; }
  function d(g, i) { var v = g.detail && g.detail[i]; return v == null || v < 0 ? null : v; }

  // ---------------------------------------------------------------- başlık kartı (PlayerHeader)
  function header(p, teamName, natTeam) {
    var label = MT.initials(p.name);
    var h = '<div class="sc phead"><div class="pband"><div class="pavw">' +
      MT.avatar(p.photo, label, 72, { ring: 'rgba(255,255,255,.85)', bg: 'rgba(255,255,255,.16)', fg: '#fff' }) +
      (p.no ? '<span class="pno" style="color:' + BAND_INK + '">' + M.esc(p.no) + '</span>' : '') + '</div><div class="f1 col pmeta">';
    var pos = MT.position(p.pos);
    if (pos) h += '<span class="ppos">' + M.esc(M.upper(pos)) + '</span>';
    h += '<span class="pname">' + M.esc(p.name) + '</span>';
    if (teamName) h += '<button type="button" class="pteam" data-team="' + M.esc(teamName) + '"><span class="plc">' + MT.crest(teamName, 16) + '</span>' + MT.name(teamName, '', p.left ? ' (ayrıldı)' : '') + '</button>';
    h += '</div></div>';
    var facts = [];
    if (p.age) facts.push(['Yaş', String(p.age), p.dob && /^\d{4}-\d{2}-\d{2}/.test(p.dob) ? dShort(p.dob) : null]);
    if (p.h) facts.push(['Boy', p.h + ' cm']);
    if (p.w) facts.push(['Kilo', p.w + ' kg']);
    var nat = MT.nation(p.nation); if (nat) facts.push(['Uyruk', [MT.nationFlag(p.nation), nat].filter(Boolean).join(' ')]);
    if (facts.length) {
      h += '<div class="pfacts">' + facts.map(function (f) {
        // uyruk: milli takımı verideyse dokununca milli takım sayfası (PlayerPage.kt PlayerHeader)
        var link = f[0] === 'Uyruk' && natTeam, tag = link ? 'button' : 'div';
        return '<' + tag + (link ? ' type="button" data-team="' + M.esc(natTeam) + '"' : '') + ' class="pfact' + (link ? ' pnat' : '') + '" style="flex:' + (f[0] === 'Uyruk' ? 1.4 : 1) + ' 1 0"><span class="l">' + f[0] + '</span><b class="ell">' + M.esc(f[1]) + '</b>' + (f[2] ? '<span class="s">' + M.esc(f[2]) + '</span>' : '') + '</' + tag + '>';
      }).join('') + '</div>';
    }
    return h + '</div>';
  }

  // ---------------------------------------------------------------- sıradaki maçta yok / cezalı / şüpheli (PlayerStatus)
  function statusCard(x, ab) {
    var hn = MT.L.byApi[x.h], an = MT.L.byApi[x.a];
    var sub = ab.reasonTr + ' · ' + dLong(x.date) + (hn && an ? ' · ' + MT.display(hn) + ' - ' + MT.display(an) : '');
    return '<div class="sc pstat"><span class="pemo">' + (ab.suspended ? '🟥' : ab.doubtful ? '⚠️' : '🩹') + '</span><div class="f1 col">' +
      '<b>' + (ab.doubtful ? 'Sıradaki maçta oynaması şüpheli' : ab.suspended ? 'Sıradaki maçta cezalı' : 'Sıradaki maçta yok') + '</b>' +
      '<span>' + M.esc(sub) + '</span></div>' + MT.absenceChip(ab) + '</div>';
  }

  // ---------------------------------------------------------------- sezon (SeasonCard)
  function seasonCard(season, p) {
    var b = '<div class="prow ppad">' + tile('Maç', p.apps, 1) + tile('Dakika', p.minutes, 1.2);
    if (p.keeper) {
      var clean = p.games.filter(function (g) { return g.starter && g.ga === 0 && (g.minutes || 0) >= 60; }).length;
      b += tile('Kurtarış', p.games.reduce(function (s, g) { return s + g.saves; }, 0), 1.2) + tile('Gol yemedi', clean, 1.3);
    } else b += tile('Gol', p.goals, 1, p.goals > 0) + tile('Asist', p.assists, 1, p.assists > 0);
    b += '</div>';
    if (p.apps > 0) {
      b += '<div class="pmini ppad"><span><em>İlk 11</em><b>' + p.starts + '</b></span><span><em>Yedekten</em><b>' + (p.apps - p.starts) + '</b></span>' +
        (p.yellow > 0 ? '<span><i class="pcard" style="background:' + VALUE + '"></i><b>' + p.yellow + '</b></span>' : '') +
        (p.red > 0 ? '<span><i class="pcard" style="background:' + LOSS + '"></i><b>' + p.red + '</b></span>' : '') + '</div>';
    }
    return section(MT.seasonLabel(season) + ' sezonu', 'bütün turnuvalar', b);
  }

  // ---------------------------------------------------------------- maç puanı grafiği (RatingChart)
  function formOf(games, n) {
    var rated = games.filter(function (g) { return g.rating != null; }).slice(-(n || 5));
    if (rated.length < 2) return null;
    var s = 0, w = 0;
    rated.forEach(function (g) { var wt = Math.max(0.5, Math.min(90, Math.max(1, g.minutes == null ? 45 : g.minutes)) / 90); s += g.rating * wt; w += wt; });
    return w > 0 ? s / w : null;
  }
  function chartCard(all) {
    var rated = all.filter(function (g) { return g.rating != null; });
    var season = rated.reduce(function (s, g) { return s + g.rating; }, 0) / rated.length;
    var form = formOf(all), diff = form == null ? null : form - season;
    var b = '<div class="ppad"><div class="pform"><b>' + (form == null ? '' : fmt1(form)) + '</b><div class="col"><span class="a">son 5 maç</span><span class="s">sezon ort. ' + fmt1(season) +
      (diff == null ? '' : diff >= 0.15 ? ' · yükselişte' : diff <= -0.15 ? ' · düşüşte' : ' · istikrarlı') + '</span></div></div>' +
      '<div class="pchart"></div><button type="button" class="psel"></button><div class="pfoot">0-10 arası maç puanı · kesik çizgi: sezon ortalaması</div></div>';
    return section('Maç puanı', null, b, 0, 'prate');
  }
  /** Grafiği kabın genişliğine göre çizer; sel: seçili nokta */
  function drawChart(box, games, season, sel) {
    var W = box.clientWidth || 300, H = 140, left = 28, right = 8, top = 8, bottom = 8, w = W - left - right, h = H - top - bottom;
    var mn = Math.min.apply(null, games.map(function (g) { return g.rating; })), mx = Math.max.apply(null, games.map(function (g) { return g.rating; }));
    var lo = Math.floor(Math.min(5.5, mn - 0.2)), hi = Math.ceil(Math.max(8.5, mx + 0.2));
    function y(v) { return top + h * (1 - (v - lo) / (hi - lo)); }
    function x(i) { return left + (games.length === 1 ? w / 2 : w * i / (games.length - 1)); }
    var s = '<svg width="' + W + '" height="' + H + '" viewBox="0 0 ' + W + ' ' + H + '">';
    for (var v = Math.ceil(lo); v <= hi; v++) {
      var yy = y(v).toFixed(1);
      s += '<line x1="' + left + '" y1="' + yy + '" x2="' + (W - right) + '" y2="' + yy + '" class="gr"/><text x="' + (left - 6) + '" y="' + yy + '" class="lb">' + v + '</text>';
    }
    var ya = y(season).toFixed(1);
    s += '<line x1="' + left + '" y1="' + ya + '" x2="' + (W - right) + '" y2="' + ya + '" class="av"/>';
    if (sel >= 0 && sel < games.length) s += '<line x1="' + x(sel).toFixed(1) + '" y1="' + top + '" x2="' + x(sel).toFixed(1) + '" y2="' + (top + h) + '" class="vl"/>';
    s += '<polyline class="ln" points="' + games.map(function (g, i) { return x(i).toFixed(1) + ',' + y(g.rating).toFixed(1); }).join(' ') + '"/>';
    games.forEach(function (g, i) {
      var r = i === sel ? 6 : 4, cx = x(i).toFixed(1), cy = y(g.rating).toFixed(1);
      s += '<circle cx="' + cx + '" cy="' + cy + '" r="' + (r + 2) + '" class="rg"/><circle cx="' + cx + '" cy="' + cy + '" r="' + r + '" class="dt"/>';
    });
    // seçili maçın puanı noktanın üstünde (yer yoksa altında) etiket olarak (PlayerPage.kt RatingChart)
    if (sel >= 0 && sel < games.length) {
      var tx = fmt1(games[sel].rating), pw = 12 + tx.length * 7.6, ph = 20, scx = x(sel), scy = y(games[sel].rating);
      var bx = Math.max(0, Math.min(W - pw, scx - pw / 2)), by = scy - 12 - ph; if (by < 0) by = scy + 12;
      s += '<rect x="' + bx.toFixed(1) + '" y="' + by.toFixed(1) + '" width="' + pw.toFixed(1) + '" height="' + ph + '" rx="' + ph / 2 + '" class="tp"/>' +
        '<text x="' + (bx + pw / 2).toFixed(1) + '" y="' + (by + ph / 2).toFixed(1) + '" class="tt">' + tx + '</text>';
    }
    box.innerHTML = s + '</svg>';
  }
  function selRow(g) {
    var opp = teamOf(g.opp);
    return (opp ? MT.crest(opp, 20) : '<i style="width:20px;flex:none"></i>') + '<span class="f1 col"><span class="pm ell">' + M.esc((g.home ? '' : '@ ') + (opp ? MT.display(opp) + '  ' : '') + g.gf + '-' + g.ga) + '</span>' +
      '<span class="s">' + MT.ddmm(g.date) + ' · ' + M.esc(MT.compShort(g.comp)) + (g.minutes != null ? ' · ' + g.minutes + ' dk' : '') + '</span></span>';
  }

  // ---------------------------------------------------------------- ayrıntılı istatistikler (DetailStatsCard)
  function detailCard(p, open) {
    var gs = p.games.filter(function (g) { return g.detail; });
    if (!gs.length) return '';
    var mins = gs.reduce(function (s, g) { return s + (g.minutes || 0); }, 0);
    function sum(i) { var any = false, t = 0; gs.forEach(function (g) { var v = d(g, i); if (v != null) { any = true; t += v; } }); return any ? t : null; }
    function per90(v) { return v == null || mins < 90 ? '' : fmt1(v * 90 / mins); }
    function pct(a, b) { return a == null || b == null || b === 0 ? '' : '%' + Math.floor((a * 100 + Math.floor(b / 2)) / b); }
    function frac(a, b) { return a == null || b == null || b < 3 ? null : Math.max(0, Math.min(1, a / b)); }
    var passes = sum(0), acc = sum(2), duels = sum(6), won = sum(7), drb = sum(8), drbOk = sum(9);
    var bars = [], f;
    if ((f = frac(acc, passes)) != null) bars.push(['İsabetli pas', f, acc + ' / ' + passes]);
    if (p.keeper) {
      var sv = p.games.reduce(function (s, g) { return s + g.saves; }, 0), cn = p.games.reduce(function (s, g) { return s + g.conceded; }, 0);
      if ((f = frac(sv, sv + cn)) != null) bars.push(['Kurtarış oranı', f, sv + ' / ' + (sv + cn)]);
    } else if ((f = frac(drbOk, drb)) != null) bars.push(['Başarılı çalım', f, drbOk + ' / ' + drb]);
    if ((f = frac(won, duels)) != null) bars.push(['Kazanılan ikili', f, won + ' / ' + duels]);
    var b = '<div class="ppad pdet">' + bars.map(function (x) {
      return '<div class="pbar"><div class="row"><span class="f1 ell">' + x[0] + '</span><span class="dd">' + x[2] + '</span><b>%' + Math.round(x[1] * 100) + '</b></div>' +
        '<div class="tr"><i style="width:' + (Math.max(0.02, x[1]) * 100).toFixed(1) + '%"></i></div></div>';
    }).join('');
    if (!p.keeper && mins >= 90) {
      var shots = p.games.reduce(function (s, g) { return s + g.shots; }, 0), tiles = [];
      var kp = sum(1); if (kp != null) tiles.push(['Kilit pas', per90(kp)]);
      var t3 = sum(3), t5 = sum(5); if (t3 != null || t5 != null) tiles.push(['Top kazanma', per90((t3 || 0) + (t5 || 0))]);
      if (shots > 0) tiles.push(['Şut', per90(shots)]);
      if (tiles.length) b += '<div><div class="p90">90 dakikada</div><div class="prow">' + tiles.map(function (t) { return tile(t[0], t[1], 1); }).join('') + '</div></div>';
    }
    b += '<button type="button" class="pall"><span class="f1">' + (open ? 'Daha az göster' : 'Tüm istatistikler') + '</span>' + MT.chev(!open) + '</button>';
    var rows = [['Pas', passes, pct(acc, passes)], ['Kilit pas', sum(1), ''], ['Başarılı çalım', drbOk, pct(drbOk, drb)], ['Kazanılan ikili', won, pct(won, duels)],
      ['Top kapma', sum(3), ''], ['Pas arası', sum(5), ''], ['Şut engelleme', sum(4), ''], ['Çalımla geçildi', sum(10), ''], ['Maruz kaldığı faul', sum(11), ''],
      ['Yaptığı faul', sum(12), ''], ['Ofsayt', sum(13), '']];
    var t = statHeader(['Toplam', '90 dk', 'Oran']);
    rows.forEach(function (r) { if (r[1] != null) t += statLine(r[0], [String(r[1]), per90(r[1]), r[2]]); });
    [['Kazandırdığı penaltı', 14], ['Yaptırdığı penaltı', 15], ['Penaltı golü', 16], ['Kaçırdığı penaltı', 17], ['Kurtardığı penaltı', 18]].forEach(function (x) {
      var v = sum(x[1]); if (v > 0) t += statLine(x[0], [String(v), '', '']);
    });
    var cap = gs.filter(function (g) { return d(g, 19) === 1; }).length;
    if (cap > 0) t += statLine('Kaptanlık', [cap + ' maç', '', '']);
    b += '<div class="pexp' + (open ? ' open' : '') + '"><div class="pexi">' + t + '</div></div></div>';
    return section('Öne çıkanlar', gs.length + ' maç', b);
  }

  // ---------------------------------------------------------------- turnuvalara göre
  function compsCard(p) {
    var by = {};
    p.games.forEach(function (g) { (by[g.comp] = by[g.comp] || []).push(g); });
    var codes = Object.keys(by);
    if (codes.length < 2) return '';
    function ord(c) { var x = M.comp(c); return x && x.ordinal != null ? x.ordinal : 999; }
    codes.sort(function (a, b) { return ord(a) - ord(b); });
    function s(list, k) { return list.reduce(function (t, g) { return t + (g[k] || 0); }, 0); }
    var b = '<div class="ppad">' + statHeader(p.keeper ? ['Maç', 'Dk', 'Kurt.', 'Yedi'] : ['Maç', 'Dk', 'Gol', 'Asist']) + codes.map(function (c) {
      var list = by[c], cm = M.comp(c), title = cm && cm.title ? cm.title.split(' (')[0] : c;
      return statLine(title, [String(list.length), String(s(list, 'minutes'))].concat(p.keeper ? [String(s(list, 'saves')), String(s(list, 'conceded'))] : [String(s(list, 'goals')), String(s(list, 'assists'))]));
    }).join('') + '</div>';
    return section('Turnuvalara göre', null, b);
  }

  // ---------------------------------------------------------------- maçlar (GameRow)
  function side(team, own, start) {
    var logo = team ? MT.crest(team, 18) : '<i style="width:18px;flex:none"></i>';
    var nm = '<span class="pgn' + (own ? ' own' : '') + (start ? '' : ' e') + '">' + M.esc(team ? MT.display(team) : '') + '</span>';
    return '<span class="pside">' + (start ? logo + nm : nm + logo) + '</span>';
  }
  function gameRow(g, i) {
    var mine = teamOf(g.team), opp = teamOf(g.opp);
    var home = g.home ? mine : opp, away = g.home ? opp : mine, hg = g.home ? g.gf : g.ga, ag = g.home ? g.ga : g.gf;
    var col = g.gf > g.ga ? WIN : g.gf === g.ga ? DRAW : LOSS;
    var sub = [g.starter ? 'İlk 11' : 'Sonradan girdi'].concat(g.minutes != null ? [g.minutes + ' dk'] : []).join(' · ');
    return '<button type="button" class="pgame" data-g="' + i + '"><span class="pgd"><b>' + MT.ddmm(g.date) + '</b><span>' + M.esc(MT.compShort(g.comp)) + '</span></span>' +
      '<span class="f1 col"><span class="pgm">' + side(home, g.home, false) + '<span class="pgs" style="color:' + col + ';background:' + col + '24">' + hg + '-' + ag + '</span>' + side(away, !g.home, true) + '</span>' +
      '<span class="pgsub"><span class="ell">' + sub + '</span>' + marks(g.goals, g.assists, 14) +
      (g.yellow > 0 && g.red === 0 ? '<i class="pcard sm" style="background:' + VALUE + '"></i>' : '') + (g.red > 0 ? '<i class="pcard sm" style="background:' + LOSS + '"></i>' : '') + '</span></span></button>';
  }

  // ---------------------------------------------------------------- sayfa
  M.page('oyuncu', {
    title: function () { return 'Oyuncu'; },
    render: function (ctx) {
      var el = ctx.el, st = ctx.state, id = String(ctx.p.args[0] || '');
      if (st.sel == null) st.sel = -1;
      el.innerHTML = M.spinner();
      var data = null;
      var ready = M.need('team').then(function () {
        var MT = window.MT, season = /^\d{4}$/.test(ctx.p.args[1] || '') ? ctx.p.args[1] : MT.cur, teamId = ctx.p.args[2] || null;
        return Promise.all([MT.lib(), M.bulletin.logos().catch(function () {}),
          M.text('data/players/' + season + '/index.csv', { maxAge: 12 * 3600e3 }).then(function (t) { return M.csv(t); }).catch(function () { return []; })]).then(function (r) {
          var hit = r[2].filter(function (x) { return String(x.Player) === id; })[0];
          var name = hit ? hit.Name : null;
          if (!teamId && hit) teamId = hit.Team || null;
          if (name) ctx.setTitle(name);
          var load = teamId ? MT.squad(season, teamId).then(function (sq) { return { sq: sq }; }, function () { return { failed: true }; }) : Promise.resolve({ failed: true });
          return load.then(function (res) {
            if (!ctx.alive()) return;
            var p = res.sq && res.sq.players.filter(function (x) { return x.id === id; })[0];
            var fb = (p && p.name) || name || 'Bu oyuncu';
            if (!p) {
              el.innerHTML = '<div class="ppg">' + MT.info(res.failed ? (teamId ? fb + ' için oyuncu bilgisi bulunamadı: bu takımın oyuncu verisi henüz yok ya da internet bağlantısı kesik.' : fb + ' için oyuncu bilgisi yok.') : fb + ' için bu sezon kayıtlı maç yok.') + '</div>';
              return;
            }
            ctx.setTitle(p.name);
            data = { p: p, season: season, team: teamOf(teamId), status: null, nat: null };
            draw();
            // uyruğun milli takımı (verideki milli maçlarda oynamışsa: milli reytingi olan takımlar)
            var nt = MT.nation(p.nation);
            if (nt) M.json('data/bulletin/ratings.json', { maxAge: 300e3 }).then(function (all) {
              var hitN = [nt, nt + ' Milli Takımı'].filter(function (k) { return all && all[k] && all[k].n != null; })[0];
              if (hitN && ctx.alive()) { data.nat = hitN; draw(); }
            }, function () {});
            // sıradaki maçta eksik mi (maç bilgisi dosyası)
            MT.matchInfo(season).then(function (all) {
              if (!ctx.alive()) return;
              var today = MT.today(), hitX = null, hitA = null;
              all.filter(function (x) { return x.date >= today; }).sort(function (a, b) { return a.date < b.date ? -1 : a.date > b.date ? 1 : 0; }).some(function (x) {
                return Object.keys(x.abs).some(function (k) { var a = x.abs[k].filter(function (y) { return y.id === id; })[0]; if (a) { hitX = x; hitA = a; } return !!a; });
              });
              if (hitX) { data.status = [hitX, hitA]; var box = M.$('.pstw', el); if (box) box.innerHTML = statusCard(hitX, hitA); }
            });
          });
        });
      });

      function rated() { return data.p.games.filter(function (g) { return g.rating != null; }).slice(-15); }
      function draw() {
        var p = data.p, games = p.games, y = el.scrollTop;
        var h = '<div class="ppg">' + header(p, data.team, data.nat) + '<div class="pstw">' + (data.status ? statusCard(data.status[0], data.status[1]) : '') + '</div>' + seasonCard(data.season, p);
        if (games.filter(function (g) { return g.rating != null; }).length >= 2) h += chartCard(games);
        if (games.some(function (g) { return g.detail; })) h += detailCard(p, !!st.all);
        if (games.length) {
          h += compsCard(p);
          var rev = games.slice().reverse();
          h += section('Maçlar', String(games.length), '<div class="pgames">' + rev.map(function (g) { return gameRow(g, games.indexOf(g)); }).join('') + '</div>', 14);
        } else h += MT.info('Bu sezon henüz maça çıkmadı.');
        el.innerHTML = h + '</div>';
        MT.fit(el);
        chart();
        el.scrollTop = y;
      }
      function chart() {
        var box = M.$('.pchart', el); if (!box) return;
        var gs = rated(), all = data.p.games.filter(function (g) { return g.rating != null; });
        var season = all.reduce(function (s, g) { return s + g.rating; }, 0) / all.length;
        if (st.sel < 0 || st.sel >= gs.length) st.sel = gs.length - 1;
        drawChart(box, gs, season, st.sel);
        var sb = M.$('.psel', el); if (sb) sb.innerHTML = selRow(gs[st.sel]);
      }
      var onResize = function () { if (!ctx.alive()) return window.removeEventListener('resize', onResize); if (data) chart(); };
      window.addEventListener('resize', onResize);

      /** Oyuncunun maçını takımın sezon maçları içinde bulur (PlayerContent.matchOf) */
      function openGame(g) {
        var team = teamOf(g.team), opp = teamOf(g.opp);
        if (!team || !opp) return;
        MT.seasonMatches(team, MT.cur).then(function (list) {
          list = list || [];
          var m = list.filter(function (m) { return m.date === g.date && (m.home === opp || m.away === opp); })[0] ||
            list.filter(function (m) { return (m.home === opp || m.away === opp) && Math.abs(epochDay(m.date) - epochDay(g.date)) <= 1 && m.comp === g.comp; })[0];
          if (m && ctx.alive()) MT.openMatch(m);
        }).catch(function () {});
      }

      el.addEventListener('click', function (e) {
        if (!data) return;
        var c = e.target.closest('.pchart');
        if (c) {
          var gs = rated(); if (gs.length < 2) return;
          var r = c.getBoundingClientRect(), w = r.width - 28 - 8;
          var i = Math.round((e.clientX - r.left - 28) / (w / (gs.length - 1)));
          st.sel = Math.max(0, Math.min(gs.length - 1, i));
          chart(); return;
        }
        var t = e.target.closest('button'); if (!t || !el.contains(t)) return;
        if (t.classList.contains('pteam') || t.classList.contains('pnat')) return M.go('takim', t.getAttribute('data-team'));
        if (t.classList.contains('psel')) { var gs2 = rated(); if (gs2[st.sel]) openGame(gs2[st.sel]); return; }
        if (t.classList.contains('pgame')) { var g = data.p.games[+t.getAttribute('data-g')]; if (g) openGame(g); return; }
        if (t.classList.contains('pall')) {
          st.all = !st.all;
          M.$('.pexp', el).classList.toggle('open', st.all);
          M.$('span', t).textContent = st.all ? 'Daha az göster' : 'Tüm istatistikler';
          M.$('.chev', t).classList.toggle('cl', !st.all);
        }
      });
      return ready;
    },
  });
})();
