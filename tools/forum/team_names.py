"""Yalnızca takım adından oluşan kullanıcı adlarını yasaklamak için takım adı listesi.

python3 tools/forum/team_names.py ../mactahmin-data/data > /tmp/names.txt
Çıktı: küçük harf, yalnızca a-z0-9 (Türkçe / aksanlı harfler sadeleşir, boşluk ve noktalama atılır), satır başına bir ad.
supabase/username_v47.sql içindeki listeyi bu çıktı oluşturur (lig ve Avrupa kupası takımları; yalnızca yerel kupada / milli maçta görünenler, yani amatör kulüpler ve ülke adları hariç).
Kullanıcı adında "_" ve "." atılıp aynı biçime getirilir: "Real_Madrid" = "realmadrid".
"""
import csv, sys, unicodedata, os, re

AFFIX = {"fc", "sk", "cf", "ac", "afc", "sc", "as", "ss", "ssc", "us", "sv", "bk", "if", "fk", "cd", "ud", "rc",
         "vfb", "vfl", "tsg", "aj", "ogc", "rcd", "sd", "ca", "cp", "sl", "nk", "hnk", "gnk", "ks", "kv", "krc",
         "rsc", "fsv", "ssv", "tsv", "spvgg", "jk", "ik", "aik", "kf", "pfc", "ofk", "1", "1."}

def norm(s):
    s = s.replace("ı", "i").replace("İ", "i").replace("ß", "ss").replace("ø", "o").replace("Ø", "o").replace("æ", "ae").replace("ł", "l")
    s = unicodedata.normalize("NFKD", s.lower())
    return "".join(c for c in s if c.isascii() and c.isalnum())

def variants(name):
    toks = [t for t in name.replace("-", " ").replace("'", " ").split() if t]
    out = {norm(name)}
    core = [t for t in toks if norm(t) not in AFFIX and t.lower() not in AFFIX]
    if core and len(core) < len(toks):
        out.add("".join(norm(t) for t in core))
    return {v for v in out if 3 <= len(v) <= 20}

LEAGUE = {"T1", "E0", "SP1", "D1", "I1", "F1", "T2", "E1", "SP2", "D2", "I2", "F2", "UCL", "UEL", "UECL"}

def main(data):
    names = set()
    with open(os.path.join(data, "teams.csv"), newline="") as f:
        for r in csv.DictReader(f):
            if not LEAGUE & set((r.get("Comps") or "").replace(";", "|").split("|")): continue
            for k in ("Name", "Espn", "Short"):
                if r.get(k): names |= variants(r[k])
    with open(os.path.join(data, "archive", "teams.csv"), newline="") as f:
        for r in csv.DictReader(f):
            comps = {x.split(":")[-1] for x in (r.get("Seasons") or "").split(";")}
            if r.get("Team") and LEAGUE & comps: names |= variants(r["Team"])
    # uygulamanın gösterdiği Türkçe / tam adlar (core/Names.kt: "Kaynak" to "Görünen")
    kt = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app/src/main/java/com/mactahmin/app/core/Names.kt")
    if os.path.exists(kt):
        for a, b in re.findall(r'"([^"]+)" to "([^"]+)"', open(kt, encoding="utf-8").read()):
            names |= variants(a) | variants(b)
    # kişi adı ya da sıradan kelime olarak da çok kullanılan takım adları yasaklanmaz
    names -= {"noah", "fcnoah", "tours"}
    for n in sorted(names): print(n)

if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "../mactahmin-data/data")
