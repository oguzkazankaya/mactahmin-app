# Logonun sahası: santra anı, yayın kamerası açısından gerçek ölçülerle (orta yuvarlak 9,15 m, çizgi 12 cm)
# perspektifli çim: biçme şeritleri, ot dokusu, tebeşir çizgiler, stadyum ışığı (sol üstten; topun gölgesi sağ öne düşer).
# Çıktı: pitch (çizgisiz çim) ve lines (yalnızca tebeşir çizgiler, saydam) katmanları + ikisinin birleşimi (simge / site).
import numpy as np, os, io, base64, json
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE))
N = 432; SS = 3                       # çıktı 432 px (108 birim x 4), 3x3 örnekleme
CAM_H, CAM_D, FOCAL = 12.0, 15.0, 1.62 # kamera yüksekliği, santra noktasına yatay uzaklığı (m), odak (yarım genişliğe göre)
SPOT_Y = 57.0                          # santra noktasının logodaki yeri (108 birimde)
TEX_M, TEX_N = 48.0, 3072              # çim dokusu: 48 m x 48 m, 1,6 cm/piksel
def camera():
    # kamera (0, H, -D), santra noktasına (0,0,0) bakar
    pos = np.array([0, CAM_H, -CAM_D]); fwd = -pos / np.linalg.norm(pos)
    right = np.array([1., 0, 0]); up = np.cross(fwd, right)
    return pos, fwd, right, up
def project(P):
    pos, fwd, right, up = camera(); v = np.asarray(P, float) - pos
    z = v @ fwd; x = v @ right / z * FOCAL; y = v @ up / z * FOCAL
    return 54 + x * 54, SPOT_Y - y * 54
def rays(n):
    pos, fwd, right, up = camera()
    s = (np.arange(n) + .5) / n * 108
    u, v = np.meshgrid(s, s)
    x = (u - 54) / 54 / FOCAL; y = -(v - SPOT_Y) / 54 / FOCAL
    d = fwd[None, None] + x[..., None] * right + y[..., None] * up
    t = -pos[1] / d[..., 1]                      # yere çarptığı yer
    X = pos[0] + t * d[..., 0]; Z = pos[2] + t * d[..., 2]
    return X, Z, t * np.linalg.norm(d, axis=-1)  # yer koordinatı ve uzaklık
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
    # tebeşir çizgiler (gerçek ölçü): orta saha çizgisi, orta yuvarlak, santra noktası; boya otların arasından görünür
    W = .11                                     # çizgi (simgede okunsun diye biraz kalın)
    r = np.hypot(X, Z)
    mask = np.maximum.reduce([np.abs(Z) < W, np.abs(r - 9.15) < W, r < .30]).astype(np.float32)
    paint = np.clip(.86 + .10 * bl - .10 * np.clip(-bl, 0, None), 0, 1)   # otların arası biraz yeşil kalır
    alpha = mask * paint
    chalk = np.array([236, 246, 236.]) * light[..., None] * (1 - haze) + np.array([120, 160, 120.]) * haze
    def down(a): return a.reshape(N, SS, N, SS, *a.shape[2:]).mean(axis=(1, 3))
    pitch = down(col); la = down(alpha); lc = down(chalk)
    comp = pitch * (1 - la[..., None]) + lc * la[..., None]
    P = Image.fromarray(np.clip(pitch, 0, 255).astype(np.uint8), 'RGB')
    L = Image.fromarray(np.dstack([np.clip(lc, 0, 255), np.clip(la * 255, 0, 255)]).astype(np.uint8), 'RGBA')
    C = Image.fromarray(np.clip(comp, 0, 255).astype(np.uint8), 'RGB')
    return P, L, C
def ball_geom(r=12.5):
    # top santra noktasında durur: alt ucu noktanın biraz altına (kamera yukarıdan baktığı için)
    sx, sy = project([0, 0, 0])
    tx, ty = project([0, .22, 0])
    k = r / ((sy - ty) / 2)               # gerçek top 22 cm; logodaki büyüklüğe oran
    cy = sy - r * 0.93
    # gölge: yerde sağ öne (ışık sol arkadan): topun altındaki temas gölgesi + uzayan yumuşak gölge
    gx, gy = project([0.11 * k * .9, 0, -0.11 * k * .55])
    return dict(cx=54.0, cy=round(cy, 2), r=r, spot=(round(sx, 2), round(sy, 2)), shadow=(round(gx, 2), round(gy, 2)))
if __name__ == '__main__':
    P, L, C = render()
    out = os.path.join(ROOT, 'app/src/main/res/drawable-nodpi'); os.makedirs(out, exist_ok=True)
    P.save(os.path.join(out, 'logo_pitch.webp'), 'WEBP', quality=90, method=6)
    L.save(os.path.join(out, 'logo_lines.webp'), 'WEBP', quality=92, method=6)
    C.save(os.path.join(out, 'logo_field.webp'), 'WEBP', quality=90, method=6)
    b = io.BytesIO(); C.save(b, 'WEBP', quality=80, method=6)
    open(os.path.join(HERE, 'field.b64'), 'w').write(base64.b64encode(b.getvalue()).decode())
    json.dump(ball_geom(), open(os.path.join(HERE, 'ball_geom.json'), 'w'))
    print(ball_geom(), 'saha', len(b.getvalue()))
