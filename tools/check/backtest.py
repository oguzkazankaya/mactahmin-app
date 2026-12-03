#!/usr/bin/env python3
# Tahmin isabet ölçümü: Backtest.kt çıktısındaki maç öncesi tahminler bahis piyasasıyla karşılaştırılır.
# Ölçütler: log-loss, Brier, RPS (küçük daha iyi), lig / sezon kırılımı, kalibrasyon, 2.5 üst.
#   python3 tools/check/backtest.py tahminler.csv
import csv, math, sys, collections
rows=[r for r in csv.DictReader(open(sys.argv[1])) if r['oH'] and r['pH']]
def res(r):
    h,a=int(r['hg']),int(r['ag']); return 0 if h>a else (1 if h==a else 2)
def mk(r):
    q=[1/float(r['oH']),1/float(r['oD']),1/float(r['oA'])]; s=sum(q); return [x/s for x in q]
def md(r): return [float(r['pH']),float(r['pD']),float(r['pA'])]
def ll(p,y): return -math.log(max(p[y],1e-9))
def brier(p,y): return sum((p[i]-(1 if i==y else 0))**2 for i in range(3))
def rps(p,y):
    c=0;cp=0;co=0
    for i in range(2):
        cp+=p[i]; co+=1 if i==y else 0; c+=(cp-co)**2
    return c/2
def mix(a,b,w): return [w*a[i]+(1-w)*b[i] for i in range(3)]
def score(fn, sel=lambda r:True):
    R=[r for r in rows if sel(r)]
    out={}
    for name,f in fn.items():
        out[name]=[sum(m(f(r),res(r)) for r in R)/len(R) for m in (ll,brier,rps)]
    return len(R),out
fns={'model':md,'market':mk,'0.5mix':lambda r:mix(md(r),mk(r),.5),'0.3m+0.7mk':lambda r:mix(md(r),mk(r),.3)}
n,o=score(fns); print("ALL n=",n)
for k,v in o.items(): print(f"  {k:12s} logloss {v[0]:.4f} brier {v[1]:.4f} rps {v[2]:.4f}")
print("by league (logloss model / market, rps model / market)")
for c in sorted({r['comp'] for r in rows}):
    n,o=score({'m':md,'k':mk},lambda r:r['comp']==c); print(f"  {c:4s} n={n:4d}  {o['m'][0]:.4f} / {o['k'][0]:.4f}   {o['m'][2]:.4f} / {o['k'][2]:.4f}")
print("by season")
for s in sorted({r['season'] for r in rows}):
    n,o=score({'m':md,'k':mk},lambda r:r['season']==s); print(f"  {s} n={n:4d}  {o['m'][0]:.4f} / {o['k'][0]:.4f}")
# calibration: model probs binned per outcome
print("calibration (model): outcome bin -> mean pred / observed / n")
for i,lab in enumerate("HDA"):
    b=collections.defaultdict(lambda:[0,0,0])
    for r in rows:
        p=md(r)[i]; k=min(int(p*10),9); b[k][0]+=p; b[k][1]+=res(r)==i; b[k][2]+=1
    print(" ",lab," ".join(f"{k/10:.1f}:{v[0]/v[2]:.2f}/{v[1]/v[2]:.2f}({v[2]})" for k,v in sorted(b.items()) if v[2]>=20))
# mean predicted vs actual outcome rates
for f,nm in ((md,'model'),(mk,'market')):
    P=[f(r) for r in rows]; print(nm,"mean H/D/A", [round(sum(p[i] for p in P)/len(P),4) for i in range(3)])
print("actual H/D/A",[round(sum(res(r)==i for r in rows)/len(rows),4) for i in range(3)])
# over 2.5
R=[r for r in rows if r['oO'] and r['oU'] and r['pO25']]
def o25(r): return int(r['hg'])+int(r['ag'])>2
lm=sum(-math.log(float(r['pO25']) if o25(r) else 1-float(r['pO25'])) for r in R)/len(R)
def mko(r):
    a,b=1/float(r['oO']),1/float(r['oU']); return a/(a+b)
lk=sum(-math.log(mko(r) if o25(r) else 1-mko(r)) for r in R)/len(R)
print(f"Over2.5 n={len(R)} logloss model {lm:.4f} market {lk:.4f}; mean pred {sum(float(r['pO25']) for r in R)/len(R):.3f} mk {sum(mko(r) for r in R)/len(R):.3f} actual {sum(o25(r) for r in R)/len(R):.3f}")

# maç listesindeki kısa öneri (uygulama/sitedeki "v" altı): MS 1 / X / 2 ve 2,5 Üst / Alt içinden olasılığı en yüksek olan
def quick(r):
    o = float(r['pO25'])
    c = [('MS1', float(r['pH'])), ('MSX', float(r['pD'])), ('MS2', float(r['pA'])), ('U25', o), ('A25', 1 - o)]
    return max(c, key=lambda x: x[1])
def quick_hit(r, k):
    hg, ag = int(r['hg']), int(r['ag'])
    return {'MS1': hg > ag, 'MSX': hg == ag, 'MS2': hg < ag, 'U25': hg + ag > 2, 'A25': hg + ag <= 2}[k]
def quick_odd(r, k):
    v = r[{'MS1': 'oH', 'MSX': 'oD', 'MS2': 'oA', 'U25': 'oO', 'A25': 'oU'}[k]]
    return float(v) if v else None
Q = {}
for r in rows:
    k, p = quick(r)
    q = Q.setdefault(k, [0, 0, 0.0, 0, 0.0])  # n, tutan, beklenen, oranlı n, oranlı getiri
    h = quick_hit(r, k)
    q[0] += 1; q[1] += h; q[2] += p
    od = quick_odd(r, k)
    if od:
        q[3] += 1; q[4] += (od - 1) if h else -1
tn = sum(q[0] for q in Q.values()); th = sum(q[1] for q in Q.values())
print(f"Kısa öneri n={tn} tuttu %{100 * th / tn:.1f}")
for k, q in sorted(Q.items(), key=lambda x: -x[1][0]):
    roi = f"getiri (piyasa oranıyla) %{100 * q[4] / q[3]:+.1f} (n={q[3]})" if q[3] else ""
    print(f"  {k}: n={q[0]:5d} tuttu %{100 * q[1] / q[0]:.1f}  beklenen %{100 * q[2] / q[0]:.1f}  {roi}")
