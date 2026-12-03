// Google Play mağaza görselleri: simge (512×512), öne çıkan görsel (1024×500) ve çerçeveli telefon ekran görüntüleri
// (1080×2160, en-boy oranı 2:1 sınırı içinde). Ekran görüntüleri uygulamanın ekran görüntüsü testinden alınır:
//   ./gradlew testSiteDebugUnitTest -Pshots --tests '*ScreenshotTest.screens'   (çıktı app/build/shots)
//   node tools/play/graphics.js [app/build/shots] [play]
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '../..');
const SHOTS = path.resolve(process.argv[2] || path.join(ROOT, 'app/build/shots'));
const OUT = path.resolve(process.argv[3] || path.join(ROOT, 'play'));
fs.mkdirSync(OUT, { recursive: true });

// logodaki öğeler (docs/assets/logo.svg): saha çizgisi, yay, sarı nokta, top
const MARK = `<path d="M12,54L96,54" stroke="#B7F0CB" stroke-opacity=".5" stroke-width="2.5" stroke-linecap="round"/>
<path d="M54,25 A29,29 0 1,1 28.89,39.5" fill="none" stroke="#B7F0CB" stroke-width="3.5" stroke-linecap="round"/>
<circle cx="28.89" cy="39.5" r="4" fill="#FFD54F"/><circle cx="54" cy="54" r="19" fill="#fff"/>
<path d="M54,46.5L54,36M61.6,52L71.6,48.7M58.7,61L64.8,69.4M49.3,61L43.2,69.4M46.4,52L36.4,48.7" stroke="#1B2A21" stroke-width="1.6" stroke-linecap="round"/>
<path d="M54,46.5L61.6,52L58.7,61L49.3,61L46.4,52Z" fill="#1B2A21"/>`;
const GRAD = `<defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#13804A"/><stop offset="1" stop-color="#0B4D2C"/></linearGradient></defs>`;
// Play simgeyi kendisi yuvarlatır: tam kare zemin
const ICON = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="512" height="512">${GRAD}<rect width="108" height="108" fill="url(#g)"/>${MARK}</svg>`;
const LOGO = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">${GRAD}<circle cx="54" cy="54" r="54" fill="url(#g)"/>${MARK}</svg>`;

const FONT = ""; // Inter sistemde kurulu olmalı (yoksa sistem yazı tipi)
const BASE = `*{margin:0;box-sizing:border-box} body{font-family:Inter,system-ui,sans-serif}`;

// ekran görüntüleri: dosya, başlık, alt başlık (kırpma: üstten bu kadar piksel atlanır)
const SCREENS = [
  ['maclar.png', 'Günün maçları tek bakışta', 'Ligler, kupalar ve en güçlü tahminler'],
  ['detay.png', '10.000 simülasyonla maç tahmini', 'Sonuç, gol, korner ve kart olasılıkları'],
  ['puan.png', 'Canlı puan durumu', 'Maçlar "şu an bitse" diye tabloya işlenir'],
  ['takim.png', 'Takım sayfaları', 'Form, fikstür ve geçmiş maçlar'],
  ['karne.png', 'Tahmin karnesi', 'Geçmiş tahminlerin ne kadar tuttuğu'],
];

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ deviceScaleFactor: 1 });

  await page.setViewportSize({ width: 512, height: 512 });
  await page.setContent(`<style>${BASE} body{width:512px;height:512px}</style>${ICON}`);
  await page.screenshot({ path: path.join(OUT, 'simge-512.png'), omitBackground: false });

  await page.setViewportSize({ width: 1024, height: 500 });
  await page.setContent(`${FONT}<style>${BASE}
    body{width:1024px;height:500px;background:linear-gradient(135deg,#17944F 0%,#0E5E35 55%,#0A3F25 100%);color:#fff;display:flex;align-items:center;padding:0 72px;gap:48px;overflow:hidden;position:relative}
    .logo{width:220px;height:220px;flex:none;filter:drop-shadow(0 18px 40px rgba(0,0,0,.35))}
    h1{font-size:76px;font-weight:800;letter-spacing:-1.5px}
    p{font-size:30px;font-weight:500;color:#C9F3D8;margin-top:14px;line-height:1.35}
    .arc{position:absolute;right:-160px;top:-160px;width:520px;height:520px;border-radius:50%;border:3px solid rgba(183,240,203,.18)}
    .line{position:absolute;left:0;right:0;top:250px;height:2px;background:rgba(183,240,203,.10)}
  </style><div class="line"></div><div class="arc"></div><div class="logo">${LOGO}</div>
  <div><h1>Santra Live</h1><p>Maç tahminleri, istatistikler<br>ve canlı puan durumu</p></div>`);
  await page.waitForTimeout(800);
  await page.screenshot({ path: path.join(OUT, 'one-cikan-1024x500.png') });

  let n = 0;
  for (const [file, title, sub] of SCREENS) {
    const src = path.join(SHOTS, file);
    if (!fs.existsSync(src)) { console.log('yok: ' + file); continue; }
    const data = 'data:image/png;base64,' + fs.readFileSync(src).toString('base64');
    await page.setViewportSize({ width: 1080, height: 2160 });
    await page.setContent(`${FONT}<style>${BASE}
      body{width:1080px;height:2160px;background:linear-gradient(180deg,#17944F 0%,#0B4D2C 100%);color:#fff;overflow:hidden;text-align:center}
      h1{font-size:68px;font-weight:800;letter-spacing:-1px;margin-top:120px;padding:0 60px}
      p{font-size:36px;font-weight:500;color:#C9F3D8;margin-top:22px;padding:0 60px}
      .phone{position:absolute;left:110px;top:430px;width:860px;height:1860px;border-radius:64px;background:#0A0F0C;padding:18px;box-shadow:0 30px 80px rgba(0,0,0,.45)}
      .scr{width:100%;height:100%;border-radius:48px;overflow:hidden;background:#F2F6F3}
      .scr img{width:100%;display:block}
    </style><h1>${title}</h1><p>${sub}</p><div class="phone"><div class="scr"><img src="${data}"></div></div>`);
    await page.waitForTimeout(500);
    n++;
    await page.screenshot({ path: path.join(OUT, `ekran-${n}.png`) });
  }
  await browser.close();
  console.log('tamam: ' + OUT);
})();
