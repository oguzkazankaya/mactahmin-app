import os, hashlib
# Site üreticisi: python3 tools/site/build.py  ->  docs/*.html (onay.html elle düzenlenir)
REPO = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
def _v(name):
    try: return hashlib.md5(open(os.path.join(REPO, "docs", "assets", name), "rb").read()).hexdigest()[:8]
    except FileNotFoundError: return "0"
OUT = os.path.join(REPO, "docs")
APK = "https://github.com/oguzkazankaya/mactahmin-app/releases/latest/download/SantraLive.apk"
NAV = [("index.html", "Maçlar"), ("puan.html", "Puan durumu"), ("nasil-calisir.html", "Nasıl çalışır"), ("iletisim.html", "İletişim")]
SB = ('<script src="assets/supabase.min.js?v=2.45.4"></script><script src="assets/sb.js?v=' + _v("sb.js") + '"></script>'
      '<script src="assets/sync.js?v=' + _v("sync.js") + '"></script>')
DL = '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 3a1 1 0 0 1 1 1v9.6l3.3-3.3a1 1 0 1 1 1.4 1.4l-5 5a1 1 0 0 1-1.4 0l-5-5a1 1 0 1 1 1.4-1.4l3.3 3.3V4a1 1 0 0 1 1-1zM5 19h14a1 1 0 1 1 0 2H5a1 1 0 1 1 0-2z"/></svg>'

import re
import sys as _sys0
_sys0.dont_write_bytecode = True
_sys0.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import comps as _comps
# Mobil site (uygulamanın birebir kopyası, docs/assets/m/): yarışma listesi, takım adları ve ekran dosyalarının sürümleri
M_DIR = os.path.join(OUT, "assets", "m")
def _m_meta():
    import json as _j
    comps = [{"code": c[0], "title": c[1], "apiId": c[2], "kind": c[3], "flag": c[4], "country": c[5]} for c in _comps.COMPS]
    files = sorted(f[:-3] for f in os.listdir(M_DIR) if f.endswith(".js") and f not in ("meta.js",))
    ver = {f: _v("m/" + f + ".js") for f in files}
    ver.update({f[:-4] + ".css": _v("m/" + f) for f in os.listdir(M_DIR) if f.endswith(".css") and f != "app.css"})
    js = ("// build.py üretir (elle düzenlenmez): yarışmalar (core/Models.kt Competition), takım adları (core/Names.kt), ekran sürümleri\n"
          "window.MMETA = " + _j.dumps({"comps": comps, "names": _comps._team_names()}, ensure_ascii=True, separators=(",", ":")) + ";\n"
          "window.MVER = " + _j.dumps(ver, separators=(",", ":")) + ";\n")
    open(os.path.join(M_DIR, "meta.js"), "w", encoding="utf-8").write(js)
_m_meta()
# ana sayfa telefonda (ya da ana ekrandan açılınca) uygulama kabuğuyla açılır; masaüstü sayfası gizlenir
# (?mobil=0 masaüstü sayfasını bu cihazda kalıcı açar, ?mobil=1 geri alır)
M_HEAD = ("<script>(function(){var s=navigator.standalone===true||(window.matchMedia&&matchMedia('(display-mode: standalone)').matches);"
          "var on=true;try{var q=/[?&]mobil=([01])/.exec(location.search);if(q)localStorage.setItem('santra-mobil',q[1]);on=localStorage.getItem('santra-mobil')!=='0';}catch(e){}if(on&&((window.matchMedia&&matchMedia('(max-width: 760px)').matches)||s)){document.documentElement.classList.add('mapp');"
          "document.write('<link rel=\"stylesheet\" href=\"assets/m/app.css?v=" + _v("m/app.css") + "\">');}})();</script>")
# telefonda masaüstü puan / yorumlarım sayfaları mobil kopyadaki ekrana geçer (uygulamayla aynı)
def M_GO(route):
    return ("<script>(function(){try{if(localStorage.getItem('santra-mobil')==='0')return;}catch(e){}"
            "var s=navigator.standalone===true||(window.matchMedia&&matchMedia('(display-mode: standalone)').matches);"
            "if((window.matchMedia&&matchMedia('(max-width: 760px)').matches)||s){var h=decodeURIComponent((location.hash||'').slice(1));"
            "location.replace('/#/" + route + "'+(h&&/^[A-Za-z0-9]+$/.test(h)&&'" + route + "'==='puan'?'/'+h:''));}})();</script>")
# telefonda (ya da ana ekrandan açılınca) mobil kopyadaki ekrana geçen masaüstü sayfaları: ana ekrandan açılmış web
# uygulamasında masaüstü sayfasından geri dönülemiyordu (KVKK bağlantıları); hesap / hesap silme Hesabım'da
M_ROUTES = {'puan.html': 'puan', 'yorumlarim.html': 'yorumlarim', 'admin.html': 'yonetim', 'hesap.html': 'uyelik', 'hesap-sil.html': 'uyelik',
            'gizlilik.html': 'belge/gizlilik', 'forum-kurallari.html': 'belge/forum-kurallari'}
M_BOOT = ('<script>if(document.documentElement.classList.contains("mapp")){document.write(\'<script src="assets/m/meta.js?v=' + _v("m/meta.js") +
          '"><\\/script><script src="assets/m/core.js?v=' + _v("m/core.js") + '"><\\/script>\');}</script>'
          '<script>if(window.M&&M.start)M.start();</script>')

PAGES = ["index", "bulten", "puan", "nasil-calisir", "indir", "kurulum", "kurulum-android", "kurulum-iphone", "forum-kurallari", "gizlilik", "iletisim", "hesap", "sifre", "hesap-sil", "yorumlarim", "admin", "onay"]
# adres çubuğunda .html görünmesin (eski bağlantılar/e-postalar .html ile gelirse adres sessizce düzeltilir)
STRIP = """<script>(function(){var p=location.pathname,n=p.replace(/\\/index\\.html$/,'/').replace(/\\.html$/,'');if(n!==p&&/^https?:$/.test(location.protocol)&&history.replaceState)history.replaceState(null,'',n+location.search+location.hash);})();</script>
"""
def clean_urls(html):
    # sayfa bağlantıları uzantısız ve köke göre (/bulten); Supabase yönlendirme adresi (https://...onay.html) değişmez
    html = re.sub(r'(["\'])(' + "|".join(PAGES) + r')\.html', lambda m: m.group(1) + ("/" if m.group(2) == "index" else "/" + m.group(2)), html)
    html = re.sub(r'(["\'(])assets/', r'\1/assets/', html)
    return html.replace("<head>\n", "<head>\n" + STRIP, 1)

# telefonda menü: uygulamadaki gibi sağdan açılan panel (yeşil degrade hesap başlığı, KISAYOLLAR / AYARLAR /
# KVKK VE HAKKINDA / DESTEK bölümleri; satırlarda yeşil kutucuk içinde simge, başlık, sağda kısa durum ve ok)
_IC = {
    "home": '<path d="M12 3.2 3 10.4V20a1 1 0 0 0 1 1h5.5v-6h5v6H20a1 1 0 0 0 1-1v-9.6z"/>',
    "ball": '<path d="M12 2.5a9.5 9.5 0 1 0 0 19 9.5 9.5 0 0 0 0-19zm0 2a7.5 7.5 0 0 1 2.6.47L12 6.7 9.4 4.97A7.5 7.5 0 0 1 12 4.5zm-4.9 1.8 3.4 2.3-1 3.5-3.2 1.2-1.7-1.3a7.5 7.5 0 0 1 2.5-5.7zm9.8 0a7.5 7.5 0 0 1 2.5 5.7l-1.7 1.3-3.2-1.2-1-3.5zM12 10.2l2.4 1.7-.9 2.8h-3l-.9-2.8zm-6.3 5 2.6-1 2 2.6-.4 2.7a7.5 7.5 0 0 1-4.2-4.3zm12.6 0a7.5 7.5 0 0 1-4.2 4.3l-.4-2.7 2-2.6z"/>',
    "list": '<path d="M4 6h2v2H4zm4 0h12v2H8zM4 11h2v2H4zm4 0h12v2H8zM4 16h2v2H4zm4 0h12v2H8z"/>',
    "check": '<path d="M12 2.5a9.5 9.5 0 1 0 0 19 9.5 9.5 0 0 0 0-19zm-1.4 13.6-4-4 1.4-1.4 2.6 2.6 5.6-5.6 1.4 1.4z"/>',
    "edit": '<path d="M4 17.2V20h2.8l8.3-8.3-2.8-2.8zm15.7-7.6a1 1 0 0 0 0-1.4l-1.9-1.9a1 1 0 0 0-1.4 0l-1.5 1.5 2.8 2.8z"/>',
    "theme": '<path d="M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zm0 2a6.5 6.5 0 0 1 0 13z"/>',
    "gear": '<path d="M19.4 13a7.6 7.6 0 0 0 0-2l2.1-1.6-2-3.5-2.5 1a7.4 7.4 0 0 0-1.7-1L15 3.3h-4l-.4 2.6a7.4 7.4 0 0 0-1.7 1l-2.5-1-2 3.5L6.6 11a7.6 7.6 0 0 0 0 2l-2.1 1.6 2 3.5 2.5-1a7.4 7.4 0 0 0 1.7 1l.4 2.6h4l.4-2.6a7.4 7.4 0 0 0 1.7-1l2.5 1 2-3.5zM13 15.5a3.5 3.5 0 1 1 0-7 3.5 3.5 0 0 1 0 7z" transform="translate(-1 0)"/>',
    "lock": '<path d="M17 9h-1V7a4 4 0 0 0-8 0v2H7a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-8a2 2 0 0 0-2-2zm-7-2a2 2 0 0 1 4 0v2h-4zm2 10a2 2 0 1 1 0-4 2 2 0 0 1 0 4z"/>',
    "rules": '<path d="M12 2.5 4.5 5.5v6c0 4.6 3.2 8.8 7.5 10 4.3-1.2 7.5-5.4 7.5-10v-6zm-1.2 13.6-3.4-3.4 1.4-1.4 2 2 4.6-4.6 1.4 1.4z"/>',
    "mail": '<path d="M4 5h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zm0 2v.4l8 5 8-5V7zm0 2.8V17h16V9.8l-8 5z"/>',
    "dl": '<path d="M12 3a1 1 0 0 1 1 1v9.6l3.3-3.3a1 1 0 1 1 1.4 1.4l-5 5a1 1 0 0 1-1.4 0l-5-5a1 1 0 1 1 1.4-1.4l3.3 3.3V4a1 1 0 0 1 1-1zM5 19h14a1 1 0 1 1 0 2H5a1 1 0 1 1 0-2z"/>',
}
_CHEV = '<svg class="chev" viewBox="0 0 24 24" aria-hidden="true"><path d="m9.3 6.3 5.7 5.7-5.7 5.7-1.4-1.4 4.3-4.3-4.3-4.3z" fill="currentColor"/></svg>'
ACCOUNT_PAGES = ("hesap.html", "sifre.html", "hesap-sil.html", "yorumlarim.html")

def _row(fname, href, icon, title, attrs="", value=""):
    on = ' class="on" aria-current="page"' if href == fname else ""
    tag = f'<a href="{href}"{on}{attrs}>' if href else f'<button type="button"{attrs}>'
    close = "</a>" if href else "</button>"
    v = f'<em>{value}</em>' if value or not href else ""
    return (f'{tag}<span class="ic"><svg viewBox="0 0 24 24" aria-hidden="true" fill="currentColor">{_IC[icon]}</svg></span>'
            f'<b>{title}</b>{v}{_CHEV}{close}')

def drawer(fname):
    r = lambda *a, **k: _row(fname, *a, **k)
    sec = lambda title, rows: f'<div class="dr-sec"><h4>{title}</h4>{"".join(rows)}</div>'
    return f'''<label for="menu" class="scrim" aria-hidden="true"></label>
<aside class="drawer" id="drawer" aria-label="Menü">
  <div class="dr-head">
    <div class="dr-title"><span>Menü</span><label for="menu" class="dr-x" aria-label="Menüyü kapat"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6.4 5 12 10.6 17.6 5 19 6.4 13.4 12l5.6 5.6-1.4 1.4-5.6-5.6L6.4 19 5 17.6l5.6-5.6L5 6.4z" fill="currentColor"/></svg></label></div>
    <div class="dr-user"><span class="dr-av" id="dr-av"><svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="4" fill="currentColor"/><path d="M4 20.5c0-4 3.6-6.5 8-6.5s8 2.5 8 6.5z" fill="currentColor"/></svg></span>
      <div><b id="dr-name">Misafir</b><small data-auth="out">Yorum yapmak için giriş yap</small><small data-auth="in" class="hidden">Oturum açık</small></div></div>
    <div class="dr-btns"><a data-auth="out" href="hesap.html#giris">Giriş yap</a><a data-auth="out" class="ghost" href="hesap.html#kayit">Kayıt ol</a><a data-auth="in" class="hidden" href="hesap.html">Hesabım</a></div>
  </div>
  <div class="dr-body">
    {sec("Kısayollar", [r("index.html", "ball", "Maçlar"), r("puan.html", "list", "Puan durumları"),
        r("nasil-calisir.html", "check", "Nasıl çalışır"), r("yorumlarim.html", "edit", "Yorumlarım", ' data-auth="in"')])}
    {sec("Ayarlar", [r("", "theme", "Tema", ' id="dr-theme"'), r("admin.html", "gear", "Yönetim paneli", ' data-auth="admin"')])}
    {sec("KVKK ve hakkında", [r("gizlilik.html", "lock", "KVKK, gizlilik ve koşullar"), r("forum-kurallari.html", "rules", "Forum kuralları")])}
    {sec("Destek", [r("indir.html", "dl", "Uygulamayı indir"), r("kurulum.html", "home", "Android ve iPhone'a kur"), r("iletisim.html", "mail", "İletişim")])}
  </div>
  <p class="dr-foot">Santra Live</p>
</aside>'''

# İçerik güvenlik politikası: sayfa yalnızca bu adreslerle konuşabilir. Olası bir betik sızdırmasında (XSS) oturum
# anahtarı başka bir sunucuya gönderilemez. Satır içi betikler ve olay öznitelikleri (onclick) nedeniyle 'unsafe-inline'.
SUPA = "https://pvthsrzrurautohnwhnn.supabase.co"
CSP = ('<meta http-equiv="Content-Security-Policy" content="'
       "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
       "font-src 'self' data: https://fonts.gstatic.com; "
       f"img-src 'self' data: blob: https://media.api-sports.io https://raw.githubusercontent.com {SUPA}; "
       f"connect-src 'self' {SUPA} wss://pvthsrzrurautohnwhnn.supabase.co https://raw.githubusercontent.com https://api.github.com https://media.api-sports.io https://fonts.gstatic.com; "
       "worker-src 'self'; manifest-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-src 'none'\">")

# Gol tabelası (bütün sayfalar): canlı bir maçta gol olunca alttan küçük skor tabelası, 1,5 sn sonra kapanır.
# Bülten kendi canlı yoklamasını yapar (SANTRA_OWN_LIVE) ve ekranda görünen maçın golünü satırında kutlar; diğer sayfalarda
# yalnızca canlı maçların skoru seyrek yoklanır (değişen satırlar, changed_at), takım adları / logolar golde bülten dosyasından.
_SB_PUB = re.search(r"SB_KEY = '(sb_publishable_[^']+)'", open(__file__, encoding="utf-8").read()).group(1)
GOAL_JS = r"""<script>
(function () {
  var NAMES = __COMP_NAMES__, LANDS = __COMP_LAND__;
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  // konfeti: golü atan tarafın skorundan saçılır (el: negatif gecikme, yeniden çizilen listede canlandırma sürsün)
  function burst(n, el) {
    var h = '';
    for (var i = 0; i < n; i++) {
      var a = (-90 + (Math.random() - 0.5) * 220) * Math.PI / 180, d = 50 + Math.random() * 80;
      h += '<i style="--x:' + (Math.cos(a) * d).toFixed(0) + 'px;--y:' + (Math.sin(a) * d).toFixed(0) + 'px;--r:' + (Math.random() * 720 - 360).toFixed(0) + 'deg;--c:' +
        ['#FFD54F', '#fff', '#B7F0CB', '#7BE0A5', '#FFB74D', '#13804A'][i % 6] + ';animation-delay:' + ((Math.random() * 80) - (el || 0)).toFixed(0) + 'ms"></i>';
    }
    return h;
  }
  // büyük yazının süresi ve alttan çıkan tabelanın kalma süresi (GoalToast.kt SPLASH_MS / SHOW_MS)
  var q = [], busy = false, SPLASH = 1600, SHOW = 4500;
  function show(o) { q.push(o); if (!busy) next(); }
  function next() {
    var o = q.shift();
    if (!o) { busy = false; return; }
    busy = true;
    var c = o.comp, land = LANDS[c] ? '<span class="flag">' + LANDS[c][0] + '</span> ' + esc(LANDS[c][1]) + ' - ' : '';
    var title = c ? land + esc(String(NAMES[c] || o.compTitle || c).replace(/ \(.*\)$/, '')) : '';
    function side(name, logo, raw, on) {
      return '<span class="gt-side' + (on ? ' on' : '') + '">' + CREST.img(logo, name, raw) + '<b>' + esc(name) + '</b></span>';
    }
    var home = o.homeScored;
    var el = document.createElement(o.href ? 'a' : 'div');
    el.className = 'goal-toast';
    el.setAttribute('role', 'status');
    if (o.href) el.href = o.href;
    // önce büyük "GOOOL!" yazısı kartın tamamını kaplar, çekilince skor (sayı ve konfeti yazı çekilirken başlar)
    el.innerHTML = '<div class="gt-top"><span class="gt-comp">' + title + '</span><span class="gt-clk">' + esc(o.clock || '') + '</span></div>' +
      '<div class="gt-mid">' + side(o.home, o.homeLogo, o.homeRaw, home) +
      '<span class="gt-sc"><i' + (home ? ' class="on"' : '') + '>' + esc(o.hs) + '</i><em>-</em><i' + (home ? '' : ' class="on"') + '>' + esc(o.as) + '</i></span>' +
      side(o.away, o.awayLogo, o.awayRaw, !home) + '</div>' +
      '<span class="gt-burst' + (home ? '' : ' away') + '" aria-hidden="true">' + burst(22, -SPLASH) + '</span>' + '<span class="gt-splash" aria-hidden="true"><b>GOOOL!</b></span>';
    if (o.onClick) el.onclick = function (e) { e.preventDefault(); o.onClick(); };
    document.body.appendChild(el);
    requestAnimationFrame(function () { requestAnimationFrame(function () { el.classList.add('in'); }); });
    setTimeout(function () {
      el.classList.remove('in'); el.classList.add('out');
      setTimeout(function () { el.remove(); next(); }, 300);
    }, 280 + SPLASH + SHOW);
  }
  // son gol olayı (golü atan tarafın)
  function scorerOf(evs, home) {
    var g = (evs || []).filter(function (e) { return e.k === 'gol' || e.k === 'pen' || e.k === 'kk'; });
    var e = g.length ? g[g.length - 1] : null;
    return e && (e.k === 'kk' || !!e.h === home) ? e : null;
  }
  // ekranda görünen maçın satırı / tabelası üstünde efekt (uygulamadaki GoalOverlay): yalnızca büyük yazı kartı kaplar,
  // çekilince skor kartı normal hâliyle görünür. el: olaydan bu yana geçen süre (yeniden çizimde canlandırma kaldığı yerden sürer)
  // o.kind: 'gi' gol iptali, 'red' kırmızı kart, 'pen' penaltı kararı, 'kp' kaçan penaltı, 'pi' iptal edilen penaltı (yoksa gol)
  var FXWORD = { '': ['GOOOL!', 'Gol'], gi: ['GOL İPTAL!', 'Gol iptal'], red: ['KIRMIZI KART!', 'Kırmızı kart'], pen: ['PENALTI!', 'Penaltı'],
    kp: ['PENALTI KAÇTI!', 'Penaltı kaçtı'], pi: ['PENALTI İPTAL!', 'Penaltı iptal'] };
  function overlay(o, compact, el) {
    var kind = o.kind || '', w = FXWORD[kind] || FXWORD[''];
    return '<div class="goal-ov' + (compact ? ' mini' : ' full') + '" role="status" aria-live="polite" aria-label="' + w[1] + ' · ' + esc(o.homeScored ? o.home : o.away) + '" style="--d:-' + Math.max(0, el | 0) + 'ms">' +
      '<span class="gt-splash' + (kind ? ' ' + kind : '') + '" aria-hidden="true"><b>' + w[0] + '</b></span></div>';
  }
  window.SantraGoal = { show: show, burst: burst, scorerOf: scorerOf, overlay: overlay, MS: SPLASH };
  if (window.SANTRA_OWN_LIVE) return;

  var SB = 'https://pvthsrzrurautohnwhnn.supabase.co/rest/v1/live_fx_v?select=id,comp,state,status,elapsed,extra,home_id,away_id,home_name,away_name,home_score,away_score,kickoff,events';
  var KEY = '__SB_PUB__', BASE = 'https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/data/bulletin/';
  var prev = {}, mark = null, full = 0, delta = true, timer = null, days = {};
  function dayOf(iso) { try { return new Date(iso).toLocaleDateString('en-CA', { timeZone: 'Europe/London' }); } catch (e) { return String(iso).slice(0, 10); } }
  function bulletin(d) {
    if (!days[d]) days[d] = fetch(BASE + d + '.json', { cache: 'no-cache' }).then(function (r) { return r.ok ? r.json() : null; }).catch(function () { return null; });
    return days[d];
  }
  function announce(x, home) {
    var d = dayOf(x.kickoff), st = String(x.status || '').toUpperCase();
    var clock = st === 'HT' ? 'İY' : x.elapsed != null ? x.elapsed + "'" + (x.extra > 0 ? '+' + x.extra + "'" : '') : '';
    bulletin(d).then(function (b) {
      var m = b && (b.matches || []).filter(function (m) { return m.comp === x.comp && String(m.ha) === String(x.home_id) && String(m.aa) === String(x.away_id); })[0];
      show({
        comp: x.comp, compTitle: m && m.compTitle, home: m ? m.home : x.home_name, away: m ? m.away : x.away_name,
        homeLogo: m && m.homeLogo, awayLogo: m && m.awayLogo, homeRaw: m ? m.homeRaw : x.home_name, awayRaw: m ? m.awayRaw : x.away_name,
        hs: x.home_score, as: x.away_score, clock: clock, homeScored: home, scorer: scorerOf(x.events, home),
        href: m ? '/#' + d + '/' + encodeURIComponent(m.key) : '/'
      });
    });
  }
  async function poll() {
    var now = Date.now(), n = -1;
    try {
      if (document.hidden) return;
      var useDelta = delta && mark && now - full < 180e3, url = SB + (delta ? ',changed_at' : '') + '&state=eq.in';
      if (useDelta) url += '&changed_at=gt.' + encodeURIComponent(new Date(Date.parse(mark) - 20e3).toISOString());
      var r = await fetch(url, { headers: { apikey: KEY }, cache: 'no-store' });
      if (r.status === 400 && delta) { delta = false; return; }
      if (!r.ok) return;
      var rows = await r.json();
      if (!useDelta) { full = now; n = rows.length; } else n = Object.keys(prev).length;
      rows.forEach(function (x) {
        if (x.changed_at && (!mark || Date.parse(x.changed_at) > Date.parse(mark))) mark = x.changed_at;
        var o = prev[x.id];
        if (o && o.hs != null && x.home_score != null) {
          if (+x.home_score > +o.hs) announce(x, true); else if (+x.away_score > +o.as) announce(x, false);
        }
        prev[x.id] = { hs: x.home_score, as: x.away_score };
      });
    } catch (e) {}
    finally {
      clearTimeout(timer);
      // canlı maç varken 30 sn'de bir, yokken 3 dakikada bir
      timer = setTimeout(poll, n === 0 ? 180e3 : 30e3);
    }
  }
  document.addEventListener('visibilitychange', function () { if (!document.hidden) poll(); });
  poll();
})();
</script>""".replace("__SB_PUB__", _SB_PUB)

# Açılış karşılaması (uygulamadaki açılışla aynı sahne): tarayıcı oturumunda bir kez; bülten maçlar gelince kapatır
import importlib.util as _ilu
_rs = _ilu.spec_from_file_location("logo_render", os.path.join(REPO, "tools", "logo", "render.py"))
_render = _ilu.module_from_spec(_rs); _rs.loader.exec_module(_render)
INTRO_SKIP = ("admin.html", "onay.html")
INTRO_HEAD = ("<script>try{if(!sessionStorage.getItem('santra-intro')){sessionStorage.setItem('santra-intro','1');"
              "document.documentElement.classList.add('intro');}}catch(e){}</script>"
              '<script src="assets/intro.js?v=' + _v("intro.js") + '" defer></script>')
def intro(fname):
    wait = fname == "index.html"
    status = "Maçlar hazırlanıyor…" if wait else "Yükleniyor…"
    return (f'<div id="intro" aria-hidden="true"{" data-wait" if wait else ""}><canvas></canvas><div class="in-col">'
            f'<div class="in-logo"><img src="assets/logo-base.svg?v={_v("logo-base.svg")}" alt="">{_render.orbit_svg()}</div>'
            '<div class="in-txt"><b class="in-name">Santra <i>Live</i></b><span class="in-tag">CANLI SKOR · TAHMİN · İSTATİSTİK</span>'
            f'<span class="in-bar"><i></i></span><span class="in-st">{status}</span></div></div></div>')

def page(fname, title, desc, body, scripts="", head=""):
    links = "".join(f'<a href="{h}"{' class="on" aria-current="page"' if h == fname else ""}>{t}</a>' for h, t in NAV)
    html = f'''<!doctype html>
<html lang="tr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover">
{CSP}
<meta name="referrer" content="strict-origin-when-cross-origin">
<title>{title}</title>
<meta name="description" content="{desc}">
<meta name="theme-color" content="#13804A">
<script>try{{var t=localStorage.getItem('santra-tema');if(t==='light'||t==='dark')document.documentElement.setAttribute('data-theme',t);}}catch(e){{}}</script>
<script>(function(){{var d=document.documentElement,n=navigator;if(/Mac|iPhone|iPad|iPod/.test(n.platform||''))d.classList.add('apple');if((/iPhone|iPad|iPod/.test(n.userAgent)||(n.platform==='MacIntel'&&n.maxTouchPoints>1))&&(n.standalone===true||(window.matchMedia&&matchMedia('(display-mode: standalone)').matches)))d.classList.add('ioshome');}})();</script>
{INTRO_HEAD if fname not in INTRO_SKIP else ''}
{M_HEAD if fname == 'index.html' else M_GO(M_ROUTES[fname]) if fname in M_ROUTES else ''}
<meta property="og:title" content="{title}">
<meta property="og:description" content="{desc}">
<meta property="og:image" content="https://santralive.com/assets/logo.svg">
<link rel="icon" href="assets/logo.svg" type="image/svg+xml">
<link rel="manifest" href="/manifest.webmanifest">
<link rel="apple-touch-icon" href="/assets/apple-touch-icon.png?v=2" sizes="180x180">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-status-bar-style" content="default">
<meta name="apple-mobile-web-app-title" content="Santra Live">
<link rel="stylesheet" href="assets/style.css?v={_v('style.css')}">
{_comps.CREST_JS}
{head}</head>
<body>
{intro(fname) if fname not in INTRO_SKIP else ''}
<header class="top">
  <div class="wrap">
    <div class="center">
      <a class="brand" href="index.html"><img src="assets/logo.svg" alt="">Santra Live</a>
      <a class="dl-top" href="kurulum.html" aria-label="Uygulamayı indir"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3a1 1 0 0 1 1 1v9.6l3.3-3.3a1 1 0 1 1 1.4 1.4l-5 5a1 1 0 0 1-1.4 0l-5-5a1 1 0 1 1 1.4-1.4l3.3 3.3V4a1 1 0 0 1 1-1zM5 19h14a1 1 0 1 1 0 2H5a1 1 0 1 1 0-2z"/></svg>Uygulamayı indir</a>
      <input type="checkbox" id="menu" aria-hidden="true">
      <nav class="nav">{links}</nav>
    </div>
    <div class="auth"><a id="nav-login" href="hesap.html#giris">Giriş yap</a><a id="nav-signup" class="cta" href="hesap.html#kayit">Kayıt ol</a><a id="nav-admin" class="hidden{' on' if fname == 'admin.html' else ''}" href="admin.html">Yönetim</a><a id="nav-acc" class="hidden{' on' if fname in ('hesap.html', 'sifre.html', 'hesap-sil.html', 'yorumlarim.html') else ''}" href="hesap.html">Hesabım</a>
    </div>
    <div class="menu-btn"><label for="menu" aria-label="Menü"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 6h18v2H3zm0 5h18v2H3zm0 5h18v2H3z" fill="currentColor"/></svg></label></div>
  </div>
</header>
{drawer(fname)}
<script>
// giriş yapılmışsa "Hesabım", yapılmamışsa "Giriş yap" ve "Kayıt ol" (oturum bilgisi tarayıcıda)
window.SANTRA_NAV = function () {{
  var on = false;
  try {{ var a = JSON.parse(localStorage.getItem('santra-auth') || 'null'); on = !!(a && a.user); }} catch (e) {{}}
  var adm = false;
  try {{ adm = on && localStorage.getItem('santra-admin') === '1'; }} catch (e) {{}}
  document.getElementById('nav-admin').classList.toggle('hidden', !adm);
  document.getElementById('nav-acc').classList.toggle('hidden', !on);
  document.getElementById('nav-login').classList.toggle('hidden', on);
  document.getElementById('nav-signup').classList.toggle('hidden', on);
  var name = 'Misafir';
  if (on) {{ try {{ var u = JSON.parse(localStorage.getItem('santra-auth')).user; name = (u.user_metadata && u.user_metadata.username) || (u.email || '').split('@')[0] || 'Hesabım'; }} catch (e) {{}} }}
  document.getElementById('dr-name').textContent = name;
  var av = document.getElementById('dr-av');
  if (on) av.textContent = name.charAt(0).toLocaleUpperCase('tr');
  document.querySelectorAll('[data-auth]').forEach(function (x) {{
    var k = x.getAttribute('data-auth');
    x.classList.toggle('hidden', k === 'in' ? !on : k === 'out' ? on : !adm);
  }});
}};
SANTRA_NAV();
// tema: cihaz varsayılanı (seçim yok) / açık / koyu; seçim bu tarayıcıda hatırlanır. Başlıkta düğme yok, yalnızca menüde (uygulamayla aynı)
(function () {{
  function cur() {{ try {{ var t = localStorage.getItem('santra-tema'); return t === 'light' || t === 'dark' ? t : 'auto'; }} catch (e) {{ return 'auto'; }} }}
  function apply(t) {{
    if (t === 'auto') document.documentElement.removeAttribute('data-theme'); else document.documentElement.setAttribute('data-theme', t);
    dt.querySelector('em').textContent = {{ auto: 'Cihaz', light: 'Açık', dark: 'Koyu' }}[t];
  }}
  var dt = document.getElementById('dr-theme');
  dt.onclick = function () {{
    var t = {{ auto: 'light', light: 'dark', dark: 'auto' }}[cur()];
    try {{ if (t === 'auto') localStorage.removeItem('santra-tema'); else localStorage.setItem('santra-tema', t); localStorage.setItem('santra-tema-at', String(Date.now())); }} catch (e) {{}}
    if (window.SantraSync) SantraSync.themeChanged(t);
    apply(t);
  }};
  document.addEventListener('keydown', function (e) {{ if (e.key === 'Escape') document.getElementById('menu').checked = false; }});
  // başka sekmede değiştirilirse bu sekme de uyar
  window.addEventListener('storage', function (e) {{ if (e.key === 'santra-tema') apply(cur()); }});
  // hesaptan gelen tema (uygulamada değiştirildi: assets/sync.js)
  window.SANTRA_THEME = function () {{ apply(cur()); }};
  apply(cur());
}})();
// seyrek değişen dosyalar (logolar, site dosyaları, yazı tipleri) tarayıcıda saklansın: sw.js
if ('serviceWorker' in navigator && location.protocol === 'https:') {{
  window.addEventListener('load', function () {{ navigator.serviceWorker.register('/sw.js').catch(function () {{}}); }});
}}
</script>
{body}
<footer>
  <div class="wrap">
    <div>
      <div><span class="age">18+</span>Santra Live — Canlı Skor ve Tahminler</div>
      <div style="margin-top:8px">Tahminler istatistiksel modellerden üretilir, kesin sonuç garantisi vermez ve bahis tavsiyesi değildir.</div>
    </div>
    <nav>
      <a href="index.html">Maçlar</a><a href="puan.html">Puan durumu</a><a href="nasil-calisir.html">Nasıl çalışır</a><a href="forum-kurallari.html">Forum kuralları</a>
      <a href="indir.html">İndir</a><a href="kurulum.html">Kurulum</a><a href="hesap.html">Hesap</a><a href="gizlilik.html">Gizlilik</a><a href="iletisim.html">İletişim</a>
    </nav>
  </div>
</footer>
{scripts}
{GOAL_JS}
</body>
</html>
'''
    open(os.path.join(OUT, fname), "w", encoding="utf-8").write(clean_urls(_comps.fill(html)))


def match(t, h, a, s="v", live=False, ms=False, hc=("#888", "#fff"), ac=("#888", "#fff")):
    # uygulamanın şimdiki maç satırı: saat, ev sahibi + kalkan arma, skor hapı, arma + deplasman
    if ms: t = "MS"
    cls = "m" + (" live" if live else "") + (" pre" if s == "v" else "")
    if live and t.endswith("'"): t = t[:-1] + "<i>'</i>"
    return (f'<div class="{cls}"><span class="t">{t}</span><span class="h">{h}{shield(h, *hc)}</span>'
            f'<span class="s"><b>{s}</b></span><span class="a">{shield(a, *ac)}{a}</span></div>')

def shield(name, bg, fg):
    # uygulamadaki gibi: takım renginde kalkan, içinde adın baş harfleri
    ab = "".join(w[0] for w in name.split()[:2]).upper() if " " in name else name[:2].upper()
    return f'<i class="cs" style="background:{bg};color:{fg}">{ab}</i>'

def league(title, count, rows, live=0, stage="", cup=False, flag=""):
    st = f' <small>({stage})</small>' if stage else ""
    cnt = (f'<em>{live} canlı</em> · ' if live else "") + f"{count} maç"
    return f'<div class="lg{" cup" if cup else ""}"><div class="lg-h"><b>{flag}{title} <u>›</u>{st}</b><span>{cnt}</span></div>{rows}</div>'

GS, FB, BJK, TS = ("#C8102E", "#FDB913"), ("#13235B", "#FFED00"), ("#1B1B1B", "#fff"), ("#7A1D2E", "#8FD0F4")
ARS, CHE, LIV, MCI, AVL, EVE = ("#DB0007", "#fff"), ("#034694", "#fff"), ("#C8102E", "#fff"), ("#6CABDD", "#fff"), ("#670E36", "#95BFE5"), ("#003399", "#fff")
BVB, RBL, B04, VFB = ("#FDE100", "#000"), ("#DD0741", "#fff"), ("#E32221", "#000"), ("#E32219", "#fff")
RMA, BAY, INT, BAR = ("#F3F3F3", "#7B5B0F"), ("#DC052D", "#fff"), ("#010E80", "#fff"), ("#A50044", "#FDB913")
phone = f"""
<div class="phone" aria-label="Santra Live uygulamasının ana ekranı">
  <div class="screen app">
    <div class="bar">
      <div class="sb"><span>21:50</span><span class="sbi">
        <svg viewBox="0 0 16 12" width="13" height="10"><path d="M8 11.5 L1 4.2 A10 10 0 0 1 15 4.2 Z" fill="currentColor"/></svg>
        <svg viewBox="0 0 14 12" width="12" height="10"><rect x="0" y="8" width="2.4" height="4" rx=".6" fill="currentColor"/><rect x="3.8" y="5.5" width="2.4" height="6.5" rx=".6" fill="currentColor"/><rect x="7.6" y="3" width="2.4" height="9" rx=".6" fill="currentColor"/><rect x="11.4" y="0" width="2.4" height="12" rx=".6" fill="currentColor"/></svg>
        %84<svg viewBox="0 0 22 12" width="17" height="10"><rect x=".6" y=".6" width="18.8" height="10.8" rx="2.4" fill="none" stroke="currentColor" stroke-width="1.2"/><rect x="2.3" y="2.3" width="13.6" height="7.4" rx="1.2" fill="currentColor"/><rect x="20.2" y="3.8" width="1.6" height="4.4" rx=".7" fill="currentColor"/></svg>
      </span></div>
      <div class="scr-top"><img src="assets/logo.svg" alt=""><b>Santra Live</b>
        <svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><path d="M15.5 14h-.8l-.3-.3A6.5 6.5 0 1 0 14 15.5l.3.3v.8l5 5 1.5-1.5zm-6 0a4.5 4.5 0 1 1 0-9 4.5 4.5 0 0 1 0 9z" fill="currentColor"/></svg>
        <svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><path d="M3 6h18v2H3zm0 5h18v2H3zm0 5h18v2H3z" fill="currentColor"/></svg>
      </div>
    </div>
    <div class="days"><span class="arr">‹</span>
      <div class="day">Pzt<b>30</b></div><div class="day">Sal<b>1 Ara</b></div><div class="day on">Bugün<b>2 Ara</b></div><div class="day">Per<b>3 Ara</b></div><div class="day">Cum<b>4 Ara</b></div>
      <span class="arr">›</span></div>
    <div class="list">
    {league("Türkiye - Süper Lig", 2, match("", "Fenerbahçe", "Trabzonspor", "2 - 1", ms=True, hc=FB, ac=TS) + match("20'", "Galatasaray", "Beşiktaş", "1 - 0", live=True, hc=GS, ac=BJK), live=1, stage="14. hafta", flag="🇹🇷 ")}
    {league("İngiltere - Premier Lig", 3, match("İY", "Arsenal", "Chelsea", "1 - 1", live=True, hc=ARS, ac=CHE) + match("22:00", "Liverpool", "Man City", hc=LIV, ac=MCI) + match("22:00", "Aston Villa", "Everton", hc=AVL, ac=EVE), live=1, stage="13. hafta", flag="🏴󠁧󠁢󠁥󠁮󠁧󠁿 ")}
    {league("Almanya - Bundesliga", 2, match("FT", "Dortmund", "Leipzig", "3 - 2", ms=True, hc=BVB, ac=RBL) + match("21:30", "Leverkusen", "Stuttgart", hc=B04, ac=VFB), stage="13. hafta", flag="🇩🇪 ")}
    {league("Şampiyonlar Ligi", 2, match("23:00", "Real Madrid", "Bayern", hc=RMA, ac=BAY) + match("23:00", "Inter", "Barcelona", hc=INT, ac=BAR), cup=True)}
    </div>
  </div>
</div>"""

# Özellik kartları: her kartın arka planında, kartı tamamen kaplayan vektör çizim (her ekranda keskin)
ART = {
 "live": """<circle cx="230" cy="70" r="16" fill="#E5484D"/><circle cx="230" cy="70" r="34" fill="none" stroke="#E5484D" stroke-width="4" opacity=".55"/><circle cx="230" cy="70" r="56" fill="none" stroke="#E5484D" stroke-width="3" opacity=".3"/><circle cx="230" cy="70" r="80" fill="none" stroke="#E5484D" stroke-width="2" opacity=".15"/>
   <path d="M0 175 L60 175 L80 140 L100 205 L120 120 L140 190 L160 175 L300 175" fill="none" stroke="#7BE0A5" stroke-width="5" stroke-linejoin="round" stroke-linecap="round"/>""",
 "sim": """<g fill="#7BE0A5">""" + "".join(f'<circle cx="{170 + (i * 37) % 120}" cy="{40 + (i * 53) % 160}" r="{2 + (i % 4)}" opacity="{0.25 + (i % 5) * 0.12:.2f}"/>' for i in range(60)) + """</g>
   <circle cx="230" cy="120" r="60" fill="none" stroke="#FFD54F" stroke-width="4"/><circle cx="230" cy="120" r="38" fill="none" stroke="#FFD54F" stroke-width="3" opacity=".7"/><circle cx="230" cy="120" r="12" fill="#FFD54F"/>""",
 "rating": """<g stroke="#7BE0A5" stroke-width="2" opacity=".35"><line x1="20" y1="60" x2="300" y2="60"/><line x1="20" y1="110" x2="300" y2="110"/><line x1="20" y1="160" x2="300" y2="160"/></g>
   <path d="M20 190 L70 165 L110 175 L150 120 L190 135 L230 80 L270 95 L300 50 L300 220 L20 220 Z" fill="#7BE0A5" opacity=".25"/>
   <path d="M20 190 L70 165 L110 175 L150 120 L190 135 L230 80 L270 95 L300 50" fill="none" stroke="#7BE0A5" stroke-width="5" stroke-linejoin="round"/><circle cx="230" cy="80" r="8" fill="#FFD54F"/>""",
 "recs": """<g transform="translate(150 40)"><rect width="140" height="30" rx="8" fill="#7BE0A5" opacity=".55"/><rect y="42" width="115" height="30" rx="8" fill="#7BE0A5" opacity=".42"/><rect y="84" width="95" height="30" rx="8" fill="#7BE0A5" opacity=".3"/><rect y="126" width="70" height="30" rx="8" fill="#7BE0A5" opacity=".2"/>
   <circle cx="-22" cy="15" r="10" fill="#FFD54F"/><path d="M-27 15 l4 4 l8 -9" stroke="#0B4D2C" stroke-width="3" fill="none"/></g>""",
 "table": """<g transform="translate(140 30)">""" + "".join(f'<rect y="{i * 32}" width="160" height="24" rx="6" fill="{"#E5484D" if i in (1, 3) else "#7BE0A5"}" opacity="{0.5 - i * 0.06:.2f}"/>' for i in range(6)) + """
   <path d="M-18 46 l8 -10 l8 10z" fill="#7BE0A5"/><path d="M-18 104 l8 10 l8 -10z" fill="#E5484D"/></g>""",
 "pitch": """<g transform="translate(120 20)" fill="none" stroke="#7BE0A5" stroke-width="4" opacity=".8"><rect width="170" height="190" rx="8"/><line x1="0" y1="95" x2="170" y2="95"/><circle cx="85" cy="95" r="26"/><rect x="45" y="0" width="80" height="34"/><rect x="45" y="156" width="80" height="34"/></g>
   <g fill="#FFD54F"><circle cx="165" cy="70" r="7"/><circle cx="245" cy="70" r="7"/><circle cx="205" cy="160" r="7"/><circle cx="180" cy="135" r="7"/><circle cx="230" cy="135" r="7"/></g>""",
 "forum": """<g transform="translate(130 30)"><path d="M0 12 a12 12 0 0 1 12 -12 h120 a12 12 0 0 1 12 12 v52 a12 12 0 0 1 -12 12 h-90 l-24 20 v-20 h-6 a12 12 0 0 1 -12 -12z" fill="#7BE0A5" opacity=".45"/>
   <path d="M50 102 a12 12 0 0 1 12 -12 h96 a12 12 0 0 1 12 12 v44 a12 12 0 0 1 -12 12 h-6 v18 l-22 -18 h-68 a12 12 0 0 1 -12 -12z" fill="#FFD54F" opacity=".55"/>
   <g fill="#0B4D2C" opacity=".6"><circle cx="45" cy="38" r="6"/><circle cx="72" cy="38" r="6"/><circle cx="99" cy="38" r="6"/></g><path d="M100 128 l6 -8 a7 7 0 0 1 12 6 l-18 16 l-18 -16 a7 7 0 0 1 12 -6z" fill="#E5484D"/></g>""",
 "bell": """<g transform="translate(215 105)"><path d="M-38 30 v-34 a38 38 0 0 1 76 0 v34 l12 14 h-100z" fill="#7BE0A5" opacity=".5"/><circle cy="54" r="10" fill="#FFD54F"/>
   <g fill="none" stroke="#FFD54F" stroke-width="5" stroke-linecap="round" opacity=".8"><path d="M58 -30 a60 60 0 0 1 0 60"/><path d="M76 -44 a80 80 0 0 1 0 88"/><path d="M-58 -30 a60 60 0 0 0 0 60"/><path d="M-76 -44 a80 80 0 0 0 0 88"/></g></g>""",
 "update": """<g transform="translate(220 110)" fill="none" stroke="#7BE0A5" stroke-width="10" stroke-linecap="round"><path d="M-60 -10 A62 62 0 0 1 50 -38"/><path d="M60 10 A62 62 0 0 1 -50 38"/></g>
   <path d="M262 50 l12 26 l-28 -2z" fill="#7BE0A5"/><path d="M178 170 l-12 -26 l28 2z" fill="#7BE0A5"/><path d="M220 82 v38 M204 106 l16 16 l16 -16" stroke="#FFD54F" stroke-width="7" fill="none" stroke-linecap="round" stroke-linejoin="round"/>""",
}

FEATURES = [
  ("live", "Canlı skor, gecikmesiz", "Skorlar 10 saniyede bir yenilenir. Gol olduğu an ekranda kocaman “GOOOL!” yazısı çıkar; kırmızı kart, penaltı ve VAR iptali anında işaretlenir. Sayfayı yenilemene gerek yok."),
  ("bell", "Golü asla kaçırma", "Favori takımlarını seç, gerisini bize bırak. Gol tribün sevinciyle, maç sonu bitiş düdüğüyle telefonuna gelir; ilk 11, kırmızı kart, kaçan penaltı, VAR iptali ve devre arası da."),
  ("sim", "Maç oynanmadan önce", "Her maç, takımların gücü, son istatistikleri, ilk 11'leri ve piyasa beklentisiyle önceden 10.000 kez oynatılır. Tahmin motorumuz sonuç, gol, korner ve kart tahminlerini içgüdüyle değil, hesapla çıkarır."),
  ("recs", "Altın, İdeal, Sürpriz, Joker", "Neredeyse kesin, herkesin bildiği sonuçlar elenir. Kalanların en güçlüleri dört kartta önüne gelir; kartlar birbiriyle hiç çelişmez. Tahminler başlama düdüğüyle kilitlenir, tahmin karnesi her türün isabetini ve son günlerin önerilerini gösterir."),
  ("table", "Canlı puan durumu", "“Bu skorla biterse kaçıncı oluruz?” Tablo maç oynanırken değişir; sahadaki takımlar kırmızı, yer değiştirenler ▲▼ ile görünür."),
  ("rating", "Kim formda, kim düşüşte?", "Lig, Avrupa ve kupa için ayrı tutulan takım reytingleri her maçtan sonra güncellenir. Takım, oyuncu ve teknik direktör sayfalarında formu tek bakışta gör."),
  ("pitch", "Maç merkezi", "Olaylar, istatistikler, oyuncu puanlarıyla sahadaki diziliş, maçın oyuncusu, muhtemel 11'ler, eksikler ve hakemin profili. Bir maç hakkında bilmek istediğin her şey tek sayfada."),
  ("forum", "Forum ve seviyeler", "Maç forumlarını üye olmadan da okursun; ana ekrandaki Forum düğmesi bütün maçların yorumlarını tek akışta toplar. Yorum yazıp beğeni topladıkça seviye atla; seviyen profil fotoğrafının çerçevesinde herkese görünür. Küfür ve spam kendiliğinden engellenir."),
  ("update", "Her yerde aynı hesap", "Favori takımların ve liglerin, engellediğin üyeler ve tema seçimin telefonda ve sitede aynı; birinde değiştirdiğin öbüründe de hemen geçerli olur. Favori takımların maçları listenin en başında."),
]
feat = "".join(
    f'<div class="card feat"><svg class="feat-bg" viewBox="0 0 300 220" preserveAspectRatio="xMidYMid slice" aria-hidden="true">{ART[k]}</svg>'
    f'<div class="feat-tx"><h3>{t}</h3><p>{d}</p></div></div>'
    for k, t, d in FEATURES
)
LEAGUES = [("Süper Lig", "TR"), ("Premier Lig", "ENG"), ("La Liga", "ESP"), ("Bundesliga", "GER"), ("Serie A", "ITA"), ("Ligue 1", "FRA"),
           ("Şampiyonlar Ligi", "UEFA"), ("Avrupa Ligi", "UEFA"), ("Konferans Ligi", "UEFA")]
lg = "".join(f'<span class="league">{n}<small>{c}</small></span>' for n, c in LEAGUES)

APPLE = '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M16.4 12.7c0-2.4 2-3.6 2.1-3.6-1.1-1.7-2.9-1.9-3.5-1.9-1.5-.2-2.9.9-3.7.9-.8 0-1.9-.9-3.2-.8-1.6 0-3.2 1-4 2.4-1.7 3-.4 7.4 1.2 9.8.8 1.2 1.8 2.5 3 2.4 1.2 0 1.7-.8 3.1-.8s1.9.8 3.2.8c1.3 0 2.1-1.2 2.9-2.4.9-1.4 1.3-2.7 1.3-2.8 0 0-2.4-1-2.4-4zM14 5.6c.7-.8 1.1-1.9 1-3-1 0-2.1.7-2.8 1.5-.6.7-1.2 1.8-1 2.9 1 .1 2.1-.6 2.8-1.4z"/></svg>'
ANDROID = '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M17.6 9.5 19.4 6.4a.4.4 0 0 0-.7-.4l-1.8 3.2a11 11 0 0 0-9.8 0L5.3 6a.4.4 0 1 0-.7.4l1.8 3.1A10 10 0 0 0 1.5 17.5h21a10 10 0 0 0-4.9-8zM7 14.8a1 1 0 1 1 0-2 1 1 0 0 1 0 2zm10 0a1 1 0 1 1 0-2 1 1 0 0 1 0 2z"/></svg>'

# İndir: tanıtım sayfası (uygulamanın özellikleri); kurulum adımları kurulum.html'de
page("indir.html", "İndir — Santra Live: Canlı Skor ve Tahminler",
     "Canlı skor, gol anında bildirim ve 10.000 maç simülasyonundan çıkan Altın, İdeal, Sürpriz ve Joker tahminler. Süper Lig, Avrupa'nın 5 büyük ligi ve ikinci ligleri, UEFA kupaları ve yerel kupalar. Android ve iPhone, ücretsiz ve reklamsız.",
f'''
<section class="hero" style="padding:0">
  <div class="wrap">
    <div>
      <h1>Maçı başlamadan <span>oyna.</span></h1>
      <p class="lead">Santra Live her maçı oynanmadan önce 10.000 kez simüle eder ve en güçlü tahminleri <b>Altın</b>, <b>İdeal</b>, <b>Sürpriz</b> ve <b>Joker</b> kartlarıyla önüne koyar; her türün bugüne kadarki isabeti de açıkça yazar. Skor 10 saniyede bir yenilenir, favori takımın gol attığı an telefonuna tribün sesiyle haber gelir.</p>
      <div class="actions">
        <a class="btn primary" href="kurulum-android.html">{ANDROID} Android için indir</a>
        <a class="btn ghost" href="kurulum-iphone.html">{APPLE} iPhone'a ekle</a>
      </div>
      <div class="note">Ücretsiz · Reklamsız · Android 8.0 ve üzeri · iPhone ve iPad'de Safari'den ana ekrana eklenir</div>
    </div>
    {phone}
  </div>
</section>

<section>
  <div class="wrap">
    <div class="kicker">Neden Santra Live</div>
    <h2>Maçı sadece izleme, önceden oku</h2>
    <p class="sub">Sıradan canlı skor uygulamaları ne olduğunu söyler. Santra Live ne olabileceğini de söyler: Süper Lig'den UEFA Şampiyonlar Ligi'ne, takip ettiğin her maç için.</p>
    <div class="grid">{feat}</div>
  </div>
</section>

<section class="alt">
  <div class="wrap">
    <div class="kicker">Nasıl çalışır</div>
    <h2>Veriden tahmine üç adım</h2>
    <p class="sub">Tahminler sezgiyle değil, binlerce maçın verisiyle üretilir. Hiçbir şey saklanmaz: her tahmin başlama düdüğüyle kilitlenir, tutup tutmadığı ✓ / ✗ ile işaretlenir ve tahmin karnesinde görünür.</p>
    <div class="steps">
      <div class="step"><h3>Veri</h3><p>Son sezonların bütün sonuçları; şut, korner, kart ve beklenen gol (xG) verileri günde birkaç kez güncellenir. Maç saati yaklaşınca ilk 11'ler, sakat ve cezalı oyuncular da eklenir.</p></div>
      <div class="step"><h3>Model</h3><p>Her takımın hücum ve savunma gücü reytingiyle birleştirilir; ev sahipliği, son form ve sahaya çıkan kadro da hesaba katılır. Piyasa beklentisiyle harmanlanır; ikisi aynı sonuçta birleşince tahmin "altın" olur.</p></div>
      <div class="step"><h3>Simülasyon</h3><p>Maç 10.000 kez oynatılır. Neredeyse kesin olanlar elenir; en güçlü tahminler kendi kartlarında, kartlar birbiriyle hiç çelişmeden önüne gelir.</p></div>
    </div>
    <p style="margin-top:22px"><a href="nasil-calisir.html">Ayrıntılı anlatım →</a></p>
  </div>
</section>

<section style="padding-top:0">
  <div class="wrap">
    <div class="cta-band">
      <div><h2>Bir sonraki maçı Santra Live'la izle</h2><p>Ücretsiz ve reklamsız, kurulumu bir dakika. Üyelik yalnızca forumda yazmak ve ortak forum için gerekir; maç yorumlarını okumak, favoriler ve bildirimler üyeliksiz de çalışır, giriş yaparsan uygulamada ve sitede aynı.</p></div>
      <a class="btn primary" href="kurulum.html">{DL} Kur</a>
    </div>
  </div>
</section>
''')

# Kurulum: telefona göre ayrı sayfalar. kurulum.html seçici: iPhone / iPad'den girilince kurulum-iphone'a,
# Android'den girilince kurulum-android'e kendiliğinden geçer (eski #iphone / #android bağlantıları da); bilgisayarda seçim gösterilir.
# Videolar tools/site/video/ sahnelerinden (node tools/site/video/record.js).
IOS_JS = "/iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)"

page("kurulum.html", "Android ve iPhone'a kur — Santra Live", "Santra Live'ı Android telefonuna kur ya da iPhone ve iPad'de ana ekrana ekle.",
f'''
<div class="page-head"><div class="wrap"><h1>Santra Live'ı kur</h1><p>Ücretsiz ve reklamsız, kurulum bir dakikadan kısa sürer. Telefonunu seç.</p></div></div>
<div class="prose">
  <div class="os-cards">
    <a class="os-card" href="kurulum-android.html">{ANDROID}<b>Android</b><span>APK'yı indir ve kur</span></a>
    <a class="os-card" href="kurulum-iphone.html">{APPLE}<b>iPhone ve iPad</b><span>Safari'den ana ekrana ekle</span></a>
  </div>
  <h2>Bilgisayarda</h2>
  <p>Bilgisayarda kurulum gerekmez: <a href="index.html">santralive.com</a> maçları, canlı skorları ve tahminleri tarayıcıda gösterir.</p>
</div>
''', head=f'''<script>
(function () {{
  var ios = {IOS_JS}, h = location.hash;
  var to = h === '#iphone' ? 'iphone' : h === '#android' ? 'android' : ios ? 'iphone' : /Android/i.test(navigator.userAgent) ? 'android' : '';
  if (to) location.replace('/kurulum-' + to);
}})();
</script>''')

page("kurulum-android.html", "Android'e kur — Santra Live", "Santra Live'ı Android telefonuna kur: APK'yı indir, izin ver, yükle. Videolu anlatım.",
f'''
<div class="page-head"><div class="wrap"><h1>{ANDROID} Android'e kur</h1><p>Android 8.0 ve üzeri telefonlarda çalışır. Ücretsiz ve reklamsız.</p></div></div>
<div class="prose">
  <p><a class="btn green" href="{APK}">{DL} APK'yı indir (son sürüm)</a></p>
  <p class="muted">Dosya GitHub üzerinden indirilir. Uygulama henüz Google Play'de değil. Menü ve düğme adları telefonun markasına göre biraz farklı olabilir.</p>
  <div class="vid-wrap"><div class="vid-phone and"><video src="assets/android.mp4?v={_v("android.mp4")}" poster="assets/android.jpg?v={_v("android.jpg")}" autoplay muted loop playsinline preload="metadata" aria-label="Android'de Santra Live'ı kurma videosu"></video></div>
  <ol class="vid-steps"><li>Yukarıdaki <b>APK'yı indir</b> düğmesine dokun.</li><li>Chrome “zararlı olabilir” derse <b>Yine de indir</b>'e dokun.</li><li>İndirme bitince altta çıkan <b>Aç</b>'a dokun. <span class="muted">Kaçırdıysan: Dosyalar → İndirilenler → SantraLive.apk.</span></li><li>Telefon izin isterse <b>Ayarlar</b>'a dokun.</li><li><b>Bu kaynağa izin ver</b>'i aç, sonra geri dön.</li><li><b>Yükle</b>'ye dokun.</li><li>Yüklenince <b>Aç</b>'a dokun: Santra Live ana ekranında.</li></ol></div>
  <div class="box warn"><b>Güvenlik uyarısı mı çıktı?</b> Google Play dışından yüklenen uygulamalarda Android bu uyarıyı her zaman gösterir. Santra Live'ı yalnızca bu sayfadan indir.</div>
  <h3>Güncellemeler</h3>
  <p>Yeni bir sürüm çıktığında uygulama açılışta haber verir; <b>Güncelle</b>'ye dokunman yeterli. Sürümlerdeki yenilikleri sağ üstteki <b>☰</b> menüsünden <b>Hakkında</b>'ya dokunarak görebilirsin.</p>
  <p class="muted os-other">iPhone ya da iPad mi kullanıyorsun? <a href="kurulum-iphone.html">iPhone ve iPad'e ekle</a></p>
</div>
''')

page("kurulum-iphone.html", "iPhone ve iPad'e ekle — Santra Live", "App Store gerekmez: Santra Live'ı iPhone ve iPad'de Safari'den ana ekrana ekle. Videolu anlatım.",
f'''
<div class="page-head"><div class="wrap"><h1>{APPLE} iPhone ve iPad'e ekle</h1><p>App Store gerekmez: birkaç dokunuşla Santra Live'ı ana ekranına ekle, kendi simgesiyle tam ekran bir uygulama gibi açılsın.</p></div></div>
<div class="prose">
  <div class="box ios-done" hidden><b>Santra Live zaten ana ekranında.</b> Şu an onu kullanıyorsun; güncellemeler kendiliğinden gelir.</div>
  <p class="ios-away muted" hidden>Bu adımları iPhone'unda ya da iPad'inde <b>santralive.com/kurulum</b> sayfasını Safari'de açarak yap.</p>
  <div class="ios-steps">
  <div class="vid-pick" role="tablist"><button type="button" class="on" data-vid="ios26">iOS 26</button><button type="button" data-vid="ios-eski">Eski iOS (18 ve öncesi)</button></div>
  <div class="vid-wrap"><div class="vid-phone"><video id="ios-vid" src="assets/ios26.mp4?v={_v("ios26.mp4")}" poster="assets/ios26.jpg?v={_v("ios26.jpg")}" autoplay muted loop playsinline preload="metadata" aria-label="iPhone'da Santra Live'ı ana ekrana ekleme videosu"></video></div>
  <ol class="vid-steps" id="vs-ios26"><li>Safari'de alttaki <b>≡</b> düğmesine dokun.</li><li><b>Paylaş</b>'a dokun.</li><li>Aşağı kaydır, <b>Ana Ekrana Ekle</b>'ye dokun.</li><li><b>Web Uygulaması Olarak Aç</b> açık kalsın, <b>Ekle</b>'ye dokun.</li><li>Ana ekrandaki <b>Santra Live</b> simgesine dokun: uygulama gibi tam ekran açılır.</li></ol>
  <ol class="vid-steps" id="vs-ios-eski" hidden><li>Safari'de alttaki <b>Paylaş</b> düğmesine dokun.</li><li>Aşağı kaydır, <b>Ana Ekrana Ekle</b>'ye dokun.</li><li>Sağ üstteki <b>Ekle</b>'ye dokun.</li><li>Ana ekrandaki <b>Santra Live</b> simgesine dokun: uygulama gibi tam ekran açılır.</li></ol></div>
  <p class="muted">Chrome'da da aynı: adres çubuğundaki Paylaş simgesi → Ana Ekrana Ekle.</p>
  </div>
  <div class="box"><b>Ana ekrandaki Santra Live'da</b> maçlar, canlı skorlar, tahminler ve puan durumları var. Hesabına girersen favori takımların, favori liglerin, engellediğin üyeler ve tema seçimin Android uygulamasıyla aynıdır. Gol bildirimleri şimdilik yalnızca Android uygulamasında.</div>
  <p class="muted os-other">Android telefon mu kullanıyorsun? <a href="kurulum-android.html">Android'e kur</a></p>
</div>
<script>
// iPhone anlatım videosu: iOS 26'da ≡ menüsü, eskilerde alttaki Paylaş düğmesi (Safari sürümüne göre kendiliğinden)
(function () {{
  var ios = {IOS_JS};
  var vid = document.getElementById('ios-vid');
  function setVid(k) {{
    document.querySelectorAll('.vid-pick button').forEach(function (b) {{ b.classList.toggle('on', b.getAttribute('data-vid') === k); }});
    ['ios26', 'ios-eski'].forEach(function (x) {{ document.getElementById('vs-' + x).hidden = x !== k; }});
    var src = 'assets/' + k + '.mp4';
    if (vid.getAttribute('src').split('?')[0] !== src) {{ vid.poster = 'assets/' + k + '.jpg'; vid.src = src; vid.play().catch(function () {{}}); }}
  }}
  document.querySelectorAll('.vid-pick button').forEach(function (b) {{ b.addEventListener('click', function () {{ setVid(b.getAttribute('data-vid')); }}); }});
  var vm = navigator.userAgent.match(/Version\\/(\\d+)/);
  if (ios && vm && +vm[1] < 26) setVid('ios-eski');
  var standalone = navigator.standalone === true || (window.matchMedia && matchMedia('(display-mode: standalone)').matches);
  if (ios && standalone) {{ document.querySelector('.ios-done').hidden = false; document.querySelector('.ios-steps').hidden = true; }}
  else if (!ios) document.querySelector('.ios-away').hidden = false;
}})();
</script>
''')

page("nasil-calisir.html", "Nasıl çalışır — Santra Live", "Tahmin motorumuzun yöntemi: reyting, gol modeli, kadro gücü, piyasa beklentisi ve 10.000 maç simülasyonu.",
'''
<div class="page-head"><div class="wrap"><h1>Nasıl çalışır?</h1><p>Tahminleri <b>tahmin motorumuz</b> üretir: istatistiksel modeller, piyasa beklentisi ve maç simülasyonları. İşte adım adım yöntem.</p></div></div>
<div class="prose">
  <h2>1. Veri</h2>
  <p>Süper Lig, Avrupa'nın 5 büyük ligi ve bu ülkelerin ikinci liglerinin son dört sezonuna ait bütün maçlar (skor, şut, isabetli şut, korner, kart, beklenen gol) ile UEFA kupalarının ve yerel kupaların (Türkiye Kupası, FA Cup, Lig Kupası, Kral Kupası, DFB Kupası, İtalya Kupası, Fransa Kupası) son dört sezonu tutulur. Milli takımların Dünya Kupası, Avrupa Şampiyonası, UEFA Uluslar Ligi, Dünya Kupası ve Avrupa Şampiyonası Avrupa elemeleri ile hazırlık maçları da tutulur. Kupa tahminleri son üç sezonla yapılır; daha eskisi geçmiş maçlarda ve ikili rekabette görünür. Veriler günde birkaç kez güncellenir. Maç saati yaklaşınca sakat ve cezalı oyuncular, açıklanan ilk 11'ler ve son piyasa beklentisi 15 dakikada bir eklenir; hata bulunursa uygulama güncellemesi beklemeden düzeltilir.</p>

  <h2>2. Takım reytingleri</h2>
  <p>Her takımın bir <b>reytingi</b> vardır ve her maçtan sonra sonuca göre güncellenir: güçlü rakibi yenen daha çok puan kazanır. Lig maçları, Avrupa kupaları, yerel kupalar ve milli takımlar için reytingler <b>tamamen ayrı</b> tutulur (milli takım tahminlerinde kulüp maçları kullanılmaz). Lige yeni çıkan takımlar daha düşük, üst ligden yeni düşen takımlar ise ikinci ligde daha yüksek bir başlangıç reytingiyle başlar. Yerel kupalarda takımın kupa reytingi ligine göre (üst lig, ikinci lig, alt lig) başlar; iki takımdan biri verisi olmayan bir alt ligdeyse o maç için tahmin yapılmaz.</p>

  <h2>3. Gol modeli</h2>
  <p>Her takımın hücum ve savunma gücü, son maçlara daha çok ağırlık verilerek hesaplanır. Bu güçler ile reyting farkı birleştirilir ve iki takımın <b>beklenen gol</b> sayısı bulunur. İlk 11'ler açıklanınca (açıklanmadıysa muhtemel 11'lerle) sahaya çıkan kadronun gücü de hesaba katılır: eksik bir yıldız oyuncu takımın beklentisini düşürür. Skor olasılıkları, futbolda beraberliklerin biraz daha sık görülmesini de hesaba katan bir Poisson modeliyle hesaplanır.</p>

  <h2>4. Piyasa beklentisi</h2>
  <p>Tahmin motorumuzun hesapladığı olasılıklar maçın kendi piyasa oranlarına oturtulur (kâr payı çıkarılmış maç sonucu, 2,5 gol ve karşılıklı gol; korner toplamında piyasanın payı %70, kart toplamı bütün kart Alt/Üst çizgilerine tamamen piyasadan). Üç sezonluk ölçümde modelimize verilen her pay olasılıkları bozdu: piyasa, son dakika takım haberleri gibi verimize girmemiş bilgileri de taşıyor. Modelimiz ise <b>ikinci görüş</b> olarak çalışır (aşağıda: altın tahmin). Olasılıklar yalnızca tahmin motorumuzda kalır, kullanıcıya gösterilmez.</p>

  <h2>5. 10.000 simülasyon</h2>
  <p>Maç, bu olasılıklarla <b>10.000 kez</b> oynatılır. Maç sonucu, toplam gol, takım golleri, karşılıklı gol, korner ve kart olasılıkları bu simülasyonların sonuçlarından çıkar.</p>

  <h2>6. Tahminler</h2>
  <ul>
    <li>Her maçta yalnızca öne çıkan tahminler kendi kartlarında gösterilir: <b>Altın</b>, <b>İdeal</b>, <b>Sürpriz</b> ve <b>Joker</b>; uygun aday yoksa kart çıkmaz.</li>
    <li>Herkesin bildiği, neredeyse kesin sonuçlar önerilmez: yalnızca piyasa oranı <b>en az 1,50</b> olan seçenekler (piyasanın %67'den az olası gördükleri) değerlendirilir. Piyasa oranı olmayan maçta öneri yapılmaz.</li>
    <li><b>Altın tahmin</b>: piyasa bir sonuca (MS 1, MS 2 ya da 2,5 Üst) en az %60 olasılık veriyor ve piyasaya hiç bakmayan kendi modelimiz (reyting, istatistik, Elo, ilk 11) de aynı sonuca en az o kadar olasılık veriyorsa bu tahmin maçın <b>altın tahmini</b> olur. Çoğu maçta altın tahmin çıkmaz. Geçmiş sezonlarda yaklaşık 3'te 2'si tuttu; piyasanın beklediğinden birkaç puan daha sık.</li>
    <li><b>İdeal tahmin</b>: piyasa oranı <b>en az 1,40</b> olan seçenekler arasında tutması en olası olan. Altın, sürpriz ve joker kartlarından sonra seçilir; onlarla aynı ya da çelişen bir tahmin olamaz. Geçmiş maçlarda yarısından biraz fazlası tuttu.</li>
    <li><b>Sürpriz tahmin</b>: piyasa oranı <b>en az 2,20</b> olan seçenekler (kombineler, takım golleri, korner ve kart dahil) arasında gerçekleşme olasılığı en yüksek olan (en az %30). Risklidir: geçmiş sezonlarda her 5 sürprizden yaklaşık 2'si tuttu.</li>
    <li><b>Joker</b>: aynı seçeneklerden olasılığı %25-30 arasında olanların en olasısı; her 10 jokerden yaklaşık 3'ü tutar. Olasılıklar ölçümde gerçekleşenle örtüştü.</li>
    <li>Kartlar birbiriyle çelişmez (altın tahmin "MS 1" ise joker "beraberlik" olamaz); uygun aday yoksa o kart çıkmaz. Bir maçta hiç kart çıkmayabilir, birkaç kart da çıkabilir: seçim tamamen <b>tahmin motorumuzun</b>. Bir maçta en fazla bir altın, bir ideal, bir sürpriz ve bir joker olur; sıra hep altın, ideal, sürpriz, joker.</li>
    <li>Maçın kendi olasılığı tahmin motorumuzda kalır; kartlarda her türün <b>şimdiye kadarki isabeti</b> açıkça yazar (1 Ocak 2026'dan bu yana biten bütün maçlar, her veri güncellemesinde yenilenir).</li>
    <li>Tahminler maç başlayana kadar güncellenir, başlama düdüğüyle <b>kilitlenir</b> ve bir daha değişmez. Biten maçta bu kilitli tahmin gösterilir, tutup tutmadığı ✓ / ✗ ile işaretlenir; bütün sonuçlar uygulamadaki <b>Tahmin karnesi</b>'nde. Karnede bir türe dokununca son 7 günün ve bugünün önerileri tek tek görünür.</li>
  </ul>

  <h2>7. Canlı maçta</h2>
  <p>Canlı tahminler şimdilik kapalı: maç başlayınca, başlama düdüğünde kilitlenen maç öncesi tahminler gösterilmeye devam eder ve maç bitince tutup tutmadıkları işaretlenir.</p>

  <div class="box warn"><b>Önemli:</b> Futbolda sürpriz her zaman mümkündür. Santra Live'daki tahminler bilgi amaçlıdır; kesin sonuç garantisi vermez ve bahis tavsiyesi değildir. Bahis oynuyorsan yalnızca yasal kuruluşlarla ve kaybetmeyi göze alabileceğin miktarlarla oyna.</div>
</div>
''')

page("forum-kurallari.html", "Forum kuralları ve kullanım koşulları — Santra Live", "Santra Live maç forumlarının kuralları ve uygulamanın kullanım koşulları.",
'''
<div class="page-head"><div class="wrap"><h1>Forum ve kullanım kuralları</h1><p>Santra Live forumu maçı birlikte konuşmak için var. Tuttuğun takım ne olursa olsun burada herkes misafir; birkaç basit kuralla herkes keyifle yazar.</p></div></div>
<div class="prose">
  <h2>Forum kuralları</h2>
  <ol class="rules">
    <li><b>Saygılı ol.</b> Rakip taraftara, oyunculara, hakemlere ve birbirimize hakaret, küfür ve aşağılama yok. Fikre itiraz et, kişiye değil.</li>
    <li><b>Nefret söylemine yer yok.</b> Irk, din, dil, cinsiyet, köken, engellilik ya da memleket üzerinden ayrımcı söz yazılmaz.</li>
    <li><b>Tehdit ve taciz yok.</b> Kimseyi hedef gösterme, ısrarla rahatsız etme, kavgayı başka maça taşıma.</li>
    <li><b>Kişisel bilgi paylaşma.</b> Kimsenin adını, adresini, telefonunu ya da fotoğrafını izni olmadan paylaşma; kendi bilgilerini de yazma.</li>
    <li><b>Reklam ve spam yok.</b> Bağlantı paylaşarak üye toplamak, bahis sitesi ya da kupon tanıtmak, aynı mesajı tekrar tekrar yazmak yasaktır. Kısa sürede çok yorum yazan önce uyarılır, sürerse bir süre yorum yazamaz.</li>
    <li><b>Yanıltma.</b> “Şike”, “garanti maç”, “kesin kazanç” gibi asılsız iddialar ve sahte haberler paylaşılmaz.</li>
    <li><b>Konuda kal.</b> Yorumunu konuştuğun maçın forumuna yaz; siyaset ve futbol dışı tartışmalar forumun konusu değil.</li>
    <li><b>Uygun ad ve fotoğraf.</b> Küfürlü, müstehcen, şiddet içeren ya da başkasını taklit eden kullanıcı adı ve profil fotoğrafı kullanılmaz.</li>
    <li><b>Seviye için hile yok.</b> Puan toplamak için anlamsız yorum yazmak ya da beğeni alışverişi yapmak yasaktır.</li>
    <li><b>Tartışmaya girme, bildir.</b> Kurala aykırı bir şey görürsen yorumun yanındaki <b>⋮</b> menüsünden şikâyet et ya da üyeyi engelle.</li>
  </ol>
  <p>Kurallara uymayan yorumlar kaldırılır; tekrarında ya da ağır ihlalde hesap süreli veya kalıcı olarak engellenir.</p>

  <h2>Üyelik</h2>
  <ul>
    <li>Üye olmak için <b>18 yaşından büyük</b> olmalısın.</li>
    <li>Kullanıcı adın ve profil fotoğrafın (eklediysen) yorumlarında herkese görünür; e-posta adresin diğer üyelere gösterilmez.</li>
    <li>Hesabının güvenliğinden sen sorumlusun; şifreni kimseyle paylaşma.</li>
  </ul>

  <h2>Kullanıcı adı ve profil fotoğrafı</h2>
  <ul>
    <li>Küfürlü, yöneticileri ya da Santra Live'ı taklit eden ve yalnızca bir takım adından oluşan kullanıcı adları (ör. “Fenerbahce”, “RealMadrid”) alınamaz; takım adına sayı ya da başka bir kelime ekleyebilirsin (ör. “fenerbahce1907”).</li>
    <li>Profil fotoğrafı isteğe bağlıdır; <b>Hesabım</b>'dan ekler, değiştirir ya da kaldırırsın. Fotoğraf kare olarak küçültülür ve forumda, seviyenin renginde bir çerçeveyle herkese görünür.</li>
    <li>Yalnızca hakkına sahip olduğun bir fotoğraf yükle: başka birinin fotoğrafı, müstehcen, şiddet içeren, nefret sembolü taşıyan ya da reklam içeren görseller yasaktır.</li>
    <li>Uygunsuz bulunan fotoğraf kaldırılır, uygunsuz kullanıcı adı yöneticiler tarafından “uye123456” biçiminde yeni bir adla değiştirilir.</li>
  </ul>

  <h2>Maç forumları ve ortak forum</h2>
  <p>Her maçın kendi forumu vardır; maç sayfasının <b>Forum</b> sekmesinde yorumları üye olmadan da okuyabilirsin. Bütün maçlara yazılan yorumlar ayrıca ana ekrandaki ve menüdeki <b>Forum</b> sayfasında en yeniden eskiye bir arada görünür; bu ortak forum yalnızca üyelere açıktır, maç adına dokununca o maçın forumu açılır. Yorum yazmak, beğenmek ve yanıtlamak için üyelik gerekir. Foruma ilk girişte kısa bir forum öğreticisi forumu tanıtır ve bu kuralları okutur; kuralları okuyup “Okudum, anladım” demeden yorum yazılamaz. Kurallar ayrıca forumların en üstünde sabittir.</p>
  <p><b>Arka arkaya yorum sınırı:</b> kısa sürede çok fazla yorum yazan üye önce uyarılır (“Kısa sürede çok fazla yorum gönderdin. Böyle devam edersen bir süre yorum yazman kısıtlanacak.”). Hız sınırları: 15 saniyede 4, 1 dakikada 8, 10 dakikada 30 ve 1 saatte 100 yorum. Sınırdan bir önceki yorumda uyarı gelir; sınırdaki yorum yayınlanmaz ve üye bir süre yorum yazamaz. Bu süre her seferinde uzar: 5 dakika, 30 dakika, 3 saat, 24 saat (sonrası hep 24 saat); kısıtlama ekranında bir sonraki sürenin ne kadar olacağı da yazar. Son kısıtlamanın bitişinden her 7 gün geçtikçe süre bir basamak geri iner. Kısıtlama sırasında yorumları okumaya devam edebilirsin.</p>
  <p><b>Aynı mesajı tekrar yazmak:</b> aynı mesaj (büyük / küçük harf, boşluk ve noktalama farkı sayılmaz) tekrar yayınlanmaz. Uzun bir mesaj 24 saat içinde, hangi maçın forumu olursa olsun, yalnızca bir kez yazılabilir; “Gol!” gibi kısa bir mesaj aynı maçın forumunda 5 dakika içinde tekrar yazılamaz ve bir maçın forumunda en fazla 5 kez yazılabilir. 24 saat içinde 3 kez tekrar mesaj gönderen üye de bir süre yorum yazamaz.</p>

  <h2>Üyelik seviyeleri</h2>
  <p>Her üyenin forumda 1 ile 200 arasında bir seviyesi vardır; profil fotoğrafının çerçevesinde numarasıyla herkese görünür, ada dokununca seviye, puan, yorum ve aldığı beğeni sayısı açılır. Yorum yaparak ve beğeni toplayarak seviye atlarsın. Puan: yorum yazdığın her saat 1 puan (bir saatte kaç yorum yazarsan yaz), yorumlarına başka üyelerden gelen her beğeni 1 puan; kendi yorumunu beğenmek, şikâyetle gizlenen ya da silinen yorumlar sayılmaz. Eşikler katlanarak artar: her seviye atlamak bir öncekinden %5 daha fazla puan ister (2. seviye 1 puan, 3. seviye 3, 10. seviye 45, 50. seviye 1.892, 100. seviye 28.482 puan, 200. seviye 3.896.293 puan). Çerçevenin rengi her 20 seviyede değişir. Kendi seviyeni <b>Hesabım → Seviyem</b> bölümünde görürsün.</p>

  <h2>Şikâyet, engelleme ve moderasyon</h2>
  <p>Santra Live'da hakaret, nefret söylemi, taciz, müstehcen ve yasa dışı içeriğe <b>hiçbir şekilde izin verilmez</b>.</p>
  <ul>
    <li><b>Şikâyet et:</b> yorumun yanındaki <b>⋮</b> menüsünden sebebini seçerek bildirirsin: hakaret / küfür, spam / reklam, yanıltıcı ya da zararlı, <b>uygunsuz ad</b>, <b>uygunsuz profil fotoğrafı</b> ya da diğer. Şikâyetler yöneticiler tarafından incelenir.</li>
    <li>Bir yorum <b>3 farklı üye</b> tarafından şikâyet edilirse inceleme beklenmeden otomatik olarak gizlenir. Bir üyenin profil fotoğrafı 3 farklı üye tarafından şikâyet edilirse fotoğraf kendiliğinden kalkar. Ad şikâyetlerini yöneticiler inceler.</li>
    <li><b>Kullanıcıyı engelle:</b> aynı menüden bir üyeyi engellediğinde onun yorumlarını artık görmezsin. Engellenen kişiye bildirilmez; engellediğin üyeleri <b>Hesabım → Engellenenler</b> bölümünde görür, engeli oradan kaldırabilirsin.</li>
    <li>Yaptırımlar ihlalin ağırlığına göre: yorumun gizlenmesi ya da silinmesi, fotoğrafın kaldırılması, adın değiştirilmesi, süreli engel, kalıcı engel. Ağır ya da tekrarlanan ihlallerde hesap uyarı yapılmadan kapatılır.</li>
  </ul>

  <h2>Sorumluluk</h2>
  <p>Santra Live'daki tahminler istatistiksel modellerden üretilir ve bilgi amaçlıdır; bahis tavsiyesi değildir. Uygulamadaki bilgilere dayanarak verdiğin kararların sorumluluğu sana aittir. Forum yorumları yazanların kendi görüşleridir.</p>
  <p class="muted">Bu koşullar zaman zaman güncellenebilir. Son güncelleme: Aralık 2026.</p>
</div>
''')

page("gizlilik.html", "Gizlilik politikası — Santra Live", "Santra Live hangi verileri toplar ve nasıl kullanır.",
'''
<div class="page-head"><div class="wrap"><h1>Gizlilik politikası</h1><p>Hangi bilgileri neden topladığımızı açıkça anlatıyoruz.</p></div></div>
<div class="prose">
  <p>Bu politika Santra Live Android uygulaması (Google Play'den ya da bu siteden indirilen) ve santralive.com için geçerlidir. Veri sorumlusu: Santra Live, <a href="mailto:info@santralive.com">info@santralive.com</a>.</p>

  <h2>Üye olmadan</h2>
  <p>Uygulamayı üye olmadan kullanabilirsin. Bu durumda seni tanımlayan hiçbir bilgi toplanmaz. Uygulama maç verilerini ve canlı skorları indirir; <b>reklam, analiz ya da izleme aracı kullanmaz</b>. Takım ve lig logoları bizim veri depomuzdan (GitHub) yüklenir; siteden indirilen sürüm oyuncu fotoğraflarını (ve depoda bulunmayan logoları) lisanslı veri sağlayıcımızın (API-Football) görsel sunucusundan indirir. Bu sunucular, her internet isteğinde olduğu gibi, cihazının IP adresini görür.</p>

  <h2>Üye olursan</h2>
  <ul>
    <li><b>Kullanıcı adı:</b> yorumlarında herkese görünür.</li>
    <li><b>Profil fotoğrafı (isteğe bağlı):</b> eklersen telefonunda ya da tarayıcında 256 piksel kareye küçültülüp üyelik sunucumuzun dosya deposunda saklanır ve forumda herkese görünür. Kaldırdığında, değiştirdiğinde ya da hesabın silindiğinde dosya da hemen silinir; kurallara aykırı bulunan fotoğraf yöneticiler tarafından ya da 3 farklı üyenin şikâyetiyle kaldırılır ve aynı şekilde silinir.</li>
    <li><b>Yorum sıklığı:</b> spamı önlemek için kısa sürede kaç yorum yazdığın sayılır; sınırı aşarsan ya da aynı mesajı tekrar göndermeye çalışırsan kısıtlama basamağın ve bitiş zamanı saklanır (basamak, son kısıtlamanın bitişinden her 7 günde bir düşer); yayınlanmayan tekrar ve hızlı yorum denemelerinin kaydı 2 gün sonra silinir.</li>
    <li><b>E-posta adresi:</b> yalnızca giriş, hesap onayı, şifre sıfırlama ve hesap silme onayı için kullanılır; diğer üyelere gösterilmez, kimseyle paylaşılmaz, pazarlama e-postası gönderilmez.</li>
    <li><b>Şifre:</b> şifrelenmiş (hash) olarak saklanır; biz dahil kimse göremez.</li>
    <li><b>Yorumlar, beğeniler ve şikâyetler:</b> forumun çalışması için saklanır. Şikâyetleri yalnızca yöneticiler görür.</li>
    <li><b>Üyelik seviyesi:</b> yorum ve aldığın beğeni sayılarından hesaplanır (ayrıca bilgi toplanmaz); seviyen, puanın, yorum ve beğeni sayın ile üyelik başlangıç ayın forumda diğer üyelere görünür.</li>
    <li><b>Engellediğin kullanıcılar:</b> engel listen yalnızca sana gösterilir; engellenen kişiye bildirilmez.</li>
    <li><b>Favori takımlar ve favori maçlar:</b> favoriler için üyelik gerekmez; üye değilsen yalnızca cihazında / tarayıcında tutulur. Giriş yaparsan hangi cihazdan girersen gir aynı listeyi görmen ve bildirimlerini alabilmen için hesabında saklanır (cihazındaki favoriler girişte hesabına eklenir); favori takımlarının yaklaşan maçları da bu amaçla kaydedilir.</li>
    <li><b>Favori ligler, tema seçimi:</b> uygulamayla sitenin aynı kalması için hesabının ayarlarında (son değişiklik zamanıyla) saklanır; üye değilsen yalnızca cihazında / tarayıcında tutulur.</li>
    <li><b>Bildirim jetonu:</b> favori takımlarının ve favori maçlarının ilk 11, maç başladı, gol, kırmızı kart, kaçan penaltı ve sonuç bildirimlerini gönderebilmek için üye cihazının bildirim kimliği (Firebase Cloud Messaging) saklanır; çıkış yaptığında sunucudan silinir. Üye değilsen bildirim kimliğin bizde saklanmaz: cihazın yalnızca izlediği maçın / takımın bildirim konusuna abone olur, sunucuda yalnızca konu adı (ör. maç numarası) ve süresi tutulur, kim olduğun bilinmez.</li>
    <li><b>Kullanım koşulları ve 18 yaş onayı:</b> kayıt sırasında verdiğin onay saklanır.</li>
  </ul>

  <h2>İstek, öneri ve hata bildirimi</h2>
  <p>Bize mesaj gönderirsen mesajın, isteğe bağlı olarak yazdığın e-posta adresi, eklediğin ekran görüntüleri (en fazla 3), uygulama sürümü ve cihaz modeli saklanır. Bunlar yalnızca sorunu anlamak ve sana dönmek için kullanılır; silinmesini istediğinde silinir.</p>

  <h2>Nerede saklanır, kimlerle paylaşılır?</h2>
  <ul>
    <li><b>Supabase:</b> üyelik, forum, favori ve hata bildirimi verileri Avrupa Birliği'ndeki (İrlanda) sunucularda saklanır.</li>
    <li><b>Google Firebase Cloud Messaging:</b> bildirimleri cihazına iletir.</li>
    <li><b>Google Workspace:</b> hesap e-postalarını gönderir.</li>
  </ul>
  <p>Maç verisi, takım logoları ve oyuncu fotoğrafları şu sunuculardan yüklenir; bu sırada cihazının IP adresi teknik olarak bu sunuculara ulaşır (kişisel veri gönderilmez): GitHub (<i>raw.githubusercontent.com</i>, maç verisi, logolar), API-Sports (<i>media.api-sports.io</i>, oyuncu fotoğrafları ve bazı logolar). Sitede yazı tipi için Google Fonts (<i>fonts.googleapis.com</i>) kullanılır.</p>
  <p>Bu hizmetler verileri yalnızca bizim adımıza işler. Verilerini satmayız, reklam için kullanmayız, başka hiçbir üçüncü tarafla paylaşmayız. Bütün bağlantılar şifrelidir (HTTPS). Uygulama oturumunu telefonunda, site tarayıcının yerel depolamasında saklar; çıkış yaptığında silinir. Site ayrıca tema seçimini ve favorilerini (takımlar, maçlar, ligler) tarayıcında tutar; açılış karşılamasının oturumda bir kez gösterilmesi için oturum depolamasına tek bir işaret yazar. Çerez kullanılmaz.</p>

  <h2>Hesabını ve verilerini silme</h2>
  <p>Hesabını uygulamada <b>Hesabım → Hesabımı sil</b> düğmesinden ya da <a href="hesap-sil.html">hesap silme sayfasından</a> kendin silebilirsin. E-postana gelen bağlantıyla onayladıktan 7 gün sonra hesabın; kullanıcı adın, e-posta adresin, yorumların, beğenilerin, şikâyetlerin, engel listen, favorilerin, bildirim jetonun, profil fotoğrafın, hata bildirimlerin (ekleriyle) ve yorum sıklığı kaydın kalıcı olarak silinir. Bu 7 gün içinde vazgeçebilirsin. Giriş yapamıyorsan kayıtlı e-posta adresinden <a href="mailto:info@santralive.com">info@santralive.com</a> adresine yazman yeterli.</p>

  <h2>Çocuklar</h2>
  <p>Santra Live 18 yaş ve üstü kullanıcılar içindir; 18 yaşından küçüklerin üye olmasına izin verilmez ve bilerek veri toplanmaz.</p>

  <h2>Hakların</h2>
  <p>6698 sayılı Kişisel Verilerin Korunması Kanunu (KVKK) ve Avrupa Birliği Genel Veri Koruma Tüzüğü (GDPR) kapsamında verilerine erişme, düzeltilmesini, taşınmasını ya da silinmesini isteme hakkın vardır. Bunun için <a href="mailto:info@santralive.com">info@santralive.com</a> adresine yaz; en geç 30 gün içinde yanıt veririz.</p>
  <p>Bu politika değişirse güncel hâli bu sayfada yayınlanır.</p>
  <p class="muted">Son güncelleme: Aralık 2026.</p>
</div>
''')

page("iletisim.html", "İletişim — Santra Live", "Santra Live ile iletişim: istek, öneri ve hata bildirimi.", '''
<div class="page-head"><div class="wrap"><h1>İletişim</h1><p>İstek, öneri, hata bildirimi ya da hesap işlemleri için bize yaz.</p></div></div>
<div class="prose">
  <div class="grid">
    <div class="card"><div class="ic">✉️</div><h3>E-posta</h3><p><a href="mailto:info@santralive.com">info@santralive.com</a></p></div>
    <div class="card"><div class="ic">🗑️</div><h3>Hesap silme</h3><p><a href="hesap.html">Hesabım</a> sayfasından ya da uygulamada Hesabım bölümünden hesabını kendin silebilirsin.</p></div>
  </div>
  <h2 id="hata">İstek, Öneri ve Hata Bildir</h2>
  <p class="muted">İsteğini, önerini ya da gördüğün hatayı yaz (hata ise hangi ekranda ve hangi maçta gördüğünü de ekle). Uygulamada da ☰ menüsünden <b>Destek → Hata bildir</b>'i kullanabilirsin.</p>
  <div id="msg" class="msg hidden"></div>
  <form id="f-bug" class="form" style="max-width:none">
    <label>Mesajın<textarea id="b-body" maxlength="3000" required minlength="5"></textarea></label>
    <label>E-posta (isteğe bağlı, dönüş için)<input id="b-contact" type="email" maxlength="200"></label>
    <label>Fotoğraf (isteğe bağlı, en fazla 3 — ekran görüntüsü gibi)<input id="b-files" type="file" accept="image/*" multiple></label>
    <div id="b-thumbs" class="row"></div>
    <div class="row"><button class="btn green" type="submit">Gönder</button></div>
  </form>
</div>
''', SB + '''
<script>
(function () {
  var S = SANTRA, el = S.el;
  S.client.auth.getSession().then(function (r) { var s = r.data.session; if (s && !el('b-contact').value) el('b-contact').value = s.user.email; });
  // fotoğraflar tarayıcıda küçültülür (en uzun kenar 1600 px, JPEG)
  var photos = [];
  function shrink(file) {
    return new Promise(function (ok, bad) {
      var img = new Image(), url = URL.createObjectURL(file);
      img.onload = function () {
        var k = Math.min(1, 1600 / Math.max(img.width, img.height)), c = document.createElement('canvas');
        c.width = Math.max(1, Math.round(img.width * k)); c.height = Math.max(1, Math.round(img.height * k));
        c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
        URL.revokeObjectURL(url);
        c.toBlob(function (b) { b ? ok(b) : bad(new Error('blob')); }, 'image/jpeg', 0.82);
      };
      img.onerror = function () { URL.revokeObjectURL(url); bad(new Error('img')); };
      img.src = url;
    });
  }
  function thumbs() {
    var box = el('b-thumbs'); box.innerHTML = '';
    photos.forEach(function (b, i) {
      var w = document.createElement('div'); w.style.cssText = 'position:relative;width:72px;height:72px';
      var im = document.createElement('img'); im.src = URL.createObjectURL(b); im.style.cssText = 'width:72px;height:72px;object-fit:cover;border-radius:10px';
      var x = document.createElement('button'); x.type = 'button'; x.textContent = '✕';
      x.style.cssText = 'position:absolute;top:2px;right:2px;width:22px;height:22px;border-radius:50%;border:0;background:#000a;color:#fff;cursor:pointer';
      x.onclick = function () { photos.splice(i, 1); thumbs(); };
      w.appendChild(im); w.appendChild(x); box.appendChild(w);
    });
  }
  function uuid() {
    if (window.crypto && crypto.randomUUID) return crypto.randomUUID();
    var b = new Uint8Array(16); crypto.getRandomValues(b); b[6] = (b[6] & 15) | 64; b[8] = (b[8] & 63) | 128;
    var h = Array.prototype.map.call(b, function (x) { return (x + 256).toString(16).slice(1); }).join('');
    return h.slice(0, 8) + '-' + h.slice(8, 12) + '-' + h.slice(12, 16) + '-' + h.slice(16, 20) + '-' + h.slice(20);
  }
  el('b-files').onchange = async function () {
    var files = Array.prototype.slice.call(this.files || []), skipped = 0, failed = 0;
    for (var i = 0; i < files.length; i++) {
      if (photos.length >= 3) { skipped++; continue; }
      try { photos.push(await shrink(files[i])); } catch (e) { failed++; }
    }
    this.value = ''; thumbs();
    var m = el('msg');
    if (skipped || failed) { m.textContent = (skipped ? 'En fazla 3 fotoğraf eklenebilir. ' : '') + (failed ? 'Bazı dosyalar açılamadı (desteklenmeyen biçim olabilir).' : ''); m.className = 'msg err'; }
  };
  el('f-bug').onsubmit = async function (e) {
    e.preventDefault();
    var m = el('msg'), body = el('b-body').value.trim(), btn = this.querySelector('button[type=submit]');
    if (body.length < 5) { m.textContent = 'Lütfen sorunu biraz daha ayrıntılı yaz.'; m.className = 'msg err'; return; }
    btn.disabled = true; btn.textContent = 'Gönderiliyor…';
    var form = this;
    try {
      var day = new Date().toISOString().slice(0, 10).replace(/-/g, ''), paths = [];
      for (var i = 0; i < photos.length; i++) {
        var path = day + '/' + uuid() + '.jpg';
        var up = await S.client.storage.from('hata-ekleri').upload(path, photos[i], { contentType: 'image/jpeg' });
        if (up.error) { m.textContent = 'Fotoğraf yüklenemedi: ' + S.tr(up.error); m.className = 'msg err'; return; }
        paths.push(path);
      }
      var r = await S.client.from('bug_reports').insert({ body: body, contact: el('b-contact').value.trim() || null, source: 'web', device: navigator.userAgent.slice(0, 120), attachments: paths });
      if (r.error) { m.textContent = S.tr(r.error); m.className = 'msg err'; return; }
      form.reset(); photos = []; thumbs(); m.textContent = 'Mesajın alındı, teşekkürler!'; m.className = 'msg ok';
    } catch (err) {
      m.textContent = 'Gönderilemedi, tekrar dene.'; m.className = 'msg err';
    } finally {
      btn.disabled = false; btn.textContent = 'Gönder';
    }
  };

})();
</script>''')

page("404.html", "Sayfa bulunamadı — Santra Live", "Sayfa bulunamadı.",
'''
<div class="page-head"><div class="wrap"><h1>Ofsayt! 🚩</h1><p>Aradığın sayfa bulunamadı.</p></div></div>
<div class="prose"><p><a class="btn green" href="index.html">Ana sayfaya dön</a></p></div>
''', head='<base href="/">\n')
print("ok")

# ---------------- Hesabım ----------------
ACC_COMMON = """
  function fmt(t) { return new Date(t).toLocaleString('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Istanbul' }); }
  function countdown(id, endIso) {
    clearInterval(window._cd); var box = el(id); if (!box) return; box.textContent = '';
    if (!endIso) return;
    var end = new Date(endIso).getTime();
    var tick = function () {
      var ms = Math.max(0, end - Date.now()), d = Math.floor(ms / 864e5), h = Math.floor(ms / 36e5) % 24, m = Math.floor(ms / 6e4) % 60, sn = Math.floor(ms / 1e3) % 60;
      box.textContent = 'Kalan süre: ' + d + ' gün ' + String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0') + ':' + String(sn).padStart(2, '0');
    };
    tick(); window._cd = setInterval(tick, 1000);
  }
  // yönetici bilgisi üst menüdeki Yönetim düğmesi için tarayıcıda saklanır
  async function syncAdmin() {
    var a = await sb.rpc('is_admin');
    try { localStorage.setItem('santra-admin', a.data === true ? '1' : '0'); } catch (e) {}
    if (window.SANTRA_NAV) SANTRA_NAV();
    return a.data === true;
  }
  function msg(t, ok) { var m = el('msg'); m.textContent = t; m.className = 'msg ' + (ok ? 'ok' : 'err'); window.scrollTo({ top: 0, behavior: 'smooth' }); }
  function clear() { el('msg').className = 'msg hidden'; }
  function busy(form, on) { form.querySelectorAll('button').forEach(function (b) { b.disabled = on; }); }
"""

page("hesap.html", "Hesabım — Santra Live", "Santra Live hesabına giriş yap, üye ol ya da hesabını yönet.", """
<div class="page-head"><div class="wrap"><h1>Hesabım</h1><p>Uygulamadaki hesabınla aynı. Buradan giriş yapabilir, üye olabilir ve hesabını yönetebilirsin.</p></div></div>
<div class="prose">
  <p id="loading" class="muted">Yükleniyor…</p>
  <div id="msg" class="msg hidden"></div>

  <div id="guest" class="hidden">
    <div class="tabs"><button id="t-login" class="on" type="button">Giriş yap</button><button id="t-signup" type="button">Kayıt ol</button></div>
    <form id="f-login" class="form">
      <label>E-posta<input id="l-email" type="email" autocomplete="email" required></label>
      <label>Şifre<input id="l-pw" type="password" autocomplete="current-password" required></label>
      <div class="row"><button class="btn green" type="submit">Giriş yap</button>
        <a href="#" id="forgot">Şifremi unuttum</a><a href="#" id="resend" class="hidden">Onay e-postasını tekrar gönder</a></div>
    </form>
    <form id="f-signup" class="form hidden">
      <label>Kullanıcı adı <span class="note">(3-20 karakter: harf, rakam, nokta, alt çizgi — yorumlarda görünür)</span><input id="s-user" maxlength="20" autocomplete="username" required></label>
      <label>E-posta <span class="note">(onay bağlantısı gönderilir, başka üyelere gösterilmez)</span><input id="s-email" type="email" autocomplete="email" required></label>
      <label>Şifre <span class="note">(en az 6 karakter)</span><input id="s-pw" type="password" autocomplete="new-password" required minlength="6"></label>
      <label>Şifre (tekrar)<input id="s-pw2" type="password" autocomplete="new-password" required minlength="6"></label>
      <div id="age" class="ask hidden"><b>18 yaşından büyük müsün?</b>
        <div class="row" style="margin-top:10px"><button id="age-yes" class="btn green small" type="button">Evet</button><button id="age-no" class="btn ghost small" type="button">Hayır</button></div></div>
      <div class="row"><button id="s-btn" class="btn green" type="submit">Kayıt ol</button></div>
      <p class="note">Kayıt olarak <a href="forum-kurallari.html">forum kurallarını</a> ve <a href="gizlilik.html">gizlilik politikasını</a> kabul etmiş olursun.</p>
    </form>
  </div>

  <div id="member" class="hidden">
    <div class="card" style="margin-bottom:18px"><h3 id="m-user"></h3><p id="m-email"></p></div>
    <div id="m-ban" class="msg err hidden" style="margin-bottom:14px"></div>
    <div id="m-del" class="msg err hidden" style="margin-bottom:14px"><span id="m-del-text"></span>
      <div id="m-del-count" style="font-size:22px;font-weight:800;margin-top:6px;font-variant-numeric:tabular-nums"></div>
      <div style="margin-top:8px"><a href="hesap-sil.html" style="color:inherit;font-weight:700">Ayrıntılar ve vazgeçme →</a></div></div>
    <div class="grid" style="grid-template-columns:repeat(auto-fit,minmax(200px,1fr))">
      <a class="card" href="yorumlarim.html" style="text-decoration:none;color:inherit"><div class="ic">💬</div><h3>Yorumlarım</h3><p>Maç forumlarına yazdığın yorumları gör, yerinde aç ya da sil.</p></a>
      <a class="card" href="sifre.html" style="text-decoration:none;color:inherit"><div class="ic">🔑</div><h3>Şifremi değiştir</h3><p>Mevcut şifrenle yeni bir şifre belirle.</p></a>
      <a class="card" href="hesap-sil.html" style="text-decoration:none;color:inherit"><div class="ic">🗑️</div><h3>Hesabımı sil</h3><p>E-posta onayıyla, 7 gün bekleme süreli silme.</p></a>
      <a class="card" href="iletisim.html#hata" style="text-decoration:none;color:inherit"><div class="ic">💡</div><h3>İstek, Öneri ve Hata Bildir</h3><p>İsteğini, önerini ya da gördüğün bir sorunu bize yaz.</p></a>
    </div>
    <p style="margin-top:22px"><button id="logout" class="btn ghost" type="button">Çıkış yap</button></p>
  </div>
</div>
""", SB + """
<script>
(function () {
  var S = SANTRA, sb = S.client, el = S.el, show = S.show;
  var REDIRECT = 'https://santralive.com/onay.html';
""" + ACC_COMMON + """
  function tab(signup) {
    el('t-login').classList.toggle('on', !signup); el('t-signup').classList.toggle('on', signup);
    show('f-login', !signup); show('f-signup', signup); clear();
  }
  el('t-login').onclick = function () { tab(false); };
  el('t-signup').onclick = function () { tab(true); };
  if (location.hash === '#kayit') tab(true);
  window.addEventListener('hashchange', function () { if (location.hash === '#kayit') tab(true); if (location.hash === '#giris') tab(false); });

  async function render() {
    var s = (await sb.auth.getSession()).data.session;
    show('loading', false);
    show('guest', !s); show('member', !!s);
    if (!s) { try { localStorage.removeItem('santra-admin'); } catch (e) {} if (window.SANTRA_NAV) SANTRA_NAV(); return; }
    var u = s.user;
    el('m-user').textContent = (u.user_metadata && u.user_metadata.username) || u.email.split('@')[0];
    el('m-email').textContent = u.email;
    syncAdmin();
    var st = await sb.rpc('my_account_status');
    var x = st.data && st.data[0];
    var ban = x && x.banned_until, del = x && (x.delete_scheduled_for || x.delete_requested_at);
    if (ban) {
      // "Küfürlü yorum nedeniyle hesabın … tarihine kadar engellendi." (uygulama ve mobil siteyle aynı)
      var why = String(x.ban_reason || '').trim().replace(/[\\s.!?]+$/, '');
      el('m-ban').textContent = (why ? why + ' nedeniyle hesabın ' : 'Hesabın ') + (/^infinity/.test(ban) || new Date(ban).getFullYear() > 9000 ? 'kalıcı olarak engellendi.' : fmt(ban) + ' tarihine kadar engellendi.') + ' Bu sürede yorum yazamaz, beğenemez ve şikâyet edemezsin.';
    }
    show('m-ban', !!ban);
    // süreli engelde üye kalan süresini görür (uygulamayla aynı); süre dolunca uyarı kalkar
    clearInterval(window._bcd);
    if (ban && !(/^infinity/.test(ban) || new Date(ban).getFullYear() > 9000)) {
      var bEnd = new Date(ban).getTime(), bBox = el('m-ban').appendChild(document.createElement('div'));
      bBox.style.cssText = 'font-size:20px;font-weight:800;margin-top:6px;font-variant-numeric:tabular-nums';
      var bTick = function () {
        var ms = Math.max(0, bEnd - Date.now()), d = Math.floor(ms / 864e5), h = Math.floor(ms / 36e5) % 24, m = Math.floor(ms / 6e4) % 60, sn = Math.floor(ms / 1e3) % 60;
        bBox.textContent = 'Kalan süre: ' + d + ' gün ' + String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0') + ':' + String(sn).padStart(2, '0');
        if (!ms) { clearInterval(window._bcd); show('m-ban', false); }
      };
      bTick(); window._bcd = setInterval(bTick, 1000);
    }
    if (del) el('m-del-text').textContent = x.delete_scheduled_for ? 'Hesabın ' + fmt(x.delete_scheduled_for) + ' tarihinde kalıcı olarak silinecek.' : 'Hesap silme isteğin e-posta onayı bekliyor.';
    show('m-del', !!del);
    countdown('m-del-count', x && x.delete_scheduled_for);
  }

  el('f-login').onsubmit = async function (e) {
    e.preventDefault(); clear(); busy(this, true);
    var email = el('l-email').value.trim().toLowerCase();
    var r = await sb.auth.signInWithPassword({ email: email, password: el('l-pw').value });
    busy(this, false);
    if (r.error) { msg(S.tr(r.error)); show('resend', /not confirmed/i.test(r.error.message || '') || r.error.code === 'email_not_confirmed'); return; }
    el('l-pw').value = ''; render();
  };
  el('forgot').onclick = async function (e) {
    e.preventDefault();
    var email = el('l-email').value.trim().toLowerCase();
    if (!/^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$/.test(email)) { msg('Şifreni sıfırlamak için önce e-posta adresini yaz.'); return; }
    var r = await sb.auth.resetPasswordForEmail(email, { redirectTo: REDIRECT });
    if (r.error) msg(S.tr(r.error)); else msg('Şifre sıfırlama bağlantısı ' + email + ' adresine gönderildi (hesap varsa).', true);
  };
  el('resend').onclick = async function (e) {
    e.preventDefault();
    var email = el('l-email').value.trim().toLowerCase();
    var r = await sb.auth.resend({ type: 'signup', email: email, options: { emailRedirectTo: REDIRECT } });
    if (r.error) msg(S.tr(r.error)); else msg('Onay e-postası ' + email + ' adresine yeniden gönderildi.', true);
  };

  el('f-signup').onsubmit = function (e) {
    e.preventDefault(); clear();
    var u = el('s-user').value.trim();
    if (!/^[A-Za-z0-9_.]{3,20}$/.test(u)) return msg('Kullanıcı adı 3-20 karakter olmalı; yalnızca harf (Türkçe karakter hariç), rakam, nokta ve alt çizgi.');
    if (el('s-pw').value.length < 6) return msg('Şifre en az 6 karakter olmalı.');
    if (el('s-pw').value !== el('s-pw2').value) return msg('Şifreler aynı değil.');
    show('age', true); show('s-btn', false);
  };
  el('age-no').onclick = function () { show('age', false); show('s-btn', true); msg('Üye olmak için 18 yaşından büyük olmalısın.'); };
  el('age-yes').onclick = async function () {
    var f = el('f-signup'); busy(f, true);
    var u = el('s-user').value.trim(), email = el('s-email').value.trim().toLowerCase();
    // kullanıcı adı denetimi (supabase/forum_v47.sql username_check; sunucuda yoksa eski "alınmış mı" sorusu)
    var chk = await sb.rpc('username_check', { u: u }), why = chk.data;
    if (chk.error) { var free = await sb.rpc('username_available', { u: u }); why = free.data === false ? 'taken' : null; }
    var bad = { taken: 'Bu kullanıcı adı alınmış.', team: 'Yalnızca takım adından oluşan kullanıcı adı alınamaz.',
      profane: 'Bu kullanıcı adı uygun değil.', reserved: 'Bu kullanıcı adı alınamaz.' }[why];
    if (bad) { busy(f, false); show('age', false); show('s-btn', true); return msg(bad); }
    var r = await sb.auth.signUp({ email: email, password: el('s-pw').value,
      options: { data: { username: u, adult: true }, emailRedirectTo: REDIRECT } });
    busy(f, false); show('age', false); show('s-btn', true);
    if (r.error) return msg(S.tr(r.error));
    if (r.data.session) { render(); return msg('Hoş geldin ' + u + '!', true); }
    f.reset(); tab(false); el('l-email').value = email;
    msg('Onay bağlantısı ' + email + ' adresine gönderildi. E-postadaki bağlantıya dokunduktan sonra giriş yapabilirsin. Gelmezse spam klasörüne bak.', true);
  };
  // yalnızca bu tarayıcıdan çıkış (uygulamadaki ve diğer cihazlardaki oturumlar açık kalır)
  el('logout').onclick = async function () { await sb.auth.signOut({ scope: 'local' }); clear(); render(); };
  render();
})();
</script>""")

# ---------------- Şifremi değiştir ----------------
page("sifre.html", "Şifremi değiştir — Santra Live", "Santra Live hesabının şifresini değiştir.", """
<div class="page-head"><div class="wrap"><h1>Şifremi değiştir</h1><p>Mevcut şifrenle yeni bir şifre belirle. Şifreni hatırlamıyorsan giriş ekranındaki "Şifremi unuttum"u kullan.</p></div></div>
<div class="prose">
  <p><a href="hesap.html">← Hesabım</a></p>
  <p id="loading" class="muted">Yükleniyor…</p>
  <div id="msg" class="msg hidden"></div>
  <div id="need" class="hidden empty"><i><svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 12a4.5 4.5 0 1 0 0-9 4.5 4.5 0 0 0 0 9zm0 2.2c-3.6 0-7.5 1.8-7.5 4.3V21h15v-2.5c0-2.5-3.9-4.3-7.5-4.3z"/></svg></i><b>Önce giriş yap</b><p>Bu sayfa hesabına bağlı; görmek için giriş yapman gerekiyor.</p><a class="btn green small-btn" href="hesap.html#giris">Giriş yap</a></div>
  <form id="f-pw" class="form hidden">
    <label>Mevcut şifre<input id="p-cur" type="password" autocomplete="current-password" required></label>
    <label>Yeni şifre <span class="note">(en az 6 karakter)</span><input id="p-new" type="password" autocomplete="new-password" required minlength="6"></label>
    <label>Yeni şifre (tekrar)<input id="p-new2" type="password" autocomplete="new-password" required minlength="6"></label>
    <div class="row"><button class="btn green" type="submit">Kaydet</button></div>
  </form>
</div>
""", SB + """
<script>
(function () {
  var S = SANTRA, sb = S.client, el = S.el, show = S.show;
""" + ACC_COMMON + """
  sb.auth.getSession().then(function (r) { var s = r.data.session; show('loading', false); show('need', !s); show('f-pw', !!s); });
  el('f-pw').onsubmit = async function (e) {
    e.preventDefault(); clear();
    var n1 = el('p-new').value, n2 = el('p-new2').value, cur = el('p-cur').value;
    if (n1.length < 6) return msg('Yeni şifre en az 6 karakter olmalı.');
    if (n1 !== n2) return msg('Yeni şifreler aynı değil.');
    if (n1 === cur) return msg('Yeni şifre eskisiyle aynı olamaz.');
    busy(this, true);
    var s = (await sb.auth.getSession()).data.session;
    if (!s) { busy(this, false); return msg('Oturumun sona erdi, yeniden giriş yap.'); }
    var v = await sb.auth.signInWithPassword({ email: s.user.email, password: cur });
    if (v.error) { busy(this, false); return msg(/invalid/i.test(v.error.message) ? 'Mevcut şifre yanlış.' : S.tr(v.error)); }
    var r = await sb.auth.updateUser({ password: n1 });
    busy(this, false);
    if (r.error) return msg(S.tr(r.error));
    this.reset(); msg('Şifren değiştirildi.', true);
  };
})();
</script>""")

# ---------------- Yorumlarım ----------------
page("yorumlarim.html", "Yorumlarım — Santra Live", "Santra Live maç forumlarına yazdığın yorumlar.", """
<div class="page-head"><div class="wrap"><h1>Yorumlarım</h1><p>Maç forumlarına yazdığın bütün yorumlar. "Yerinde gör" ile yorumu maçın forumundaki yerinde görebilir, istemediğini silebilirsin.</p></div></div>
<div class="prose">
  <p><a href="hesap.html">← Hesabım</a></p>
  <p id="loading" class="muted">Yükleniyor…</p>
  <div id="msg" class="msg hidden"></div>
  <div id="need" class="hidden empty"><i><svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 12a4.5 4.5 0 1 0 0-9 4.5 4.5 0 0 0 0 9zm0 2.2c-3.6 0-7.5 1.8-7.5 4.3V21h15v-2.5c0-2.5-3.9-4.3-7.5-4.3z"/></svg></i><b>Önce giriş yap</b><p>Bu sayfa hesabına bağlı; görmek için giriş yapman gerekiyor.</p><a class="btn green small-btn" href="hesap.html#giris">Giriş yap</a></div>
  <p id="count" class="muted hidden"></p>
  <div id="mine"></div>
</div>
<style>
.myc{border:1px solid var(--line);border-radius:14px;padding:14px 16px;margin:0 0 12px;background:var(--surface)}
.myc h3{margin:0;font-size:16px}.myc .meta{font-size:12.5px;color:var(--muted);margin:2px 0 8px}
.myc small{color:var(--muted)}
.myc .body{white-space:pre-wrap;word-break:break-word;margin:6px 0 10px}
.myc .tag{display:inline-block;font-size:11.5px;font-weight:700;border-radius:6px;padding:1px 7px;margin-right:6px}
.myc .tag.r{background:color-mix(in srgb,var(--g1) 20%,transparent);color:var(--accent)}.myc .tag.h{background:color-mix(in srgb,var(--red) 22%,transparent);color:var(--red)}
.myc .acts{display:flex;gap:8px;justify-content:flex-end;flex-wrap:wrap}
.myc .acts .btn:not(.danger){background:var(--surface2);color:var(--text)}
.thread{margin:4px 0 12px;padding:10px 12px;border-radius:12px;background:var(--surface2)}
.thread .c{padding:8px 10px;border-radius:10px;margin:6px 0;background:var(--surface)}
.thread .c.rep{margin-left:22px}.thread .c.me{outline:2px solid var(--spark);background:color-mix(in srgb,var(--spark) 12%,var(--surface))}
.thread .c b{font-size:13px}.thread .c small{color:var(--muted);margin-left:6px}.thread .c p{margin:4px 0 0;white-space:pre-wrap;word-break:break-word}
</style>
""", SB + """
<script>
(function () {
  var S = SANTRA, sb = S.client, el = S.el, show = S.show, esc = S.esc;
  var COMP = __COMP_NAMES__;
  var list = [], me = null;
  function msg(t, ok) { var m = el('msg'); m.textContent = t; m.className = 'msg' + (ok ? '' : ' err'); show('msg', !!t); }
  function title(key) {
    var p = key.split('|');
    return { teams: [p[2], p[3]].filter(Boolean).join(' – '), comp: (COMP[p[0]] || p[0]) + (p[1] ? ' • ' + p[1] + ' sezonu' : '') };
  }
  function render() {
    el('count').textContent = list.length ? list.length + ' yorum' : '';
    show('count', list.length > 0);
    if (!list.length) { el('mine').innerHTML = '<p class="note">Henüz yorum yazmadın. Maçların forumuna uygulamadan yorum yazabilirsin.</p>'; return; }
    el('mine').innerHTML = list.map(function (c) {
      var t = title(c.match_key), likes = (c.comment_likes && c.comment_likes[0] && c.comment_likes[0].count) || 0;
      return '<div class="myc" id="c' + c.id + '"><h3>' + esc(t.teams) + '</h3><div class="meta">' + esc(t.comp) + '</div>' +
        '<div>' + (c.parent_id ? '<span class="tag r">↪ Yanıt</span>' : '') + (c.hidden ? '<span class="tag h">Şikâyetler nedeniyle gizlendi</span>' : '') +
        '<small class="muted">' + esc(S.when(c.created_at)) + (likes ? ' • ♥ ' + likes : '') + '</small></div>' +
        '<p class="body">' + esc(c.body) + '</p><div class="th"></div>' +
        '<div class="acts"><button class="btn small" data-v="' + c.id + '" type="button">Yerinde gör</button>' +
        '<button class="btn small danger" data-d="' + c.id + '" type="button">Sil</button></div></div>';
    }).join('');
  }
  async function load() {
    var r = await sb.from('comments').select('id,match_key,body,created_at,parent_id,hidden,comment_likes(count)')
      .eq('user_id', me).order('created_at', { ascending: false }).limit(1000);
    show('loading', false);
    if (r.error) return msg(S.tr(r.error));
    list = r.data || []; render();
  }
  // yorumu forumdaki yerinde göster: ait olduğu konu (ana yorum + yanıtlar), yorum vurgulu
  async function thread(c, box, btn) {
    if (box.innerHTML) { box.innerHTML = ''; btn.textContent = 'Yerinde gör'; return; }
    btn.disabled = true;
    var rootId = c.parent_id || c.id;
    // yalnızca bu konu (ana yorum + yanıtları) ve forumdaki toplam yorum sayısı
    var res = await Promise.all([
      sb.from('comments').select('id,username,body,created_at,parent_id,hidden')
        .eq('match_key', c.match_key).or('id.eq.' + rootId + ',parent_id.eq.' + rootId).order('created_at', { ascending: true }).limit(500),
      sb.from('comments').select('id', { count: 'exact', head: true }).eq('match_key', c.match_key)
    ]);
    btn.disabled = false;
    var r = res[0];
    if (r.error) return msg(S.tr(r.error));
    var th = r.data || [], total = res[1].count;
    if (!th.length) th = [c];
    box.innerHTML = '<div class="thread"><div class="note" style="margin:0 0 4px">Maç forumunda' + (total != null ? ' (' + total + ' yorum)' : '') + ' bu konu:</div>' + th.map(function (x) {
      return '<div class="c' + (x.parent_id ? ' rep' : '') + (x.id === c.id ? ' me' : '') + '"><b>' + esc(x.username || 'Ben') + '</b><small>' + esc(S.when(x.created_at)) + '</small><p>' + esc(x.body) + '</p></div>';
    }).join('') + '<div class="note" style="margin-top:6px">Forumun tamamı uygulamada maçın Forum sekmesinde.</div></div>';
    btn.textContent = 'Gizle';
  }
  el('mine').onclick = async function (e) {
    var v = e.target.closest('[data-v]'), d = e.target.closest('[data-d]');
    if (v) {
      var c = list.find(function (x) { return String(x.id) === v.dataset.v; });
      if (c) thread(c, el('c' + c.id).querySelector('.th'), v);
    }
    if (d) {
      var c2 = list.find(function (x) { return String(x.id) === d.dataset.d; });
      if (!c2) return;
      if (!confirm(c2.parent_id ? 'Bu yanıt kalıcı olarak silinecek.' : 'Bu yorum ve altındaki yanıtlar kalıcı olarak silinecek.')) return;
      d.disabled = true;
      var r = await sb.from('comments').delete().eq('id', c2.id);
      if (r.error) { d.disabled = false; return msg(S.tr(r.error)); }
      list = list.filter(function (x) { return x.id !== c2.id && x.parent_id !== c2.id; });
      msg('Yorum silindi.', true); render();
    }
  };
  sb.auth.getSession().then(function (r) {
    var s = r.data.session;
    if (!s) { show('loading', false); show('need', true); return; }
    me = s.user.id; load();
  });
})();
</script>""")

# ---------------- Hesabımı sil ----------------
page("hesap-sil.html", "Hesabımı sil — Santra Live", "Santra Live hesabını sil.", """
<div class="page-head"><div class="wrap"><h1>Hesabımı sil</h1><p>E-postana bir onay bağlantısı gönderilir. Onaylarsan hesabın 7 gün sonra silinir; bu sürede istediğin zaman vazgeçebilirsin.</p></div></div>
<div class="prose">
  <p><a href="hesap.html">← Hesabım</a></p>
  <p id="loading" class="muted">Yükleniyor…</p>
  <div id="msg" class="msg hidden"></div>
  <div id="need" class="hidden empty"><i><svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 12a4.5 4.5 0 1 0 0-9 4.5 4.5 0 0 0 0 9zm0 2.2c-3.6 0-7.5 1.8-7.5 4.3V21h15v-2.5c0-2.5-3.9-4.3-7.5-4.3z"/></svg></i><b>Önce giriş yap</b><p>Bu sayfa hesabına bağlı; görmek için giriş yapman gerekiyor.</p><a class="btn green small-btn" href="hesap.html#giris">Giriş yap</a></div>
  <div id="state" class="msg err hidden"><span id="state-text"></span>
    <div id="count" style="font-size:28px;font-weight:800;margin-top:8px;font-variant-numeric:tabular-nums"></div>
    <div style="margin-top:12px"><button id="cancel" class="btn small" type="button" style="background:#fff;color:#0B4D2C">Silmekten vazgeç</button></div></div>
  <div id="req" class="hidden">
    <p class="muted">Hesabın, bütün yorumların, beğenilerin, şikâyetlerin, profil fotoğrafın ve hata bildirimlerin kalıcı olarak silinir. Onay e-postasındaki bağlantı 1 saat geçerlidir.</p>
    <form id="f-del" class="form">
      <label>Onaylamak için şifren<input id="d-pw" type="password" autocomplete="current-password" required></label>
      <div class="row"><button class="btn danger" type="submit">Onay e-postası gönder</button></div>
    </form>
  </div>
</div>
""", SB + """
<script>
(function () {
  var S = SANTRA, sb = S.client, el = S.el, show = S.show;
  var REDIRECT = 'https://santralive.com/onay.html';
""" + ACC_COMMON + """
  async function render() {
    var s = (await sb.auth.getSession()).data.session;
    show('loading', false); show('need', !s);
    if (!s) { show('state', false); show('req', false); return; }
    var st = await sb.rpc('my_account_status');
    var x = st.data && st.data[0], del = x && (x.delete_scheduled_for || x.delete_requested_at);
    show('state', !!del); show('req', !del);
    if (del) el('state-text').textContent = x.delete_scheduled_for ? 'Hesabın ' + fmt(x.delete_scheduled_for) + ' tarihinde kalıcı olarak silinecek.'
      : 'Hesap silme isteğin e-posta onayı bekliyor. E-postadaki "Hesap silmeyi onayla" bağlantısına 1 saat içinde dokunmazsan hesabın silinmez.';
    countdown('count', x && x.delete_scheduled_for);
  }
  el('cancel').onclick = async function () {
    var r = await sb.rpc('cancel_account_deletion');
    if (r.error) return msg(S.tr(r.error));
    msg('Hesap silme işlemi iptal edildi.', true); render();
  };
  el('f-del').onsubmit = async function (e) {
    e.preventDefault(); clear(); busy(this, true);
    var s = (await sb.auth.getSession()).data.session;
    if (!s) { busy(this, false); return msg('Oturumun sona erdi, yeniden giriş yap.'); }
    var v = await sb.auth.signInWithPassword({ email: s.user.email, password: el('d-pw').value });
    if (v.error) { busy(this, false); return msg(/invalid/i.test(v.error.message) ? 'Şifre yanlış.' : S.tr(v.error)); }
    var r = await sb.rpc('request_account_deletion');
    if (r.error) { busy(this, false); return msg(S.tr(r.error)); }
    var o = await sb.auth.signInWithOtp({ email: s.user.email, options: { shouldCreateUser: false, emailRedirectTo: REDIRECT } });
    busy(this, false);
    if (o.error) return msg(S.tr(o.error));
    this.reset(); render();
    msg('Onay bağlantısı ' + s.user.email + ' adresine gönderildi. Bağlantıya dokunduğunda hesabın 7 gün sonra silinmek üzere planlanır.', true);
  };
  render();
})();
</script>""")

# ---------------- Bülten (uygulamayla aynı veri: veri deposundaki bulletin/*.json + sunucudaki canlı skor) ----------------
page("index.html", "Santra Live — Canlı Skor ve Tahminler", "Günün maçları, canlı skorlar ve tahminler: Süper Lig, Avrupa'nın üst ve ikinci ligleri, UEFA kupaları ve yerel kupalar.", """
<h1 class="sr-only">Maçlar, canlı skorlar ve tahminler</h1>
<div class="daystrip"><div class="wrap"><button type="button" class="dayarr" id="dprev" aria-label="Önceki gün">‹</button><div id="dates" class="datebar"></div><button type="button" class="dayarr" id="dnext" aria-label="Sonraki gün">›</button></div></div>
<div class="wrap bwrap" style="padding-top:14px;padding-bottom:56px;max-width:820px">
  <div id="list"><p class="note">Yükleniyor…</p></div>
  <p id="foot" class="note"></p>
</div>
""", """
<script>
(function () {
  // telefonda uygulama kabuğu (docs/assets/m) çalışır, bu masaüstü listesi değil
  if (document.documentElement.classList.contains('mapp')) { window.SANTRA_OWN_LIVE = true; return; }
  // canlı yoklamayı bülten kendisi yapar: ortak gol betiği ayrıca yoklamaz
  window.SANTRA_OWN_LIVE = true;
  var BASE = 'https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/data/bulletin/';
  var TREC = null;
  var TZ = 'Europe/Istanbul';
  var closed = {}, open = {};
  // maç bağlantısı (#YYYY-MM-DD/<anahtar>): açılacak maç, kısa vurgu ve "Bağlantı kopyalandı" notu
  var animK = null, animC = null, flipC = null, pendingK = null, scrollK = null, flashK = null, flashUntil = 0, copiedK = null, missK = false;
  var REDUCE = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;
  // sayfa her açılışta ilk hâliyle gelir: kapatılan lig grupları ve açılan maçlar saklanmaz.
  // Yenilemede adresteki maç / gün de bırakılır (paylaşılan bağlantı ilk açılışta yine o maçı açar).
  try { localStorage.removeItem('bulten-kapali'); } catch (e) {}
  (function () {
    var reload = false;
    try { var nv = performance.getEntriesByType('navigation')[0]; reload = nv ? nv.type === 'reload' : (performance.navigation && performance.navigation.type === 1); } catch (e) {}
    if (!reload) return;
    if (location.hash) history.replaceState(null, '', location.pathname + location.search);
    if ('scrollRestoration' in history) history.scrollRestoration = 'manual';
    window.scrollTo(0, 0);
  })();
  function ymd(d) { return d.toLocaleDateString('en-CA', { timeZone: TZ }); }
  var today = ymd(new Date()), sel = null, index = null, day = null, live = {}, timer = null, armed = false, updated = null;
  // dün başlayıp henüz bitmemiş maçlar bugünün listesinde de görünür (bitince yalnızca başladığı günde kalır)
  var carry = [];
  // gün kendiliğinden seçildi (adreste / tıklamayla seçilmedi): dünün maçları bitince bugüne geçilir
  var autoSel = false;
  function yesterday() { var d = new Date(today + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() - 1); return d.toISOString().slice(0, 10); }
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  // "1 Ocak 2026'dan": isabet sayacının başladığı gün; yılın ayrılma eki okunuşuna göre (2024'ten, 2026'dan, 2027'den)
  function sinceText(s) {
    var d = /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/.test(s || '') ? s : '2026-01-01', y = +d.slice(0, 4);
    var w = y % 10 ? ['', 'bir', 'iki', 'üç', 'dört', 'beş', 'altı', 'yedi', 'sekiz', 'dokuz'][y % 10]
      : y % 100 ? ['', 'on', 'yirmi', 'otuz', 'kırk', 'elli', 'altmış', 'yetmiş', 'seksen', 'doksan'][Math.floor(y / 10) % 10] : 'bin';
    var v = w.replace(/[^aeıioöuü]/g, '').slice(-1), back = /[aıou]/.test(v), hard = /[çfhkpsşt]$/.test(w);
    var mo = ['Ocak', 'Şubat', 'Mart', 'Nisan', 'Mayıs', 'Haziran', 'Temmuz', 'Ağustos', 'Eylül', 'Ekim', 'Kasım', 'Aralık'][+d.slice(5, 7) - 1];
    return +d.slice(8, 10) + ' ' + mo + ' ' + y + "'" + (hard ? 't' : 'd') + (back ? 'a' : 'e') + 'n';
  }


  // dünün bitmemiş maçı (uygulamada MainViewModel.bulletinDay): sürüyor (başlayalı en fazla 4 saat) ya da
  // başlayalı 3 saat olmamış ve bittiği / ertelendiği görülmemiş
  function unfinished(m) {
    if (m.played || m.timeTbd) return false;
    var L = live[m.key], s = L && L.state, age = Date.now() - new Date(m.kickoff).getTime();
    if (s === 'post' || s === 'off') return false;
    return age >= 0 && age < (s === 'in' ? 4 : 3) * 3600e3;
  }
  function plainDay(ds) { return ds.indexOf(today) >= 0 ? today : (ds.filter(function (d) { return d > today; })[0] || ds[ds.length - 1]); }
  // gün seçilmemişken açılan gün (kullanıcı kuralı): dünün bütün maçları bitmeden yeni güne geçilmez
  async function autoDay(ds) {
    var y = yesterday(), d = plainDay(ds);
    if (fallback || Date.now() - Date.parse(today + 'T00:00:00+03:00') >= 4 * 3600e3 || ds.indexOf(y) < 0) return d;
    try { var j = await getJson(BASE + y + '.json'); return (j.matches || []).some(unfinished) ? y : d; } catch (e) { return d; }
  }

  async function getJson(u) { var r = await fetch(u + '?t=' + Math.floor(Date.now() / 60000)); if (!r.ok) throw new Error(r.status); return r.json(); }

  // uygulamadaki gibi: gün şeridinin iki yanında önceki / sonraki gün okları
  function goDay(step) {
    if (!index) return;
    var i = index.days.findIndex(function (d) { return d.date === sel; }), d = index.days[i + step];
    if (!d) return;
    sel = d.date; autoSel = false; open = {}; pendingK = null; missK = false; location.hash = sel; dates(); loadDay();
  }
  // gün şeridi üst çubuğun hemen altında sabit kalır (üst çubuğun yüksekliği ekrana göre değişir)
  function topH() { var t = document.querySelector('.top'); if (t) document.documentElement.style.setProperty('--top-h', t.offsetHeight + 'px'); }
  topH(); window.addEventListener('resize', topH);
  document.getElementById('dprev').onclick = function () { goDay(-1); };
  document.getElementById('dnext').onclick = function () { goDay(1); };
  function dates() {
    var box = document.getElementById('dates'); box.innerHTML = '';
    var di = index.days.findIndex(function (d) { return d.date === sel; });
    document.getElementById('dprev').disabled = di <= 0;
    document.getElementById('dnext').disabled = di < 0 || di >= index.days.length - 1;
    index.days.forEach(function (d) {
      var dt = new Date(d.date + 'T12:00:00Z');
      var b = document.createElement('button');
      b.type = 'button';
      b.className = d.date === sel ? 'on' : '';
      if (d.date === sel) b.setAttribute('aria-current', 'date');
      var wd = d.date === today ? 'Bugün' : dt.toLocaleDateString('tr-TR', { weekday: 'short', timeZone: 'UTC' });
      b.innerHTML = esc(wd) + '<b>' + esc(dt.toLocaleDateString('tr-TR', { day: 'numeric', month: 'short', timeZone: 'UTC' })) + '</b>';
      b.onclick = function () { sel = d.date; autoSel = false; open = {}; pendingK = null; missK = false; location.hash = sel; dates(); loadDay(); };
      box.appendChild(b);
      if (d.date === sel) setTimeout(function () { b.scrollIntoView({ inline: 'center', block: 'nearest' }); }, 0);
    });
  }

  // canlı skor: Santra Live sunucusundaki tablo (sunucu lisanslı kaynaktan, API-Football'dan, herkes için tek yoklama yapar).
  // Maçlar bültendeki takım kimlikleriyle (ha / aa) eşleşir; kimliği bilinmeyen takımda ad benzerliği denenir.
  var lastLive = 0;
  var SB_URL = 'https://pvthsrzrurautohnwhnn.supabase.co', SB_KEY = 'sb_publishable_l12kiNmhEIgm8R8c6f3iIw_ArDiXGBJ';
  var NOT_PLAYED = /^(PST|CANC|ABD|AWD|WO|TBD)$/;
  function setLive(k, x) {
    lastFetch[k] = Date.now();
    var st = String(x.status || '').toUpperCase(), off = NOT_PLAYED.test(st);
    var clock = st === 'HT' ? 'İY' : st === 'BT' ? 'Ara' : st === 'P' ? 'Pen.' :
      x.elapsed != null ? x.elapsed + "'" + (x.extra > 0 ? '+' + x.extra + "'" : '') : 'Canlı';
    live[k] = { state: off ? 'off' : x.state, el: x.elapsed, hs: x.home_score, as: x.away_score, clock: clock,
      hst: x.home_stats || null, ast: x.away_stats || null, evs: x.events == null ? null : x.events,
      et: x.state === 'post' && /^(AET|PEN)$/.test(st), ph: x.pen_home, pa: x.pen_away,
      endedAt: x.ended_at ? Date.parse(x.ended_at) : null };
  }
  // gol: maç ekranda görünüyorsa (satırı ya da açık tabelası) efekt orada (skordan konfeti, sayı büyür, GOL! rozeti);
  // görünmüyorsa alttan küçük skor tabelası (ortak betik: SantraGoal)
  var gfx = {}, giAt = {};
  function onScreen(k) {
    var el = document.querySelector('.fx[data-k="' + (window.CSS && CSS.escape ? CSS.escape(k) : k) + '"]');
    if (!el) return false;
    var r = el.getBoundingClientRect();
    return r.height > 0 && r.bottom > 0 && r.top < (window.innerHeight || document.documentElement.clientHeight);
  }
  // kırmızı kart / penaltı kararı: yalnızca ekrandaki satırda / tabelada efekt (alttan tabela çıkmaz)
  function alertFx(m, home, kind, player) {
    if (!onScreen(m.key)) return;
    var at = Date.now();
    gfx[m.key] = { at: at, home: home, kind: kind, player: player };
    setTimeout(function () { if (gfx[m.key] && gfx[m.key].at === at) { delete gfx[m.key]; render(); } }, fxMs(kind) + 100);
  }
  // VAR'ın verdiği, henüz kullanılmamış penaltı (uygulamadaki pendingPenalty gibi): true ev sahibi, false deplasman, null yok
  function pendPen(evs) {
    // Kural: "Penalty confirmed" kararından sonra gelen ilk yeni olay (gol, kaçan penaltı, kart, değişiklik) penaltının
    // kullanıldığını gösterir; yazı kalkar. Tek istisna: penaltıya sebep olan faul için rakibe aynı dakikada gösterilen kart.
    // Aynı takımın aynı ya da sonraki dakikadaki golü listede karardan önce yazılmışsa da penaltı kullanılmış sayılır.
    var p = null, pm = -1, pi = -1, list = evs || [];
    function mn(e) { var x = /^(\\d+)'?(?:\\+(\\d+))?/.exec(String(e.m || '')); return x ? +x[1] + (x[2] ? +x[2] / 100 : 0) : -1; }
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
  }
  function goalToast(m, home) {
    if (onScreen(m.key)) {
      var at = Date.now();
      gfx[m.key] = { at: at, home: home };
      setTimeout(function () { if (gfx[m.key] && gfx[m.key].at === at) { delete gfx[m.key]; render(); } }, SantraGoal.MS + 100);
      return;
    }
    SantraGoal.show(goalInfo(m, home, {
      onClick: function () { open[m.key] = true; closed[m.comp] = false; scrollK = flashK = m.key; flashUntil = Date.now() + 2200; render(); }
    }));
  }
  function goalInfo(m, home, extra) {
    var L = live[m.key] || {}, o = {
      comp: m.comp, compTitle: m.compTitle, home: m.home, away: m.away,
      homeLogo: m.homeLogo || TLOGO[m.homeRaw], awayLogo: m.awayLogo || TLOGO[m.awayRaw], homeRaw: m.homeRaw, awayRaw: m.awayRaw,
      hs: L.hs, as: L.as, clock: L.clock, homeScored: home, scorer: SantraGoal.scorerOf(L.evs, home)
    };
    for (var k in extra || {}) o[k] = extra[k];
    return o;
  }
  // satırdaki / tabeladaki gol efekti (yeniden çizimde canlandırma kaldığı yerden sürer)
  // kırmızı kart yalnızca büyük yazı kadar sürer
  function fxMs() { return SantraGoal.MS + 100; }
  function fxOf(k) { var g = gfx[k]; return g && Date.now() - g.at < fxMs(g.kind) ? g : null; }
  // canlı maçta tarafın kırmızı kartları: adın yanında sabit simge (iki ve fazlasında içinde sayı)
  function redBadge(m, home) {
    var L = live[m.key];
    var n = L && L.evs && (L.state === 'in' || L.state === 'post') ? L.evs.filter(function (e) { return e.k === 'kirmizi' && !!e.h === home; }).length : 0;
    return n ? '<i class="rcd' + (n > 1 ? ' n' : '') + '" role="img" aria-label="' + (n > 1 ? n + ' kırmızı kart' : 'Kırmızı kart') + '">' + (n > 1 ? n : '') + '</i>' : '';
  }
  function goalCard(m, g, compact) { return SantraGoal.overlay(goalInfo(m, g.home, { kind: g.kind, player: g.player }), compact, Date.now() - g.at); }
  // ad benzerliği (uygulamadaki LiveMatcher gibi): ortak kelimeler, 4 harflik ön ek yeter
  var STOP = { fc: 1, cf: 1, ac: 1, as: 1, sc: 1, afc: 1, cd: 1, ud: 1, ss: 1, us: 1, club: 1, de: 1, the: 1, sv: 1, vfb: 1, vfl: 1, tsg: 1, rc: 1, ogc: 1, stade: 1, olympique: 1, calcio: 1, sk: 1, fk: 1, '1': 1 };
  function toks(s) {
    return String(s || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/ı/g, 'i').replace(/[^a-z0-9 ]/g, ' ')
      .split(' ').filter(function (t) { return t && !STOP[t]; });
  }
  function sim(a, b) {
    var ta = toks(a), tb = toks(b);
    if (!ta.length || !tb.length) return 0;
    var hit = ta.filter(function (t) { return tb.some(function (u) { return u === t || (Math.min(u.length, t.length) >= 4 && (u.slice(0, 4) === t.slice(0, 4))); }); }).length;
    return hit / Math.min(ta.length, tb.length);
  }
  function findRow(m, rows) {
    var ko = new Date(m.kickoff).getTime(), best = null, bs = 0;
    rows.forEach(function (x) {
      if (x.comp !== m.comp) return;
      var gap = Math.abs(new Date(x.kickoff).getTime() - ko);
      if (m.ha && m.aa && x.home_id === m.ha && x.away_id === m.aa && gap <= 2 * 864e5) { best = x; bs = 9; return; }
      if (gap > 3 * 3600e3) return;
      var sh = Math.max(sim(x.home_name, m.homeRaw), sim(x.home_name, m.home)), sa = Math.max(sim(x.away_name, m.awayRaw), sim(x.away_name, m.away));
      if (sh >= 0.4 && sa >= 0.4 && sh + sa > bs) { best = x; bs = sh + sa; }
    });
    return best;
  }
  function dayShift(d, n) { var t = new Date(d + 'T12:00:00Z'); t.setUTCDate(t.getUTCDate() + n); return t.toISOString().slice(0, 10); }
  // ne sıklıkla: biten maç bitişten sonraki 10 dk her turda, 2 saate kadar 30 dk'da bir, sonra 4 saatte bir;
  // 2 günden eski maçlar için hiç veri alınmaz (olduğu gibi kalır)
  var lastFetch = {};
  function due(m, now) {
    var ko = new Date(m.kickoff).getTime(), L = live[m.key];
    if (now - ko > 48 * 3600e3) return false;
    // veride sonucu olan maç: istatistikleri (korner, kart) için bir kez alınır
    if (m.played) return !L;
    // başlamamış maç: başlamasına 15 dakika kalana dek sorulmaz (sekme açık kaldıkça boşuna istek gitmesin)
    if (!L || L.state !== 'post') return (L && L.state === 'in') || ko - now < 15 * 60e3;
    var age = now - (L.endedAt || ko + 115 * 60e3), last = lastFetch[m.key] || 0;
    if (age < 10 * 60e3) return true;
    return now - last >= (age < 2 * 3600e3 ? 30 * 60e3 : 4 * 3600e3);
  }
  // Canlı satırlar: ilk yoklamada hepsi, sonrakilerde yalnızca o zamandan beri değişen maçlar istenir (sunucudaki changed_at);
  // çoğu yoklamanın yanıtı boş liste olur. 3 dakikada bir bütün liste yeniden alınır.
  var LIVE_COLS = 'id,comp,state,status,elapsed,extra,home_id,away_id,home_name,away_name,home_score,away_score,pen_home,pen_away,kickoff,events,home_stats,away_stats,ended_at';
  var snap = null, deltaOk = true;
  async function liveRows(q) {
    var now = Date.now(), url = SB_URL + '/rest/v1/live_fx_v?select=' + LIVE_COLS;
    var opt = { headers: { apikey: SB_KEY }, cache: 'no-store' };
    if (deltaOk && snap && snap.q === q && snap.mark && now - snap.at < 180e3) {
      var since = new Date(Date.parse(snap.mark) - 20e3).toISOString();
      var d = await fetch(url + ',changed_at' + q + '&changed_at=gt.' + encodeURIComponent(since), opt);
      if (!d.ok) return null;
      (await d.json()).forEach(function (x) {
        snap.rows[x.id] = x;
        if (x.changed_at && Date.parse(x.changed_at) > Date.parse(snap.mark)) snap.mark = x.changed_at;
      });
      return Object.keys(snap.rows).map(function (k) { return snap.rows[k]; });
    }
    var r = await fetch(url + (deltaOk ? ',changed_at' : '') + q, opt);
    // sunucuda changed_at sütunu yoksa (veritabanı güncellemesi uygulanmadıysa) her seferinde bütün liste alınır
    if (r.status === 400 && deltaOk) { deltaOk = false; r = await fetch(url + q, opt); }
    if (!r.ok) return null;
    var rows = await r.json();
    if (deltaOk) {
      var m = null, by = {};
      rows.forEach(function (x) { by[x.id] = x; if (x.changed_at && (!m || Date.parse(x.changed_at) > Date.parse(m))) m = x.changed_at; });
      snap = { q: q, rows: by, mark: m, at: now };
    }
    return rows;
  }
  // sekme arka plandayken olan gol / kart / penaltı efekt olarak gösterilmez: dönüşteki ilk yoklama yalnızca skorları günceller
  var fxQuiet = document.hidden;
  async function refreshLive(gen) {
    var now = Date.now(), quiet = fxQuiet || document.hidden;
    var ms = day.matches.concat(carry).filter(function (m) { return due(m, now); });
    if (!ms.length) return;
    var comps = {}, days = {};
    ms.forEach(function (m) { comps[m.comp] = 1; var d = ymd(new Date(m.kickoff)); days[d] = days[dayShift(d, -1)] = days[dayShift(d, 1)] = 1; });
    var rows = await liveRows('&comp=in.(' + Object.keys(comps).sort().join(',') + ')&day=in.(' + Object.keys(days).sort().join(',') + ')');
    if (!rows) return;
    ms.forEach(function (m) {
      var x = findRow(m, rows); if (!x) return;
      var o = live[m.key];
      setLive(m.key, x);
      // gol: skor bir önceki yoklamaya göre arttıysa alttan küçük skor tabelası (uygulamadaki gibi)
      var n = live[m.key];
      if (!quiet && o && o.state === 'in' && n.state === 'in' && o.hs != null && n.hs != null) {
        var gis = function (l) { return l.filter(function (e) { return e.k === 'var' && String(e.d || '').toLowerCase().indexOf('goal cancelled') >= 0; }); };
        var gside = o.evs && o.evs.length && n.evs && gis(n.evs).length > gis(o.evs).length ? !!gis(n.evs).slice(-1)[0].h
          : +n.hs < +o.hs ? true : +n.as < +o.as ? false : null;
        if (+n.hs > +o.hs) goalToast(m, true); else if (+n.as > +o.as) goalToast(m, false);
        // VAR golü iptal etti ("GOL İPTAL!"): olay listesindeki karar ya da skorun düşmesi; aynı maçta 3 dakikada bir kez
        else if (gside !== null && Date.now() - (giAt[m.key] || 0) > 180000) { giAt[m.key] = Date.now(); alertFx(m, gside, 'gi'); }
        else if (o.evs && n.evs) {
          // yeni kırmızı kart, penaltı kararı ya da kaçan penaltı: ekrandaysa satırda / tabelada "KIRMIZI KART!" / "PENALTI!" / "PENALTI KAÇTI!"
          var reds = function (l) { return l.filter(function (e) { return e.k === 'kirmizi'; }); };
          var kps = function (l) { return l.filter(function (e) { return e.k === 'kp'; }); };
          var pis = function (l) { return l.filter(function (e) { return e.k === 'var' && String(e.d || '').toLowerCase().indexOf('penalty cancelled') >= 0; }); };
          var rb = reds(o.evs), ra = reds(n.evs), pb = pendPen(o.evs), pa = pendPen(n.evs), kb = kps(o.evs), ka = kps(n.evs), ib = pis(o.evs), ia = pis(n.evs);
          if (ra.length > rb.length) { var r = ra[ra.length - 1]; alertFx(m, !!r.h, 'red', r.p); }
          else if (ka.length > kb.length) { var x = ka[ka.length - 1]; alertFx(m, !!x.h, 'kp', x.p); }
          else if (ia.length > ib.length) alertFx(m, !!ia[ia.length - 1].h, 'pi');
          else if (pa !== null && pb === null) alertFx(m, pa, 'pen');
        }
      }
    });
    if (gen === undefined || gen === G) lastLive = Date.now();
    if (!document.hidden) fxQuiet = false;
  }

  // uygulamadaki gibi: kart sayısında ikinci sarıdan kırmızı görenin ilk sarısı sayılmaz (football-data kuralı)
  function cardsOf(evs, home) {
    var mine = evs.filter(function (e) { return !!e.h === home; });
    var reds = mine.filter(function (e) { return e.k === 'kirmizi'; }), yel = mine.filter(function (e) { return e.k === 'sari'; });
    var second = reds.filter(function (r) { return r.p && yel.some(function (y) { return y.p === r.p; }); }).length;
    return yel.length + reds.length - second;
  }
  // olayın dakikası 90 ve öncesi mi ("90'+3'" sayılır, "105'" sayılmaz)
  function in90(e) { var b = parseInt(String(e.m || ''), 10); return isNaN(b) || b <= 90; }
  // tahmin tuttu mu: veride sonucu yoksa (ör. korner / kart henüz işlenmemişse) maç sonu canlı veriden değerlendirilir.
  // Tahminler 90 dakikaya göredir: uzatmaya giden maçta skor ve kartlar 90. dakikaya kadarki olaylardan, korner değerlendirilmez.
  function judgeRec(r, m) {
    if (r.hit === true || r.hit === false) return r.hit;
    if (!r.t) return null;
    var L = live[m.key], done = L && L.state === 'post', v = null;
    var evs = done ? (L.et ? (L.evs || []).filter(in90) : (L.evs || [])) : [];
    var isGoal = function (e) { return e.k === 'gol' || e.k === 'pen' || e.k === 'kk'; };
    if (r.kind === 'GOALS') {
      if (m.played && !(done && L.et)) v = [m.hg, m.ag];
      else if (done && L.et && L.evs != null) v = [evs.filter(function (e) { return isGoal(e) && e.h; }).length, evs.filter(function (e) { return isGoal(e) && !e.h; }).length];
      else if (done) v = [+L.hs, +L.as];
    }
    else if (done && !L.et && r.kind === 'CORNERS' && L.hst && L.ast) v = [parseInt(L.hst['Corner Kicks'] || 0, 10), parseInt(L.ast['Corner Kicks'] || 0, 10)];
    else if (done && r.kind === 'CARDS' && L.evs != null) v = [cardsOf(evs, true), cardsOf(evs, false)];
    if (!v || isNaN(v[0]) || isNaN(v[1])) return null;
    var n = r.kind === 'GOALS' ? 10 : 30, idx = Math.min(v[0], n - 1) * n + Math.min(v[1], n - 1);
    var nib = parseInt(r.t.charAt(idx >> 2), 16);
    return isNaN(nib) ? null : ((nib >> (3 - (idx & 3))) & 1) === 1;
  }

  function row(m, ctx) {
    var L = live[m.key];
    var isLive = L && L.state === 'in', done = m.played || (L && L.state === 'post');
    var hs = m.played ? m.hg : (L && (isLive || done) ? +L.hs : null), as = m.played ? m.ag : (L && (isLive || done) ? +L.as : null);
    var t = L && L.state === 'off' ? 'Ertelendi' : isLive ? L.clock : done ? 'MS' : (m.timeTbd ? '' : new Date(m.kickoff).toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit', timeZone: TZ }));
    // skor iki parça: masaüstünde "1 - 2", mobilde takımların hizasında alt alta
    var g = isLive ? fxOf(m.key) : null;
    var score = hs != null ? '<i>' + esc(hs) + '</i><em> - </em><i>' + esc(as) + '</i>' : '<em>v</em>';
    function team(name, logo, home, win, key) {
      // logo yoksa ya da yüklenemezse takımın arması (baş harfler, takıma özgü renk): hiçbir takım logosuz kalmaz
      var img = CREST.img(logo, name, key);
      var rc = redBadge(m, home);
      var nm = '<span class="' + (win ? 'win' : '') + '">' + esc(name) + '</span>';
      return home ? rc + nm + img : img + nm + rc;
    }
    var pk = '';
    var fl = flashK === m.key && Date.now() < flashUntil ? ' flash' : '';
    var attrs = fallback ? '' : ' role="button" tabindex="0" aria-expanded="' + (open[m.key] ? 'true' : 'false') + '"' +
      (fl ? ' style="cursor:pointer;animation-delay:-' + (2200 - (flashUntil - Date.now())) + 'ms"' : ' style="cursor:pointer"');
    var hl = m.homeLogo || TLOGO[m.homeRaw], al = m.awayLogo || TLOGO[m.awayRaw];
    // açılan maçta satırın kendisi skor tabelasına dönüşür (üstte ayrı satır, altında ikinci bir tabela olmaz); tıklayınca kapanır
    if (open[m.key] && !fallback) {
      return '<div class="fx fxb' + (isLive ? ' live' : '') + (animK === m.key ? ' anim' : '') + fl + '" data-k="' + esc(m.key) + '"' + attrs + '>' +
        boardBlock(m, t, hs, as, hl, al) + '</div>' + detail(m, hs, as);
    }
    var html = '<div class="fx' + (ctx ? ' ctx' : '') + (isLive ? ' live' : '') + (g ? ' gfx' : '') + fl + '" data-k="' + esc(m.key) + '"' + attrs + '><span class="t">' + esc(t) + '</span>' +
      '<span class="h">' + team(m.home, hl, true, hs != null && hs > as, m.homeRaw) + '</span><span class="s' + (hs != null ? ' sc' : '') + '">' + score + '</span>' +
      '<span class="a">' + team(m.away, al, false, hs != null && as > hs, m.awayRaw) + '</span>' + pk +
      (ctx ? '<small class="c">' + esc([String(TITLES[m.comp] || m.compTitle || '').replace(/ \\(.*\\)$/, ''), m.stage].filter(Boolean).join(' · ')) + '</small>' : '') +
      (g ? goalCard(m, g, true) : '') + '</div>';
    if (open[m.key]) html += detail(m, hs, as);
    return html;
  }


  var STATS = [['Ball Possession', 'Topa sahip olma', '%'], ['expected_goals', 'Gol beklentisi (xG)'], ['Total Shots', 'Şut'], ['Shots on Goal', 'İsabetli şut'],
    ['Corner Kicks', 'Korner'], ['Fouls', 'Faul'], ['Offsides', 'Ofsayt'], ['Yellow Cards', 'Sarı kart'], ['Red Cards', 'Kırmızı kart'], ['Goalkeeper Saves', 'Kurtarış']];
  var EV_ICON = { gol: '⚽', pen: '⚽ (P)', kk: '⚽ (K.K)', sari: '🟨', kirmizi: '🟥' };
  // maç akışı: goller ve kartlar 90 dakikalık şeritte (ev sahibi üstte, konuk altta; uygulamadaki gibi)
  function evMin(t) { var p = String(t || '').split('+'); return (parseInt(p[0], 10) || 0) + (parseInt(p[1], 10) || 0) / 2; }
  function flowSvg(evs, L) {
    var last = 0; evs.forEach(function (e) { last = Math.max(last, evMin(e.m)); });
    var tot = Math.max(90, last + 1, L.state === 'in' ? (+L.el || 0) : 0), W = 300, pad = 8, w = W - 2 * pad;
    var x = function (mn) { return (pad + w * Math.min(1, Math.max(0, mn / tot))).toFixed(1); };
    var h = '<svg viewBox="0 0 ' + W + ' 50" style="width:100%;height:auto;max-height:64px;display:block;margin:2px 0 6px" role="img" aria-label="Maç akışı">' +
      '<line x1="' + pad + '" y1="22" x2="' + (pad + w) + '" y2="22" stroke="var(--line,#d5ddd8)" stroke-width="3" stroke-linecap="round"/>';
    if (L.state === 'in' && +L.el > 0) h += '<line x1="' + pad + '" y1="22" x2="' + x(+L.el) + '" y2="22" stroke="var(--g1,#13804A)" stroke-opacity=".45" stroke-width="3" stroke-linecap="round"/>';
    [45, 90].forEach(function (mn) { h += '<line x1="' + x(mn) + '" y1="17" x2="' + x(mn) + '" y2="27" stroke="var(--muted,#6b7a72)" stroke-width="1"/>'; });
    h += '<text x="' + pad + '" y="48" font-size="9" fill="var(--muted,#6b7a72)">0&#39;</text><text x="' + x(45) + '" y="48" font-size="9" fill="var(--muted,#6b7a72)" text-anchor="middle">İY</text><text x="' + x(90) + '" y="48" font-size="9" fill="var(--muted,#6b7a72)" text-anchor="middle">90&#39;</text>';
    evs.forEach(function (e) {
      var cx = x(evMin(e.m)), cy = e.h ? 10 : 34;
      h += '<line x1="' + cx + '" y1="22" x2="' + cx + '" y2="' + cy + '" stroke="var(--muted,#6b7a72)" stroke-opacity=".5" stroke-width="1"/>';
      if (e.k === 'sari' || e.k === 'kirmizi') h += '<rect x="' + (cx - 3) + '" y="' + (cy - 4.5) + '" width="6" height="9" rx="1.2" fill="' + (e.k === 'kirmizi' ? '#D65151' : '#E0A100') + '"/>';
      else if (e.k === 'kk') h += '<circle cx="' + cx + '" cy="' + cy + '" r="4.5" fill="var(--surface,#fff)" stroke="#D65151" stroke-width="2"/>';
      else h += '<circle cx="' + cx + '" cy="' + cy + '" r="5" fill="var(--g1,#13804A)"/><circle cx="' + cx + '" cy="' + cy + '" r="1.8" fill="var(--surface,#fff)"/>';
    });
    return h + '</svg>';
  }
  function liveBlock(m) {
    var L = live[m.key];
    if (!L || L.state === 'pre' || L.state === 'off') return '';
    var out = '';
    var evs = (L.evs || []).filter(function (e) { return EV_ICON[e.k]; });
    if (evs.length) {
      out += '<div class="note" style="margin:10px 0 4px">Maç olayları</div>' + flowSvg(evs, L) + evs.map(function (e) {
        // oyuncu adı yoksa (ör. teknik ekibe kart) takım adı yazılır
        var txt = '<b>' + esc(e.m || '') + '</b> ' + (EV_ICON[e.k] || '') + ' ' + esc(e.p || (e.h ? m.home : m.away));
        // golden sonra asist yapan oyuncu parantez içinde (asist yoksa hiçbir şey yazılmaz)
        var ast = e.k === 'gol' && e.a && e.a !== e.p ? e.a : null;
        if (ast) txt += ' (' + esc(ast) + ')';
        return '<div style="display:flex;justify-content:' + (e.h ? 'flex-start' : 'flex-end') + ';padding:3px 0;font-size:14px">' + txt + '</div>';
      }).join('');
    }
    if (L.hst && L.ast) {
      // kaynak sıfırı boş bırakır: bir taraf doluysa öbürü 0 (oranlarda ikisi de gerekir)
      var sv = function (o, k) { var v = o[k]; return v == null ? null : String(v).replace('%', '').trim(); };
      var rows = STATS.filter(function (x) { var h = sv(L.hst, x[0]), a = sv(L.ast, x[0]); return x[2] ? h != null && a != null : h != null || a != null; }).map(function (x) {
        var hr = sv(L.hst, x[0]) || '0', ar = sv(L.ast, x[0]) || '0';
        var h = parseFloat(hr) || 0, a = parseFloat(ar) || 0, t = h + a, hp = t ? h / t * 100 : 50;
        var fmtv = function (v) { v = String(v).replace('.', ','); return x[2] ? '%' + v : v; };
        var hv = fmtv(hr), av = fmtv(ar);
        return '<div style="margin:7px 0"><div style="display:flex;justify-content:space-between;font-size:14px"><b>' + esc(hv) + '</b><span class="note">' + x[1] + '</span><b>' + esc(av) + '</b></div>' +
          '<div style="display:flex;height:6px;border-radius:3px;overflow:hidden;background:var(--surface2);margin-top:3px">' +
          '<div style="width:' + hp.toFixed(1) + '%;background:var(--g1)"></div><div style="flex:1;background:#E5484D;opacity:.75"></div></div></div>';
      }).join('');
      if (rows) out += '<div class="note" style="margin:12px 0 2px">' + (L.state === 'in' ? 'Canlı istatistikler' : 'Maç istatistikleri') + '</div>' + rows;
    }
    return out;
  }

  // eski bülten dosyalarında 1,5 / 3,5 Üst yoksa beklenen gollerden (Poisson) hesaplanır

  // karşılaştırma: iki takımın son 5 maçı ve aralarındaki son maçlar (uygulamadaki Karşılaştırma sekmesi gibi)
  function cmpBlock(m) {
    var f = m.form || {}, hf = f.h || [], af = f.a || [], hh = m.h2h || [];
    if (!hf.length && !af.length && !hh.length) return '';
    var badge = function (x) { return '<span class="' + esc(x) + '">' + esc(x) + '</span>'; };
    var pts = function (l) { return l.reduce(function (s, x) { return s + (x[0] === 'G' ? 3 : x[0] === 'B' ? 1 : 0); }, 0); };
    var team = function (name, l) {
      if (!l.length) return '<div class="cmp-t"><div class="cmp-h"><b>' + esc(name) + '</b></div><div class="note">Son bir yılda kayıtlı maç yok.</div></div>';
      return '<div class="cmp-t"><div class="cmp-h"><b>' + esc(name) + '</b><span class="fm">' + l.map(function (x) { return badge(x[0]); }).join('') + '</span></div>' +
        '<div class="note" style="margin:2px 0 4px">Son ' + l.length + ' maçta ' + pts(l) + ' puan</div>' +
        l.map(function (x) {
          return '<div class="cmp-l"><span class="note">' + esc(x[1]) + '</span><span>' + esc(x[2]) + ' <span class="note">(' + (x[4] ? 'E' : 'D') + ')</span></span><b class="r' + esc(x[0]) + '">' + esc(x[3]) + '</b></div>';
        }).join('') + '</div>';
    };
    // aralarındaki maçlar önce, sonra iki takımın son maçları (uygulamadaki sıra)
    var out = '';
    if (hh.length) {
      out += '<div class="note" style="margin:16px 0 4px">Aralarındaki son ' + hh.length + ' maç</div>' + hh.map(function (x) {
        return '<div class="cmp-l h2"><span class="note">' + esc(x[0]) + '</span><span style="text-align:right">' + esc(x[1]) + '</span><b>' + esc(x[2]) + '</b><span>' + esc(x[3]) + '</span></div>';
      }).join('');
    }
    out += '<div class="note" style="margin:' + (hh.length ? 14 : 16) + 'px 0 6px">Son maçlar</div><div class="cmp">' + team(m.home, hf) + team(m.away, af) + '</div>';
    return out;
  }

  // skor tabelası (uygulamadaki gibi): arma, takım adı, altında son 5 maç (G / B / M, en yenisi solda), sonra sıra ve reyting;
  // ortada saat / dakika ve skor. Ad alanı iki satır yüksekliğinde: form rozetleri iki takımda aynı hizada.
  function boardBlock(m, t, hs, as, hl, al) {
    var f = m.form || {};
    var side = function (name, logo, raw, l, r, e, win, home) {
      var fm = (l || []).slice(0, 5).map(function (x) { return '<span class="' + esc(x[0]) + '">' + esc(x[0]) + '</span>'; }).join('');
      return '<div class="bd-t">' + CREST.img(logo, name, raw) + '<b' + (win ? ' class="win"' : '') + '>' + esc(name) + redBadge(m, home) + '</b>' + (fm ? '<span class="fm">' + fm + '</span>' : '') +
        '<small>' + (r ? esc(r) + '. sırada<br>' : '') + esc(m.eloLabel.replace('reytingi', 'reyting')) + ' ' + esc(e) + '</small></div>';
    };
    var L = live[m.key], g = L && L.state === 'in' && !m.played ? fxOf(m.key) : null;
    var mid = '<div class="bd-c"><span class="bd-tm">' + esc(t) + '</span><span class="bd-sc">' +
      (hs != null ? '<b>' + esc(hs) + '</b><em>–</em><b>' + esc(as) + '</b>' : '<em>v</em>') + '</span></div>';
    return '<div class="board' + (g ? ' gfx' : '') + '">' + side(m.home, hl, m.homeRaw, f.h, m.homeRank, m.homeElo, hs != null && hs > as, true) + mid +
      side(m.away, al, m.awayRaw, f.a, m.awayRank, m.awayElo, hs != null && as > hs, false) + (g ? goalCard(m, g, false) : '') + '</div>';
  }

  // favori takım düğmeleri (uygulamayla aynı liste; maçları bültenin başına gelir, bildirimleri uygulamada açık)
  var FAV = '__fav', favMsg = null;
  function isFavM(m) { var S = window.SantraSync; return !!S && (S.isTeam(m.homeRaw) || S.isTeam(m.awayRaw) || (S.isMatch && S.isMatch(m.key))); }
  function groupOf(m) { return isFavM(m) ? FAV : m.comp; }
  function teamId(u) { var i = (u || '').lastIndexOf('/logos/t/'); return i < 0 ? 0 : parseInt(u.slice(i + 9), 10) || 0; }
  function favBtns(m) {
    var S = window.SantraSync; if (!S || !m.homeRaw || !m.awayRaw) return '';
    // maçın kendisi (üyelik gerekmez); favori takımın maçı hep favori
    var teamFav = S.isTeam(m.homeRaw) || S.isTeam(m.awayRaw), mOn = teamFav || S.isMatch(m.key);
    var mb = teamFav ? '' : '<button type="button" class="share-btn favt' + (mOn ? ' on' : '') + '" data-favm="' + esc(m.key) + '" aria-pressed="' + mOn + '" title="' + (mOn ? 'Favorilerden çıkar' : 'Favorilere ekle') + '">' + (mOn ? '★ ' : '☆ ') + 'Maç</button>';
    return mb + [[m.home, m.homeRaw, m.homeLogo || TLOGO[m.homeRaw]], [m.away, m.awayRaw, m.awayLogo || TLOGO[m.awayRaw]]].map(function (t) {
      var on = S.isTeam(t[1]);
      return '<button type="button" class="share-btn favt' + (on ? ' on' : '') + '" data-fav="' + esc(t[1]) + '" data-tid="' + teamId(t[2]) + '" data-mk="' + esc(m.key) + '" aria-pressed="' + on + '" title="' + (on ? 'Favori takımlardan çıkar' : 'Favori takımlara ekle') + '">' + (on ? '★ ' : '☆ ') + esc(t[0]) + '</button>';
    }).join('');
  }
  // maç bilgisi (uygulamadaki kart): stadyum, hakem (yalnızca resmi veri kaynağından)
  var NATION = {England: 'İngiltere', Spain: 'İspanya', Germany: 'Almanya', Italy: 'İtalya', France: 'Fransa', Turkey: 'Türkiye', 'Türkiye': 'Türkiye',
    Netherlands: 'Hollanda', Portugal: 'Portekiz', Poland: 'Polonya', Scotland: 'İskoçya', Wales: 'Galler', 'Northern-Ireland': 'Kuzey İrlanda', 'Northern Ireland': 'Kuzey İrlanda',
    Ireland: 'İrlanda', Romania: 'Romanya', Slovenia: 'Slovenya', Croatia: 'Hırvatistan', Serbia: 'Sırbistan', Sweden: 'İsveç', Norway: 'Norveç',
    Denmark: 'Danimarka', Belgium: 'Belçika', Switzerland: 'İsviçre', Austria: 'Avusturya', Greece: 'Yunanistan', Ukraine: 'Ukrayna',
    'Czech-Republic': 'Çekya', 'Czech Republic': 'Çekya', Slovakia: 'Slovakya', Hungary: 'Macaristan', Israel: 'İsrail', Georgia: 'Gürcistan',
    Lithuania: 'Litvanya', Latvia: 'Letonya', Estonia: 'Estonya', Cyprus: 'Kıbrıs', Bulgaria: 'Bulgaristan', Russia: 'Rusya', Finland: 'Finlandiya',
    Azerbaijan: 'Azerbaycan', Kazakhstan: 'Kazakistan', Armenia: 'Ermenistan', Iceland: 'İzlanda', Albania: 'Arnavutluk', Montenegro: 'Karadağ',
    Bosnia: 'Bosna-Hersek', 'Bosnia and Herzegovina': 'Bosna-Hersek', Moldova: 'Moldova', Belarus: 'Belarus', Malta: 'Malta', Luxembourg: 'Lüksemburg'};
  var INFO_IC = {
    venue: 'M12 2C8.13 2 5 5.13 5 9c0 5.25 7 13 7 13s7-7.75 7-13c0-3.87-3.13-7-7-7zm0 9.5c-1.38 0-2.5-1.12-2.5-2.5s1.12-2.5 2.5-2.5 2.5 1.12 2.5 2.5-1.12 2.5-2.5 2.5z',
    ref: 'M11.23 6c-1.66 0-3.22.66-4.36 1.73C6.54 6.73 5.61 6 4.5 6 3.12 6 2 7.12 2 8.5S3.12 11 4.5 11c.21 0 .41-.03.61-.08-.05.25-.09.51-.1.78-.18 3.68 2.95 6.68 6.68 6.27 2.55-.28 4.68-2.26 5.19-4.77.15-.71.15-1.4.06-2.06-.09-.6.38-1.13.99-1.13H22V6H11.23zM4.5 9c-.28 0-.5-.22-.5-.5s.22-.5.5-.5.5.22.5.5-.22.5-.5.5zm6.5 6c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3z',
    tv: 'M21 6h-7.59l3.29-3.29L16 2l-4 4-4-4-.71.71L10.59 6H3c-1.1 0-2 .89-2 2v12c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V8c0-1.11-.9-2-2-2zm0 14H3V8h18v12zM9 10v8l7-4z'
  };
  function refName(s) {
    var i = s.indexOf(','), n = (i < 0 ? s : s.slice(0, i)).trim(), c = i < 0 ? '' : s.slice(i + 1).trim();
    return c ? n + ' (' + (NATION[c] || c) + ')' : n;
  }
  function infoBlock(m) {
    var rows = [];
    if (m.venue) rows.push(['venue', 'Stadyum', m.venue + (m.city && m.venue.toLowerCase().indexOf(m.city.toLowerCase()) < 0 ? ', ' + m.city : '')]);
    if (m.referee) rows.push(['ref', 'Hakem', refName(m.referee)]);
    if (!rows.length) return '';
    return '<div class="minfo"><div class="mi-h">Maç bilgisi</div>' + rows.map(function (r) {
      return '<div class="mi-r"><span class="mi-ic" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="' + INFO_IC[r[0]] + '"/></svg></span>' +
        '<div><small>' + r[1] + '</small><b>' + esc(r[2]) + '</b></div></div>';
    }).join('') + '</div>';
  }
  function detail(m, hs, as) {
    var p = m.pred, out = '<div class="det' + (animK === m.key ? ' anim' : '') + '">';
    out += '<div class="dshare">' + (copiedK === m.key ? '<span class="note" role="status">Bağlantı kopyalandı</span>' : '') +
      (favMsg && favMsg.k === m.key ? '<span class="note" role="status">' + (favMsg.login ? 'Favori takım için <a href="/hesap#giris">giriş yap</a>' : esc(favMsg.text || '')) + '</span>' : '') +
      favBtns(m) + '<button type="button" class="share-btn" data-share="' + esc(m.key) + '">Paylaş</button></div>';
    out += liveBlock(m);
    if (m.cupNote) out += '<p class="note" style="margin:6px 0">' + esc(m.cupNote) + '</p>';
    // tahminlerin önünde maç bilgisi (uygulamadaki gibi)
    out += infoBlock(m);
    if (!m.predictable || !p) return out + cmpBlock(m) + '</div>';
    // yerel kupada lig verisi olmayan (alt lig) takım: olasılık ve öneri gösterilmez
    if (m.limited) return out + '<p class="note" style="margin:10px 0 0">Bu maç için tahmin yapılmadı: takımlardan en az biri verisi olmayan bir alt ligde oynuyor.</p>' + cmpBlock(m) + '</div>';
    // başlamamış maçta olasılık çubuğu ve kartlar; oynanan / canlı maçta tahmin listesi tek başına yeterli (uygulamadaki gibi)
    // başlamış mı: olay / istatistik henüz gelmemiş canlı maç da başlamış sayılır (uygulamadaki RecMode gibi)
    var Lr = live[m.key], ended = m.played || (Lr && Lr.state === 'post'), running = Lr && Lr.state === 'in';
    // altın ve sürpriz / joker tahmin: listeden ayrı, en üstte kendi kartlarında (temadan bağımsız renkler; maç başına
    // en fazla birer tane). Maçın kendi olasılığı gösterilmez (motorda kalır); halkada türün ölçülmüş isabeti
    // (uygulamadaki core/Confidence.kt TrackRecord ile aynı)
    var sures = m.recs.filter(function (r) { return r.sure; }).slice(0, 1);
    var sp = m.surprise || null;
    var jk = m.joker || (sp && sp.p < 30 ? sp : null);
    if (sp && sp.p < 30) sp = null;
    var idl = m.ideal || null;
    function hitMark(h) { return h === true ? '<span class="hit ok" role="img" title="Tuttu" aria-label="Tuttu">✓</span>' : h === false ? '<span class="hit no" role="img" title="Tutmadı" aria-label="Tutmadı">✗</span>' : ''; }
    // tür: 'gold' / 'ideal' / 'surprise' / 'joker'; fb: sayaç gelmezse ilk sayımdaki isabet (%)
    function specCard(cls, icon, title, r, kind, fb) {
      r = Object.assign({}, r, { hit: judgeRec(r, m) });
      var t = TREC && TREC[kind], rate = t && t.n > 0 ? Math.round(100 * t.hit / t.n) : fb;
      var txt = sinceText(TREC && TREC.since) + ' itibaren %' + rate + ' başarılı olmuştur.';
      return '<div class="surecard' + cls + '"><div class="sc-head"><span class="ic" aria-hidden="true">' + icon + '</span><span class="t">' + title + '</span>' + hitMark(r.hit) + '</div>' +
        '<div class="sc-top"><div class="rx"><b>' + esc(r.label) + '</b>' + (r.family ? '<span class="chip">' + esc(r.family) + '</span>' : '') + '</div>' +
        '<div class="ring" title="Bu tür tahminlerin bugüne kadarki isabeti"><i style="--v:' + rate + '"></i><span>%' + rate + '</span></div></div>' +
        '<div class="risk"><span>' + esc(txt) + '</span></div></div>';
    }
    // sıra hep: altın, ideal, sürpriz, joker
    if (sures.length || idl || sp || jk) {
      out += '<div class="recs" style="margin-top:14px">' + sures.map(function (r) {
        return specCard(' gold', '✓', 'ALTIN TAHMİN', r, 'gold', 69);
      }).join('') +
        (idl ? specCard(' ideal', '◎', 'İDEAL TAHMİN', idl, 'ideal', 54) : '') +
        (sp ? specCard(' surprise', '⚡', 'SÜRPRİZ TAHMİN', sp, 'surprise', 39) : '') +
        (jk ? specCard(' joker', '✦', 'JOKER', jk, 'joker', 29) : '') + '</div>';
    }
    // "Diğer tahminler" listesi yok (kullanıcı kararı): yalnızca altın, ideal, sürpriz, joker
    else if (!m.limited) out += '<p class="note" style="margin-top:14px">Bu maç için öne çıkan bir tahmin yok.</p>';
    out += cmpBlock(m);
    return out + '<p class="note" style="margin-top:12px">Gol bildirimleri, istatistikler, kadrolar ve maç forumu uygulamada. <a href="/indir">Ücretsiz indir →</a></p></div>';
  }

  // adres: #YYYY-MM-DD ya da #YYYY-MM-DD/<maç anahtarı>
  function parseHash() {
    var h = (location.hash || '').slice(1), i = h.indexOf('/'), k = null;
    if (i >= 0) { try { k = decodeURIComponent(h.slice(i + 1)); } catch (e) {} }
    return { d: i >= 0 ? h.slice(0, i) : h, k: k || null };
  }
  function hashKey() { var w = parseHash(); return w.d === sel ? w.k : null; }
  // paylaşılan maç bültende yok (eski maç): karşılama kartı, maç uygulamada (anahtar: KOD|yyyy-aa-gg|ev|deplasman)
  var TEAMS = __TEAM_NAMES__;
  function missCard() {
    var k = parseHash().k || '', p = k.split('|'), title = '', sub = '';
    if (p.length === 4) {
      title = esc(TEAMS[p[2]] || p[2]) + ' <span>–</span> ' + esc(TEAMS[p[3]] || p[3]);
      var d = new Date(p[1] + 'T12:00:00Z');
      sub = [TITLES[p[0]], isNaN(d) ? '' : d.toLocaleDateString('tr-TR', { day: 'numeric', month: 'long', year: 'numeric' })].filter(Boolean).map(esc).join(' · ');
    }
    return '<div class="share-miss" role="status">' +
      '<img src="assets/logo.svg" alt="" width="56" height="56">' +
      '<small>Sana bir maç paylaşıldı</small>' +
      (title ? '<b>' + title + '</b>' + (sub ? '<em>' + sub + '</em>' : '') : '') +
      '<p>Bu maçın skoru, gol ve kart olayları, istatistikleri, kadroları ve teknik direktörleri <strong>Santra Live</strong> uygulamasında. ' +
      'Uygulamayı ücretsiz indir, bağlantıya yeniden dokun: maç doğrudan uygulamada açılır.</p>' +
      '<a class="btn green small-btn" href="/indir">Uygulamayı indir</a>' +
      '<span class="share-miss-note">Aşağıda günün maçları var.</span></div>';
  }
  function share(k) {
    var m = carry.concat(day.matches).filter(function (x) { return x.key === k; })[0];
    // /bulten: uygulama yüklüyse App Links ile maç uygulamada açılır; sitede ana sayfaya (bülten) yönlenir
    var url = location.origin + '/bulten#' + sel + '/' + encodeURIComponent(k);
    var title = m ? m.home + ' - ' + m.away + ' · Santra Live' : 'Santra Live';
    function copied() { copiedK = k; render(); setTimeout(function () { if (copiedK === k) { copiedK = null; render(); } }, 2500); }
    function copy() {
      if (navigator.clipboard && window.isSecureContext) return navigator.clipboard.writeText(url).then(copied, legacy);
      legacy();
    }
    function legacy() {
      var ta = document.createElement('textarea'); ta.value = url; ta.setAttribute('readonly', ''); ta.style.position = 'fixed'; ta.style.opacity = '0';
      document.body.appendChild(ta); ta.select();
      var ok = false; try { ok = document.execCommand('copy'); } catch (e) {}
      ta.remove();
      if (ok) copied(); else window.prompt('Bağlantıyı kopyala:', url);
    }
    if (navigator.share) navigator.share({ title: title, url: url }).catch(function (e) { if (!e || e.name !== 'AbortError') copy(); });
    else copy();
  }

  function render() {
    var groups = [], by = {};
    var carried = carry.filter(function (m) { var L = live[m.key]; return L && L.state === 'in'; });
    // uygulamadaki gibi: favori takımların maçları en üstte kendi bölümünde (liglerinden çıkarılır), favori ligler
    // listenin başında (hesapla eşitlenir: SantraSync)
    carried.concat(day.matches).forEach(function (m) { var g = groupOf(m); if (!by[g]) { by[g] = []; groups.push(g); } by[g].push(m); });
    var ORDER = __COMP_ORDER__, SS = window.SantraSync;
    function rank(c) { return c === FAV ? -2000 : (SS && SS.isComp(c) ? -1000 : 0) + ORDER.indexOf(c); }
    groups.sort(function (x, y) { return rank(x) - rank(y); });
    // adresteki maç: açılır, ligi kapalıysa açılır, görünür yere kaydırılır ve kısa süre vurgulanır
    if (pendingK && !fallback) {
      var pm = carried.concat(day.matches).filter(function (m) { return m.key === pendingK; })[0];
      if (pm) {
        open[pm.key] = true; closed[groupOf(pm)] = false; scrollK = flashK = pm.key; flashUntil = Date.now() + 2200; pendingK = null; missK = false;
        setTimeout(function () { document.querySelectorAll('#list .fx.flash').forEach(function (r) { r.classList.remove('flash'); }); }, 2250);
      }
    }
    // liste yeniden çizilince klavye odağı aynı maçta / lig başlığında kalsın
    var ae = document.activeElement, fk = null, fc = null, fs = null;
    if (ae && ae.closest && ae.closest('#list')) { fk = ae.getAttribute('data-k'); fc = ae.getAttribute('data-c'); fs = ae.getAttribute('data-share'); }
    var anyPk = false;
    var html = '', liveN = 0;
    groups.forEach(function (c) {
      var ms = by[c];
      var ln = ms.filter(function (m) { var L = live[m.key]; return L && L.state === 'in'; }).length;
      liveN += ln;
      // başlıkta parantez içinde: Avrupa'da ortak tur, ligde günün haftası (en sık görülen)
      var cnt = {}, best = '', bestN = 0;
      ms.forEach(function (m) { if (m.stage) { cnt[m.stage] = (cnt[m.stage] || 0) + 1; if (cnt[m.stage] > bestN) { bestN = cnt[m.stage]; best = m.stage; } } });
      var single = ms.every(function (m) { return (m.stage || '') === best; });
      // ad tek başına üstte; hafta / tur, canlı ve maç sayısı altta küçük (uygulamadaki gibi, ad kesilmez)
      var sub = (best && (ms[0].domestic || single) ? esc(best) + ' · ' : '') + (ln ? '<span class="lv">' + ln + ' canlı</span> · ' : '') + ms.length + ' maç';
      // ülkesi olanlarda (ligler, yerel kupalar) "bayrak Ülke - logo Ad"; Avrupa kupalarında "logo Ad"
      var land = c === FAV ? '' : LAND[c] ? '<span class="flag">' + LAND[c][0] + '</span> ' + LAND[c][1] + ' - '
        : CUPLOGO[c] ? cupLogo(c) + ' ' : '';
      if (c === FAV) sub = (ln ? '<span class="lv">' + ln + ' canlı</span> · ' : '') + ms.length + ' maç';
      var favC = SS && SS.isComp(c);
      var title = c === FAV ? '<span class="lglink"><span class="favst" aria-hidden="true">★</span> Favoriler</span><small class="favn">' + sub + '</small>'
        // hazırlık maçlarının puan durumu yok: bağlantı ve ok yok
        : c === 'FRI' ? '<span class="lglink">' + land + esc(String(TITLES[c] || ms[0].compTitle || c)) + '</span>'
        : '<a class="lglink" href="/puan#' + encodeURIComponent(c) + '" title="Puan durumu">' + land + esc(String(TITLES[c] || ms[0].compTitle || c).replace(/ \\(.*\\)$/, '')) + ' <span class="go">›</span></a>';
      var star = c === FAV || !SS ? '' : '<button type="button" class="lgstar' + (favC ? ' on' : '') + '" data-star="' + esc(c) + '" aria-pressed="' + favC + '" title="' + (favC ? 'Favori liglerden çıkar' : 'Favori liglere ekle') + '">' + (favC ? '★' : '☆') + '</button>';
      var rowsHtml = closed[c] ? '' : ms.map(function (m) { return row(m, c === FAV); }).join('');
      if (rowsHtml.indexOf('class="pk"') >= 0) anyPk = true;
      html += '<div class="league-card' + (c === FAV ? ' fav' : ms[0].domestic ? '' : ' cup') + (animC === c ? ' anim' : '') + '"><h3' + (flipC === c ? ' class="flip"' : '') + ' data-c="' + esc(c) + '" role="button" tabindex="0" aria-expanded="' + (closed[c] ? 'false' : 'true') + '"><span>' + title + (c === FAV ? '' : '<small class="lgsub">' + sub + '</small>') + '</span>' + star +
        (c === FAV ? '' : '<svg class="chev" viewBox="0 0 24 24" aria-hidden="true"><path d="M7.4 15.4 12 10.8l4.6 4.6L18 14l-6-6-6 6z" fill="currentColor"/></svg>') + '</h3>' +
        rowsHtml + '</div>';
    });
    var list = document.getElementById('list');
    // paylaşılan maç bültende yoksa (eski bağlantı) sessizce başka gün gösterilmesin
    list.innerHTML = (missK ? missCard() : '') +
      (html || '<div class="empty"><i><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19 4h-1V2h-2v2H8V2H6v2H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2zm0 16H5V9h14zM7 11h2v2H7zm4 0h2v2h-2zm4 0h2v2h-2z" fill="currentColor"/></svg></i>' +
        '<b>Bu tarihte maç yok</b><p>Başka bir güne geçmek için üstteki günlere dokun.</p></div>');
    // tahmin rozeti olan günde masaüstü satırlarına dar bir 5. sütun eklenir (bütün satırlar hizalı kalır)
    list.classList.toggle('pk', anyPk);
    // açılış hareketi yalnızca bir kez: canlı skorla yeniden çizimde tekrar oynamaz
    animK = animC = flipC = null;
    // Enter / Boşluk tıklama gibi çalışır (iç bağlantıda değil)
    function keys(el) { el.onkeydown = function (ev) { if (ev.target !== el || (ev.key !== 'Enter' && ev.key !== ' ')) return; ev.preventDefault(); el.click(); }; }
    list.querySelectorAll('h3[data-c]').forEach(function (h) {
      h.onclick = function (ev) { if (ev.target.closest("a, .lgstar")) return; var c = h.getAttribute('data-c'); closed[c] = !closed[c]; animC = closed[c] ? null : c; flipC = c;
        // grup kapanınca içindeki açık maçlar da kapanır: grup yeniden açılınca maçlar satır (küçük) hâliyle gelir
        if (closed[c]) carry.concat(day ? day.matches : []).forEach(function (m) {
          if (groupOf(m) === c && open[m.key]) { delete open[m.key]; if (hashKey() === m.key) history.replaceState(null, '', '#' + sel); }
        });
        render(); };
      keys(h);
      if (fc && h.getAttribute('data-c') === fc) h.focus({ preventScroll: true });
    });
    list.querySelectorAll('.fx[data-k]').forEach(function (r) {
      r.onclick = function () {
        if (fallback) return;
        var k = r.getAttribute('data-k'); open[k] = !open[k]; animK = open[k] ? k : null;
        // açılan maç adreste: bağlantısı paylaşılabilir; kapanınca adres yalnızca güne döner
        if (open[k]) history.replaceState(null, '', '#' + sel + '/' + encodeURIComponent(k));
        else if (hashKey() === k) history.replaceState(null, '', '#' + sel);
        render();
      };
      if (!fallback) keys(r);
      var k = r.getAttribute('data-k');
      if (fk && k === fk) r.focus({ preventScroll: true });
      if (scrollK && k === scrollK) { scrollK = null; r.scrollIntoView({ block: 'center', behavior: REDUCE ? 'instant' : 'smooth' }); }
    });
    list.querySelectorAll('[data-star]').forEach(function (b) {
      b.onclick = function (ev) { ev.stopPropagation(); if (window.SantraSync) SantraSync.toggleComp(b.getAttribute('data-star')); };
    });
    list.querySelectorAll('[data-fav]').forEach(function (b) {
      b.onclick = async function (ev) {
        ev.stopPropagation();
        if (!window.SantraSync) return;
        var k = b.getAttribute('data-mk'), r = await SantraSync.toggleTeam(b.getAttribute('data-fav'), +b.getAttribute('data-tid'));
        favMsg = r && (r.login || r.error) ? { k: k, login: !!r.login, text: r.error } : null;
        render();
      };
    });
    list.querySelectorAll('[data-favm]').forEach(function (b) {
      b.onclick = async function (ev) {
        ev.stopPropagation();
        if (!window.SantraSync) return;
        var k = b.getAttribute('data-favm'), r = await SantraSync.toggleMatch(k);
        favMsg = r && r.error ? { k: k, text: r.error } : null;
        render();
      };
    });
    list.querySelectorAll('[data-share]').forEach(function (b) {
      b.onclick = function () { share(b.getAttribute('data-share')); };
      if (fs && b.getAttribute('data-share') === fs) b.focus({ preventScroll: true });
    });
    var upd = updated ? new Date(updated.replace(' ', 'T')).toLocaleString('tr-TR', { day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit', timeZone: TZ }) : null;
    var age = index && index.generated ? (Date.now() - new Date(index.generated)) / 36e5 : 0;
    document.getElementById('foot').textContent = (age > 12 ? 'Maç verisi ' + Math.floor(age) + ' saattir güncellenemedi; tahminler eski veriyle olabilir · ' : '') + 'Bu gün ' + day.matches.length + ' maç var' + (upd ? ' · Veriler: ' + upd : '') + (lastLive ? ' · Canlı skorlar: ' + new Date(lastLive).toLocaleTimeString('tr-TR', { timeZone: TZ }) + ' (10 saniyede bir)' : '');
    return liveN;
  }

  var G = 0;
  async function loadDay(quiet) {
    clearTimeout(timer);
    armed = false;
    var gen = ++G;
    lastLive = 0;
    if (!quiet) document.getElementById('list').innerHTML = '<p class="note">Yükleniyor…</p>';
    var d;
    try { d = fallback ? await serverDay() : await getJson(BASE + sel + '.json'); }
    catch (e) {
      if (gen === G) {
        document.getElementById('list').innerHTML = '<p class="msg err">Maçlar şu an alınamadı. 30 saniye sonra yeniden denenecek.</p>';
        if (window.SantraIntro) SantraIntro.done();
        timer = setTimeout(function () { if (gen === G) loadDay(); }, 30000);
      }
      return;
    }
    if (gen !== G) return;
    carry = [];
    if (sel === today && !fallback && index.days.some(function (x) { return x.date === yesterday(); })) {
      try { var y = await getJson(BASE + yesterday() + '.json'); carry = y.matches.filter(function (m) { return !m.played; }); } catch (e) {}
      if (gen !== G) return;
    }
    day = d; render();
    var near = Math.abs(new Date(sel) - new Date(today)) <= 2 * 864e5, ln = 0;
    if (near) { try { await refreshLive(gen); } catch (e) {} if (gen !== G) return; ln = render(); }
    if (window.SantraIntro) SantraIntro.done();
    if (pendingK) { pendingK = null; missK = true; render(); }
    // bugün ya da canlı maç varken 10 saniyede bir (uygulamayla aynı sıklık)
    arm(gen, ln);
  }
  // sonraki canlı yoklama: bugün ya da canlı maç varken 10 saniyede bir; sekme arka plandayken dakikada bir
  function arm(gen, ln) {
    clearTimeout(timer);
    armed = sel === today || !!ln || (autoSel && sel === yesterday());
    if (armed) timer = setTimeout(function () { loadLiveOnly(gen); }, document.hidden ? 60000 : 10000);
  }
  document.addEventListener('visibilitychange', function () {
    // sekmeye dönülünce beklemeden yenilenir
    if (document.hidden) fxQuiet = true;
    else if (armed) { clearTimeout(timer); loadLiveOnly(G); }
  });
  async function loadLiveOnly(gen) {
    // gece yarısı geçtiyse (sayfa açık kaldıysa) yeni gün yüklenir
    var now = ymd(new Date());
    if (now !== today) {
      var wasToday = sel === today || autoSel;
      today = now;
      if (wasToday) { history.replaceState(null, '', location.pathname); location.reload(); return; }
      if (index) dates();
    }
    var ln = 0;
    try { await refreshLive(gen); if (gen !== G) return; ln = render(); }
    catch (e) {}
    finally {
      // bir hata yoklamayı durdurmasın
      if (gen === G) arm(gen, ln);
    }
  }

  // yedek mod: bülten dosyası alınamazsa maçlar sunucudaki canlı skor tablosundan listelenir (tahminsiz)
  // lig başlığı: ülke bayrağı ve adı ("🏴 İngiltere - Premier Lig"); Avrupa kupalarında yok
  // kupa logoları: lisanslı veri kaynağının lig logoları
  var CUPLOGO = __COMP_CUPLOGO__;
  function cupLogo(c) {
    if (!MEDIA.logos) return '';
    return '<img class="cl" loading="lazy" alt="" src="https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/logos/l/' + CUPLOGO[c] + '.png">';
  }
  var LAND = __COMP_LAND__;
  var fallback = false, TITLES = __COMP_NAMES__;
  var CODES = __COMP_ORDER__;
  async function serverDay() {
    var r = await fetch(SB_URL + '/rest/v1/live_fx_v?select=id,comp,home_id,away_id,home_name,away_name,kickoff&day=eq.' + sel + '&order=kickoff', { headers: { apikey: SB_KEY }, cache: 'no-store' });
    if (!r.ok) throw new Error('canlı');
    var matches = (await r.json()).map(function (x) {
      return { key: x.comp + '|' + x.id, comp: x.comp, compTitle: TITLES[x.comp], home: x.home_name, away: x.away_name, homeRaw: x.home_name, awayRaw: x.away_name,
        ha: x.home_id, aa: x.away_id, kickoff: x.kickoff, timeTbd: false, domestic: !CUPLOGO[x.comp], played: false, predictable: false, recs: [],
        homeLogo: 'https://media.api-sports.io/football/teams/' + x.home_id + '.png', awayLogo: 'https://media.api-sports.io/football/teams/' + x.away_id + '.png' };
    });
    matches.sort(function (x, y) { return CODES.indexOf(x.comp) - CODES.indexOf(y.comp) || new Date(x.kickoff) - new Date(y.kickoff); });
    return { date: sel, matches: matches };
  }

  function wait(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }
  async function getIndex() {
    for (var i = 0; ; i++) {
      try { return await getJson(BASE + 'index.json'); }
      catch (e) { if (i >= 2) throw e; await wait(1500 * (i + 1)); }
    }
  }
  // yedek moddan çıkış: bülten dizini yeniden alınabilirse sayfa normal bültene döner
  function retryIndex() {
    setTimeout(async function () {
      if (!fallback) return;
      try { var ix = await getJson(BASE + 'index.json'); } catch (e) { retryIndex(); return; }
      fallback = false; index = ix; updated = ix.updated;
      if (!index.days.some(function (d) { return d.date === sel; })) sel = index.days.some(function (d) { return d.date === today; }) ? today : index.days[0].date;
      dates(); loadDay(true);
    }, 120000);
  }
  // gece yarısı: seçili gün ne olursa olsun "Bugün" etiketi ve tarih şeridi yenilenir
  setInterval(function () {
    var now = ymd(new Date());
    if (now === today) return;
    var wasToday = sel === today || autoSel;
    today = now;
    if (wasToday) { history.replaceState(null, '', location.pathname); location.reload(); return; }
    if (index) dates();
  }, 60000);
  // dünde bekleniyorsa: son maç bitince bugüne geçilir
  setInterval(function () {
    if (!autoSel || !index || !day || day.date !== sel || sel !== yesterday() || day.matches.some(unfinished)) return;
    sel = plainDay(index.days.map(function (d) { return d.date; })); open = {}; dates(); loadDay();
  }, 30000);

  // takım logoları: uygulamayla aynı tek kaynak (logos.json); yoksa puan durumu verisindeki logolar. Gelince liste yenilenir
  var TLOGO = {};
  // hesap eşitlemesi (sync.js bu betikten sonra yüklenir): favori takım / lig değişince liste yeniden çizilir
  window.addEventListener('DOMContentLoaded', function () { if (window.SantraSync) SantraSync.on(function () { if (day) render(); }); });
  // tahmin türlerinin bugüne kadarki isabeti (uygulamayla aynı dosya); gelmezse geçmiş maçlardaki ölçüm
  getJson(BASE + 'record.json').then(function (r) { if (r && r.gold) { TREC = r; if (day) render(); } }).catch(function () {});
  getJson(BASE + 'logos.json').then(function (l) { TLOGO = l || {}; if (day) render(); }).catch(function () {
    return getJson(BASE + 'tables.json').then(function (t) {
      Object.keys(t.comps || {}).forEach(function (k) {
        var c = t.comps[k]; (c.rows || c.table || []).forEach(function (r) { if (r.logo && r.raw) TLOGO[r.raw] = r.logo; });
      });
      if (day) render();
    });
  }).catch(function () {});

  (async function start() {
    try { index = await getIndex(); }
    catch (e) {
      retryIndex();
      fallback = true;
      var base = new Date(today + 'T12:00:00Z'), ds = [];
      for (var i = -3; i <= 7; i++) ds.push({ date: new Date(base.getTime() + i * 864e5).toISOString().slice(0, 10) });
      index = { days: ds };
    }
    updated = index.updated;
    var want = parseHash(), ds = index.days.map(function (d) { return d.date; });
    autoSel = ds.indexOf(want.d) < 0;
    sel = autoSel ? await autoDay(ds) : want.d;
    if (want.d === sel) pendingK = want.k; else if (want.k) missK = true;
    dates(); loadDay();
    // tarayıcının geri / ileri tuşu ya da yapıştırılan maç bağlantısı: adresteki güne geçilir, maç varsa açılır
    window.addEventListener('hashchange', function () {
      var w = parseHash();
      if (!w.d || !index.days.some(function (d) { return d.date === w.d; })) { if (w.k && day) { missK = true; render(); } return; }
      if (w.d !== sel) { sel = w.d; autoSel = false; open = {}; pendingK = w.k; dates(); loadDay(); }
      else if (w.k && day) { pendingK = w.k; render(); }
    });
  })();
})();
</script>""" + SB + M_BOOT, head='<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin><link href="' + _comps.FLAG_FONT_URL + '" rel="stylesheet"><style>.flag{font-family:"Noto Color Emoji","Apple Color Emoji",sans-serif;font-weight:400}@supports (-webkit-touch-callout:none){.flag{font-family:"Apple Color Emoji",sans-serif}}html.apple .flag{font-family:"Apple Color Emoji",sans-serif}.league-card h3 a.lglink{color:inherit;text-decoration:none}.league-card h3 a.lglink:hover{text-decoration:underline}.league-card h3 .go{color:var(--muted);font-weight:600}.league-card h3 .lglink{display:inline-flex;align-items:center;gap:2px}@media (min-width:1000px){.bwrap,.daystrip .wrap{zoom:1.25}}@media (min-width:1400px){.bwrap,.daystrip .wrap{zoom:1.35}}</style>\n')

# Puan durumu / turnuva ağacı (bülten lig başlığından açılır)
import sys as _sys
_sys.dont_write_bytecode = True
_sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import puan as _puan
page("puan.html", "Puan Durumu — Santra Live", "Süper Lig, Avrupa'nın üst ve ikinci liglerinin puan durumları, UEFA kupaları ve yerel kupaların eleme turları.",
     _puan.BODY, _puan.SCRIPT, head=_puan.HEAD)

# ---------------- Yönetim paneli (yalnızca yönetici; yetkiyi veritabanı denetler) ----------------
page("admin.html", "Yönetim — Santra Live", "Santra Live yönetim paneli.", '''
<div class="page-head"><div class="wrap"><h1>Yönetim paneli</h1><p>Şikâyetler, istek / öneri / hata bildirimleri, üyeler ve yorumlar.</p></div></div>
<div class="wrap" style="padding-top:24px;padding-bottom:56px">
  <p id="loading" class="note">Yükleniyor…</p>
  <div id="msg" class="msg hidden"></div>
  <form id="f-login" class="form hidden">
    <p>Yönetici hesabınla giriş yap.</p>
    <label>E-posta<input id="l-email" type="email" required></label>
    <label>Şifre<input id="l-pw" type="password" required></label>
    <div class="row"><button class="btn green" type="submit">Giriş yap</button></div>
  </form>
  <p id="denied" class="msg err hidden">Bu sayfaya erişim yetkin yok.</p>
  <div id="panel" class="hidden">
    <div class="tabs">
      <button data-t="reports" class="on" type="button">Şikâyetler <span id="c-reports" class="pill"></span></button>
      <button data-t="bugs" type="button">İstek, öneri ve hatalar <span id="c-bugs" class="pill"></span></button>
      <button data-t="members" type="button">Üyeler <span id="c-members" class="pill"></span></button>
      <button data-t="banned" type="button">Engelli üyeler <span id="c-banned" class="pill"></span></button>
      <button data-t="comments" type="button">Son yorumlar</button>
    </div>
    <div id="view" class="adm-wrap"></div>
  </div>
</div>
''', SB + '''
<script>
(function () {
  var S = SANTRA, sb = S.client, el = S.el, show = S.show, esc = S.esc, when = S.when;
  var tab = 'reports', me = null, SUP = false;
  // yönetici seviyeleri (supabase/admin_v48.sql): Supervisor herkese (kendisi hariç), yönetici yalnızca yönetici olmayan üyelere
  function canTouch(uid, staff, sup) { return uid !== me && !sup && (SUP || !staff); }
  function msg(t, ok) { var m = el('msg'); m.textContent = t; m.className = 'msg ' + (ok ? 'ok' : 'err'); setTimeout(function () { m.className = 'msg hidden'; }, 4000); }
  function matchName(k) { var p = String(k || '').split('|'); return p.length >= 4 ? p[2] + ' - ' + p[3] + ' (' + p[0] + ')' : k; }
  async function run(q, okText) { var r = await q; if (r.error) { msg(S.tr(r.error)); return false; } if (okText) msg(okText, true); await draw(); return true; }

  var acts = {
    hide: async function (id, v) {
      if (!v) { var c = await sb.from('comment_reports').delete().eq('comment_id', id); if (c.error) return msg(S.tr(c.error)); }
      return run(sb.from('comments').update({ hidden: v }).eq('id', id), v ? 'Yorum gizlendi.' : 'Yorum yeniden görünür (şikâyetleri de temizlendi).');
    },
    delc: function (id) { if (!confirm('Yorum (ve yanıtları) silinsin mi?')) return; return run(sb.from('comments').delete().eq('id', id), 'Yorum silindi.'); },
    clr: async function (id) {
      var r = await sb.from('comment_reports').delete().eq('comment_id', id);
      if (r.error) return msg(S.tr(r.error));
      return run(sb.from('comments').update({ hidden: false }).eq('id', id), 'Şikâyetler temizlendi, yorum yeniden görünür.');
    },
    // uygunsuz profil fotoğrafı / ad şikâyetleri (forum_v47.sql)
    avatar: function (uid) {
      if (!confirm('Üyenin profil fotoğrafı kaldırılsın mı?')) return;
      return run(sb.rpc('admin_clear_avatar', { uid: uid }), 'Profil fotoğrafı kaldırıldı.');
    },
    rename: async function (uid, name) {
      if (!confirm(name + ' adı "uye123456" biçiminde yeni bir adla değiştirilsin mi? Yorumlarındaki ad da değişir.')) return;
      var r = await sb.rpc('admin_reset_username', { uid: uid });
      if (r.error) return msg(S.tr(r.error));
      msg('Yeni adı: ' + r.data, true); await draw();
    },
    ban: function (uid, v) {
      if (uid === me) return msg('Kendini engelleyemezsin.');
      if (!v) return run(sb.rpc('admin_set_ban', { uid: uid, until: null }), 'Engel kaldırıldı.');
      var d = prompt('Engel süresi (gün). Kalıcı engel için 0 yaz:', '7');
      if (d === null) return;
      var days = parseInt(d, 10);
      if (isNaN(days) || days < 0) return msg('Geçerli bir gün sayısı gir.');
      var reason = prompt('Engel sebebi (üye görür, isteğe bağlı). Üye şöyle görür: "Küfürlü yorum nedeniyle hesabın … engellendi."', '') || null;
      var until = days === 0 ? 'infinity' : new Date(Date.now() + days * 864e5).toISOString();
      return run(sb.rpc('admin_set_ban', { uid: uid, until: until, reason: reason }), days === 0 ? 'Üye kalıcı olarak engellendi.' : 'Üye ' + days + ' gün engellendi.');
    },
    // süreli engelde kalan süre (uygulama ve mobil siteyle aynı biçim), saniyede bir güncellenir
    left: function (ms) {
      if (ms <= 0) return 'Engel süresi doldu';
      var s = Math.floor(ms / 1000), d = Math.floor(s / 86400), p = function (n) { return (n < 10 ? '0' : '') + n; };
      return 'Kalan süre: ' + d + ' gün ' + p(Math.floor(s % 86400 / 3600)) + ':' + p(Math.floor(s % 3600 / 60)) + ':' + p(s % 60);
    },
    // yanlışlıkla basılmasın: üyenin kullanıcı adı aynen yazılmadan yetki değişmez (uygulama AdminRoleDialog ile aynı)
    admin: function (uid, v) {
      var name = (ADM.names || {})[uid] || '';
      var typed = prompt((v ? name + ' yönetici olursa bu paneli kullanabilir: yorumları gizleyip silebilir, üyeleri engelleyebilir.' : name + ' artık bu paneli kullanamayacak.') + '\\n\\nOnaylamak için kullanıcı adını yaz:', '');
      if (typed === null) return;
      if (!name || typed.trim() !== name) return msg('Kullanıcı adı eşleşmedi, yetki değişmedi.');
      return run(sb.rpc('admin_set_admin', { uid: uid, make: v }), v ? 'Üye yönetici yapıldı.' : 'Yöneticilik kaldırıldı.');
    },
    status: function (id, v) { return run(sb.from('bug_reports').update({ status: v }).eq('id', id), 'Durum güncellendi.'); },
    note: function (id, v) { return run(sb.from('bug_reports').update({ admin_note: v || null }).eq('id', id), 'Not kaydedildi.'); },
    delb: async function (id) {
      if (!confirm('Bildirim (ve fotoğrafları) silinsin mi?')) return;
      var r = await sb.from('bug_reports').select('attachments').eq('id', id).single();
      if (r.data && r.data.attachments && r.data.attachments.length) {
        var rm = await sb.storage.from('hata-ekleri').remove(r.data.attachments);
        if (rm.error) return msg('Fotoğraflar silinemedi, bildirim silinmedi: ' + S.tr(rm.error));
      }
      return run(sb.from('bug_reports').delete().eq('id', id), 'Bildirim silindi.');
    }
  };
  window.ADM = acts;
  var expired = {};
  setInterval(function () {
    var now = Date.now();
    document.querySelectorAll('.adm-cd').forEach(function (c) {
      var u = +c.getAttribute('data-until'), t = acts.left(u - now);
      if (c.textContent !== t) c.textContent = t;
      if (u <= now && !expired[u]) { expired[u] = 1; draw(); }
    });
  }, 1000);
  var swept = false;
  async function sweepOrphans() {
    if (swept) return; swept = true;
    // sunucu bir yanıtta en fazla 1000 satır verir: hepsi sayfa sayfa okunur (eksik liste kullanılan fotoğrafı sildirmesin)
    var refs = {};
    for (var from = 0; ; from += 1000) {
      var all = await sb.from('bug_reports').select('id, attachments').neq('attachments', '{}').order('id').range(from, from + 999);
      if (all.error) return;
      all.data.forEach(function (x) { (x.attachments || []).forEach(function (p) { refs[p] = 1; }); });
      if (all.data.length < 1000) break;
    }
    var dirs = await sb.storage.from('hata-ekleri').list('', { limit: 1000 });
    if (dirs.error) return;
    var cutoff = new Date(Date.now() - 2 * 864e5).toISOString().slice(0, 10).replace(/-/g, '');
    for (var i = 0; i < dirs.data.length; i++) {
      var d = dirs.data[i].name;
      if (!/^[0-9]{8}$/.test(d) || d >= cutoff) continue;
      var files = await sb.storage.from('hata-ekleri').list(d, { limit: 1000 });
      if (files.error) continue;
      var gone = files.data.map(function (f) { return d + '/' + f.name; }).filter(function (p) { return !refs[p]; });
      if (gone.length) await sb.storage.from('hata-ekleri').remove(gone);
    }
  }
  function b(label, call, cls) { return '<button class="btn small ' + (cls || 'ghost') + '" type="button" onclick="' + call + '">' + label + '</button>'; }

  async function draw() {
    var v = el('view'), html = '';
    if (tab === 'reports') {
      var r = await sb.rpc('admin_reported_comments');
      if (r.error) return msg(S.tr(r.error));
      el('c-reports').textContent = r.data.length || '';
      if (!r.data.length) html = '<p class="note">Şikâyet edilen yorum yok.</p>';
      else html = '<table class="adm"><tr><th>Yorum</th><th>Şikâyet</th><th>Durum</th><th>İşlem</th></tr>' + r.data.map(function (c) {
        var touch = canTouch(c.user_id, c.author_admin, c.author_supervisor);
        return '<tr><td><b>' + esc(c.username) + '</b> · ' + esc(matchName(c.match_key)) + ' · ' + esc(when(c.created_at)) + '<br>' + esc(c.body) + '</td>' +
          '<td><b>' + c.report_count + '</b><br>' + (c.reasons || []).map(function (x) { return '<span class="pill">' + esc(x) + '</span>'; }).join(' ') + '</td>' +
          '<td>' + (c.hidden ? '<span class="pill red">Gizli</span>' : '<span class="pill green">Görünür</span>') + (c.banned ? ' <span class="pill red">Üye engelli</span>' : '') + '</td>' +
          '<td class="adm-actions">' + (touch || c.user_id === me ? b(c.hidden ? 'Göster' : 'Gizle', 'ADM.hide(' + c.id + ',' + !c.hidden + ')') + b('Sil', 'ADM.delc(' + c.id + ')', 'danger') : '') +
          b('Şikâyetleri temizle', 'ADM.clr(' + c.id + ')') +
          (touch && (c.reasons || []).indexOf('Uygunsuz profil fotoğrafı') >= 0 ? b('Fotoğrafı kaldır', "ADM.avatar('" + c.user_id + "')") : '') +
          (touch && (c.reasons || []).indexOf('Uygunsuz ad') >= 0 ? b('Adı değiştir', "ADM.rename('" + c.user_id + "'," + esc(JSON.stringify(c.username)).replace(/"/g, '&quot;') + ')') : '') +
          (!touch ? '' : b(c.banned ? 'Engeli kaldır' : 'Üyeyi engelle', "ADM.ban('" + c.user_id + "'," + !c.banned + ')')) + '</td></tr>';
      }).join('') + '</table>';
    } else if (tab === 'bugs') {
      var r2 = await sb.from('bug_reports').select('*').order('created_at', { ascending: false }).limit(300);
      if (r2.error) return msg(S.tr(r2.error));
      // hiçbir bildirime bağlı olmayan (gönderimi yarıda kalan) 2 günden eski fotoğraflar silinir
      sweepOrphans();
      // kapatılalı 7 günü geçen bildirimlerin fotoğrafları silinir (yer kaplamasın)
      var old = r2.data.filter(function (x) { return x.closed_at && (x.attachments || []).length && Date.now() - new Date(x.closed_at).getTime() > 7 * 864e5; });
      for (var oi = 0; oi < old.length; oi++) {
        var rm = await sb.storage.from('hata-ekleri').remove(old[oi].attachments);
        if (!rm.error) { await sb.from('bug_reports').update({ attachments: [] }).eq('id', old[oi].id); old[oi].attachments = []; }
      }
      el('c-bugs').textContent = r2.data.filter(function (x) { return x.status === 'yeni'; }).length || '';
      // eklerin geçici (1 saatlik) bağlantıları
      var allPaths = [];
      r2.data.forEach(function (x) { (x.attachments || []).forEach(function (pth) { allPaths.push(pth); }); });
      var signed = {};
      if (allPaths.length) {
        var sg = await sb.storage.from('hata-ekleri').createSignedUrls(allPaths, 3600);
        (sg.data || []).forEach(function (o) { if (o.signedUrl) signed[o.path] = o.signedUrl; });
      }
      function pics(x) {
        return (x.attachments || []).map(function (pth) {
          var u = signed[pth];
          return u ? '<a href="' + esc(u) + '" target="_blank" rel="noopener"><img src="' + esc(u) + '" alt="ek" style="width:72px;height:72px;object-fit:cover;border-radius:8px;margin:6px 6px 0 0"></a>' : '<span class="note">(görsel silindi)</span> ';
        }).join('');
      }
      if (!r2.data.length) html = '<p class="note">İstek, öneri ya da hata bildirimi yok.</p>';
      else html = '<table class="adm"><tr><th>Bildirim</th><th>Gönderen</th><th>Durum / not</th><th></th></tr>' + r2.data.map(function (x) {
        var opts = ['yeni', 'inceleniyor', 'çözüldü', 'kapandı'].map(function (s) { return '<option' + (s === x.status ? ' selected' : '') + '>' + s + '</option>'; }).join('');
        return '<tr><td style="min-width:240px">' + esc(when(x.created_at)) + '<br>' + esc(x.body).replace(/\\n/g, '<br>') + (x.attachments && x.attachments.length ? '<div>' + pics(x) + '</div>' : '') + '</td>' +
          '<td>' + esc(x.contact || '') + '<br><span class="note">' + esc(x.source) + (x.app_version ? ' · v' + esc(x.app_version) : '') + '<br>' + esc(x.device || '') + '</span></td>' +
          '<td class="form" style="min-width:180px"><select onchange="ADM.status(' + x.id + ',this.value)">' + opts + '</select>' +
          (x.closed_at && (x.attachments || []).length ? '<span class="note">Fotoğraflar ' + esc(when(new Date(new Date(x.closed_at).getTime() + 7 * 864e5).toISOString())) + ' sonrasında silinir</span>' : '') +
          '<textarea placeholder="Not" onchange="ADM.note(' + x.id + ',this.value)" style="min-height:60px">' + esc(x.admin_note || '') + '</textarea></td>' +
          '<td>' + b('Sil', 'ADM.delb(' + x.id + ')', 'danger') + '</td></tr>';
      }).join('') + '</table>';
    } else if (tab === 'members' || tab === 'banned') {
      var r3 = await sb.rpc('admin_members');
      if (r3.error) return msg(S.tr(r3.error));
      var banned = r3.data.filter(function (m) { return m.banned_until; });
      var active = r3.data.filter(function (m) { return !m.banned_until; }); // engelliler yalnızca kendi sekmesinde
      el('c-members').textContent = active.length || '';
      el('c-banned').textContent = banned.length || '';
      var rows = tab === 'banned' ? banned : active;
      ADM.names = {};
      r3.data.forEach(function (m) { ADM.names[m.id] = m.username; });
      function until(m) { return /^infinity/.test(m.banned_until) || new Date(m.banned_until).getFullYear() > 9000 ? 'kalıcı' : when(m.banned_until) + ' tarihine kadar'; }
      if (!rows.length) html = '<p class="note">' + (tab === 'banned' ? 'Engelli üye yok.' : 'Üye yok.') + '</p>';
      else html = '<table class="adm"><tr><th>Kullanıcı</th><th>E-posta</th><th>Kayıt / son giriş</th><th>Yorum</th><th>Durum</th><th>İşlem</th></tr>' + rows.map(function (m) {
        var st = [];
        if (m.banned_until) st.push('<span class="pill red">Engelli · ' + esc(until(m)) + '</span>' + (/kalıcı/.test(until(m)) ? '' : '<br><b class="adm-cd" data-until="' + new Date(m.banned_until).getTime() + '">' + ADM.left(new Date(m.banned_until).getTime() - Date.now()) + '</b>') + (m.ban_reason ? '<br><span class="note">' + esc(m.ban_reason) + '</span>' : ''));
        if (m.delete_scheduled_for) st.push('<span class="pill red">' + esc(when(m.delete_scheduled_for)) + ' silinecek</span>');
        var acts = '';
        if (canTouch(m.id, m.is_admin, m.is_supervisor)) {
          acts += m.banned_until ? b('Engeli kaldır', "ADM.ban('" + m.id + "',false)") : b('Engelle', "ADM.ban('" + m.id + "',true)", 'danger');
        }
        // yetki değişikliği göze batmasın: işlem düğmelerinde değil, kullanıcı adının altında küçük bağlantı; yalnızca Supervisor
        var role = m.id === me || !SUP || m.is_supervisor ? '' : '<br><a href="#" class="note adm-role" onclick="ADM.admin(\\'' + m.id + '\\',' + !m.is_admin + ');return false">' + (m.is_admin ? 'yöneticiliği kaldır' : 'yönetici yap') + '</a>';
        return '<tr><td><b>' + esc(m.username) + '</b>' + (m.is_supervisor ? ' <span class="pill green">Supervisor</span>' : m.is_admin ? ' <span class="pill green">yönetici</span>' : '') + (m.id === me ? ' <span class="note">(sen)</span>' : '') + role + '</td><td>' + esc(m.email) + '</td>' +
          '<td>' + esc(when(m.created_at)) + (m.last_sign_in ? '<br><span class="note">son giriş ' + esc(when(m.last_sign_in)) + '</span>' : '') + '<br>' + (m.confirmed ? '<span class="pill green">onaylı</span>' : '<span class="pill">onaysız</span>') + '</td>' +
          '<td>' + m.comment_count + '</td><td>' + st.join('<br>') + '</td><td class="adm-actions">' + acts + '</td></tr>';
      }).join('') + '</table>';
    } else {
      var r4 = await sb.from('comments').select('id,user_id,username,body,match_key,hidden,created_at,parent_id').order('created_at', { ascending: false }).limit(150);
      if (r4.error) return msg(S.tr(r4.error));
      // yöneticilerin ve Supervisor'ın yorumlarına yalnızca Supervisor dokunur
      var staff = {};
      ((await sb.rpc('admin_members')).data || []).forEach(function (m) { if (m.is_admin || m.is_supervisor) staff[m.id] = m; });
      if (!r4.data.length) html = '<p class="note">Henüz yorum yok.</p>';
      else html = '<table class="adm"><tr><th>Yorum</th><th>Maç</th><th>Durum</th><th></th></tr>' + r4.data.map(function (c) {
        return '<tr><td><b>' + esc(c.username) + '</b> · ' + esc(when(c.created_at)) + (c.parent_id ? ' · <span class="note">yanıt</span>' : '') + '<br>' + esc(c.body) + '</td>' +
          '<td>' + esc(matchName(c.match_key)) + '</td><td>' + (c.hidden ? '<span class="pill red">Gizli</span>' : '<span class="pill green">Görünür</span>') + '</td>' +
          '<td class="adm-actions">' + (c.user_id === me || !staff[c.user_id] || canTouch(c.user_id, true, staff[c.user_id].is_supervisor) ? b(c.hidden ? 'Göster' : 'Gizle', 'ADM.hide(' + c.id + ',' + !c.hidden + ')') + b('Sil', 'ADM.delc(' + c.id + ')', 'danger') : '') + '</td></tr>';
      }).join('') + '</table>';
    }
    v.innerHTML = html;
  }

  document.querySelectorAll('.tabs button').forEach(function (bt) {
    bt.onclick = function () { tab = bt.getAttribute('data-t'); document.querySelectorAll('.tabs button').forEach(function (x) { x.classList.toggle('on', x === bt); }); draw(); };
  });
  el('f-login').onsubmit = async function (e) {
    e.preventDefault();
    var r = await sb.auth.signInWithPassword({ email: el('l-email').value.trim().toLowerCase(), password: el('l-pw').value });
    if (r.error) return msg(S.tr(r.error));
    start();
  };
  async function start() {
    var s = (await sb.auth.getSession()).data.session;
    show('loading', false);
    if (!s) { show('f-login', true); return; }
    show('f-login', false);
    me = s.user.id;
    var a = await sb.rpc('is_admin');
    try { localStorage.setItem('santra-admin', a.data === true ? '1' : '0'); } catch (e) {}
    if (window.SANTRA_NAV) SANTRA_NAV();
    if (a.data !== true) { show('denied', true); return; }
    // admin_role sunucuda yoksa (v48 öncesi) Supervisor yok sayılır
    var ro = await sb.rpc('admin_role');
    SUP = !ro.error && ro.data === 'supervisor';
    show('panel', true);
    // sekme sayaçları
    sb.rpc('admin_reported_comments').then(function (r) { if (r.data) el('c-reports').textContent = r.data.length || ''; });
    sb.from('bug_reports').select('id', { count: 'exact', head: true }).eq('status', 'yeni').then(function (r) { el('c-bugs').textContent = r.count || ''; });
    draw();
  }
  start();
})();
</script>''', head='<meta name="robots" content="noindex, nofollow">\n')

# Eski bülten adresi (/bulten): uygulamanın paylaştığı maç bağlantıları (App Links bu yolu doğrular) ve eski
# yer imleri ana sayfaya (bülten) aynı tarih / maç ile yönlenir
open(os.path.join(OUT, "bulten.html"), "w", encoding="utf-8").write("""<!doctype html>
<html lang="tr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Santra Live</title><meta name="robots" content="noindex"><link rel="canonical" href="https://santralive.com/">
<script>location.replace('/' + location.search + location.hash);</script>
<meta http-equiv="refresh" content="0;url=/"></head>
<body><p><a href="/">Santra Live</a></p></body></html>
""")
