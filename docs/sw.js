// Santra Live — seyrek değişen dosyalar tarayıcıda saklanır, her açılışta yeniden indirilmez.
//  - Takım ve kupa logoları (veri deposundaki logo önbelleği ve media.api-sports.io, lisanslı veri kaynağı): saklanan kopya hemen gösterilir; 30 günden eskiyse arka planda
//    güncel mi diye bakılır ve gerekirse yenisiyle değiştirilir.
//  - Sürüm etiketli site dosyaları (/assets/...?v=...): içerik değişince etiket de değiştiği için kalıcı saklanır;
//    eski sürümleri silinir.
//  - Yazı tipi dosyaları (fonts.gstatic.com): adresleri içerikle birlikte değişir, kalıcı saklanır.
// Sayfalar, bülten ve puan durumu verisi saklanmaz: her zaman ağdan gelir.
var LOGO = 'santra-logolar-v2', STATIC = 'santra-statik-v1';
var KEEP = [LOGO, STATIC];
var LOGO_MAX = 800, STATIC_MAX = 60;
var CHECK_MS = 30 * 24 * 60 * 60 * 1000;
var STAMP = 'x-santra-saklandi';

self.addEventListener('install', function () { self.skipWaiting(); });
self.addEventListener('activate', function (e) {
  e.waitUntil(caches.keys().then(function (ks) {
    return Promise.all(ks.filter(function (k) { return k.indexOf('santra-') === 0 && KEEP.indexOf(k) < 0; }).map(function (k) { return caches.delete(k); }));
  }).then(function () { return self.clients.claim(); }));
});

function trim(cache, max) {
  return cache.keys().then(function (ks) {
    if (ks.length <= max) return;
    return Promise.all(ks.slice(0, ks.length - max).map(function (k) { return cache.delete(k); }));
  });
}

// yanıtı saklama zamanıyla birlikte saklar
function store(cache, key, res, max) {
  return res.clone().blob().then(function (body) {
    var h = new Headers(res.headers);
    h.set(STAMP, String(Date.now()));
    return cache.put(key, new Response(body, { status: res.status, statusText: res.statusText, headers: h }));
  }).then(function () { return trim(cache, max); }).catch(function () {});
}

// CORS ile alınabilen yanıt saklanır; alınamazsa dosya yine normal yoldan gösterilir (saklanmaz)
function fetchAndStore(cache, req, key, max) {
  return fetch(key, { mode: 'cors', credentials: 'omit' }).then(function (res) {
    if (res.ok) store(cache, key, res, max);
    return res;
  }).catch(function () { return fetch(req); });
}

function logo(e, url) {
  var key = url.href;
  e.respondWith(caches.open(LOGO).then(function (cache) {
    return cache.match(key).then(function (hit) {
      if (!hit) return fetchAndStore(cache, e.request, key, LOGO_MAX);
      var t = Number(hit.headers.get(STAMP)) || 0;
      if (Date.now() - t > CHECK_MS) {
        // eski kopya hemen gösterilir; arka planda yenisi alınır (alınamazsa eski kopya kalır)
        e.waitUntil(fetch(key, { mode: 'cors', credentials: 'omit', cache: 'no-cache' }).then(function (res) {
          if (res.ok) return store(cache, key, res, LOGO_MAX);
        }).catch(function () {}));
      }
      return hit;
    });
  }));
}

function immutable(e, url, sameOrigin) {
  var key = url.href;
  e.respondWith(caches.open(STATIC).then(function (cache) {
    return cache.match(key).then(function (hit) {
      if (hit) return hit;
      var p = sameOrigin
        ? fetch(e.request).then(function (res) { if (res.ok) store(cache, key, res, STATIC_MAX); return res; })
        : fetchAndStore(cache, e.request, key, STATIC_MAX);
      if (sameOrigin) {
        // aynı dosyanın eski sürümleri (farklı ?v=) silinir
        cache.keys().then(function (ks) {
          ks.forEach(function (k) { var u = new URL(k.url); if (u.pathname === url.pathname && u.href !== key) cache.delete(k); });
        }).catch(function () {});
      }
      return p;
    });
  }));
}

self.addEventListener('fetch', function (e) {
  var req = e.request;
  if (req.method !== 'GET') return;
  var url;
  try { url = new URL(req.url); } catch (x) { return; }
  if (url.hostname === 'media.api-sports.io' && /\.(png|svg|jpe?g|webp)$/i.test(url.pathname)) return logo(e, url);
  if (url.hostname === 'raw.githubusercontent.com' && url.pathname.indexOf('/oguzkazankaya/mactahmin-data/main/logos/') === 0) return logo(e, url);
  if (url.origin === self.location.origin && url.pathname.indexOf('/assets/') === 0 && url.searchParams.has('v')) return immutable(e, url, true);
  if (url.hostname === 'fonts.gstatic.com') return immutable(e, url, false);
});
