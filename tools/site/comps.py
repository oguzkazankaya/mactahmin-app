"""
Sitedeki yarışma listesi: tek kaynak. Uygulamadaki core/Models.kt Competition sırası, adları ve API-Football lig kimlikleriyle
aynı tutulur (yeni lig / kupa eklenince yalnızca burası ve Models.kt değişir). Sayfa betiklerindeki __COMP_*__
yer tutucuları build.py tarafından bu listeden üretilen JavaScript değerleriyle doldurulur.
"""
import json

TR = "\U0001F1F9\U0001F1F7"
ENG = "\U0001F3F4\U000E0067\U000E0062\U000E0065\U000E006E\U000E0067\U000E007F"
ESP = "\U0001F1EA\U0001F1F8"
GER = "\U0001F1E9\U0001F1EA"
ITA = "\U0001F1EE\U0001F1F9"
FRA = "\U0001F1EB\U0001F1F7"

# (kod, ad, API-Football lig kimliği, tür, bayrak, ülke)
COMPS = [
    ("T1", "Süper Lig", 203, "league", TR, "Türkiye"),
    ("E0", "Premier Lig", 39, "league", ENG, "İngiltere"),
    ("SP1", "La Liga", 140, "league", ESP, "İspanya"),
    ("D1", "Bundesliga", 78, "league", GER, "Almanya"),
    ("I1", "Serie A", 135, "league", ITA, "İtalya"),
    ("F1", "Ligue 1", 61, "league", FRA, "Fransa"),
    ("T2", "1. Lig", 204, "league", TR, "Türkiye"),
    ("E1", "Championship", 40, "league", ENG, "İngiltere"),
    ("SP2", "LaLiga 2", 141, "league", ESP, "İspanya"),
    ("D2", "2. Bundesliga", 79, "league", GER, "Almanya"),
    ("I2", "Serie B", 136, "league", ITA, "İtalya"),
    ("F2", "Ligue 2", 62, "league", FRA, "Fransa"),
    ("UCL", "UEFA Şampiyonlar Ligi", 2, "euro", None, None),
    ("UEL", "UEFA Avrupa Ligi", 3, "euro", None, None),
    ("UECL", "UEFA Konferans Ligi", 848, "euro", None, None),
    ("TKF", "Türkiye Kupası", 206, "cup", TR, "Türkiye"),
    ("FAC", "FA Cup", 45, "cup", ENG, "İngiltere"),
    ("EFL", "Lig Kupası (Carabao Cup)", 48, "cup", ENG, "İngiltere"),
    ("CDR", "Kral Kupası (Copa del Rey)", 143, "cup", ESP, "İspanya"),
    ("DFB", "Almanya Kupası (DFB-Pokal)", 81, "cup", GER, "Almanya"),
    ("CIT", "İtalya Kupası (Coppa Italia)", 137, "cup", ITA, "İtalya"),
    ("CDF", "Fransa Kupası (Coupe de France)", 66, "cup", FRA, "Fransa"),
]


def _js(v):
    # ensure_ascii: bayraklar \\uXXXX kaçışlarıyla yazılır (dosya kodlamasından bağımsız)
    return json.dumps(v, ensure_ascii=True, separators=(", ", ": "))


# bayrak yazı tipi: yalnızca kullanılan bayraklar (tam Noto Color Emoji ~720 KB, bu alt küme ~65 KB)
FLAG_FONT_URL = ("https://fonts.googleapis.com/css2?family=Noto+Color+Emoji&display=swap&text="
                 + __import__("urllib.parse").parse.quote("".join(sorted({c[4] for c in COMPS if c[4]}))))

def _team_names():
    """Uygulamadaki takım adları (core/Names.kt DISPLAY): veri adı -> ekranda gösterilen ad (yalnızca farklı olanlar)."""
    import os
    import re
    p = os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main", "java", "com", "mactahmin", "app", "core", "Names.kt")
    try:
        text = open(p, encoding="utf-8").read()
    except OSError:
        return {}
    i = text.find("private val DISPLAY = mapOf(")
    j = text.find("\n    )", i)
    if i < 0 or j < 0:
        return {}
    return {a: b for a, b in re.findall(r'"([^"]+)" to "([^"]+)"', text[i:j]) if a != b}


def broadcast():
    """Türkiye yayıncıları (core/Broadcast.kt): {"from", "until", "tv": {kod: yayıncı}} — uygulamayla tek kaynak."""
    import os
    import re
    p = os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main", "java", "com", "mactahmin", "app", "core", "Broadcast.kt")
    text = open(p, encoding="utf-8").read()
    d = {k: "%04d-%02d-%02d" % tuple(int(x) for x in re.search(k.upper() + r": LocalDate = LocalDate\.of\((\d+), (\d+), (\d+)\)", text).groups())
         for k in ("from", "until")}
    i = text.index("private val TR = mapOf(")
    d["tv"] = dict(re.findall(r'"(\w+)" to "([^"]+)"', text[i:text.index("\n    )", i)]))
    d["note"] = re.search(r'const val NOTE = "([^"]+)"', text).group(1)
    return d


VALUES = {
    "__COMP_ORDER__": _js([c[0] for c in COMPS]),
    "__COMP_NAMES__": _js({c[0]: c[1] for c in COMPS}),
    # bayrak + ülke: ligler ve yerel kupalar (Avrupa kupalarında yok)
    "__COMP_LAND__": _js({c[0]: [c[4], c[5]] for c in COMPS if c[4]}),
    # kupa logosu: lisanslı veri kaynağının lig logosu (yalnızca kupalar)
    "__COMP_CUPLOGO__": _js({c[0]: c[2] for c in COMPS if c[3] != "league"}),
    # bütün yarışmaların logosu (bülten başlığında "bayrak Ülke - logo Lig")
    "__COMP_KIND__": _js({c[0]: c[3] for c in COMPS}),
    "__TEAM_NAMES__": _js(_team_names()),
    "__BROADCAST__": _js(broadcast()),
}


def fill(text):
    for k, v in VALUES.items():
        text = text.replace(k, v)
    return text


# Logosu olmayan / logosu yüklenemeyen takım için arma (uygulamadaki MonogramCrest ile aynı renkler ve baş harfler:
# renk takımın veri adının Java hashCode'una göre seçilir, böylece bir takım uygulamada ve sitede aynı renkte görünür).
CREST_JS = r"""<script>
window.CREST = (function () {
  var C = ['#1E5AA8', '#B3261E', '#0F7A4A', '#6A3FA0', '#C25E00', '#00707A', '#8E244D', '#3B4A5A', '#7A5C00', '#2E6B2E'];
  var SKIP = { fc: 1, cf: 1, cd: 1, ud: 1, sd: 1, ad: 1, sc: 1, ac: 1, afc: 1, sv: 1, fk: 1, sk: 1, club: 1, de: 1, la: 1, el: 1 };
  function hash(s) { var h = 0; for (var i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) | 0; return h; }
  function ini(n) {
    var w = String(n || '').split(/[\s.\-]+/).filter(Boolean);
    var m = w.filter(function (x) { return !SKIP[x.toLowerCase()] && x[0].toLowerCase() !== x[0].toUpperCase(); });
    if (!m.length) m = w;
    var s = m.length >= 2 ? m[0][0] + m[1][0] : (m[0] || '').slice(0, 2);
    return s.toLocaleUpperCase('en');
  }
  function q(s) { return String(s).replace(/[&<>"']/g, function (c) { return '&#' + c.charCodeAt(0) + ';'; }); }
  // name: ekrandaki ad (baş harfler), key: verideki ad (renk); cls: yerine geçtiği görselin sınıfı (boyut aynı kalsın)
  function html(name, key, cls) {
    var n = C.length, c = C[((hash(key || name || '') % n) + n) % n];
    return '<span class="crest ' + q(cls || '') + '" style="background:' + c + '" aria-hidden="true">' + q(ini(name)) + '</span>';
  }
  // logo varsa görsel (yüklenemezse armaya döner), yoksa doğrudan arma
  function img(url, name, key, cls) {
    if (!url || !/^https:\/\//.test(url)) return html(name, key, cls);
    return '<img' + (cls ? ' class="' + q(cls) + '"' : '') + ' src="' + q(url) + '" alt="" loading="lazy" data-n="' + q(name || '') +
      '" data-k="' + q(key || '') + '" onerror="CREST.swap(this)">';
  }
  function swap(el) { el.outerHTML = html(el.getAttribute('data-n'), el.getAttribute('data-k'), el.className); }
  return { html: html, img: img, swap: swap };
})();
</script>"""
