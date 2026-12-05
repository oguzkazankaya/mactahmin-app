# Logonun zemini: kuşbakışı gerçek saha çimi (biçme şeritleri, ot dokusu), stadyum ışığı sol üstten
# (logonun bütün ışık-gölgesi aynı yönden). Çizgiler, yörünge, sarı nokta ve top render.py / android.py / Brand.kt'de vektör.
# Çıktı: drawable-nodpi/logo_pitch.webp (simgenin arka planı, uygulama içi logo) ve site logosuna gömülen kopya (pitch.b64).
import numpy as np, os, io, base64
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE))
N = 432; SS = 3                       # çıktı 432 px (108 birim x 4), 3x3 örnekleme
M_PER_U = 9.15 / 29.0                  # orta yuvarlak logoda 29 birim yarıçap (eski logodaki yörünge)
TEX_M, TEX_N = 48.0, 3072              # çim dokusu: 48 m x 48 m, 1,6 cm/piksel
def rays(n):
    # kuşbakışı: her piksel yerde bir nokta (santra noktası logonun ortasında)
    sc = (np.arange(n) + .5) / n * 108 - 54
    X, Z = np.meshgrid(sc * M_PER_U, -sc * M_PER_U)
    return X, Z, np.zeros_like(X)
def grass_tex(seed=11):
    rng = np.random.default_rng(seed); n = TEX_N
    blades = np.zeros((n, n), np.float32)
    for sig, w in (((1.6, .45), .55), ((3.5, 1.0), .3), ((.7, .7), .35)):
        g = gaussian_filter(rng.standard_normal((n, n)).astype(np.float32), sig); blades += w * g / g.std()
    clumps = gaussian_filter(rng.standard_normal((n // 8, n // 8)).astype(np.float32), 6)
    clumps = np.kron(clumps / clumps.std(), np.ones((8, 8), np.float32))
    wear = gaussian_filter(rng.standard_normal((n // 16, n // 16)).astype(np.float32), 5)
    wear = np.kron(wear / wear.std(), np.ones((16, 16), np.float32))
    return blades, clumps, wear
def sample(tex, X, Z, foot=None):
    i = (Z / TEX_M + .5) * TEX_N; j = (X / TEX_M + .5) * TEX_N
    if foot is None: return map_coordinates(tex, [i, j], order=1, mode='wrap')
    # uzakta bir piksele düşen çok sayıda ot ortalanır (seviyeler arası karışım): titreşen çizgiler oluşmaz
    out = np.zeros_like(X); wsum = np.zeros_like(X)
    for lvl, sig in enumerate((0, 1.5, 3, 6, 12)):
        t = tex if sig == 0 else gaussian_filter(tex, sig, mode='wrap')
        w = np.exp(-((np.log2(np.maximum(foot, .5)) - np.log2(max(sig, .5) * 1.6 + .01)) ** 2) / .8)
        out += w * map_coordinates(t, [i, j], order=1, mode='wrap'); wsum += w
    return out / np.maximum(wsum, 1e-6)
def render():
    n = N * SS
    X, Z, dist = rays(n)
    blades, clumps, wear = grass_tex()
    # bir örneğin yerde kapladığı alan (doku pikseli cinsinden)
    gz = np.hypot(*np.gradient(Z)); gx = np.hypot(*np.gradient(X))
    foot = np.maximum(gz, gx) * SS / (TEX_M / TEX_N) / SS
    bl = sample(blades, X, Z, foot); cl = sample(clumps, X, Z); we = sample(wear, X, Z)
    # uzakta ince doku ortalanır (gerçek kamera gibi): uzaklıkla azalır
    far = np.clip((dist - 8) / 16, 0, 1)
    bl = bl * (1 - .65 * far)
    # biçme şeritleri: orta saha çizgisine paralel 5,5 m bantlar, bir de hafif dama (yan yana 6 m)
    band = np.sign(np.sin((Z + 2.75) / 5.5 * np.pi)) * .5
    band = gaussian_filter(band, SS * .8)
    check = np.sign(np.sin(X / 6.0 * np.pi)) * .5
    sheen = .17 * band + .04 * band * check
    v = .50 + .085 * bl + .035 * cl + .03 * we + sheen
    # stadyum ışığı: sol üstten (sol uzak), kamera tarafına doğru hafif kararma; uzakta hafif pus
    sx = (np.arange(n) + .5) / n * 2 - 1; ux, uy = np.meshgrid(sx, sx)
    light = 1.16 - .26 * np.hypot(ux + .45, uy + .5)
    v = np.clip(v, 0, 1)[..., None]
    dark = np.array([8, 52, 24.]); mid = np.array([30, 120, 48.]); lite = np.array([108, 186, 82.])
    col = np.where(v < .5, dark + (mid - dark) * (v / .5), mid + (lite - mid) * ((v - .5) / .5))
    col = col + np.clip(bl, 0, None)[..., None] * np.array([5, 3, -5.]) * (1 - far[..., None])
    haze = (far * .16)[..., None]
    col = (col * (1 - haze) + np.array([120, 160, 120.]) * haze) * light[..., None]
    def down(a): return a.reshape(N, SS, N, SS, *a.shape[2:]).mean(axis=(1, 3))
    return Image.fromarray(np.clip(down(col), 0, 255).astype(np.uint8), 'RGB')
if __name__ == '__main__':
    P = render()
    out = os.path.join(ROOT, 'app/src/main/res/drawable-nodpi'); os.makedirs(out, exist_ok=True)
    P.save(os.path.join(out, 'logo_pitch.webp'), 'WEBP', quality=90, method=6)
    b = io.BytesIO(); P.save(b, 'WEBP', quality=80, method=6)
    open(os.path.join(HERE, 'pitch.b64'), 'w').write(base64.b64encode(b.getvalue()).decode())
    print('çim', len(b.getvalue()), 'bayt')
