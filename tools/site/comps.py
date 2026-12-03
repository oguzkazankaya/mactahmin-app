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

# (kod, ad, ESPN kısaltması, tür, bayrak, ülke, ESPN kupa logosu kimliği)
COMPS = [
    ("T1", "Süper Lig", "tur.1", "league", TR, "Türkiye", None),
    ("E0", "Premier Lig", "eng.1", "league", ENG, "İngiltere", None),
    ("SP1", "La Liga", "esp.1", "league", ESP, "İspanya", None),
    ("D1", "Bundesliga", "ger.1", "league", GER, "Almanya", None),
    ("I1", "Serie A", "ita.1", "league", ITA, "İtalya", None),
    ("F1", "Ligue 1", "fra.1", "league", FRA, "Fransa", None),
    ("E1", "Championship", "eng.2", "league", ENG, "İngiltere", None),
    ("SP2", "LaLiga 2", "esp.2", "league", ESP, "İspanya", None),
    ("D2", "2. Bundesliga", "ger.2", "league", GER, "Almanya", None),
    ("I2", "Serie B", "ita.2", "league", ITA, "İtalya", None),
    ("F2", "Ligue 2", "fra.2", "league", FRA, "Fransa", None),
    ("UCL", "UEFA Şampiyonlar Ligi", "uefa.champions", "euro", None, None, 2),
    ("UEL", "UEFA Avrupa Ligi", "uefa.europa", "euro", None, None, 2310),
    ("UECL", "UEFA Konferans Ligi", "uefa.europa.conf", "euro", None, None, 20296),
    ("FAC", "FA Cup", "eng.fa", "cup", ENG, "İngiltere", 40),
    ("EFL", "Lig Kupası (Carabao Cup)", "eng.league_cup", "cup", ENG, "İngiltere", 41),
    ("CDR", "Kral Kupası (Copa del Rey)", "esp.copa_del_rey", "cup", ESP, "İspanya", 80),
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
    "__COMP_SLUG__": _js({c[0]: c[2] for c in COMPS}),
    # bayrak + ülke: ligler ve yerel kupalar (Avrupa kupalarında yok)
    "__COMP_LAND__": _js({c[0]: [c[4], c[5]] for c in COMPS if c[4]}),
    "__COMP_CUPLOGO__": _js({c[0]: c[6] for c in COMPS if c[6]}),
    "__COMP_KIND__": _js({c[0]: c[3] for c in COMPS}),
}


def fill(text):
    for k, v in VALUES.items():
        text = text.replace(k, v)
    return text
