// Kurulum anlatım videoları: sahneler (ios.html, android.html) kare kare çekilir, ffmpeg ile MP4 (H.264) yapılır.
// Depo kökünden: node tools/site/video/record.js  ->  docs/assets/ios26.mp4, ios-eski.mp4, android.mp4 (+ .jpg kapak)
// Tek kare denemesi: node tools/site/video/record.js kare <sahne?param> <ms> <çıktı.png>  (ör. 'ios.html?v=26' 4000 k.png)
const {chromium} = require('playwright');
const fs = require('fs');
const path = require('path');
const {execFileSync} = require('child_process');
const os = require('os');
const FPS = 30;
const dirUrl = 'file://' + __dirname + '/';
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({viewport: {width: 780, height: 1688}});
  if (process.argv[2] === 'kare') {
    await p.goto(dirUrl + process.argv[3]);
    await p.waitForFunction('window.READY');
    await p.evaluate(ms => seek(ms), +process.argv[4]);
    await p.screenshot({path: process.argv[5] || 'kare.png'});
    await b.close();
    return;
  }
  for (const [scene, out] of [['ios.html?v=26', 'ios26'], ['ios.html?v=old', 'ios-eski'], ['android.html', 'android']]) {
    if (process.argv[2] && process.argv[2] !== out) continue;
    await p.goto(dirUrl + scene);
    await p.waitForFunction('window.READY');
    await p.evaluate(() => document.fonts.ready);
    await p.waitForTimeout(300);
    const dur = await p.evaluate('DURATION');
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'iosv-'));
    const n = Math.ceil(dur / 1000 * FPS);
    for (let f = 0; f <= n; f++) {
      await p.evaluate(ms => seek(ms), f * 1000 / FPS);
      await p.screenshot({path: path.join(dir, String(f).padStart(5, '0') + '.png')});
    }
    const mp4 = path.resolve('docs/assets/' + out + '.mp4');
    execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-framerate', String(FPS), '-i', path.join(dir, '%05d.png'),
      '-vf', 'scale=540:-2:flags=lanczos', '-c:v', 'libx264', '-profile:v', 'main', '-pix_fmt', 'yuv420p', '-crf', '26',
      '-preset', 'slow', '-movflags', '+faststart', '-an', mp4]);
    // kapak: ilk adımın karesi
    execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-i', path.join(dir, String(Math.round(FPS * 1.2)).padStart(5, '0') + '.png'),
      '-vf', 'scale=540:-2', '-q:v', '5', path.resolve('docs/assets/' + out + '.jpg')]);
    fs.rmSync(dir, {recursive: true, force: true});
    console.log(out, (fs.statSync(mp4).size / 1024).toFixed(0) + ' KB', (dur / 1000).toFixed(1) + ' sn');
  }
  await b.close();
})();
