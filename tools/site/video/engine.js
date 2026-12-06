// Anlatım videolarının ortak zaman çizelgesi (ios.html, android.html): bütün hareketler Web Animations ile tek çizelgede,
// duraklatılmış; record.js her kare için seek(ms) çağırıp ekran görüntüsü alır (kare kare, kayıpsız).
var E = { T: 0, P: {}, tracks: [], slow: 1.4, EASE: 'cubic-bezier(.2,0,0,1)' };
/** öğenin ekrandaki ortası (sahne 2 kat büyütülmüş çizilir) */
E.center = function (id) { var r = document.getElementById(id).getBoundingClientRect(); return [(r.left + r.width / 2) / 2, (r.top + r.height / 2) / 2]; };
E.track = function (el, prop, pts) { E.tracks.push([typeof el === 'string' ? document.getElementById(el) : el, prop, pts]); };
/** sıradaki zaman noktası: öncekinden ms sonra (okumaya zaman kalsın diye yavaşlatılır) */
E.at = function (name, ms) { E.T += Math.round(ms * E.slow); E.P[name] = E.T; return E.T; };
/** parmak: her dokunuştan önce hedefe süzülür, dokunuşta küçülür ve sarı halka yayılır. taps: [[ms, [x, y]]] */
E.finger = function (taps, x0, hideAt) {
  var fp = [[0, 'translate(' + x0[0] + 'px,' + x0[1] + 'px) scale(1)']], fo = [[0, 0], [500, 1]];
  var rp = [[0, 'translate(0px,0px) scale(.6)']], ro = [[0, 0]], prev = x0;
  taps.forEach(function (tp, i) {
    var ts = tp[0], p = tp[1], tr = function (s) { return 'translate(' + p[0] + 'px,' + p[1] + 'px) scale(' + s + ')'; };
    var moveStart = Math.max(i ? taps[i - 1][0] + 450 : 600, ts - 1100);
    fp.push([moveStart, 'translate(' + prev[0] + 'px,' + prev[1] + 'px) scale(1)'], [ts - 200, tr(1)], [ts - 60, tr(.78)], [ts + 160, tr(1)]);
    rp.push([ts - 61, tr(.6)], [ts + 450, tr(1.9)]);
    ro.push([ts - 61, 0], [ts - 60, 1], [ts + 450, 0]);
    prev = p;
  });
  fo.push([hideAt, 1], [hideAt + 200, 0]);
  E.track('finger', 'transform', fp); E.track('finger', 'opacity', fo);
  E.track('ring', 'transform', rp); E.track('ring', 'opacity', ro);
};
/** üstteki adım yazısı: capT[i] anında steps[i] */
E.captions = function (steps, capT) {
  E.steps = steps; E.capT = capT;
  E.track('cap', 'opacity', [[0, 0], [300, 0], [600, 1], [E.T - 250, 1], [E.T, 0]]);
  var pts = [[0, 'translateY(0) scale(1)']];
  capT.slice(1).forEach(function (c) { pts.push([c - 160, 'translateY(0) scale(1)'], [c, 'translateY(-6px) scale(.96)'], [c + 220, 'translateY(0) scale(1)']); });
  E.track('cap', 'transform', pts);
};
/** dokunulan öğe kısa süre koyulaşır */
E.press = function (id, ms, color) { E.track(id, 'background', [[0, 'transparent'], [ms - 60, 'transparent'], [ms, color], [ms + 300, color], [ms + 600, color]]); };
E.finish = function () {
  var T = E.T;
  var anims = E.tracks.map(function (tr) {
    var pts = tr[2].slice().sort(function (a, b) { return a[0] - b[0]; });
    if (pts[0][0] > 0) pts.unshift([0, pts[0][1]]);
    if (pts[pts.length - 1][0] < T) pts.push([T, pts[pts.length - 1][1]]);
    var kf = pts.map(function (p) { var k = { offset: Math.min(1, Math.max(0, p[0] / T)), easing: E.EASE }; k[tr[1]] = p[1]; return k; });
    for (var i = 1; i < kf.length; i++) if (kf[i].offset < kf[i - 1].offset) kf[i].offset = kf[i - 1].offset;
    var a = tr[0].animate(kf, { duration: T, fill: 'both' });
    a.pause();
    return a;
  });
  function capAt(ms) { var i = 0; for (var k = 0; k < E.capT.length; k++) if (ms >= E.capT[k]) i = k; return E.steps[Math.min(i, E.steps.length - 1)]; }
  window.DURATION = T;
  window.seek = function (ms) {
    anims.forEach(function (a) { a.currentTime = Math.min(ms, T - 0.01); });
    var c = capAt(ms);
    document.getElementById('capn').textContent = c[0];
    document.getElementById('capt').innerHTML = c[1];
  };
  seek(0);
  window.READY = true;
};
