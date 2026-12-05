// logo -> PWA / iOS simgeleri. Depo kökünden: node tools/logo/icons.js
//  - apple-touch-icon.png (180) ve icon-maskable-512.png: kare, kenarına kadar çim (render.svg(square=True));
//    köşeleri iOS / Android kendisi yuvarlar, yay maskenin güvenli alanında kalır
//  - icon-192.png / icon-512.png: yuvarlak logo (docs/assets/logo.svg), saydam zemin
//  - uygulamanın sistem açılış ekranı: drawable-nodpi/splash_logo.webp (yuvarlak logo, 672 px = 168dp xxxhdpi; drawable/splash_icon)
const {chromium} = require('playwright');
const fs = require('fs');
const {execFileSync} = require('child_process');
const square = execFileSync('python3', ['-c', 'import render; print(render.svg(True))'], {cwd: 'tools/logo'}).toString();
const round = fs.readFileSync('docs/assets/logo.svg', 'utf8');
(async () => {
  const b = await chromium.launch();
  const mk = async (name, size, svg, transparent) => {
    const p = await b.newPage({viewport: {width: size, height: size}});
    await p.setContent(`<body style="margin:0;width:${size}px;height:${size}px;overflow:hidden;background:${transparent ? 'transparent' : '#0E5A31'}">` +
      svg.replace('<svg', `<svg width="${size}" height="${size}" style="display:block"`) + '</body>');
    await p.screenshot({path: 'docs/assets/' + name, omitBackground: transparent});
    await p.close();
  };
  await mk('apple-touch-icon.png', 180, square, false);
  await mk('icon-maskable-512.png', 512, square, false);
  await mk('icon-192.png', 192, round, true);
  await mk('icon-512.png', 512, round, true);
  await mk('../../.splash.png', 672, round, true);
  await b.close();
  execFileSync('python3', ['-c', "from PIL import Image; Image.open('.splash.png').save('app/src/main/res/drawable-nodpi/splash_logo.webp', quality=90, method=6)"]);
  fs.unlinkSync('.splash.png');
})();
