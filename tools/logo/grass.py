# Logonun çim zemini: biçilmiş saha şeritleri, ot dokusu ve sol üstten gelen ışık (logonun bütün ışık-gölgesi aynı yönden).
# Çıktı: uygulama (drawable-nodpi/logo_grass.webp, simgenin arka planı ve uygulama içi logo) ve site logosuna gömülen küçük kopya.
import numpy as np, os, io, base64
from PIL import Image
from scipy.ndimage import gaussian_filter, rotate
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE))
N = 432                      # 108 birim x 4
LIGHT = (-0.42, -0.48)       # ışığın geldiği yön (merkeze göre, birim çember): sol üst
def grass(n=N, seed=7):
    rng = np.random.default_rng(seed)
    blades = np.zeros((n, n))
    for ang, w in ((0, .5), (-12, .25), (14, .25)):      # otlar hafif farklı eğimlerde
        g = rng.standard_normal((n, n))
        g = gaussian_filter(g, (n / 150, n / 650))          # dikey kısa, ince lifler
        if ang: g = rotate(g, ang, reshape=False, mode='wrap')
        blades += w * g / g.std()
    fine = gaussian_filter(rng.standard_normal((n, n)), .6); fine /= fine.std()
    clumps = gaussian_filter(rng.standard_normal((n, n)), n / 30); clumps /= clumps.std()
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1           # -1..1
    # biçme şeritleri: orta saha çizgisine paralel, kenarları yumuşak
    st = np.tanh(np.sin((y + 1) * np.pi * 2.5 + 0.6) * 5) * 0.5
    v = 0.52 + 0.10 * blades + 0.07 * fine + 0.04 * clumps + 0.20 * st
    # ışık: sol üst aydınlık, sağ alt koyu; kenarlara doğru hafif kararma
    lx, ly = LIGHT
    d = np.hypot(x - lx, y - ly)
    light = 1.18 - 0.30 * d
    vign = 1 - 0.22 * np.clip(np.hypot(x, y) - 0.55, 0, None) ** 1.5
    v = np.clip(v, 0, 1)
    dark = np.array([10, 58, 30.]); mid = np.array([24, 118, 58.]); lite = np.array([92, 178, 88.])
    t = v[..., None]
    col = np.where(t < .5, dark + (mid - dark) * (t / .5), mid + (lite - mid) * ((t - .5) / .5))
    # ot uçlarında hafif sarımsı ton
    tips = np.clip(blades, 0, None)[..., None] * np.array([6, 3, -6.])
    col = (col + tips) * (light * vign)[..., None]
    return Image.fromarray(np.clip(col, 0, 255).astype(np.uint8), 'RGB')
if __name__ == '__main__':
    im = grass()
    out = os.path.join(ROOT, 'app/src/main/res/drawable-nodpi'); os.makedirs(out, exist_ok=True)
    im.save(os.path.join(out, 'logo_grass.webp'), 'WEBP', quality=88, method=6)
    b = io.BytesIO(); im.resize((216, 216), Image.LANCZOS).save(b, 'WEBP', quality=80, method=6)
    open(os.path.join(HERE, 'grass_216.b64'), 'w').write(base64.b64encode(b.getvalue()).decode())
    print('çim:', os.path.getsize(os.path.join(out, 'logo_grass.webp')), 'bayt; site kopyası', len(b.getvalue()), 'bayt')
