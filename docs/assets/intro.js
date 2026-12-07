// Santra Live — açılış karşılaması (uygulamadaki açılışla aynı sahne: ekran kuşbakışı bir saha, ortada logo,
// logonun orta saha çizgisi ekranın orta saha çizgisine uzanır, üstte ve altta ceza sahaları). Tarayıcı oturumunda
// bir kez gösterilir (ana ekrana eklenen sitede her açılışta). Sayfa hazır olunca (bültende maçlar gelince)
// SantraIntro.done() çağrılır; çağrılmazsa en geç 4 saniyede kapanır.
(function () {
  var root = document.documentElement;
  var box = document.getElementById('intro');
  function noop() {}
  if (!box || !root.classList.contains('intro')) { window.SantraIntro = { done: noop }; return; }
  var canvas = box.querySelector('canvas'), ctx = canvas.getContext('2d');
  var t0 = performance.now(), LOGO = 168, linesP = 0, closed = false, ready = false;
  var reduce = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;

  function draw() {
    var dpr = Math.min(window.devicePixelRatio || 1, 2), w = box.clientWidth || window.innerWidth, h = box.clientHeight || window.innerHeight;
    if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
      canvas.width = Math.round(w * dpr); canvas.height = Math.round(h * dpr);
    }
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    var cx = w / 2, cy = h / 2, big = Math.max(w, h);
    var g = ctx.createLinearGradient(0, 0, 0, h);
    g.addColorStop(0, '#15874F'); g.addColorStop(0.5, '#0E6B3C'); g.addColorStop(1, '#07361F');
    ctx.fillStyle = g; ctx.fillRect(0, 0, w, h);
    // biçme şeritleri
    var bands = 12, band = h / bands;
    ctx.fillStyle = 'rgba(255,255,255,.035)';
    for (var i = 0; i < bands; i += 2) ctx.fillRect(0, i * band, w, band);
    // ışık sol üstten, kenarlarda gölge
    var lx = w * 0.15, ly = h * 0.08, lg = ctx.createRadialGradient(lx, ly, 0, lx, ly, big * 0.8);
    lg.addColorStop(0, 'rgba(255,255,255,.14)'); lg.addColorStop(1, 'rgba(255,255,255,0)');
    ctx.fillStyle = lg; ctx.fillRect(0, 0, w, h);
    var vg = ctx.createRadialGradient(cx, cy, 0, cx, cy, big * 0.72);
    vg.addColorStop(0.5, 'rgba(0,0,0,0)'); vg.addColorStop(1, 'rgba(0,0,0,.34)');
    ctx.fillStyle = vg; ctx.fillRect(0, 0, w, h);
    var p = Math.max(0, Math.min(1, linesP));
    if (p > 0) {
      var sw = 1.6, lr = LOGO / 2, reach = lr + (w / 2 - lr) * p;
      ctx.lineWidth = sw;
      ctx.strokeStyle = 'rgba(243,251,244,.17)';
      ctx.beginPath(); ctx.moveTo(cx - reach, cy); ctx.lineTo(cx - lr, cy); ctx.moveTo(cx + lr, cy); ctx.lineTo(cx + reach, cy); ctx.stroke();
      // ceza sahaları gerçek oranlarla (40,3 x 16,5 m; kale alanı 18,3 x 5,5 m; penaltı yayı 9,15 m)
      var a = 0.17 * p, bh = Math.min(w * 0.25, h * 0.11), bw = bh * 2.44, gw = bh * 1.11, gh = bh * 0.333, ar = bh * 0.555, spot = bh * 0.667;
      ctx.strokeStyle = 'rgba(243,251,244,' + a + ')'; ctx.fillStyle = ctx.strokeStyle;
      [true, false].forEach(function (top) {
        var y0 = top ? -sw : h + sw, dir = top ? 1 : -1;
        ctx.strokeRect((w - bw) / 2, top ? y0 : y0 - bh, bw, bh);
        ctx.strokeRect((w - gw) / 2, top ? y0 : y0 - gh, gw, gh);
        var sy = y0 + dir * spot;
        ctx.beginPath(); ctx.arc(cx, sy, 2, 0, Math.PI * 2); ctx.fill();
        var s = (top ? 36 : 216) * Math.PI / 180;
        ctx.beginPath(); ctx.arc(cx, sy, ar, s, s + 108 * Math.PI / 180); ctx.stroke();
      });
    }
  }
  function ease(x) { return x < 0 ? 0 : x > 1 ? 1 : 1 - Math.pow(1 - x, 3); }
  function frame(now) {
    if (closed) return;
    linesP = reduce ? 1 : ease((now - t0 - 80) / 520);
    draw();
    if (linesP < 1) requestAnimationFrame(frame);
  }
  requestAnimationFrame(frame);
  window.addEventListener('resize', function () { if (!closed) draw(); });

  function close() {
    if (closed) return;
    closed = true;
    box.classList.add('out');
    setTimeout(function () {
      root.classList.remove('intro');
      if (box.parentNode) box.parentNode.removeChild(box);
    }, reduce ? 0 : 320);
  }
  function done() {
    if (ready) return;
    ready = true;
    box.classList.add('ready');
    // en az 0,85 sn görünür (göz açıp kapayıncaya kadar kaybolmasın), hazır olunca çubuk dolar ve 0,25 sn sonra kapanır
    // (uygulamadaki IntroOverlay ile aynı süreler; kullanıcı isteğiyle hızlandırıldı)
    var wait = Math.max(250, 850 - (performance.now() - t0));
    setTimeout(close, wait);
  }
  setTimeout(done, 4000);
  // bülten dışındaki sayfalar yüklenince kapanır
  if (!box.hasAttribute('data-wait')) { if (document.readyState === 'complete') done(); else window.addEventListener('load', done); }
  // dokununca / tıklayınca / tuşa basınca hemen geçilir
  box.addEventListener('click', close);
  document.addEventListener('keydown', function k() { close(); document.removeEventListener('keydown', k); });
  window.SantraIntro = { done: done };
})();
