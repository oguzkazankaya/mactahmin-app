# faces.json + saha (pitch.py) -> site logosu (docs/assets/logo.svg). Bütün ışık-gölge sol üstten (stadyum ışığı):
# saha aydınlığı, top parlaması, topun yerdeki temas ve uzayan gölgesi, kenar kabartması ve en üstteki ortak ışık katmanı.
import json, sys, os
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
F = json.load(open(os.path.join(HERE, 'faces.json')))
G = json.load(open(os.path.join(HERE, 'ball_geom.json')))   # pitch.py: topun santra noktasındaki yeri ve gölgesi
C = 54; BX, BY, BALL_R = G['cx'], G['cy'], G['r']; SPOT = G['spot']; SHADOW = G['shadow']
def lerp(a, b, t): return tuple(round(x + (y - x) * t) for x, y in zip(a, b))
def hx(c): return '#%02X%02X%02X' % c
def faces(cx, cy, r, prec=2):
    out = []
    for f in sorted(F, key=lambda f: f['z']):
        d = 'M' + 'L'.join(f"{cx + x * r:.{prec}f},{cy + y * r:.{prec}f}" for x, y in f['xy']) + 'Z'
        t = f['shade'] ** 0.8
        col = lerp((0x0E, 0x16, 0x12), (0x2E, 0x3D, 0x34), t) if f['pent'] else lerp((0xC4, 0xCD, 0xC8), (0xFF, 0xFF, 0xFF), min(1, t * 1.15))
        out.append((d, hx(col), f['pent']))
    return out
def shadows():
    """topun yerdeki gölgeleri (perspektifte yassı elipsler): uzayan yumuşak gölge ve temas gölgesi -> (cx, cy, rx, ry, koyuluk)"""
    r = BALL_R; sx, sy = SPOT; gx, gy = SHADOW
    return [((sx + gx) / 2 + r * .15, (sy + gy) / 2 - r * .05, r * 1.35, r * .42, .55), (sx + r * .08, sy - r * .02, r * .78, r * .2, .85)]
def svg():
    field = open(os.path.join(HERE, 'field.b64')).read()
    r = BALL_R
    seams = ''.join(f'<path d="{d}" fill="{c}"/>' for d, c, p in faces(BX, BY, r))
    sh = ''.join(f'<ellipse cx="{x:.2f}" cy="{y:.2f}" rx="{a:.2f}" ry="{b:.2f}" fill="url(#sh)" opacity="{o}"/>' for x, y, a, b, o in shadows())
    return f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 108 108"><defs>
<clipPath id="disc"><circle cx="54" cy="54" r="54"/></clipPath><clipPath id="bc"><circle cx="{BX}" cy="{BY}" r="{r}"/></clipPath>
<radialGradient id="bh" cx="{BX - r * .38:.2f}" cy="{BY - r * .42:.2f}" r="{r * 1.5:.2f}" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="#fff" stop-opacity=".55"/><stop offset=".35" stop-color="#fff" stop-opacity="0"/><stop offset=".7" stop-color="#06180D" stop-opacity="0"/><stop offset="1" stop-color="#06180D" stop-opacity=".6"/></radialGradient>
<radialGradient id="sh"><stop offset="0" stop-color="#021008" stop-opacity=".8"/><stop offset=".5" stop-color="#021008" stop-opacity=".4"/><stop offset="1" stop-color="#021008" stop-opacity="0"/></radialGradient>
<radialGradient id="lt" cx="30" cy="27" r="96" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="#fff" stop-opacity=".14"/><stop offset=".45" stop-color="#fff" stop-opacity="0"/><stop offset=".8" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".3"/></radialGradient>
<linearGradient id="rim" x1="16" y1="12" x2="92" y2="96" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="#fff" stop-opacity=".45"/><stop offset=".5" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".4"/></linearGradient>
</defs><g clip-path="url(#disc)">
<image width="108" height="108" preserveAspectRatio="none" xlink:href="data:image/webp;base64,{field}" href="data:image/webp;base64,{field}"/>
{sh}
<g clip-path="url(#bc)"><circle cx="{BX}" cy="{BY}" r="{r}" fill="#fff"/><g stroke="#25332B" stroke-opacity=".55" stroke-width="{r * .028:.2f}" stroke-linejoin="round">{seams}</g><circle cx="{BX}" cy="{BY}" r="{r}" fill="url(#bh)"/></g>
<circle cx="54" cy="54" r="54" fill="url(#lt)"/>
<circle cx="54" cy="54" r="52.9" fill="none" stroke="url(#rim)" stroke-width="2.2"/>
</g></svg>'''
if __name__ == '__main__':
    open(os.path.join(ROOT, 'docs/assets/logo.svg'), 'w').write(svg())
