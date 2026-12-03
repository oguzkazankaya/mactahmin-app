# Puan durumu / turnuva ağacı sayfası (bülten lig başlığından açılır). Veri: bulletin/tables.json (tools/bulletin/Export.kt)
# build.py tarafından içe aktarılır: page(...) çağrısı oradaki yardımcıyla yapılır.

BODY = """
<div class="page-head slim"><div class="wrap"><h1 id="ttl">Puan Durumu</h1><p id="sub">Ligi seç.</p></div></div>
<div class="wrap" style="padding-top:16px;padding-bottom:56px;max-width:1140px">
  <div id="comps" class="datebar"></div>
  <div id="tabs" class="tabs" style="display:none"></div>
  <div id="body"><p class="note">Yükleniyor…</p></div>
  <p class="note"><a href="bulten.html">← Bültene dön</a></p>
</div>
<style>
.st { width: 100%; border-collapse: collapse; font-size: clamp(15px, 4.1vw, 17px); font-variant-numeric: tabular-nums; }
.st td.tm { font-size: clamp(16px, 4.4vw, 18px); font-weight: 500; }
.tl { display: inline-block; width: 24px; height: 24px; object-fit: contain; vertical-align: -6px; margin-right: 8px; }
.tie .tl { width: 18px; height: 18px; vertical-align: -4px; margin-right: 6px; }
.st th { color: var(--muted); font-weight: 600; font-size: clamp(13px, 3.6vw, 15px); text-align: right; padding: 8px 5px; border-bottom: 1px solid var(--line); }
.st td { text-align: right; padding: 10px 5px; border-bottom: 1px solid var(--line); }
.st th.tm, .st td.tm { text-align: left; width: 100%; max-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.st td.rk { width: 30px; text-align: left; border-left: 3px solid transparent; padding-left: 6px; }
.st td.z1 { border-left-color: var(--g1); } .st td.z2 { border-left-color: #3F88C5; }
.st b { font-weight: 800; }
.st .fm { white-space: nowrap; }
.st .fm span { display: inline-block; width: 20px; height: 20px; line-height: 20px; border-radius: 5px; font-size: 12px; font-weight: 700; text-align: center; color: #fff; margin-left: 2px; }
.fm .G { background: #2E9E5B; } .fm .B { background: #8A949B; } .fm .M { background: var(--red); }
@media (max-width: 520px) { .st .opt { display: none; } }
.rounds { display: grid; gap: 14px; }
@media (min-width: 760px) { .rounds { grid-auto-flow: column; grid-auto-columns: minmax(220px, 1fr); overflow-x: auto; align-items: start; } }
.round h4 { margin: 0 0 8px; font-size: 14px; color: var(--muted); }
.tie { background: var(--surface); border: 1px solid var(--line); border-radius: 12px; padding: 9px 12px; margin-bottom: 8px; font-size: 14px; }
.tie .r { display: flex; justify-content: space-between; gap: 8px; }
.tie .r span:first-child { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tie .w { font-weight: 800; } .tie .l { color: var(--muted); }
.tie .legs { margin-top: 6px; font-size: 12px; color: var(--muted); }
.leg-note { font-size: 14px; color: var(--muted); margin: 0 0 10px; }
.flag { font-family: "Noto Color Emoji", sans-serif; font-weight: 400; }
#comps { display: grid; grid-template-columns: repeat(9, minmax(0, 1fr)); gap: 10px; overflow: visible; padding-bottom: 16px; }
#comps button { width: auto; min-width: 0; height: 112px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px; padding: 10px 6px; border-radius: 16px; }
#comps button b { font-size: 15px; line-height: 1.2; white-space: normal; text-align: center; overflow-wrap: anywhere; }
#comps .flag { font-size: 38px; line-height: 1; height: 42px; display: flex; align-items: center; }
#comps img.cl { width: 42px; height: 42px; margin: 0; }
/* tablet: 5 + 4; telefon: 3 x 3 — hepsi ekrana sığar, yana kaydırma gerekmez */
@media (max-width: 1099px) { #comps { grid-template-columns: repeat(5, minmax(0, 1fr)); } }
@media (max-width: 640px) {
  #comps { grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; }
  #comps button { height: 92px; gap: 6px; padding: 8px 4px; border-radius: 14px; }
  #comps button b { font-size: 13.5px; }
  #comps .flag { font-size: 30px; height: 34px; }
  #comps img.cl { width: 34px; height: 34px; }
}
@media (max-width: 360px) { #comps button { height: 84px; } #comps button b { font-size: 12.5px; } #comps .flag { font-size: 26px; height: 30px; } #comps img.cl { width: 30px; height: 30px; } }
.st th { white-space: nowrap; }
.tree { display: grid; grid-template-columns: repeat(5, minmax(190px, 1fr)); gap: 14px; overflow-x: auto; padding-bottom: 8px; }
.tree .col { display: flex; flex-direction: column; min-width: 190px; }
.tree h4 { margin: 0 0 8px; font-size: 13px; color: var(--muted); text-align: center; }
.tree .ms { flex: 1; display: flex; flex-direction: column; justify-content: space-around; gap: 8px; }
.tree .mt { position: relative; background: var(--surface); border: 1px solid var(--line); border-radius: 10px; overflow: hidden; }
.tree .col:not(:last-child) .mt::after { content: ""; position: absolute; right: -15px; top: 50%; width: 14px; border-top: 2px solid var(--line); }
.tree .sl { display: flex; justify-content: space-between; align-items: baseline; gap: 6px; padding: 7px 10px; font-size: 14px; }
.tree .sl + .sl { border-top: 1px solid var(--line); }
.tree .sl span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tree .sl small { color: var(--muted); font-size: 11px; white-space: nowrap; }
.tree .tbd span { color: var(--muted); font-style: italic; }
.tree .two span { white-space: normal; line-height: 1.3; }
.tree .two { align-items: center; }
#ttl img.cl { width: 30px; height: 30px; margin-right: 8px; vertical-align: -5px; }
#ttl img.cl-l { display: none !important; } #ttl img.cl-d { display: inline !important; }
</style>
"""

SCRIPT = r"""
<script>
(function () {
  var URL_T = 'https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/data/bulletin/tables.json';
  var ORDER = ['T1', 'E0', 'SP1', 'D1', 'I1', 'F1', 'UCL', 'UEL', 'UECL'];
  var NAMES = { T1: 'Süper Lig', E0: 'Premier Lig', SP1: 'La Liga', D1: 'Bundesliga', I1: 'Serie A', F1: 'Ligue 1', UCL: 'Şampiyonlar Ligi', UEL: 'Avrupa Ligi', UECL: 'Konferans Ligi' };
  var LAND = { T1: ['\u{1F1F9}\u{1F1F7}', 'Türkiye'], E0: ['\u{1F3F4}\u{E0067}\u{E0062}\u{E0065}\u{E006E}\u{E0067}\u{E007F}', 'İngiltere'],
    SP1: ['\u{1F1EA}\u{1F1F8}', 'İspanya'], D1: ['\u{1F1E9}\u{1F1EA}', 'Almanya'], I1: ['\u{1F1EE}\u{1F1F9}', 'İtalya'], F1: ['\u{1F1EB}\u{1F1F7}', 'Fransa'] };
  var CUPLOGO = { UCL: 2, UEL: 2310, UECL: 20296 };
  function cupLogo(c) {
    var u = 'https://a.espncdn.com/i/leaguelogos/soccer/';
    return '<img class="cl cl-l" alt="" src="' + u + '500/' + CUPLOGO[c] + '.png"><img class="cl cl-d" alt="" src="' + u + '500-dark/' + CUPLOGO[c] + '.png">';
  }
  var TZ = 'Europe/Istanbul', data = null, sel = null, tab = null;
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  function label(c) { return (LAND[c] ? '<span class="flag">' + LAND[c][0] + '</span> ' + LAND[c][1] + ' - ' : CUPLOGO[c] ? cupLogo(c) : '') + esc(NAMES[c]); }
  // takım logosu (ESPN); yoksa aynı genişlikte boşluk, adlar hizalı kalsın
  function logo(u) { return u && /^https:\/\//.test(u) ? '<img class="tl" src="' + esc(u) + '" alt="" loading="lazy">' : '<span class="tl"></span>'; }
  function gd(r) { var d = r.gf - r.ga; return d > 0 ? '+' + d : '' + d; }
  function pc(x) { return x >= 99.95 ? '100' : x < 0.05 ? '0' : x >= 10 ? '' + Math.round(x) : x.toFixed(1).replace('.', ','); }
  function head(extra) {
    return '<table class="st"><tr><th></th><th class="tm">Takım</th><th>O</th><th class="opt">G</th><th class="opt">B</th><th class="opt">M</th><th>AV</th><th>P</th>' + extra + '</tr>';
  }
  function cells(r, z) {
    return '<td class="rk' + (z || '') + '">' + r.rank + '</td><td class="tm">' + logo(r.logo) + esc(r.team) + (r.ded ? ' <small style="color:var(--red)">(−' + r.ded + ')</small>' : '') +
      '</td><td>' + r.p + '</td><td class="opt">' + r.w + '</td><td class="opt">' + r.d + '</td><td class="opt">' + r.l + '</td><td>' + gd(r) + '</td><td><b>' + r.pts + '</b></td>';
  }

  function league(c) {
    var h = head('<th class="opt">Form</th>');
    (c.rows || []).forEach(function (r) {
      var fm = (r.form || '').split('').map(function (x) { return '<span class="' + esc(x) + '">' + esc(x) + '</span>'; }).join('');
      h += '<tr>' + cells(r) + '<td class="opt fm">' + fm + '</td></tr>';
    });
    return h + '</table><p class="leg-note" style="margin-top:8px">Form: son 5 maç (G galibiyet, B beraberlik, M mağlubiyet), en yenisi sağda.</p>';
  }
  function cupTable(c) {
    var rows = c.table || [];
    if (!rows.length) return '<p class="note">Bu sezon için lig aşaması tablosu henüz yok.</p>';
    var sim = rows.some(function (r) { return r.top8 != null; });
    var h = '<p class="leg-note"><span style="color:var(--g1)">▌</span> 1–8: doğrudan Son 16 · <span style="color:#3F88C5">▌</span> 9–24: play-off' +
      (sim ? ' · İlk 8 / İlk 24: kalan maçların simülasyonuna göre olasılık' : '') + '</p>' + head(sim ? '<th>İlk 8</th><th class="opt">İlk 24</th>' : '');
    rows.forEach(function (r) {
      var z = r.rank <= 8 ? ' z1' : r.rank <= 24 ? ' z2' : '';
      h += '<tr>' + cells(r, z) + (sim ? '<td>' + (r.top8 == null ? '' : '%' + pc(r.top8)) + '</td><td class="opt">' + (r.top24 == null ? '' : '%' + pc(r.top24)) + '</td>' : '') + '</tr>';
    });
    return h + '</table>';
  }
  function bracket(c) {
    var by = [], idx = {};
    (c.ties || []).forEach(function (t) {
      if (!(t.stage in idx)) { idx[t.stage] = by.length; by.push({ label: t.stageLabel, ties: [] }); }
      by[idx[t.stage]].ties.push(t);
    });
    return '<div class="rounds">' + by.map(function (r) {
      return '<div class="round"><h4>' + esc(r.label) + '</h4>' + r.ties.map(function (t) {
        var ca = t.winner === 'a' ? 'w' : t.winner === 'b' ? 'l' : '', cb = t.winner === 'b' ? 'w' : t.winner === 'a' ? 'l' : '';
        var legs = (t.legs || []).map(function (m) {
          var d = new Date(m.kickoff).toLocaleDateString('tr-TR', { day: 'numeric', month: 'short', timeZone: TZ });
          return esc(d) + ': ' + esc(m.home) + ' ' + (m.hg != null ? m.hg + '-' + m.ag : '–') + ' ' + esc(m.away);
        }).join('<br>');
        var prob = t.winner == null && t.probA != null
          ? '<br>Tur atlama: ' + esc(t.a) + ' %' + Math.round(t.probA) + ' – ' + esc(t.b) + ' %' + (100 - Math.round(t.probA)) : '';
        return '<div class="tie"><div class="r ' + ca + '"><span>' + logo(t.logoA) + esc(t.a) + '</span><span>' + (t.ga != null ? t.ga : '') + '</span></div>' +
          '<div class="r ' + cb + '"><span>' + logo(t.logoB) + esc(t.b) + '</span><span>' + (t.gb != null ? t.gb : '') + '</span></div><div class="legs">' + legs + prob + '</div></div>';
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
    return '<p class="leg-note">Lig aşaması şu an bitse oluşacak ağaç (UEFA eşleşme düzeni). "/" ile ayrılan takımlar kurada birbirinin yerine gelebilir (ör. 9./10. – 23./24.: 9. ya da 10., 23. ya da 24. ile eşleşir); ' +
      'eleme turları başlayınca gerçek eşleşmeler gösterilir. Yana kaydırabilirsin.</p>' +
      '<div class="tree">' + col('Play-off', po) + col('Son 16', r16) + col('Çeyrek Final', qf) + col('Yarı Final', sf) + col('Final', fin) + '</div>';
  }

  function render() {
    var box = document.getElementById('comps'); box.innerHTML = '';
    ORDER.forEach(function (k) {
      if (!data.comps[k]) return;
      var b = document.createElement('button');
      b.className = k === sel ? 'on' : '';
      b.innerHTML = (LAND[k] ? '<span class="flag">' + LAND[k][0] + '</span>' : cupLogo(k)) + '<b>' + esc(NAMES[k]) + '</b>';
      b.onclick = function () { location.hash = k; };
      box.appendChild(b);
    });
    var c = data.comps[sel];
    document.getElementById('ttl').innerHTML = label(sel);
    document.title = NAMES[sel] + ' Puan Durumu — Santra Live';
    var tabs = document.getElementById('tabs'), body = document.getElementById('body');
    if (c.kind === 'league') {
      tabs.style.display = 'none';
      document.getElementById('sub').textContent = 'Puan durumu';
      body.innerHTML = league(c);
      return;
    }
    // kupa: eleme turları başladıysa turnuva ağacı önce gösterilir, lig aşaması ikinci sekmede
    // gerçek eleme eşleşmeleri varsa onlar, yoksa lig aşamasına göre olası ağaç gösterilir
    var hasKo = (c.ties || []).length > 0, hasTable = (c.table || []).length > 0, canTree = hasKo || (c.table || []).length >= 24;
    var t = tab && ((tab === 'ko' && canTree) || (tab === 'lp' && hasTable)) ? tab : (hasKo ? 'ko' : 'lp');
    document.getElementById('sub').textContent = t === 'ko' ? 'Turnuva ağacı' : 'Lig aşaması';
    if (canTree && hasTable) {
      tabs.style.display = '';
      tabs.innerHTML = '<button data-t="lp"' + (t === 'lp' ? ' class="on"' : '') + '>Lig aşaması</button><button data-t="ko"' + (t === 'ko' ? ' class="on"' : '') + '>Turnuva ağacı</button>';
      tabs.querySelectorAll('button').forEach(function (b) { b.onclick = function () { tab = b.getAttribute('data-t'); render(); }; });
    } else tabs.style.display = 'none';
    body.innerHTML = t === 'ko' ? (hasKo ? bracket(c) : tree(c)) : cupTable(c);
  }
  function pick() {
    var w = (location.hash || '').slice(1).toUpperCase();
    sel = data.comps[w] ? w : ORDER.filter(function (k) { return data.comps[k]; })[0];
    tab = null; render();
  }
  async function load(tries) {
    try {
      var r = await fetch(URL_T + '?t=' + Math.floor(Date.now() / 60000));
      // veri deposunda henüz yoksa sitedeki son kopya gösterilir
      if (r.status === 404) r = await fetch('/assets/tables.json?t=' + Math.floor(Date.now() / 60000));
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
  }
  load(0);
})();
</script>"""

HEAD = ('<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>'
        '<link href="https://fonts.googleapis.com/css2?family=Noto+Color+Emoji&display=swap" rel="stylesheet">\n')
