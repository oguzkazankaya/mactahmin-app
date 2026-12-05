# faces.json + çim -> site logosu (docs/assets/logo.svg). Bütün ışık-gölge sol üstten (grass.LIGHT):
# çim aydınlığı, top parlaması, topun sağ alta düşen gölgesi, kenar kabartması ve en üstteki ortak ışık katmanı.
import json, sys, os
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
F = json.load(open(os.path.join(HERE, 'faces.json')))
C = 54; BALL_R = 15.0; RING_R = 29.0
CHALK = '#F3FBF4'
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
def ring_end():
    import math
    a = math.radians(-90 + 300)
    return C + RING_R * math.cos(a), C + RING_R * math.sin(a)
def svg():
    grass = open(os.path.join(HERE, 'grass_216.b64')).read()
    ex, ey = ring_end()
    r = BALL_R
    seams = ''.join(f'<path d="{d}" fill="{c}"/>' for d, c, p in faces(C, C, r))
    return f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 108 108"><defs>
<clipPath id="disc"><circle cx="54" cy="54" r="54"/></clipPath><clipPath id="bc"><circle cx="54" cy="54" r="{r}"/></clipPath>
<radialGradient id="bh" cx="{C - r * .38:.2f}" cy="{C - r * .42:.2f}" r="{r * 1.5:.2f}" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="#fff" stop-opacity=".5"/><stop offset=".35" stop-color="#fff" stop-opacity="0"/><stop offset=".72" stop-color="#06180D" stop-opacity="0"/><stop offset="1" stop-color="#06180D" stop-opacity=".55"/></radialGradient>
<radialGradient id="sh"><stop offset="0" stop-color="#03140A" stop-opacity=".62"/><stop offset=".55" stop-color="#03140A" stop-opacity=".28"/><stop offset="1" stop-color="#03140A" stop-opacity="0"/></radialGradient>
<radialGradient id="sp" cx=".35" cy=".3" r=".75"><stop offset="0" stop-color="#FFF6C4"/><stop offset=".45" stop-color="#FFD54F"/><stop offset="1" stop-color="#C98F00"/></radialGradient>
<radialGradient id="lt" cx="30" cy="27" r="96" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="#fff" stop-opacity=".16"/><stop offset=".45" stop-color="#fff" stop-opacity="0"/><stop offset=".8" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".28"/></radialGradient>
<linearGradient id="rim" x1="16" y1="12" x2="92" y2="96" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="#fff" stop-opacity=".45"/><stop offset=".5" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".4"/></linearGradient>
</defs><g clip-path="url(#disc)">
<image width="108" height="108" preserveAspectRatio="none" xlink:href="data:image/webp;base64,{grass}" href="data:image/webp;base64,{grass}"/>
<path d="M12,54L96,54" stroke="{CHALK}" stroke-opacity=".78" stroke-width="2.2" stroke-linecap="round"/>
<path d="M54,25 A29,29 0 1,1 {ex:.2f},{ey:.2f}" fill="none" stroke="{CHALK}" stroke-opacity=".92" stroke-width="3.2" stroke-linecap="round"/>
<ellipse cx="{ex + 1.1:.2f}" cy="{ey + 1.3:.2f}" rx="4.4" ry="3.6" fill="url(#sh)"/>
<circle cx="{ex:.2f}" cy="{ey:.2f}" r="3.8" fill="url(#sp)"/>
<ellipse cx="{C + r * .34:.2f}" cy="{C + r * .42:.2f}" rx="{r * 1.08:.2f}" ry="{r * .86:.2f}" fill="url(#sh)"/>
<g clip-path="url(#bc)"><circle cx="54" cy="54" r="{r}" fill="#fff"/><g stroke="#25332B" stroke-opacity=".55" stroke-width="{r * .028:.2f}" stroke-linejoin="round">{seams}</g><circle cx="54" cy="54" r="{r}" fill="url(#bh)"/></g>
<circle cx="54" cy="54" r="54" fill="url(#lt)"/>
<circle cx="54" cy="54" r="52.9" fill="none" stroke="url(#rim)" stroke-width="2.2"/>
</g></svg>'''
if __name__ == '__main__':
    open(os.path.join(ROOT, 'docs/assets/logo.svg'), 'w').write(svg())
