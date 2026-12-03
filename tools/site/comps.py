"""
Sitedeki yarışma listesi: tek kaynak. Uygulamadaki core/Models.kt Competition sırası, adları ve ESPN kısaltmalarıyla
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

# (kod, ad, ESPN kısaltması (yoksa None: veri TFF), tür, bayrak, ülke, ESPN kupa logosu kimliği)
COMPS = [
    ("T1", "Süper Lig", "tur.1", "league", TR, "Türkiye", None),
    ("E0", "Premier Lig", "eng.1", "league", ENG, "İngiltere", None),
    ("SP1", "La Liga", "esp.1", "league", ESP, "İspanya", None),
    ("D1", "Bundesliga", "ger.1", "league", GER, "Almanya", None),
    ("I1", "Serie A", "ita.1", "league", ITA, "İtalya", None),
    ("F1", "Ligue 1", "fra.1", "league", FRA, "Fransa", None),
    ("T2", "1. Lig", None, "league", TR, "Türkiye", None),
    ("E1", "Championship", "eng.2", "league", ENG, "İngiltere", None),
    ("SP2", "LaLiga 2", "esp.2", "league", ESP, "İspanya", None),
    ("D2", "2. Bundesliga", "ger.2", "league", GER, "Almanya", None),
    ("I2", "Serie B", "ita.2", "league", ITA, "İtalya", None),
    ("F2", "Ligue 2", "fra.2", "league", FRA, "Fransa", None),
    ("UCL", "UEFA Şampiyonlar Ligi", "uefa.champions", "euro", None, None, 2),
    ("UEL", "UEFA Avrupa Ligi", "uefa.europa", "euro", None, None, 2310),
    ("UECL", "UEFA Konferans Ligi", "uefa.europa.conf", "euro", None, None, 20296),
    ("TKF", "Türkiye Kupası", None, "cup", TR, "Türkiye", None),
    ("FAC", "FA Cup", "eng.fa", "cup", ENG, "İngiltere", 40),
    ("EFL", "Lig Kupası (Carabao Cup)", "eng.league_cup", "cup", ENG, "İngiltere", 41),
    ("CDR", "Kral Kupası (Copa del Rey)", "esp.copa_del_rey", "cup", ESP, "İspanya", 80),
    ("DFB", "Almanya Kupası (DFB-Pokal)", "ger.dfb_pokal", "cup", GER, "Almanya", 2061),
    ("CIT", "İtalya Kupası (Coppa Italia)", "ita.coppa_italia", "cup", ITA, "İtalya", 2192),
    ("CDF", "Fransa Kupası (Coupe de France)", "fra.coupe_de_france", "cup", FRA, "Fransa", 182),
]


def _js(v):
    # ensure_ascii: bayraklar \\uXXXX kaçışlarıyla yazılır (dosya kodlamasından bağımsız)
    return json.dumps(v, ensure_ascii=True, separators=(", ", ": "))


# bayrak yazı tipi: yalnızca kullanılan bayraklar (tam Noto Color Emoji ~720 KB, bu alt küme ~65 KB)
FLAG_FONT_URL = ("https://fonts.googleapis.com/css2?family=Noto+Color+Emoji&display=swap&text="
                 + __import__("urllib.parse").parse.quote("".join(sorted({c[4] for c in COMPS if c[4]}))))

VALUES = {
    "__COMP_ORDER__": _js([c[0] for c in COMPS]),
    "__COMP_NAMES__": _js({c[0]: c[1] for c in COMPS}),
    "__COMP_SLUG__": _js({c[0]: c[2] for c in COMPS if c[2]}),  # ESPN verisi olmayanlar (TFF) canlı sorguya girmez
    # bayrak + ülke: ligler ve yerel kupalar (Avrupa kupalarında yok)
    "__COMP_LAND__": _js({c[0]: [c[4], c[5]] for c in COMPS if c[4]}),
    "__COMP_CUPLOGO__": _js({c[0]: c[6] for c in COMPS if c[6]}),
    "__COMP_KIND__": _js({c[0]: c[3] for c in COMPS}),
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
