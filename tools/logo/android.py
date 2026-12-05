# faces.json + çim -> uygulama simgesi (arka plan: drawable-nodpi/logo_pitch.webp; ön plan: ic_launcher_foreground.xml),
# bildirim simgesi ve Brand.kt için top yüzleri (BallArt). Işık-gölge render.py ile aynı (sol üst).
import os, math
from render import faces, F, ROOT, HERE, C, BALL_R, RING_R, ring_end
r = BALL_R
ex, ey = ring_end()
def grad_circle(cx, cy, rad, stops, gx=None, gy=None, gr=None, ind='        '):
    gx = cx if gx is None else gx; gy = cy if gy is None else gy; gr = rad if gr is None else gr
    items = '\n'.join(f'{ind}            <item android:offset="{o}" android:color="{c}" />' for o, c in stops)
    return f'''{ind}<path android:pathData="M{cx - rad:.2f},{cy:.2f}a{rad:.2f},{rad:.2f} 0,1 1,{2 * rad:.2f},0a{rad:.2f},{rad:.2f} 0,1 1,{-2 * rad:.2f},0z">
{ind}    <aapt:attr name="android:fillColor">
{ind}        <gradient android:type="radial" android:centerX="{gx:.2f}" android:centerY="{gy:.2f}" android:gradientRadius="{gr:.2f}">
{items}
{ind}        </gradient>
{ind}    </aapt:attr>
{ind}</path>'''
SH = [(0, '#9E03140A'), (0.55, '#4703140A'), (1, '#0003140A')]
def shadow(cx, cy, rx, ry):
    return f'''    <group android:pivotX="{cx:.2f}" android:pivotY="{cy:.2f}" android:scaleY="{ry / rx:.3f}">
{grad_circle(cx, cy, rx, SH)}
    </group>'''
ball_c = f'M{C},{C - r:.0f}a{r},{r} 0,1 1,0 {2 * r:.0f}a{r},{r} 0,1 1,0 {-2 * r:.0f}z'
x = ['<?xml version="1.0" encoding="utf-8"?>',
'<!-- Santra logosu (ön plan; arka plan çim: logo_pitch): orta yuvarlak, orta saha çizgisi ve başlama noktasındaki futbol topu.',
'     Işık sol üstten: top parlaması, sağ alta düşen gölgeler ve ortak ışık katmanı. tools/logo ile üretilir. -->',
'<vector xmlns:android="http://schemas.android.com/apk/res/android"',
'    xmlns:aapt="http://schemas.android.com/aapt"',
'    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">',
'    <path android:strokeColor="#C7F3FBF4" android:strokeWidth="2.2" android:strokeLineCap="round" android:pathData="M12,54L96,54" />',
f'    <path android:strokeColor="#EBF3FBF4" android:strokeWidth="3.2" android:strokeLineCap="round" android:fillColor="#00000000" android:pathData="M54,25 A29,29 0 1,1 {ex:.2f},{ey:.2f}" />',
shadow(ex + 1.1, ey + 1.3, 4.4, 3.6),
grad_circle(ex, ey, 3.8, [(0, '#FFFFF6C4'), (0.45, '#FFFFD54F'), (1, '#FFC98F00')], ex - 1.14, ey - 1.52, 5.7, '    '),
shadow(C + r * .34, C + r * .42, r * 1.08, r * .86),
'    <group>',
f'        <clip-path android:pathData="{ball_c}" />',
f'        <path android:fillColor="#FFFFFFFF" android:pathData="{ball_c}" />']
for d, c, p in faces(C, C, r):
    x.append(f'        <path android:fillColor="#FF{c[1:]}" android:strokeColor="#8C25332B" android:strokeWidth="{r * .028:.2f}" android:strokeLineJoin="round" android:pathData="{d}" />')
x += [grad_circle(C, C, r, [(0, '#80FFFFFF'), (0.35, '#00FFFFFF'), (0.72, '#0006180D'), (1, '#8C06180D')], C - r * .38, C - r * .42, r * 1.5),
'    </group>',
'    <!-- ortak ışık: sol üst aydınlık, sağ alt koyu (çim, çizgiler ve top aynı ışıkta) -->',
'    <path android:pathData="M0,0h108v108h-108z">',
'        <aapt:attr name="android:fillColor">',
'            <gradient android:type="radial" android:centerX="30" android:centerY="27" android:gradientRadius="96">',
'                <item android:offset="0" android:color="#29FFFFFF" />',
'                <item android:offset="0.45" android:color="#00FFFFFF" />',
'                <item android:offset="0.8" android:color="#00000000" />',
'                <item android:offset="1" android:color="#47000000" />',
'            </gradient>',
'        </aapt:attr>',
'    </path>',
'</vector>', '']
open(os.path.join(ROOT, 'app/src/main/res/drawable/ic_launcher_foreground.xml'), 'w').write('\n'.join(x))
# bildirim simgesi: tek renk top, beşgenler oyuk
holes = ' '.join(d for d, c, p in faces(12, 12, 10) if p)
open(os.path.join(ROOT, 'app/src/main/res/drawable/ic_stat_santra.xml'), 'w').write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- bildirim simgesi: tek renk futbol topu (beşgenler oyuk) -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:fillColor="#FFFFFFFF" android:fillType="evenOdd"
        android:pathData="M2,12a10,10 0,1 0,20 0a10,10 0,1 0,-20 0z {holes}"/>
</vector>
''')
# Brand.kt BallArt: birim çember (merkez 0, yarıçap 100)
kt = ['    // gerçek futbol topu (kesik ikosahedron, hafif eğik): yüzler arkadan öne; tools/logo ile üretilir',
      '    private val BALL_FACES: List<Pair<String, Long>> = listOf(']
kt += [f'        "{d}" to 0xFF{c[1:]},' for d, c, p in faces(0, 0, 100, 1)]
kt.append('    )')
open(os.path.join(HERE, 'faces.kt'), 'w').write('\n'.join(kt) + '\n')
print('ön plan, bildirim simgesi yazıldı; BallArt yüzleri', os.path.join(HERE, 'faces.kt'))
