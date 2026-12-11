# Puan durumu / turnuva ağacı sayfası (bülten lig başlığından açılır). Veri: bulletin/tables.json (tools/bulletin/Export.kt)
# build.py tarafından içe aktarılır: page(...) çağrısı oradaki yardımcıyla yapılır.

import comps as _comps
BODY = """
<div class="page-head slim fixed"><div class="wrap"><h1 id="ttl">Puan durumu</h1></div></div>
<div class="wrap" style="padding-top:16px;padding-bottom:56px;max-width:1140px">
  <div id="comps" class="datebar"></div>
  <div id="tabs" class="tabs" style="display:none"></div>
  <h2 id="sub" class="sec-h"></h2>
  <div id="body"><p class="note">Yükleniyor…</p></div>
  <p class="note"><a href="index.html">← Maçlara dön</a></p>
</div>
<style>
/* başlık bandı her ligde aynı yükseklikte */
.page-head.fixed { height: 112px; min-height: 0; padding: 0; }
#ttl { display: flex; align-items: center; justify-content: center; height: 64px; margin: 0; overflow: hidden; }
#ttl .flag { font-size: 34px; margin-right: 10px; }
#ttl .tt { min-width: 0; line-height: 1.15; }
.sec-h { margin: 6px 0 16px; font-size: 22px; font-weight: 700; text-align: center; }
@media (min-width: 900px) { .page-head.fixed { height: 200px; } #ttl { height: 84px; font-size: 46px; } #ttl .flag { font-size: 46px; margin-right: 14px; } #ttl img.cl { width: 76px; height: 76px; } }
@media (max-width: 640px) { .page-head.fixed { height: 96px; } #ttl { height: 56px; font-size: 21px; } #ttl .flag { font-size: 28px; margin-right: 8px; } .sec-h { font-size: 20px; } }
.st { width: 100%; border-collapse: collapse; font-size: clamp(15px, 4.1vw, 17px); font-variant-numeric: tabular-nums; }
.st td.tm { font-size: clamp(16px, 4.4vw, 18px); font-weight: 500; }
.tl { display: inline-block; width: 24px; height: 24px; object-fit: contain; vertical-align: -6px; margin-right: 8px; }
.tie .tl { width: 20px; height: 20px; vertical-align: -4px; margin-right: 6px; }
.st th { color: var(--muted); font-weight: 600; font-size: clamp(13px, 3.6vw, 15px); text-align: right; padding: 8px 5px; border-bottom: 1px solid var(--line); }
.st td { text-align: right; padding: 10px 5px; border-bottom: 1px solid var(--line); }
.st th.tm, .st td.tm { text-align: left; width: 100%; max-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.st td.rk { width: 30px; text-align: left; border-left: 3px solid transparent; padding-left: 6px; }
.st td.z1 { border-left-color: var(--g1); } .st td.z2 { border-left-color: #3F88C5; }
.st b { font-weight: 800; }
.st .fm { white-space: nowrap; }
.st .fm span { display: inline-block; width: 20px; height: 20px; line-height: 20px; border-radius: 5px; font-size: 12px; font-weight: 700; text-align: center; color: #fff; margin-left: 2px; }
.fm .G { background: #2E9E5B; } .fm .B { background: #8A949B; } .fm .M { background: var(--red); }
/* telefon: sıkı düzen — tüm sütunlar ve 20 takım tek ekrana sığsın (form sütunu yalnızca geniş ekranda) */
@media (max-width: 640px) {
  .st { font-size: 13px; }
  .st td.tm { font-size: 13.5px; font-weight: 600; }
  .st th { font-size: 11.5px; padding-top: 5px; padding-bottom: 5px; }
  .st td { padding: 4px 4px; line-height: 1.25; }
  .st th { padding-left: 4px; padding-right: 4px; }
  .st td.rk { width: 22px; padding-left: 4px; font-size: 12px; color: var(--muted); }
  .st .tl { width: 16px; height: 16px; vertical-align: -3px; margin-right: 5px; }
  .st .fmcol { display: none; } .fmnote { display: none; }
  .st .pts { font-size: 14px; padding-left: 4px; }
  .cup .st td, .cup .st th { padding-left: 3px; padding-right: 3px; }
  .cup .st td { font-size: 12px; } .cup .st td.tm { font-size: 13px; }
}
@media (max-width: 400px) { .cup .st .opt { display: none; } .st td, .st th { padding-left: 3px; padding-right: 3px; } }
.rounds { display: grid; gap: 14px; }
@media (min-width: 760px) { .rounds { grid-auto-flow: column; grid-auto-columns: minmax(220px, 1fr); overflow-x: auto; align-items: start; } }
.round h4 { margin: 0 0 8px; font-size: 14px; color: var(--muted); }
.round.grp h5 { margin: 10px 0 4px; font-size: 13.5px; font-weight: 600; }
.round.grp .st { margin-bottom: 6px; }
.tie { background: var(--surface); border: 1px solid var(--line); border-radius: 12px; padding: 10px 13px; margin-bottom: 8px; font-size: 16px; }
.tie .r { display: flex; justify-content: space-between; gap: 8px; }
.tie .r span:first-child { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tie .w { font-weight: 800; } .tie .l { color: var(--muted); }
.tie .legs { margin-top: 6px; font-size: 13.5px; color: var(--muted); }
.leg-note { font-size: 15px; color: var(--muted); margin: 0 0 10px; }
.leg-note.zones { display: flex; flex-wrap: wrap; gap: 6px 16px; margin: 10px 0 4px; }
.zk { display: inline-flex; align-items: center; gap: 6px; white-space: nowrap; } .zk i { width: 4px; height: 16px; border-radius: 2px; display: inline-block; }
.flag { font-family: "Noto Color Emoji", "Apple Color Emoji", sans-serif; font-weight: 400; }
@supports (-webkit-touch-callout: none) { .flag { font-family: "Apple Color Emoji", sans-serif; } }
html.apple .flag { font-family: "Apple Color Emoji", sans-serif; }
#comps { gap: 10px; padding-bottom: 16px; }
#comps button { flex: 0 0 132px; width: 132px; height: 112px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px; padding: 10px 8px; border-radius: 16px; }
#comps button b { font-size: 15px; line-height: 1.2; white-space: normal; text-align: center; }
#comps .flag { font-size: 38px; line-height: 1; height: 42px; display: flex; align-items: center; }
#comps img.cl { width: 42px; height: 42px; margin: 0; }
@media (min-width: 1100px) { #comps { display: grid; grid-template-columns: repeat(auto-fill, minmax(118px, 1fr)); overflow: visible; } #comps button { width: auto; } }
.st th { white-space: nowrap; }
.tree { display: grid; grid-template-columns: repeat(5, minmax(230px, 1fr)); gap: 18px; overflow-x: auto; padding-bottom: 8px;
  width: max(100%, min(1360px, calc(100vw - 32px))); position: relative; left: 50%; transform: translateX(-50%); }
.tree .col { display: flex; flex-direction: column; min-width: 230px; }
.tree h4 { margin: 0 0 10px; font-size: 16px; color: var(--muted); text-align: center; }
.tree .ms { flex: 1; display: flex; flex-direction: column; justify-content: space-around; gap: 10px; }
.tree .mt { position: relative; background: var(--surface); border: 1px solid var(--line); border-radius: 12px; overflow: hidden; }
.tree .col:not(:last-child) .mt::after { content: ""; position: absolute; right: -19px; top: 50%; width: 18px; border-top: 2px solid var(--line); }
.tree .sl { display: flex; justify-content: space-between; align-items: baseline; gap: 8px; padding: 10px 12px; font-size: 16.5px; }
.tree .sl + .sl { border-top: 1px solid var(--line); }
.tree .sl span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tree .sl small { color: var(--muted); font-size: 13px; white-space: nowrap; }
.tree .tbd span { color: var(--muted); font-style: italic; }
.tree .two span { white-space: normal; line-height: 1.3; }
.tree .two { align-items: center; }
#ttl img.cl { width: 64px; height: 64px; margin-right: 14px; vertical-align: middle; }
@media (max-width: 640px) { #ttl img.cl { width: 44px; height: 44px; margin-right: 10px; } }
#ttl img.cl-l { display: none !important; } #ttl img.cl-d { display: inline !important; }
/* uygulamadaki gibi: tablo ve eşleşmeler yumuşak gölgeli beyaz kartlarda */
.st { border-collapse: separate; border-spacing: 0; background: var(--surface); border: 1px solid var(--soft-line); border-radius: var(--r-lg); box-shadow: var(--shadow); overflow: hidden; }
.st th, .st td { border-bottom-color: var(--soft-line); }
.st tr:last-child td { border-bottom: 0; }
.st th:first-child, .st td.rk { padding-left: 12px; }
.st th:last-child, .st td:last-child { padding-right: 14px; }
.st tr:not(:first-child) { transition: background-color .2s var(--ease); }
.st tr:not(:first-child):hover { background: color-mix(in srgb, var(--accent) 6%, transparent); }
@media (max-width: 640px) { .st th:first-child, .st td.rk { padding-left: 8px; } .st th:last-child, .st td:last-child { padding-right: 10px; } }
.st .fm span { border-radius: 7px; }
.tie, .tree .mt { border-color: var(--soft-line); border-radius: var(--r-md); box-shadow: var(--shadow-sm); }
.tree .sl + .sl { border-top-color: var(--soft-line); }
#comps button { border-radius: var(--r-md); }
/* telefonda uygulamadaki gibi küçük çipler: bayrak / kupa logosu + ad, tek satır */
@media (max-width: 760px) {
  #comps { gap: 8px; padding: 4px 2px 14px; }
  #comps button { flex: 0 0 auto; width: auto; height: 42px; flex-direction: row; gap: 8px; padding: 0 16px 0 12px; border-radius: 999px; }
  #comps button b { font-size: 14.5px; font-weight: 600; white-space: nowrap; }
  #comps button.on b { font-weight: 700; }
  #comps .flag { font-size: 20px; height: 22px; }
  #comps img.cl { width: 22px; height: 22px; }
}
/* harfli arma (logosu olmayan takım) ad ile aynı hizada */
.crest.tl { vertical-align: middle; position: relative; top: -1px; }
#body > :not(.tree) { animation: det-in .4s var(--ease-dec) both; }
/* lig istatistikleri (ui/Table.kt LeagueStatsCard) */
.lsx { margin-top: 28px; }
.lsx-h { display: flex; align-items: baseline; gap: 10px; margin: 0 0 10px; }
.lsx-h h3 { flex: 1; margin: 0; font-size: 20px; font-weight: 700; }
.lsx-h span { color: var(--muted); font-weight: 500; }
.lsx-c { display: grid; gap: 16px; background: var(--surface); border: 1px solid var(--soft-line); border-radius: var(--r-lg); box-shadow: var(--shadow); padding: 16px 18px; }
@media (min-width: 900px) { .lsx-c { grid-template-columns: 1fr 1fr; gap: 28px; } }
.lsx-ts { display: flex; gap: 8px; }
.lsx-t { flex: 1 1 0; min-width: 0; display: flex; flex-direction: column; align-items: center; padding: 8px 4px; border-radius: 10px; background: color-mix(in srgb, var(--accent) 8%, transparent); }
.lsx-t span { font-size: 12.5px; color: var(--muted); white-space: nowrap; } .lsx-t b { font-size: 18px; }
.lsx-r { margin: 16px 0 14px; } .lsx-r > b { display: block; font-size: 14px; margin-bottom: 6px; }
.lsx-r .bar { display: flex; gap: 2px; height: 8px; border-radius: 99px; overflow: hidden; } .lsx-r .bar i { display: block; height: 8px; }
.lsx-lg { display: flex; justify-content: space-between; margin-top: 6px; font-size: 13px; }
.lsx-lg span { display: inline-flex; align-items: center; gap: 5px; white-space: nowrap; } .lsx-lg i { width: 8px; height: 8px; border-radius: 50%; display: block; }
.lsx-r i.h { background: var(--accent); } .lsx-r i.d { background: #8A949B; } .lsx-r i.a { background: #3F88C5; }
.lsx-s { margin-bottom: 10px; } .lsx-s div { display: flex; justify-content: space-between; gap: 8px; font-size: 14.5px; } .lsx-s b { white-space: nowrap; }
.lsx-s p { margin: 5px 0 0; height: 5px; border-radius: 99px; background: color-mix(in srgb, var(--accent) 12%, transparent); overflow: hidden; }
.lsx-s p i { display: block; height: 5px; border-radius: 99px; background: var(--accent); }
.lsx-ld { list-style: none; margin: 0; padding: 0; }
.lsx-ld li + li { border-top: 1px solid var(--soft-line); }
.lsx-ld li { display: flex; align-items: center; gap: 10px; padding: 9px 2px; }
.lsx-ld .tl { margin: 0; }
.lsx-ld .nm { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.lsx-ld small { color: var(--muted); font-size: 12.5px; } .lsx-ld b { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.lsx-ld em { font-style: normal; font-weight: 700; color: var(--accent); white-space: nowrap; font-size: 16px; }
/* gol / asist krallığı */
#leaders { margin-top: 28px; }
#leaders .lh { display: flex; align-items: center; gap: 10px; margin: 0 0 10px; }
#leaders .lh h3 { flex: 1; margin: 0; font-size: 20px; font-weight: 700; }
#leaders .lcats { display: flex; gap: 6px; overflow-x: auto; margin: 0 0 10px; padding-bottom: 2px; scrollbar-width: none; }
#leaders .lcats::-webkit-scrollbar { display: none; }
#leaders .lcats button { flex: none; border: 1px solid var(--line); background: var(--surface); color: var(--text); border-radius: 999px; padding: 6px 16px; font: inherit; font-weight: 600; cursor: pointer; }
#leaders .lcats button.on { background: var(--accent); color: var(--on-accent); border-color: transparent; }
.ld { list-style: none; margin: 0; padding: 0; }
.ld li { display: flex; align-items: center; gap: 10px; padding: 9px 4px; border-bottom: 1px solid var(--line); }
.ld .rk { width: 24px; text-align: center; color: var(--muted); font-variant-numeric: tabular-nums; }
.ld .top .rk, .ld .top .v { color: var(--accent); font-weight: 700; }
.ld .ph { width: 38px; height: 38px; border-radius: 50%; object-fit: cover; background: var(--soft-line, #eee); flex: 0 0 38px; display: inline-flex; align-items: center; justify-content: center; font-weight: 700; font-size: 14px; }
.ld .top .ph { box-shadow: 0 0 0 2px var(--accent); }
.ld .who { flex: 1; min-width: 0; }
.ld .who b { display: block; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; font-weight: 600; }
.ld .who small { display: block; color: var(--muted); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.ld .who small .tl { width: 16px; height: 16px; vertical-align: -3px; margin-right: 5px; }
.ld .v { font-size: 22px; font-weight: 700; font-variant-numeric: tabular-nums; min-width: 28px; text-align: right; }
#leaders .more { display: block; margin: 10px auto 0; border: 0; background: none; color: var(--accent); font: inherit; font-weight: 600; cursor: pointer; }
</style>
"""

SCRIPT = r"""
<script>
(function () {
  var URL_T = 'https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/data/bulletin/tables.json';
  var ORDER = __COMP_ORDER__;
  var NAMES = __COMP_NAMES__;
  var LAND = __COMP_LAND__;
  var CUPLOGO = __COMP_CUPLOGO__;
  var KIND = __COMP_KIND__;
  // kupa logosu: lisanslı veri kaynağının lig logosu
  function cupLogo(c) {
    if (!MEDIA.logos) return '';
    return '<img class="cl" alt="" src="https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/logos/l/' + CUPLOGO[c] + '.png">';
  }
  var URL_L = 'https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/data/players/';
  var TZ = 'Europe/Istanbul', data = null, sel = null, tab = null, leaders = null, lmode = 'g', lall = false;
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  // kupalarda kupa logosu, liglerde bayrak; ülkesi olanlarda (ligler, yerel kupalar) "Ülke - Ad"
  function mark(c) { return CUPLOGO[c] ? cupLogo(c) : LAND[c] ? '<span class="flag">' + LAND[c][0] + '</span>' : ''; }
  function label(c) { return mark(c) + '<span class="tt">' + (LAND[c] ? LAND[c][1] + ' - ' : '') + esc(NAMES[c]) + '</span>'; }
  // takım logosu (lisanslı veri kaynağı); yoksa ya da yüklenemezse aynı boyutta takımın arması (adlar hizalı kalır)
  function logo(u, name, key) { return CREST.img(u, name, key, 'tl'); }
  function gd(r) { var d = r.gf - r.ga; return d > 0 ? '+' + d : '' + d; }
  function pc(x) { return x >= 99.95 ? '100' : x < 0.05 ? '0' : x >= 10 ? '' + Math.round(x) : x.toFixed(1).replace('.', ','); }
  function head(extra) {
    return '<table class="st"><tr><th></th><th class="tm">Takım</th><th>O</th><th class="opt">G</th><th class="opt">B</th><th class="opt">M</th><th>AV</th><th>P</th>' + extra + '</tr>';
  }
  // veri dosyasından gelen sayı ve renkler HTML'e yalnızca doğrulanmış biçimde girer
  function n(x) { return +x || 0; }
  function okColor(c) { return typeof c === 'string' && /^#[0-9a-f]{3,8}$/i.test(c); }
  function cells(r, z, zc) {
    return '<td class="rk' + (z || '') + '"' + (okColor(zc) ? ' style="border-left-color:' + zc + '"' : '') + '>' + n(r.rank) + '</td><td class="tm">' + logo(r.logo, r.team, r.raw) + esc(r.team) + (n(r.ded) ? ' <small style="color:var(--red)">(−' + n(r.ded) + ')</small>' : '') +
      '</td><td>' + n(r.p) + '</td><td class="opt">' + n(r.w) + '</td><td class="opt">' + n(r.d) + '</td><td class="opt">' + n(r.l) + '</td><td>' + gd(r) + '</td><td class="pts"><b>' + n(r.pts) + '</b></td>';
  }

  function league(c) {
    var h = head('<th class="fmcol">Form</th>'), col = {};
    (c.zones || []).forEach(function (z) { col[z.code] = z.color; });
    (c.rows || []).forEach(function (r) {
      var fm = (r.form || '').split('').map(function (x) { return '<span class="' + esc(x) + '">' + esc(x) + '</span>'; }).join('');
      h += '<tr>' + cells(r, '', col[r.zone]) + '<td class="fmcol fm">' + fm + '</td></tr>';
    });
    // sıranın anlamı (Avrupa kupaları, küme düşme): tablonun hemen altında
    var zl = (c.zones || []).map(function (z) { return '<span class="zk"><i' + (okColor(z.color) ? ' style="background:' + z.color + '"' : '') + '></i>' + esc(z.label) + '</span>'; }).join('');
    return h + '</table>' + (zl ? '<p class="leg-note zones">' + zl + '</p>' + (c.zoneNote ? '<p class="leg-note" style="margin-top:2px">' + esc(c.zoneNote) + '</p>' : '') : '') +
      '<p class="leg-note fmnote" style="margin-top:8px">Form: son 5 maç (G galibiyet, B beraberlik, M mağlubiyet), en yenisi sağda.</p>';
  }
  // iç saha / deplasman tablosu: satır [veri adı, O, G, B, M, atılan, yenilen]
  function info(c) { var o = {}; (c.rows || []).forEach(function (r) { o[r.raw] = r; }); return o; }
  function splitTable(c, home) {
    var by = info(c), h = head('');
    ((home ? c.home : c.away) || []).forEach(function (x, i) {
      var t = by[x[0]] || { team: x[0] };
      h += '<tr>' + cells({ rank: i + 1, logo: t.logo, team: t.team, raw: x[0], p: x[1], w: x[2], d: x[3], l: x[4], gf: x[5], ga: x[6], pts: n(x[2]) * 3 + n(x[3]) }, '') + '</tr>';
    });
    return h + '</table><p class="leg-note" style="margin-top:8px">' + (home ? 'Yalnızca takımların kendi sahasındaki lig maçları.' : 'Yalnızca takımların deplasmandaki lig maçları.') + '</p>';
  }
  function dec1(x) { return (Math.round(x * 10) / 10).toFixed(1).replace('.', ','); }
  function pct(a, b) { return '%' + (b ? Math.round(100 * a / b) : 0); }
  function leagueStats(c) {
    var s = c.stats;
    if (!s || !n(s.n)) return '';
    var by = info(c);
    function tile(l, v) { return '<div class="lsx-t"><span>' + esc(l) + '</span><b>' + esc(v) + '</b></div>'; }
    var h = '<section class="lsx"><div class="lsx-h"><h3>Lig istatistikleri</h3><span>' + n(s.n) + ' maç</span></div><div class="lsx-c"><div class="lsx-l">' +
      '<div class="lsx-ts">' + tile('Gol / maç', dec1(n(s.g) / n(s.n))) + (s.cn ? tile('Korner / maç', dec1(n(s.c) / n(s.cn))) : '') + (s.kn ? tile('Sarı kart / maç', dec1(n(s.y) / n(s.kn))) : '') + '</div>';
    var parts = [['Ev sahibi', n(s.hw), 'h'], ['Beraberlik', n(s.d), 'd'], ['Deplasman', n(s.aw), 'a']];
    h += '<div class="lsx-r"><b>Maç sonuçları</b><div class="bar">' + parts.filter(function (p) { return p[1] > 0; }).map(function (p) { return '<i class="' + p[2] + '" style="flex:' + p[1] + ' 1 0"></i>'; }).join('') + '</div>' +
      '<div class="lsx-lg">' + parts.map(function (p) { return '<span><i class="' + p[2] + '"></i>' + p[0] + ' ' + pct(p[1], n(s.n)) + '</span>'; }).join('') + '</div></div>';
    [['3 ve üzeri gollü maçlar', n(s.o3)], ['İki takımın da gol attığı maçlar', n(s.bs)], ['Golsüz biten maçlar', n(s.nil)]].forEach(function (x) {
      h += '<div class="lsx-s"><div><span>' + x[0] + '</span><b>' + x[1] + ' maç · ' + pct(x[1], n(s.n)) + '</b></div><p><i style="width:' + Math.min(100, 100 * x[1] / n(s.n)) + '%"></i></p></div>';
    });
    if (s.kn && n(s.r)) h += '<p class="leg-note">Bu sezon ' + n(s.r) + ' kırmızı kart gösterildi.</p>';
    h += '</div>';
    if ((s.lead || []).length) h += '<ul class="lsx-ld">' + s.lead.map(function (l) {
      var t = by[l[2]] || { team: l[2] };
      return '<li>' + logo(t.logo, t.team, l[2]) + '<span class="nm"><small>' + esc(l[1]) + '</small><b>' + esc(t.team) + '</b></span><em>' + esc(l[3]) + '</em></li>';
    }).join('') + '</ul>';
    return h + '</div></section>';
  }
  function cupTable(c) {
    var rows = c.table || [];
    if (!rows.length) return '<p class="note">Bu sezon için lig aşaması tablosu henüz yok.</p>';
    var sim = rows.some(function (r) { return r.top8 != null; });
    var note = '<p class="leg-note" style="margin-top:8px"><span style="color:var(--g1)">▌</span> 1–8: doğrudan Son 16 · <span style="color:#3F88C5">▌</span> 9–24: play-off' +
      (sim ? ' · İlk 8 / İlk 24: kalan maçların simülasyonuna göre olasılık' : '') + '</p>';
    var h = head(sim ? '<th>İlk 8</th><th>İlk 24</th>' : '');
    rows.forEach(function (r) {
      var z = r.rank <= 8 ? ' z1' : r.rank <= 24 ? ' z2' : '';
      h += '<tr>' + cells(r, z) + (sim ? '<td>' + (r.top8 == null ? '' : '%' + pc(r.top8)) + '</td><td>' + (r.top24 == null ? '' : '%' + pc(r.top24)) + '</td>' : '') + '</tr>';
    });
    return '<div class="cup">' + h + '</table>' + note + '</div>';
  }
  function bracket(c) {
    var by = [], idx = {};
    (c.ties || []).forEach(function (t) {
      if (!(t.stage in idx)) { idx[t.stage] = by.length; by.push({ stage: t.stage, label: t.stageLabel, ties: [] }); }
      by[idx[t.stage]].ties.push(t);
    });
    // grup aşaması (ör. Türkiye Kupası): son 64 / son 32 / son 16 / çeyrek finalden önceki yerine
    if ((c.groups || []).length) {
      var late = ['round-of-64', 'round-of-32', 'knockout-round-playoffs', 'round-of-16', 'quarterfinals', 'semifinals', 'final'];
      var at = by.findIndex(function (r) { return late.indexOf(r.stage) >= 0; });
      by.splice(at < 0 ? by.length : at, 0, { label: 'Grup aşaması', groups: c.groups });
    }
    // yerel kupa: en son tur önce (ilk turlarda onlarca eşleşme var)
    if (c.local) by.reverse();
    return '<div class="rounds">' + by.map(function (r) {
      if (r.groups) return '<div class="round grp"><h4>' + esc(r.label) + '</h4>' + r.groups.map(function (g) {
        var h = '<h5>' + esc(g.name) + '</h5>' + head('');
        g.rows.forEach(function (x) { h += '<tr>' + cells(x, '') + '</tr>'; });
        return h + '</table>';
      }).join('') + '</div>';
      return '<div class="round"><h4>' + esc(r.label) + '</h4>' + r.ties.map(function (t) {
        var ca = t.winner === 'a' ? 'w' : t.winner === 'b' ? 'l' : '', cb = t.winner === 'b' ? 'w' : t.winner === 'a' ? 'l' : '';
        var legs = (t.legs || []).map(function (m) {
          var d = new Date(m.kickoff).toLocaleDateString('tr-TR', { day: 'numeric', month: 'short', timeZone: TZ });
          return esc(d) + ': ' + esc(m.home) + ' ' + (m.hg != null ? n(m.hg) + '-' + n(m.ag) + ' ' : '') + esc(m.away);
        }).join('<br>');
        var prob = t.winner == null && t.probA != null
          ? '<br>Tur atlama: ' + esc(t.a) + ' %' + Math.round(t.probA) + ' – ' + esc(t.b) + ' %' + (100 - Math.round(t.probA)) : '';
        return '<div class="tie"><div class="r ' + ca + '"><span>' + logo(t.logoA, t.a, t.rawA) + esc(t.a) + '</span><span>' + (t.ga != null ? n(t.ga) : '') + '</span></div>' +
          '<div class="r ' + cb + '"><span>' + logo(t.logoB, t.b, t.rawB) + esc(t.b) + '</span><span>' + (t.gb != null ? n(t.gb) : '') + '</span></div><div class="legs">' + legs + prob + '</div></div>';
      }).join('') + '</div>';
    }).join('') + '</div>';
  }

  // Olası turnuva ağacı (lig aşaması şu an bitse). UEFA'nın sabit düzeni: play-off 9–24 arası (ör. 16–17, 9–24),
  // Son 16'da 1–8 ile play-off galipleri; 1 ve 2 ancak finalde karşılaşabilir. Eşleşmelerin bir kısmı kurayla belirlenir.
  var HALF = [1, 8, 4, 5, 2, 7, 3, 6];
  function tree(c) {
    var rows = c.table || [], at = {};
    rows.forEach(function (r) { at[r.rank] = r.team; });
    if (!at[24]) return '<p class="note">Turnuva ağacı lig aşaması tablosu oluşunca gösterilir.</p>';
    function slot(txt, sub, cls) { return '<div class="sl' + (cls ? ' ' + cls : '') + '"><span>' + txt + '</span>' + (sub ? '<small>' + sub + '</small>' : '') + '</div>'; }
    // kurada yer değiştirebilecek iki takım (ör. 9. ve 10.) aynı kutuda "/" ile gösterilir
    function pair(rk) { var a = rk % 2 ? rk : rk - 1, b = a + 1; return { a: a, b: b, txt: esc(at[a]) + ' / ' + esc(at[b]), lab: a + './' + b + '.' }; }
    function pslot(rk) { var p = pair(rk); return slot(p.txt, p.lab, 'two'); }
    function box(a, b) { return '<div class="mt">' + a + b + '</div>'; }
    var po = HALF.map(function (s) { return box(pslot(17 - s), pslot(16 + s)); });
    var r16 = HALF.map(function (s) { return box(pslot(s), slot('Play-off galibi', pair(17 - s).lab + ' – ' + pair(16 + s).lab, 'tbd two')); });
    function side(s) { return pair(s).lab + ' tarafı'; }
    var qf = [0, 2, 4, 6].map(function (i) { return box(slot('Galip', side(HALF[i]), 'tbd'), slot('Galip', side(HALF[i + 1]), 'tbd')); });
    var sf = [0, 4].map(function (i) { return box(slot('Galip', pair(HALF[i]).lab + ' – ' + pair(HALF[i + 1]).lab, 'tbd'), slot('Galip', pair(HALF[i + 2]).lab + ' – ' + pair(HALF[i + 3]).lab, 'tbd')); });
    var fin = [box(slot('Galip', '1. yarı', 'tbd'), slot('Galip', '2. yarı', 'tbd'))];
    function col(title, list) { return '<div class="col"><h4>' + title + '</h4><div class="ms">' + list.join('') + '</div></div>'; }
    return '<div class="tree">' + col('Play-off', po) + col('Son 16', r16) + col('Çeyrek Final', qf) + col('Yarı Final', sf) + col('Final', fin) + '</div>' +
      '<p class="leg-note" style="margin-top:10px">Lig aşaması şu an bitse oluşacak ağaç (UEFA eşleşme düzeni). "/" ile ayrılan takımlar kurada birbirinin yerine gelebilir (ör. 9./10. – 23./24.: 9. ya da 10., 23. ya da 24. ile eşleşir); ' +
      'eleme turları başlayınca gerçek eşleşmeler gösterilir. Yana kaydırabilirsin.</p>';
  }

  // oynanan en fazla maç sayısı = geldiğimiz hafta
  function week(rows) { var n = 0; (rows || []).forEach(function (r) { if (r.p > n) n = r.p; }); return n ? ' · ' + n + '. hafta' : ''; }

  function render() { render0(); showLeaders(); }
  function render0() {
    var box = document.getElementById('comps'); box.innerHTML = '';
    ORDER.forEach(function (k) {
      if (!data.comps[k]) return;
      var b = document.createElement('button');
      b.className = k === sel ? 'on' : '';
      b.innerHTML = mark(k) + '<b>' + esc(NAMES[k].replace(/^UEFA /, '').replace(/ \(.*\)$/, '')) + '</b>';
      b.onclick = function () { location.hash = k; };
      box.appendChild(b);
      if (k === sel) setTimeout(function () { b.scrollIntoView({ inline: 'center', block: 'nearest' }); }, 0);
    });
    var c = data.comps[sel];
    document.getElementById('ttl').innerHTML = label(sel);
    document.title = NAMES[sel] + (c.local ? ' Turnuva Ağacı' : ' Puan Durumu') + ' — Santra Live';
    var tabs = document.getElementById('tabs'), body = document.getElementById('body');
    if (c.missing) {
      // bilinen yarışma ama verisi henüz üretilmedi (yeni eklenen lig / sezonu başlamamış kupa)
      tabs.style.display = 'none';
      document.getElementById('sub').textContent = c.local ? 'Turnuva ağacı' : 'Puan durumu';
      body.innerHTML = '<p class="note">' + (c.local ? 'Bu sezonun kupa maçları başlayınca eşleşmeler burada gösterilir.' : 'Bu ligin puan durumu henüz hazır değil; veri güncellenince burada gösterilir.') + '</p>';
      return;
    }
    if (c.kind === 'league') {
      // genel / iç saha / deplasman (ui/Table.kt StandingsPage) + lig istatistikleri
      var hs = (c.home || []).length > 0, lt = hs && (tab === 'ic' || tab === 'dep') ? tab : 'gen';
      if (hs) {
        tabs.style.display = '';
        tabs.innerHTML = [['gen', 'Genel'], ['ic', 'İç saha'], ['dep', 'Deplasman']].map(function (x) { return '<button data-t="' + x[0] + '"' + (lt === x[0] ? ' class="on"' : '') + '>' + x[1] + '</button>'; }).join('');
        tabs.querySelectorAll('button').forEach(function (b) { b.onclick = function () { tab = b.getAttribute('data-t'); render(); }; });
      } else tabs.style.display = 'none';
      document.getElementById('sub').textContent = lt === 'ic' ? 'İç saha puan durumu' : lt === 'dep' ? 'Deplasman puan durumu' : 'Puan durumu' + week(c.rows);
      body.innerHTML = (lt === 'gen' ? league(c) : splitTable(c, lt === 'ic')) + leagueStats(c);
      return;
    }
    if (c.national) {
      // milli turnuva (ui/Table.kt): "Gruplar" (resmi grup tabloları) ve "Eleme turları"; ikisi de varsa sekmeli
      var nt = (c.ties || []).length > 0, ng = (c.groups || []).length > 0;
      var nk = tab && ((tab === 'ko' && nt) || (tab === 'gr' && ng)) ? tab : (nt || !ng ? 'ko' : 'gr');
      document.getElementById('sub').textContent = nk === 'ko' ? 'Eleme turları' : 'Gruplar';
      if (nt && ng) {
        tabs.style.display = '';
        tabs.innerHTML = '<button data-t="gr"' + (nk === 'gr' ? ' class="on"' : '') + '>Gruplar</button><button data-t="ko"' + (nk === 'ko' ? ' class="on"' : '') + '>Eleme turları</button>';
        tabs.querySelectorAll('button').forEach(function (b) { b.onclick = function () { tab = b.getAttribute('data-t'); render(); }; });
      } else tabs.style.display = 'none';
      if (nk === 'ko') body.innerHTML = nt ? bracket({ ties: c.ties }) : '<p class="note">Eleme turları başlayınca eşleşmeler burada gösterilir.</p>';
      else body.innerHTML = '<div class="rounds"><div class="round grp">' + c.groups.map(function (g) {
        var h = '<h5>' + esc(g.name) + '</h5>' + head('');
        g.rows.forEach(function (x) { h += '<tr>' + cells(x, '') + '</tr>'; });
        return h + '</table>';
      }).join('') + '</div></div><p class="leg-note" style="margin-top:8px">Sıralar ve puanlar resmi puan durumundan.</p>';
      return;
    }
    // kupa: eleme turları başladıysa turnuva ağacı önce gösterilir, lig aşaması ikinci sekmede
    // gerçek eleme eşleşmeleri varsa onlar, yoksa lig aşamasına göre olası ağaç gösterilir
    var hasKo = (c.ties || []).length > 0 || (c.groups || []).length > 0, hasTable = (c.table || []).length > 0, canTree = hasKo || (c.table || []).length >= 24;
    if (c.local && !hasKo) {
      tabs.style.display = 'none';
      document.getElementById('sub').textContent = 'Turnuva ağacı';
      body.innerHTML = '<p class="note">Bu sezonun kupa maçları başlayınca eşleşmeler burada gösterilir.</p>';
      return;
    }
    var t = tab && ((tab === 'ko' && canTree) || (tab === 'lp' && hasTable)) ? tab : (hasKo ? 'ko' : 'lp');
    document.getElementById('sub').textContent = t === 'ko' ? 'Turnuva ağacı' : 'Lig aşaması' + week(c.table);
    if (canTree && hasTable) {
      tabs.style.display = '';
      tabs.innerHTML = '<button data-t="lp"' + (t === 'lp' ? ' class="on"' : '') + '>Lig aşaması</button><button data-t="ko"' + (t === 'ko' ? ' class="on"' : '') + '>Turnuva ağacı</button>';
      tabs.querySelectorAll('button').forEach(function (b) { b.onclick = function () { tab = b.getAttribute('data-t'); render(); }; });
    } else tabs.style.display = 'none';
    body.innerHTML = t === 'ko' ? (hasKo ? bracket(c) : tree(c)) : cupTable(c);
  }
  // gol / asist krallığı (data/players/<sezon>/leaders.csv; maç maç oyuncu istatistiklerinden)
  function csv(t) {
    var rows = [], row = [], f = '', q = false;
    for (var i = 0; i < t.length; i++) {
      var ch = t[i];
      if (q) { if (ch === '"') { if (t[i + 1] === '"') { f += '"'; i++; } else q = false; } else f += ch; }
      else if (ch === '"') q = true;
      else if (ch === ',') { row.push(f); f = ''; }
      else if (ch === '\n' || ch === '\r') { if (ch === '\r' && t[i + 1] === '\n') i++; row.push(f); f = ''; if (row.length > 1) rows.push(row); row = []; }
      else f += ch;
    }
    if (f || row.length) { row.push(f); if (row.length > 1) rows.push(row); }
    var h = rows.shift() || [];
    return rows.map(function (r) { var o = {}; h.forEach(function (k, j) { o[k] = r[j]; }); return o; });
  }
  async function loadLeaders() {
    if (leaders) return;
    try {
      // sezon kodu (ör. 2627): Temmuz'dan itibaren yeni sezon; dosya henüz yoksa önceki sezon
      var d = new Date(), y = d.getUTCFullYear() % 100, p2 = function (x) { return ('0' + ((x + 100) % 100)).slice(-2); };
      var sc = d.getUTCMonth() >= 6 ? p2(y) + p2(y + 1) : p2(y - 1) + p2(y), t = '/leaders.csv?t=' + Math.floor(Date.now() / 600000);
      var r = await fetch(URL_L + sc + t);
      if (r.status === 404) r = await fetch(URL_L + p2(+sc.slice(0, 2) - 1) + sc.slice(0, 2) + t);
      leaders = r.ok ? csv(await r.text()) : [];
    } catch (e) { leaders = []; }
    showLeaders();
  }
  function initials(nm) { return String(nm || '').split(/\s+/).filter(Boolean).slice(0, 2).map(function (w) { return w[0]; }).join('').toUpperCase(); }
  function showLeaders() {
    var old = document.getElementById('leaders');
    if (old) old.remove();
    var c = data && data.comps[sel];
    if (!leaders || !c || c.missing) return;
    // kategoriler: [düğme, başlık, sütun, eşitlikte ikinci sütun, alt bilgi, ilk N]
    var CATS = {
      g: ['Gol', 'Gol krallığı', 'Goals', 'Assists', function (p) { return n(p.Assists) ? n(p.Assists) + ' asist' : ''; }, 25],
      a: ['Asist', 'Asist krallığı', 'Assists', 'Goals', function (p) { return n(p.Goals) ? n(p.Goals) + ' gol' : ''; }, 25],
      r: ['Puan', 'En yüksek puan ortalaması', 'Rating', 'Rated', function (p) { return n(p.Rated) < n(p.Games) ? n(p.Rated) + ' maçta puan' : ''; }, 15],
      s: ['Şut', 'En çok şut', 'Shots', 'OnTarget', function (p) { return n(p.OnTarget) + ' isabetli'; }, 15],
      k: ['Kilit pas', 'En çok kilit pas', 'KeyPasses', 'Assists', function (p) { return n(p.Assists) ? n(p.Assists) + ' asist' : ''; }, 15],
      t: ['Top kapma', 'Top kapma + araya girme', 'Tackles', 'Games', function () { return ''; }, 15],
      d: ['Çalım', 'En çok başarılı çalım', 'Dribbles', 'Games', function () { return ''; }, 15],
      v: ['Kurtarış', 'En çok kurtarış', 'Saves', 'Games', function () { return ''; }, 15],
      y: ['Kart', 'En çok sarı kart', 'Yellow', 'Red', function (p) { return n(p.Red) ? n(p.Red) + ' kırmızı' : ''; }, 15]
    };
    var mine = leaders.filter(function (r) { return r.Comp === sel; });
    var avail = Object.keys(CATS).filter(function (k) { var c = CATS[k]; return mine.some(function (r) { return n(r[c[2]]) > 0; }); });
    if (avail.indexOf(lmode) < 0) lmode = 'g';
    var cat = CATS[lmode], key = cat[2], key2 = cat[3], rate = lmode === 'r';
    var list = mine.filter(function (r) { return n(r[key]) > 0; });
    if (!list.length) return;
    list.sort(function (a, b) { return n(b[key]) - n(a[key]) || n(b[key2]) - n(a[key2]) || n(a.Minutes) - n(b.Minutes); });
    if (list.length > cat[5]) { var cut = n(list[cat[5] - 1][key]); list = list.filter(function (r) { return n(r[key]) >= cut; }); }
    // takım adı ve logosu puan tablosundakiyle aynı (logo adresindeki takım kimliğinden)
    var byId = {};
    (c.rows || c.table || []).forEach(function (r) { var m = /(?:teams|logos\/t)\/(\d+)\.png/.exec(r.logo || ''); if (m) byId[m[1]] = r; });
    var shown = lall ? list : list.slice(0, 10), prev = -1, rank = 0;
    var h = '<div class="lh"><h3>' + cat[1] + '</h3></div><div class="lcats">' + avail.map(function (k) {
      return '<button data-m="' + k + '"' + (k === lmode ? ' class="on"' : '') + '>' + CATS[k][0] + '</button>';
    }).join('') + '</div><ul class="ld">';
    shown.forEach(function (p, i) {
      var v = n(p[key]); if (v !== prev) { rank = i + 1; prev = v; }
      var id = /^\d+$/.test(p.Team || '') ? p.Team : '', t = byId[id], tn = t ? t.team : (p.TeamName || '');
      var note = cat[4](p);
      var pid = /^\d+$/.test(p.Player || '') ? p.Player : '';
      var ph = pid && MEDIA.photos ? '<img class="ph" alt="" loading="lazy" src="https://media.api-sports.io/football/players/' + pid + '.png" onerror="this.outerHTML=\'<span class=ph>' + esc(initials(p.Name)).replace(/'/g, '') + '</span>\'">' : '<span class="ph">' + esc(initials(p.Name)) + '</span>';
      h += '<li' + (rank === 1 ? ' class="top"' : '') + '><span class="rk">' + (rank === i + 1 ? rank : '') + '</span>' + ph +
        '<span class="who"><b>' + esc(p.Name) + '</b><small>' + (id ? logo(t ? t.logo : 'https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/logos/t/' + id + '.png', tn, t ? t.raw : tn) : '') + esc(tn) +
        ' · ' + n(p.Games) + ' maç' + (note ? ' · ' + note : '') + '</small></span><span class="v">' + (rate ? v.toFixed(2).replace('.', ',') : v) + '</span></li>';
    });
    h += '</ul>' + (list.length > 10 ? '<button class="more">' + (lall ? 'Daha az göster' : 'Tümünü göster (' + list.length + ')') + '</button>' : '') +
      '<p class="leg-note" style="margin-top:8px">' + (rate ? 'Maç puanlarının ortalaması; yarışmada en çok maç oynayanların en az %40\'ı kadar maçta puan alanlar.' : 'Maç maç oyuncu istatistiklerinden; eşitlikte daha az dakikada yapan önde.') + '</p>';
    var box = document.createElement('div');
    box.id = 'leaders';
    box.innerHTML = h;
    box.querySelectorAll('.lcats button').forEach(function (b) { b.onclick = function () { lmode = b.getAttribute('data-m'); lall = false; showLeaders(); }; });
    var more = box.querySelector('.more');
    if (more) more.onclick = function () { lall = !lall; showLeaders(); };
    document.getElementById('body').appendChild(box);
  }
  function pick() {
    var w = (location.hash || '').slice(1).toUpperCase();
    // bülten kartları her yarışmaya bağlantı verir: verisi henüz yoksa Süper Lig'e sessizce düşmek yerine not gösterilir
    if (!data.comps[w] && ORDER.indexOf(w) >= 0) data.comps[w] = { missing: true, local: KIND[w] === 'cup' };
    sel = data.comps[w] ? w : ORDER.filter(function (k) { return data.comps[k]; })[0];
    tab = null; lall = false; render();
  }
  async function load(tries) {
    try {
      var r = await fetch(URL_T + '?t=' + Math.floor(Date.now() / 60000));
      if (!r.ok) throw new Error(r.status);
      data = await r.json();
    } catch (e) {
      if (tries < 2) { setTimeout(function () { load(tries + 1); }, 1500 * (tries + 1)); return; }
      document.getElementById('body').innerHTML = '<p class="msg err">Puan durumu şu an alınamadı. Biraz sonra yeniden dene.</p>';
      return;
    }
    if (!data || !data.comps || !Object.keys(data.comps).length) { document.getElementById('body').innerHTML = '<p class="note">Puan durumu henüz hazır değil.</p>'; return; }
    pick();
    window.addEventListener('hashchange', pick);
    loadLeaders();
  }
  load(0);
})();
</script>"""

HEAD = ('<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>'
        '<link href="' + _comps.FLAG_FONT_URL + '" rel="stylesheet">\n')
