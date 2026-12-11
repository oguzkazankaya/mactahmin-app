// Santra Live mobil site: uygulamanın birebir kopyası. Bu dosya kabuk: sayfa yığını (geri oku, geçiş animasyonları),
// üst çubuk (ui/App.kt TopAppBar), yan menü (ui/SideMenu.kt), tema (ui/Theme.kt ThemePrefs), veri yükleme, ortak parçalar
// (ui/Components.kt, Motion.kt, Brand.kt). Ekranlar ayrı dosyalarda, ilk açılışta yüklenir (ROUTES).
//
// Ekran yazmak (docs/assets/m/<dosya>.js):
//   M.page('takim', {
//     title: function (p) { return 'Galatasaray'; },        // üst çubuk başlığı (p.args: adresteki parçalar)
//     actions: function (p, ctx) { return [ {icon:'share', label:'Paylaş', on: fn} | {html:'...', bind: fn(el)} ]; },
//     render: function (ctx) { ... }                         // ctx.el: sayfa kabı, ctx.p: parametreler, ctx.state: sayfanın
//   });                                                      // kalıcı durumu (geri dönünce aynı), ctx.alive(): sayfa hâlâ açık mı
//   Bağlantı: M.href('takim', 'Galatasaray', '2627') -> '#/takim/Galatasaray/2627'; M.go(...) aynı adrese gider.
//   Aynı derinlikte değiştirme (ör. sezon / lig seçici): M.replace('takim', ...).
//   Veri: M.json('data/bulletin/index.json'), M.text('data/2627/T1.csv') (veri deposunun kökünden; önbellekli).
//   Parçalar: M.card, M.section, M.tabs, M.chip, M.empty, M.skeleton, M.crest, M.compTitle, M.formBadges, M.icon ...
(function () {
  'use strict';
  var D = document, H = D.documentElement;
  var META = window.MMETA || { comps: [], names: {} };
  var M = window.M = {};
  M.meta = META;

  // ---------------------------------------------------------------- yardımcılar
  M.esc = function (s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); };
  M.$ = function (sel, root) { return (root || D).querySelector(sel); };
  M.$$ = function (sel, root) { return Array.prototype.slice.call((root || D).querySelectorAll(sel)); };
  M.h = function (html) { var t = D.createElement('template'); t.innerHTML = html.trim(); return t.content.firstElementChild; };
  M.on = function (root, ev, sel, fn) {
    root.addEventListener(ev, function (e) { var t = e.target.closest(sel); if (t && root.contains(t)) fn.call(t, e, t); });
  };
  M.lower = function (s) { return String(s || '').toLocaleLowerCase('tr'); };
  M.upper = function (s) { return String(s || '').toLocaleUpperCase('tr'); };
  M.pct = function (x) { return '%' + Math.round(x * 100); };
  M.num = function (x, d) { return Number(x).toLocaleString('tr-TR', { minimumFractionDigits: d || 0, maximumFractionDigits: d || 0 }); };

  // ---------------------------------------------------------------- tarih (Türkiye saati)
  var TZ = 'Europe/Istanbul';
  function fmt(o) { return new Intl.DateTimeFormat('tr-TR', Object.assign({ timeZone: TZ }, o)); }
  var F = { hm: fmt({ hour: '2-digit', minute: '2-digit' }), wd: fmt({ weekday: 'short' }), dm: fmt({ day: 'numeric', month: 'short' }),
    dmy: fmt({ day: '2-digit', month: '2-digit', year: '2-digit' }), long: fmt({ day: 'numeric', month: 'long', weekday: 'long' }),
    dml: fmt({ day: 'numeric', month: 'long' }), full: fmt({ day: 'numeric', month: 'long', year: 'numeric', weekday: 'long' }), ymd: fmt({ year: 'numeric', month: '2-digit', day: '2-digit' }) };
  M.date = {
    hm: function (d) { return F.hm.format(new Date(d)); },
    weekday: function (d) { return F.wd.format(new Date(d)).replace('.', ''); },
    dayMonth: function (d) { return F.dm.format(new Date(d)); },
    short: function (d) { return F.dmy.format(new Date(d)); },
    long: function (d) { return F.long.format(new Date(d)); },
    dayMonthLong: function (d) { return F.dml.format(new Date(d)); },
    // "6 Aralık 2026 Pazar" (Maç bilgisi)
    full: function (d) { return F.full.format(new Date(d)); },
    // "2026-12-06" (Türkiye günü)
    ymd: function (d) { var p = F.ymd.formatToParts(new Date(d)), o = {}; p.forEach(function (x) { o[x.type] = x.value; }); return o.year + '-' + o.month + '-' + o.day; },
    today: function () { return M.date.ymd(Date.now()); },
    // YYYY-MM-DD gününü öğlen saatine çevirir (biçimlendirmek için)
    noon: function (ymd) { return new Date(ymd + 'T12:00:00+03:00'); },
    shift: function (ymd, n) { var t = new Date(ymd + 'T12:00:00Z'); t.setUTCDate(t.getUTCDate() + n); return t.toISOString().slice(0, 10); },
  };

  // ---------------------------------------------------------------- veri
  // veri deposunun kökü (deneme için tarayıcıda localStorage 'santra-veri-kok' = '/_veri/' gibi başka kök verilebilir)
  var ROOT = 'https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/';
  try { ROOT = localStorage.getItem('santra-veri-kok') || ROOT; } catch (e) {}
  M.ROOT = ROOT;
  M.url = function (path) { return /^(https?:)?\//.test(path) ? path : ROOT + path; };
  var cache = {};
  function load(path, kind, opt) {
    var key = kind + '|' + path;
    var c = cache[key];
    var fresh = opt && opt.maxAge != null;
    if (c && (!fresh || Date.now() - c.at < opt.maxAge)) return c.p;
    var p = fetch(M.url(path), { cache: fresh ? 'no-cache' : 'default' }).then(function (r) {
      if (!r.ok) throw new Error(r.status + ' ' + path);
      return kind === 'json' ? r.json() : r.text();
    });
    cache[key] = { p: p, at: Date.now() };
    p.catch(function () { if (cache[key] && cache[key].p === p) delete cache[key]; });
    return p;
  }
  /** JSON (veri deposu kökünden yol ya da tam adres). opt.maxAge: ms, eskiyse yeniden istenir */
  M.json = function (path, opt) { return load(path, 'json', opt); };
  M.text = function (path, opt) { return load(path, 'text', opt); };
  /** CSV -> nesne dizisi (ilk satır başlık; tırnaklı alanlar) */
  M.csv = function (text) {
    var rows = [], row = [], f = '', q = false, i = 0, c;
    for (; i < text.length; i++) {
      c = text[i];
      if (q) { if (c === '"') { if (text[i + 1] === '"') { f += '"'; i++; } else q = false; } else f += c; }
      else if (c === '"') q = true;
      else if (c === ',') { row.push(f); f = ''; }
      else if (c === '\n' || c === '\r') { if (c === '\r' && text[i + 1] === '\n') i++; row.push(f); f = ''; if (row.length > 1 || row[0] !== '') rows.push(row); row = []; }
      else f += c;
    }
    if (f !== '' || row.length) { row.push(f); rows.push(row); }
    var hd = rows.shift() || [];
    return rows.map(function (r) { var o = {}; hd.forEach(function (h, j) { o[h] = r[j] == null ? '' : r[j]; }); return o; });
  };
  M.bulletin = {
    index: function () { return M.json('data/bulletin/index.json', { maxAge: 120e3 }); },
    day: function (d) { return M.json('data/bulletin/' + d + '.json', { maxAge: 120e3 }); },
    logos: function () { return M.json('data/bulletin/logos.json'); },
    tables: function () { return M.json('data/bulletin/tables.json', { maxAge: 300e3 }); },
    record: function () { return M.json('data/bulletin/record.json', { maxAge: 600e3 }); },
  };
  // takım logoları (ad -> adres): ilk çizimde yoksa arma çizilir, gelince sayfalar yeniden çizebilir
  M.logos = {};
  M.bulletin.logos().then(function (l) { M.logos = l || {}; }).catch(function () {});

  // ---------------------------------------------------------------- yarışmalar, takım adları
  var COMPS = {};
  META.comps.forEach(function (c, i) {
    // dir: veri klasörü (lig: data/<sezon>, Avrupa: data/euro, yerel kupa: data/cup, milli: data/national)
    COMPS[c.code] = Object.assign({ ordinal: i, domestic: c.kind === 'league', euro: c.kind === 'euro', cup: c.kind !== 'league', national: c.kind === 'national',
      dir: c.kind === 'league' ? '' : c.kind === 'euro' ? 'euro/' : c.kind === 'national' ? 'national/' : 'cup/' }, c);
  });
  M.comps = META.comps.map(function (c) { return COMPS[c.code]; });
  M.comp = function (code) { return COMPS[code] || { code: code, title: code, ordinal: 99, kind: 'league', domestic: true }; };
  /** Takımın ekranda gösterilen adı (core/Names.kt DISPLAY) */
  M.team = function (raw) { return META.names[raw] || raw; };
  M.leagueLogo = function (apiId) { return M.url('logos/l/' + apiId + '.png'); };
  /** görsel anahtarları (comps.py window.MEDIA, uygulamada data/MediaSwitch.kt): Admin resmi görselleri gizleyebilir */
  M.logosOn = function () { return !window.MEDIA || window.MEDIA.logos; };
  M.photosOn = function () { return !window.MEDIA || window.MEDIA.photos; };
  M.teamLogo = function (raw) { return M.logosOn() && M.logos[raw] || null; };

  // ---------------------------------------------------------------- simgeler (Material Icons, 24 birim)
  var P = {
    back: 'M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z',
    menu: 'M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z',
    forum: 'M21 6h-2v9H6v2c0 .55.45 1 1 1h11l4 4V7c0-.55-.45-1-1-1zM17 12V3c0-.55-.45-1-1-1H3c-.55 0-1 .45-1 1v14l4-4h10c.55 0 1-.45 1-1z',
    groups: 'M12 12.75c1.63 0 3.07.39 4.24.9 1.08.48 1.76 1.56 1.76 2.73V18H6v-1.61c0-1.18.68-2.26 1.76-2.73 1.17-.52 2.61-.91 4.24-.91zM4 13c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm1.13 1.1c-.37-.06-.74-.1-1.13-.1-.99 0-1.93.21-2.78.58C.48 14.9 0 15.62 0 16.43V18h4.5v-1.61c0-.83.23-1.61.63-2.29zM20 13c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm4 3.43c0-.81-.48-1.53-1.22-1.85-.85-.37-1.79-.58-2.78-.58-.39 0-.76.04-1.13.1.4.68.63 1.46.63 2.29V18H24v-1.57zM12 6c1.66 0 3 1.34 3 3s-1.34 3-3 3-3-1.34-3-3 1.34-3 3-3z',
    pin: 'M16 9V4h1c.55 0 1-.45 1-1s-.45-1-1-1H7c-.55 0-1 .45-1 1s.45 1 1 1h1v5c0 1.66-1.34 3-3 3v2h5.97v7l1 1 1-1v-7H19v-2c-1.66 0-3-1.34-3-3z',
    search: 'M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z',
    share: 'M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11A2.99 2.99 0 0 0 21 5a3 3 0 1 0-5.91.7L8.04 9.81A2.99 2.99 0 0 0 3 12a2.99 2.99 0 0 0 5.04 2.19l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z',
    star: 'M12 17.27 18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z',
    starO: 'm22 9.24-7.19-.62L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21 12 17.27 18.18 21l-1.63-7.03L22 9.24zM12 15.4l-3.76 2.27 1-4.28-3.32-2.88 4.38-.38L12 6.1l1.71 4.04 4.38.38-3.32 2.88 1 4.28L12 15.4z',
    add: 'M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z',
    close: 'M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z',
    right: 'M8.59 16.59 13.17 12 8.59 7.41 10 6l6 6-6 6-1.41-1.41z',
    left: 'M15.41 16.59 10.83 12l4.58-4.59L14 6l-6 6 6 6 1.41-1.41z',
    up: 'M7.41 15.41 12 10.83l4.59 4.58L18 14l-6-6-6 6z',
    down: 'M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6 1.41-1.41z',
    drop: 'M7 10l5 5 5-5z',
    check: 'M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z',
    account: 'M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 3c1.66 0 3 1.34 3 3s-1.34 3-3 3-3-1.34-3-3 1.34-3 3-3zm0 14.2a7.2 7.2 0 0 1-6-3.22c.03-1.99 4-3.08 6-3.08 1.99 0 5.97 1.09 6 3.08a7.2 7.2 0 0 1-6 3.22z',
    exit: 'M10.09 15.59 11.5 17l5-5-5-5-1.41 1.41L12.67 11H3v2h9.67l-2.58 2.59zM19 3H5a2 2 0 0 0-2 2v4h2V5h14v14H5v-4H3v4a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2z',
    list: 'M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z',
    checkCircle: 'M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z',
    edit: 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a.996.996 0 0 0 0-1.41l-2.34-2.34a.996.996 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z',
    bell: 'M12 22c1.1 0 2-.9 2-2h-4c0 1.1.89 2 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z',
    settings: 'M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.49.49 0 0 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32a.49.49 0 0 0-.12-.61l-2.01-1.58zM12 15.6A3.6 3.6 0 1 1 12 8.4a3.6 3.6 0 0 1 0 7.2z',
    lock: 'M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z',
    news: 'M23 12l-2.44-2.78.34-3.68-3.61-.82-1.89-3.18L12 3 8.6 1.54 6.71 4.72l-3.61.81.34 3.68L1 12l2.44 2.78-.34 3.69 3.61.82 1.89 3.18L12 21l3.4 1.46 1.89-3.18 3.61-.82-.34-3.68L23 12zm-10 5h-2v-2h2v2zm0-4h-2V7h2v6z',
    info: 'M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z',
    email: 'M20 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4-8 5-8-5V6l8 5 8-5v2z',
    home: 'M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z',
    date: 'M9 11H7v2h2v-2zm4 0h-2v2h2v-2zm4 0h-2v2h2v-2zm2-7h-1V2h-2v2H8V2H6v2H5a2 2 0 0 0-1.99 2L3 20a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 16H5V9h14v11z',
    person: 'M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z',
    refresh: 'M17.65 6.35A7.958 7.958 0 0 0 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0 1 12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z',
    download: 'M12 3a1 1 0 0 1 1 1v9.6l3.3-3.3a1 1 0 1 1 1.4 1.4l-5 5a1 1 0 0 1-1.4 0l-5-5a1 1 0 1 1 1.4-1.4l3.3 3.3V4a1 1 0 0 1 1-1zM5 19h14a1 1 0 1 1 0 2H5a1 1 0 1 1 0-2z',
    send: 'M2.01 21 23 12 2.01 3 2 10l15 2-15 2z',
    more: 'M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z',
    thumb: 'M1 21h4V9H1v12zm22-11c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.59 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2z',
    flag: 'M14.4 6 14 4H5v17h2v-7h5.6l.4 2h7V6z',
    block: 'M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM4 12c0-4.42 3.58-8 8-8 1.85 0 3.55.63 4.9 1.69L5.69 16.9A7.902 7.902 0 0 1 4 12zm8 8c-1.85 0-3.55-.63-4.9-1.69L18.31 7.1A7.902 7.902 0 0 1 20 12c0 4.42-3.58 8-8 8z',
    warn: 'M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z',
    trophy: 'M19 5h-2V3H7v2H5c-1.1 0-2 .9-2 2v1c0 2.55 1.92 4.63 4.39 4.94A5.01 5.01 0 0 0 11 15.9V19H7v2h10v-2h-4v-3.1a5.01 5.01 0 0 0 3.61-2.96C19.08 12.63 21 10.55 21 8V7c0-1.1-.9-2-2-2zM5 8V7h2v3.82C5.84 10.4 5 9.3 5 8zm14 0c0 1.3-.84 2.4-2 2.82V7h2v1z',
    // ui/Theme.kt ThemeIcons
    moon: 'M12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9 9-4.03 9-9c0-.46-.04-.92-.1-1.36a5.389 5.389 0 0 1-4.4 2.26 5.403 5.403 0 0 1-3.14-9.8c-.44-.06-.9-.1-1.36-.1z',
    sun: 'M12 7c-2.76 0-5 2.24-5 5s2.24 5 5 5 5-2.24 5-5-2.24-5-5-5zM2 13h2c.55 0 1-.45 1-1s-.45-1-1-1H2c-.55 0-1 .45-1 1s.45 1 1 1zm18 0h2c.55 0 1-.45 1-1s-.45-1-1-1h-2c-.55 0-1 .45-1 1s.45 1 1 1zM11 2v2c0 .55.45 1 1 1s1-.45 1-1V2c0-.55-.45-1-1-1s-1 .45-1 1zm0 18v2c0 .55.45 1 1 1s1-.45 1-1v-2c0-.55-.45-1-1-1s-1 .45-1 1zM5.99 4.58a.996.996 0 0 0-1.41 0 .996.996 0 0 0 0 1.41l1.06 1.06c.39.39 1.03.39 1.41 0s.39-1.03 0-1.41L5.99 4.58zm12.37 12.37a.996.996 0 0 0-1.41 0 .996.996 0 0 0 0 1.41l1.06 1.06c.39.39 1.03.39 1.41 0a.996.996 0 0 0 0-1.41l-1.06-1.06zm1.06-10.96a.996.996 0 0 0 0-1.41.996.996 0 0 0-1.41 0l-1.06 1.06c-.39.39-.39 1.03 0 1.41s1.03.39 1.41 0l1.06-1.06zM7.05 18.36a.996.996 0 0 0 0-1.41.996.996 0 0 0-1.41 0l-1.06 1.06c-.39.39-.39 1.03 0 1.41s1.03.39 1.41 0l1.06-1.06z',
    palette: 'M12 3a9 9 0 0 0 0 18c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zm-5.5 9a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm3-4a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm5 0a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm3 4a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z',
  };
  M.ICONS = P;
  /** Material simgesi (svg). size px, cls ek sınıf */
  M.icon = function (name, size, cls) {
    var d = P[name] || name;
    return '<svg viewBox="0 0 24 24" aria-hidden="true"' + (size ? ' width="' + size + '" height="' + size + '" style="width:' + size + 'px;height:' + size + 'px"' : '') + (cls ? ' class="' + cls + '"' : '') + '><path d="' + d + '"/></svg>';
  };

  // ---------------------------------------------------------------- ortak parçalar (ui/Components.kt, Motion.kt)
  /** SoftCard: geniş köşe, yumuşak gölge. opt.tap: dokunulabilir (basınca küçülür), opt.attrs: ek nitelikler */
  M.card = function (inner, opt) {
    opt = opt || {};
    return '<div class="sc' + (opt.tap ? ' tap' : '') + (opt.cls ? ' ' + opt.cls : '') + '"' + (opt.attrs || '') + '>' + inner + '</div>';
  };
  /** ThemedSection: renkli çizgi + büyük harf başlık (sağda kısa değer). opt.flush: içerik kenara dayalı, opt.pad */
  M.section = function (title, inner, opt) {
    opt = opt || {};
    return '<div class="sc ths' + (opt.cls ? ' ' + opt.cls : '') + '"' + (opt.pad != null ? ' style="padding:' + opt.pad + 'px 0"' : '') + (opt.attrs || '') + '><div class="hd"><span class="tt">' + M.esc(title) + '</span>' +
      (opt.trailing ? '<span class="tr">' + M.esc(opt.trailing) + '</span>' : '') + '</div><div class="bd' + (opt.flush ? ' flush' : '') + '">' + inner + '</div></div>';
  };
  /** SectionCard (sade başlıklı kart) */
  M.sectionCard = function (title, inner) { return '<div class="sc scd"><div class="tt">' + M.esc(title) + '</div>' + inner + '</div>'; };
  M.infoCard = function (text) { return '<div class="sc info t-bm">' + M.esc(text) + '</div>'; };
  /** EmptyState: yeşil daire içinde simge, başlık, açıklama, isteğe bağlı düğme (data-act) */
  M.empty = function (icon, title, text, action) {
    return '<div class="empty"><div class="ic">' + M.icon(icon) + '</div><div class="tt">' + M.esc(title) + '</div><div class="tx t-bm">' + M.esc(text) + '</div>' +
      (action ? '<button class="chip" data-act="' + M.esc(action[1]) + '">' + M.esc(action[0]) + '</button>' : '') + '</div>';
  };
  /** SkeletonCard: yüklenirken silik kart taslağı */
  M.skeleton = function (rows) {
    var r = '';
    for (var i = 0; i < (rows || 3); i++) r += '<div class="row"><i class="b" style="width:34px;height:10px"></i><span class="f1"></span><i class="b" style="width:90px;height:12px"></i><span style="width:14px"></span><i class="b" style="width:18px;height:12px"></i><span style="width:14px"></span><i class="b" style="width:90px;height:12px"></i><span class="f1"></span></div>';
    return '<div class="sc skel"><div class="col" style="padding:16px;gap:16px"><i class="b" style="width:160px;height:14px"></i>' + r + '</div></div>';
  };
  M.spinner = function () { return '<div class="center"><div class="spin"></div></div>'; };
  /** SoftChip (hap düğme). opt: {on, lead (svg/html), trail, attrs, cls} */
  M.chip = function (text, opt) {
    opt = opt || {};
    return '<button type="button" class="chip' + (opt.on ? ' on' : '') + (opt.lead ? ' lead' : '') + (opt.trail ? ' trail' : '') + (opt.cls ? ' ' + opt.cls : '') + '"' + (opt.attrs || '') + '>' +
      (opt.lead || '') + (text ? '<span>' + M.esc(text) + '</span>' : '') + (opt.trail || '') + '</button>';
  };
  /** PillTabRow: seçili sekmenin arkasında kayan hap. onSelect(i). opt.fixed: genişliği eşit paylaşır, opt.live: [i] canlı noktalı */
  M.tabs = function (titles, selected, onSelect, opt) {
    opt = opt || {};
    var el = M.h('<div class="tabs' + (opt.fixed ? ' fixed' : '') + '" role="tablist"><span class="ind"></span>' + titles.map(function (t, i) {
      return '<button type="button" class="tab' + (i === selected ? ' on' : '') + '" role="tab" data-i="' + i + '">' +
        ((opt.live || []).indexOf(i) >= 0 ? '<span class="pdot"></span>' : '') + M.esc(t) + '</button>';
    }).join('') + '</div>');
    function place(anim) {
      var b = el.querySelector('.tab.on'), ind = el.querySelector('.ind');
      if (!b) { ind.style.width = '0'; return; }
      if (!anim) ind.style.transition = 'none';
      ind.style.left = (b.offsetLeft + 4) + 'px'; ind.style.width = (b.offsetWidth - 8) + 'px';
      if (!anim) { void ind.offsetWidth; ind.style.transition = ''; }
      var l = b.offsetLeft - (el.clientWidth - b.offsetWidth) / 2;
      if (el.scrollWidth > el.clientWidth) el.scrollTo({ left: l, behavior: anim ? 'smooth' : 'auto' });
    }
    el.select = function (i, silent) {
      M.$$('.tab', el).forEach(function (b, j) { b.classList.toggle('on', j === i); });
      place(true);
      if (!silent && onSelect) onSelect(i);
    };
    el.addEventListener('click', function (e) { var b = e.target.closest('.tab'); if (b) el.select(+b.getAttribute('data-i')); });
    // yerleşince göstergeyi koy
    requestAnimationFrame(function () { place(false); });
    if (window.ResizeObserver) new ResizeObserver(function () { place(false); }).observe(el);
    return el;
  };
  /** Sekmeler arası yana kaydırma (uygulamadaki HorizontalPager): içerik parmakla kayar, yarısı geçilince ya da
   *  hızlı fırlatınca komşu sekmeye geçilir (maç sayfasıyla aynı eşikler); kenardan geri kaydırma kabukta kalır.
   *  opts.edge: ilk sekmede değilken kenardan başlayan sağa kaydırma da sekmelere kalır, önceki sekmeye geçer
   *  (yönetim paneli; uygulamada App.kt EdgeYield). */
  M.swipeTabs = function (area, count, getCur, go, opts) {
    var EDGE = 28, edgeTabs = !!(opts && opts.edge);
    var sx, sy, mode = null, dx = 0, w = 1, t0 = 0, dragged = false, busy = false;
    function reset(anim) {
      area.style.transition = anim ? 'transform .3s var(--ease), opacity .3s' : 'none';
      area.style.transform = ''; area.style.opacity = '';
    }
    area.addEventListener('touchstart', function (e) {
      if (e.touches.length !== 1 || busy) { mode = 'none'; return; }
      var t = e.touches[0];
      sx = t.clientX; sy = t.clientY; dx = 0; w = area.clientWidth || 1; t0 = Date.now(); dragged = false;
      mode = e.target.closest('input,textarea,select,.tabs,[data-noswipe]') ? 'none' : null;
      // kenar: kabuğun geri hareketi (edgeSwipe ile aynı 28px); edge açıksa ve ilk sekmede değilse sekmelere kalır
      if (mode === null && sx <= EDGE && M.stack.length > 1) {
        if (edgeTabs && getCur() > 0) e.santraTabEdge = true; else mode = 'none';
      }
    }, { passive: true });
    area.addEventListener('touchmove', function (e) {
      if (mode === 'none') return;
      var t = e.touches[0], x = t.clientX - sx, y = t.clientY - sy;
      if (mode === null) {
        if (Math.abs(x) < 10 && Math.abs(y) < 10) return;
        if (Math.abs(y) >= Math.abs(x)) { mode = 'none'; return; }
        mode = 'drag'; dragged = true;
      }
      e.preventDefault();
      dx = x;
      var cur = getCur(), v = (dx > 0 && cur === 0) || (dx < 0 && cur >= count() - 1) ? dx / 3 : dx;
      area.style.transition = 'none';
      area.style.transform = 'translateX(' + v + 'px)';
      area.style.opacity = String(1 - Math.min(1, Math.abs(v) / w) * 0.5);
    }, { passive: false });
    function end() {
      if (mode !== 'drag') { mode = null; return; }
      mode = null;
      var cur = getCur(), v = dx / Math.max(1, Date.now() - t0), to = cur;
      if (dx < -w * 0.5 || (v < -0.35 && dx < -20)) to = cur + 1;
      else if (dx > w * 0.5 || (v > 0.35 && dx > 20)) to = cur - 1;
      to = Math.max(0, Math.min(count() - 1, to));
      setTimeout(function () { dragged = false; }, 350);
      if (to === cur) { reset(true); return; }
      // eski içerik parmak yönünde çıkar, yenisi öbür yandan gelir
      var s = to > cur ? -1 : 1;
      busy = true;
      area.style.transition = 'transform .14s ease-in, opacity .14s';
      area.style.transform = 'translateX(' + (s * w * 0.6) + 'px)'; area.style.opacity = '0';
      setTimeout(function () {
        go(to);
        area.style.transition = 'none';
        area.style.transform = 'translateX(' + (-s * w * 0.3) + 'px)'; area.style.opacity = '0.4';
        void area.offsetWidth;
        reset(true);
        busy = false;
      }, 140);
    }
    area.addEventListener('touchend', end);
    area.addEventListener('touchcancel', end);
    // sürükleme sonunda tıklama sayılmasın
    area.addEventListener('click', function (e) { if (dragged) { e.preventDefault(); e.stopPropagation(); dragged = false; } }, true);
  };
  /** FormBadge dizisi ("GBM" ya da ['G','B']) */
  M.formBadges = function (f, size) {
    var s = size ? ' style="width:' + size + 'px;height:' + size + 'px;font-size:' + (size < 20 ? Math.round(size * 0.58) : 11) + 'px;border-radius:' + Math.round(size * 0.32) + 'px"' : '';
    return '<span class="fbs">' + String(Array.isArray(f) ? f.join('') : f || '').split('').map(function (c) { return '<span class="fb ' + c + '"' + s + '>' + c + '</span>'; }).join('') + '</span>';
  };
  /** LeagueTag (yarışma etiketi) */
  M.leagueTag = function (code) { var c = M.comp(code); return '<span class="ltag' + (c.domestic ? '' : ' eu') + '">' + M.esc(c.title) + '</span>'; };
  /** Takım arması: logo (yüklenemezse renkli baş harf arması, uygulamadaki MonogramCrest) */
  M.crest = function (raw, size, logo) {
    size = size || 20;
    var url = logo || M.teamLogo(raw), name = M.team(raw);
    var cls = 'crest';
    var st = 'width:' + size + 'px;height:' + size + 'px';
    if (url && window.CREST) return window.CREST.img(url, name, raw, cls).replace('<img', '<img style="' + st + '"');
    if (window.CREST) return window.CREST.html(name, raw, cls + ' ph').replace('style="', 'style="' + st + ';font-size:' + Math.round(size * 0.42) + 'px;');
    return '<span class="crest ph" style="' + st + '"></span>';
  };
  /** Yarışma başlığı: "bayrak Ülke - Lig" (Avrupa kupasında yalnızca ad; opt.logo: lig logosu adın önünde) */
  M.compTitle = function (code, opt) {
    opt = opt || {};
    var c = M.comp(code), title = c.title.split(' (')[0];
    if (!c.country) return M.esc(title);
    return '<span class="flag">' + c.flag + '</span> ' + M.esc(c.country) + ' - ' +
      (opt.logo && M.logosOn() ? '<img class="crest" style="height:' + (opt.logo) + 'px;max-width:' + Math.round(opt.logo * 2.6) + 'px;display:inline-block;vertical-align:-3px;margin-right:4px" src="' + M.leagueLogo(c.apiId) + '" alt="" onerror="this.remove()">' : '') +
      M.esc(title);
  };
  /** Kupa / Avrupa logosu (lig ise boş) */
  M.cupLogo = function (code, size) { var c = M.comp(code); return c.domestic || !M.logosOn() ? '' : '<img class="crest" style="width:' + size + 'px;height:' + size + 'px" src="' + M.leagueLogo(c.apiId) + '" alt="" onerror="this.remove()">'; };
  /** Favori yıldızı (data-star ile bağlanır) */
  M.star = function (on, size, attrs, offColor) {
    return '<button type="button" class="star' + (on ? ' on' : '') + '" aria-label="' + (on ? 'Favorilerden çıkar' : 'Favorilerime ekle') + '"' +
      (offColor ? ' style="color:' + offColor + '"' : '') + (attrs || '') + '>' + M.icon(on ? 'star' : 'starO', size || 20) + '</button>';
  };
  M.setStar = function (btn, on) {
    btn.classList.toggle('on', on); btn.innerHTML = M.icon(on ? 'star' : 'starO', parseInt(btn.querySelector('svg').getAttribute('width'), 10) || 20);
    btn.setAttribute('aria-label', on ? 'Favorilerden çıkar' : 'Favorilerime ekle');
    btn.classList.remove('pop'); void btn.offsetWidth; btn.classList.add('pop');
    if (navigator.vibrate) try { navigator.vibrate(12); } catch (e) {}
  };

  // ---------------------------------------------------------------- kısa bildirim, iletişim kutusu, açılır menü
  var snackT = null;
  M.toast = function (msg) {
    var old = M.$('.m-snack'); if (old) old.remove();
    var s = M.h('<div class="m-snack" role="status">' + M.esc(msg) + '</div>');
    D.body.appendChild(s); clearTimeout(snackT);
    snackT = setTimeout(function () { s.remove(); }, 3200);
  };
  /** AlertDialog. opt: {title, body (html), buttons: [{text, on, cls}], onClose}. Döner: kapat() */
  M.dialog = function (opt) {
    var w = M.h('<div class="m-dlg-w" role="dialog" aria-modal="true"><div class="m-dlg">' + (opt.title ? '<div class="dt">' + M.esc(opt.title) + '</div>' : '') +
      '<div class="db t-bm">' + (opt.body || '') + '</div><div class="da">' + (opt.buttons || [{ text: 'Kapat' }]).map(function (b, i) {
        return '<button type="button" class="btn ' + (b.cls || 'txt') + '" data-b="' + i + '">' + M.esc(b.text) + '</button>';
      }).join('') + '</div></div></div>');
    function close() { if (w.parentNode) w.remove(); D.removeEventListener('keydown', esc); if (opt.onClose) opt.onClose(); popHandlers.pop(); }
    function esc(e) { if (e.key === 'Escape') close(); }
    w.addEventListener('click', function (e) {
      if (e.target === w) return close();
      var b = e.target.closest('[data-b]'); if (!b) return;
      var bt = opt.buttons[+b.getAttribute('data-b')];
      if (!bt || !bt.on || bt.on(close) !== false) close();
    });
    D.addEventListener('keydown', esc);
    D.body.appendChild(w);
    popHandlers.push(close);
    if (opt.mount) opt.mount(w.querySelector('.m-dlg'), close);
    return close;
  };
  /** DropdownMenu: anchor öğesinin altında. items: [{text, on (seçili), fn}] */
  M.dropdown = function (anchor, items) {
    var r = anchor.getBoundingClientRect();
    var w = M.h('<div class="m-pop-w"><div class="m-pop" role="menu">' + items.map(function (it, i) {
      return '<button type="button" class="pi' + (it.on ? ' on' : '') + '" data-i="' + i + '" role="menuitem">' + (it.html || M.esc(it.text)) + (it.on ? M.icon('check') : '') + '</button>';
    }).join('') + '</div></div>');
    var pop = w.firstChild;
    function close() { if (w.parentNode) w.remove(); popHandlers.pop(); }
    w.addEventListener('click', function (e) {
      var b = e.target.closest('[data-i]'); close();
      if (b) items[+b.getAttribute('data-i')].fn();
    });
    D.body.appendChild(w);
    var top = r.bottom + 4, right = Math.max(8, innerWidth - r.right);
    pop.style.top = top + 'px'; pop.style.right = right + 'px';
    pop.style.maxHeight = (innerHeight - top - 16) + 'px';
    var on = pop.querySelector('.pi.on'); if (on) on.scrollIntoView({ block: 'center' });
    popHandlers.push(close);
    return close;
  };
  // geri tuşu önce açık menüyü / kutuyu kapatır
  var popHandlers = [];

  // ---------------------------------------------------------------- tema (ui/Theme.kt ThemePrefs; site ve hesapla eşit)
  M.theme = {
    get: function () { try { var t = localStorage.getItem('santra-tema'); return t === 'light' || t === 'dark' ? t : 'auto'; } catch (e) { return 'auto'; } },
    dark: function () { var t = M.theme.get(); return t === 'dark' || (t === 'auto' && matchMedia('(prefers-color-scheme: dark)').matches); },
    set: function (t) {
      try { if (t === 'auto') localStorage.removeItem('santra-tema'); else localStorage.setItem('santra-tema', t); localStorage.setItem('santra-tema-at', JSON.stringify(Date.now())); } catch (e) {}
      apply();
      if (window.SantraSync) window.SantraSync.themeChanged(t);
    },
    label: function () { return { auto: 'Cihaz varsayılanı', light: 'Açık', dark: 'Koyu' }[M.theme.get()]; },
  };
  function apply() {
    var t = M.theme.get();
    if (t === 'auto') H.removeAttribute('data-theme'); else H.setAttribute('data-theme', t);
    var dark = M.theme.dark();
    var meta = M.$('meta[name="theme-color"]'); if (meta) meta.setAttribute('content', '#13804A');
    H.setAttribute('data-dark', dark ? '1' : '0');
    if (topBar) renderTop();
    emit('theme');
  }
  // hesaptan gelen tema (sync.js) da buradan yeniden çizer
  window.SANTRA_THEME = apply;
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', apply);

  // ---------------------------------------------------------------- olaylar (tema, giriş, favoriler)
  var subs = {};
  function emit(ev, x) { (subs[ev] || []).slice().forEach(function (f) { try { f(x); } catch (e) { console.error(e); } }); }
  M.sub = function (ev, f) { (subs[ev] = subs[ev] || []).push(f); return function () { subs[ev] = (subs[ev] || []).filter(function (g) { return g !== f; }); }; };
  M.emit = emit;

  // ---------------------------------------------------------------- hesap (Supabase oturumu)
  M.user = function () { var s = window.SantraSync && window.SantraSync.state; return s && s.user; };
  M.username = function () { var u = M.user(); return u ? ((u.user_metadata && u.user_metadata.username) || (u.email || '').split('@')[0]) : null; };
  M.sb = function () { return window.SANTRA && window.SANTRA.client; };
  M.isAdmin = false;
  /** Supervisor (supabase/admin_v48.sql): yönetici yapma / yöneticiliği alma yalnızca onda */
  M.isSupervisor = false;
  /** Yöneticinin rolündeki yetkiler ve rol adı (supabase/roles_v51.sql admin_me) */
  M.adminPerms = [];
  M.adminRole = null;
  /**
   * Yetkileri yeniden okur (admin.js her yenilemede de çağırır). admin_me sunucuda yoksa (v51 öncesi) yönetici her şeye
   * yetkilidir, Supervisor admin_role ile anlaşılır. Değişince sayfalar yeniden çizilir.
   */
  M.refreshAdmin = function () {
    var sb = M.sb();
    if (!sb || !M.isAdmin) return Promise.resolve();
    var before = JSON.stringify([M.isSupervisor, M.adminPerms, M.adminRole]);
    function done() { if (JSON.stringify([M.isSupervisor, M.adminPerms, M.adminRole]) !== before) emit('account'); }
    return sb.rpc('admin_me').then(function (r) {
      if (r && !r.error && r.data && typeof r.data === 'object') {
        M.isSupervisor = !!r.data.supervisor;
        M.adminPerms = Array.isArray(r.data.perms) ? r.data.perms : [];
        M.adminRole = r.data.role || null;
        return done();
      }
      if (r && r.error && !/admin_me|PGRST202|404/i.test((r.error.code || '') + ' ' + (r.error.message || ''))) return; // bağlantı hatası: önceki hâl kalır
      return sb.rpc('admin_role').then(function (q) {
        M.isSupervisor = !!(q && !q.error && q.data === 'supervisor');
        M.adminPerms = M.PERMS.map(function (p) { return p[0]; });
        M.adminRole = null;
        done();
      });
    }, function () {});
  };

  // ---------------------------------------------------------------- üyelik seviyeleri (data/Levels.kt, ui/LevelViews.kt ile birebir)
  // puan sunucuda (supabase/level_v46.sql member_stats): yorum yazılan her saat 1, başkasından gelen her beğeni 1.
  // Eşikler katlanarak: ilk adım 1, her adım bir öncekinden %5 (en az 1) fazla (toplam 2: 1, 3: 3, 10: 45, 50: 1.892,
  // 100: 28.482); en yüksek seviye 200 (renk sayısı × PER), çerçeve rengi her 20 seviyede değişir.
  // Rozet adları (name) şimdilik kullanıcıya gösterilmez (kullanıcı kararı). Levels.kt ile aynı liste.
  M.levels = {
    PER: 20,
    TIERS: [
      { name: 'Çaylak', from: '#66737C', to: '#66737C', ink: '#FFFFFF' },
      { name: 'Altyapı', from: '#2F8A43', to: '#2F8A43', ink: '#FFFFFF' },
      { name: 'Yedek', from: '#0F7F70', to: '#0F7F70', ink: '#FFFFFF' },
      { name: 'As oyuncu', from: '#2B6CC4', to: '#2B6CC4', ink: '#FFFFFF' },
      { name: 'Kaptan', from: '#7046C2', to: '#7046C2', ink: '#FFFFFF' },
      { name: 'Yıldız', from: '#F2C14E', to: '#D08E1A', ink: '#3F2800' },
      { name: 'Süperstar', from: '#DCE3E8', to: '#9DA9B3', ink: '#1E2A33' },
      { name: 'Maestro', from: '#C22F45', to: '#7A1430', ink: '#FFFFFF' },
      { name: 'Efsane', from: '#3A1670', to: '#0B5162', ink: '#5CFFB2' },
      { name: 'Ölümsüz', from: '#2A2A2A', to: '#0D0D0D', ink: '#F2C14E' },
    ],
    max: function () { return M.levels.TIERS.length * M.levels.PER; },
    GROWTH: 5,
    table: null,
    minPoints: function (n) {
      var L = M.levels, mx = L.max();
      if (!L.table || L.table.length !== mx) { // tam sayıyla, Levels.kt ile birebir
        var t = [0], step = 1;
        for (var i = 1; i < mx; i++) { t.push(t[i - 1] + step); step += Math.max(1, Math.ceil(step * L.GROWTH / 100)); }
        L.table = t;
      }
      return L.table[Math.max(1, Math.min(mx, n)) - 1];
    },
    level: function (p) { var n = 1, mx = M.levels.max(); while (n < mx && M.levels.minPoints(n + 1) <= p) n++; return n; },
    tier: function (n) { var L = M.levels; return L.TIERS[Math.floor((Math.max(1, Math.min(L.max(), n)) - 1) / L.PER)]; },
    bg: function (t) { return t.from === t.to ? t.from : 'linear-gradient(90deg,' + t.from + ',' + t.to + ')'; },
  };
  // kimlik -> {s: sayılar, t: alındığı an}; 2 dakikadan eskiler yeniden istenir (Forum.memberStats)
  var statsCache = {};
  /** Üyelerin seviye sayıları: Promise<{id: {userId, comments, likes, points, since}}>; sunucuda yoksa boş */
  M.memberStats = function (ids, fresh) {
    var now = Date.now(), want = [], seen = {};
    (ids || []).forEach(function (id) { if (id && !seen[id]) { seen[id] = 1; want.push(id); } });
    var stale = want.filter(function (id) { var c = statsCache[id]; return fresh || !c || now - c.t > 120000; }).slice(0, 200);
    var sb = M.sb();
    var p = stale.length && sb ? sb.rpc('member_stats', { uids: stale }).then(function (r) {
      if (r.error || !Array.isArray(r.data)) return;
      r.data.forEach(function (o) {
        if (!o || !o.user_id) return;
        statsCache[o.user_id] = { t: now, s: { userId: o.user_id, comments: o.comments | 0, likes: o.likes | 0, points: o.points | 0, since: o.since || null, avatar: o.avatar || null, supervisor: !!o.supervisor, frame: o.frame || (o.supervisor ? 'altin' : null), role: o.role || (o.supervisor ? 'Admin' : null) } };
      });
    }, function () {}) : Promise.resolve();
    return p.then(function () { var out = {}; want.forEach(function (id) { if (statsCache[id]) out[id] = statsCache[id].s; }); return out; });
  };
  M.dropStats = function (id) { delete statsCache[id]; };
  /** Profil fotoğrafı (supabase/forum_v47.sql "avatars" deposu); yoksa baş harf */
  M.AVATARS = 'https://pvthsrzrurautohnwhnn.supabase.co/storage/v1/object/public/avatars/';
  /**
   * Üyenin yuvarlak resmi (ui/LevelViews.kt MemberAvatar): çerçeve seviyenin renginde, alt kenarında seviye numarası;
   * seviyesi bilinmiyorsa çerçevesiz baş harf.
   */
  M.avatar = function (username, s, size) {
    var L = M.levels, n = s ? L.level(s.points) : 0, t = s ? L.tier(n) : null;
    var ring = Math.max(2, Math.min(4, size * 0.07)), chip = Math.max(9, Math.min(16, size * 0.3)), inner = t ? size - 2 * ring : size;
    var img = s && s.avatar ? '<img src="' + M.esc(M.AVATARS + s.avatar) + '" alt="" loading="lazy" decoding="async">' : '';
    return '<span class="mav' + (t ? ' t' : '') + '" style="width:' + size + 'px;height:' + (t ? size + chip * 0.45 : size).toFixed(1) + 'px">' +
      '<span class="mav-r" style="width:' + size + 'px;height:' + size + 'px' + (t ? ';background:' + L.bg(t) + ';padding:' + ring.toFixed(1) + 'px' : '') + '">' +
      '<span class="mav-i" style="font-size:' + (inner * 0.42).toFixed(1) + 'px">' + M.esc(M.upper(String(username || '').charAt(0))) + img + '</span></span>' +
      (t ? '<b class="mav-n" style="background:' + L.bg(t) + ';color:' + t.ink + ';font-size:' + (chip * 0.72).toFixed(1) + 'px;line-height:' + (chip * 0.9).toFixed(1) + 'px;padding:0 ' + (chip * 0.3).toFixed(1) + 'px">' + n + '</b>' : '') +
      '</span>';
  };
  var monthYearF = new Intl.DateTimeFormat('tr-TR', { month: 'long', year: 'numeric' });
  /** Üye kartının içeriği (ui/LevelViews.kt MemberSummary) */
  /**
   * Ad çerçeveleri (supabase/roles_v51.sql; data/Levels.kt NameFrames aynı): degradenin açık / koyu ucu, yazı rengi.
   * Supervisor hep Altın; Altın rollere verilmez.
   */
  M.FRAMES = {
    altin: ['Altın', '#FFE08A', '#C8962E', '#3A2A05'],
    kizil: ['Kızıl', '#FF5A4E', '#B3121B', '#FFFFFF'], zumrut: ['Zümrüt', '#34D399', '#047857', '#FFFFFF'],
    safir: ['Safir', '#60A5FA', '#1D4ED8', '#FFFFFF'], ametist: ['Ametist', '#C084FC', '#7E22CE', '#FFFFFF'],
    gul: ['Gül', '#F472B6', '#BE185D', '#FFFFFF'], platin: ['Platin', '#F8FAFC', '#94A3B8', '#1E293B'],
    gece: ['Gece', '#334155', '#0B1220', '#5EEAD4']
  };
  M.ROLE_FRAMES = ['kizil', 'zumrut', 'safir', 'ametist', 'gul', 'platin', 'gece'];
  /** Yönetici yetkileri (data/Admin.kt AdminPerm aynı sıra): anahtar, ad, açıklama, kısa ad */
  M.PERMS = [
    ['gizle', 'Yorumları gizle / göster', 'şikâyetleri temizlemek dahil', 'gizleme'], ['sil', 'Yorumları sil', '', 'silme'],
    ['engel', 'Üyeleri engelle', 'engeli kaldırmak dahil', 'engelleme'], ['ad', 'Uygunsuz adı değiştir', '', 'ad değiştirme'],
    ['foto', 'Profil fotoğrafını kaldır', '', 'fotoğraf kaldırma'], ['istek', 'İstek, öneri ve hatalar', 'durum, not, silme', 'istekler'],
    ['uyeler', 'Üye listesi', 'e-posta adresleriyle', 'üye listesi'],
    ['atama', 'Moderatör ata / kaldır', 'yalnızca "Supervisor verebilir" işaretli roller', 'moderatör atama']
  ];
  M.permSummary = function (ps) {
    ps = ps || [];
    if (M.PERMS.every(function (p) { return ps.indexOf(p[0]) >= 0; })) return 'Bütün yetkiler';
    return M.PERMS.filter(function (p) { return ps.indexOf(p[0]) >= 0; }).map(function (p) { return p[3]; }).join(', ') || 'Yetki yok';
  };
  /** Oturumdaki yetkilinin yetkisi var mı (Admin hep; kodda isSupervisor = en üst hesap "Admin") */
  M.can = function (p) { return M.isAdmin && (M.isSupervisor || (M.adminPerms || []).indexOf(p) >= 0); };
  var CROWN = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 7l4.5 4L12 4l4.5 7L21 7l-2 11H5L3 7zM5 20h14v2H5z"/></svg>';
  var SHIELD = '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill-rule="evenodd" d="M12 2l8 3v6c0 5-3.4 9.4-8 11-4.6-1.6-8-6-8-11V5l8-3zm-1.2 13.6l6-6-1.4-1.4-4.6 4.6-2.2-2.2-1.4 1.4 3.6 3.6z"/></svg>';
  M.SHIELD = SHIELD;
  /** Ad rozeti (LevelViews.kt NamePlate): Admin taçlı Altın, yetkili rolünün renginde kalkanlı */
  M.namePlate = function (name, frame, crown, cls) {
    var f = M.FRAMES[frame];
    if (!f) return '<span class="' + (cls || '') + ' ell">' + M.esc(name) + '</span>';
    return '<span class="np ' + (cls || '') + '" style="--np-a:' + f[1] + ';--np-b:' + f[2] + ';color:' + f[3] + '">' + (crown ? CROWN : SHIELD) +
      '<span class="ell">' + M.esc(name) + '</span></span>';
  };
  /** Üye adı; Supervisor'ın ve yöneticilerin adı çerçeveli (LevelViews.kt MemberName) */
  M.memberName = function (name, s, cls) { return M.namePlate(name, s && s.frame, !!(s && s.supervisor), cls); };
  M.memberSummary = function (username, s) {
    var L = M.levels, n = L.level(s.points), top = n >= L.max();
    var lo = L.minPoints(n), hi = L.minPoints(n + 1);
    var frac = top ? 1 : Math.max(0, Math.min(1, (s.points - lo) / (hi - lo)));
    var since = s.since ? new Date(s.since) : null;
    function tile(label, v) { return '<div class="lv-tile"><b>' + M.num(v) + '</b><span>' + label + '</span></div>'; }
    return '<div class="lv-sum"><div class="lv-top">' + M.avatar(username, s, 56) +
      '<div class="lv-who"><div class="lv-nm">' + M.memberName(username, s, 'lv-name') + '</div><div class="lv-lr">' +
      '<span class="lv-n">' + M.esc((s.role ? s.role + ' · ' : '') + 'Seviye ' + n + ' / ' + L.max()) + '</span></div></div></div>' +
      '<div class="lv-bar"><i style="width:' + (frac * 100).toFixed(1) + '%"></i></div>' +
      '<div class="lv-nx"><b>' + M.num(s.points) + ' puan</b><span class="ell">' + M.esc(top ? 'En yüksek seviye' : 'Sonraki seviyeye ' + M.num(hi - s.points) + ' puan') + '</span></div>' +
      '<div class="lv-tiles">' + tile('YORUM', s.comments) + tile('BEĞENİ', s.likes) + '</div>' +
      (since && !isNaN(since) ? '<div class="lv-since">Üyelik: ' + M.esc(monthYearF.format(since)) + '</div>' : '') + '</div>';
  };
  /** Forumda üyenin adına dokununca açılan kart (MemberCardDialog) */
  M.memberCard = function (username, s) { return M.dialog({ body: M.memberSummary(username, s), buttons: [{ text: 'Kapat' }] }); };

  // ---------------------------------------------------------------- sayfalar
  var ROUTES = {
    '': 'list', mac: 'detail', 'mac-bilgi': 'detail', takim: 'team', oyuncu: 'player', td: 'coach', hakem: 'referee', puan: 'table', ara: 'search',
    karne: 'record', gecmis: 'record', favorilerim: 'fav', 'favori-maclar': 'fav', 'takim-sec': 'fav',
    uyelik: 'account', yorumlarim: 'account', forum: 'forum', tribun: 'forum', hakkinda: 'account', belge: 'account', yonetim: 'admin', yetkili: 'admin',
  };
  M.ROUTES = ROUTES;
  var defs = {}, loading = {};
  M.page = function (name, def) { defs[name] = def; };
  var VER = (D.currentScript && D.currentScript.src.split('?')[1]) || '';
  // önce yüklenmesi gereken ortak dosyalar (forum.js tahmin kataloğunu pick.js'ten alır)
  var DEPS = { forum: ['pick'] };
  function needFile(file) {
    if (loading[file]) return loading[file];
    var deps = DEPS[file];
    if (deps) return (loading[file] = Promise.all(deps.map(needFile)).then(function () { return loadFile(file); }, function (e) { delete loading[file]; throw e; }));
    return (loading[file] = loadFile(file));
  }
  function loadFile(file) {
    return new Promise(function (ok, bad) {
      var s = D.createElement('script');
      s.src = 'assets/m/' + file + '.js' + (window.MVER && window.MVER[file] ? '?v=' + window.MVER[file] : (VER ? '?' + VER : ''));
      s.onload = ok; s.onerror = function () { delete loading[file]; bad(new Error(file)); };
      // ekranın kendi stil dosyası (m/<ekran>.css) varsa betikle birlikte yüklenir
      var cv = window.MVER && window.MVER[file + '.css'];
      if (cv) { var l = D.createElement('link'); l.rel = 'stylesheet'; l.href = 'assets/m/' + file + '.css?v=' + cv; D.head.appendChild(l); }
      D.head.appendChild(s);
    });
  }
  M.need = needFile;
  /**
   * TeamNameText kuralı (puan tabloları): [data-fit] öğesindeki tam ad tek satıra sığmazsa kısa ad (MT.shortest,
   * data-fit = ham ad), o da sığmazsa CSS'in "…"si. Takım kütüphanesi gerekince yüklenir.
   */
  var fitWait = null;
  M.fitShort = function (root) {
    if (!window.MT || !MT.L || !MT.shortest) {
      if (!fitWait) fitWait = needFile('team').then(function () { return MT.lib(); }).then(function () { M.fitShort(D); }).catch(function () { fitWait = null; });
      return;
    }
    Array.prototype.forEach.call((root || D).querySelectorAll('[data-fit]'), function (el) {
      var full = el.getAttribute('data-f') || el.textContent, short = MT.shortest(el.getAttribute('data-fit'));
      el.setAttribute('data-f', full);
      if (!el.offsetParent) return;
      el.textContent = full;
      if (!short || short === full) return;
      var rg = D.createRange(); rg.selectNodeContents(el);
      if (rg.getBoundingClientRect().width > el.getBoundingClientRect().width + 0.25) el.textContent = short;
    });
  };
  var fitT2 = 0;
  window.addEventListener('resize', function () { clearTimeout(fitT2); fitT2 = setTimeout(function () { if (window.MT && MT.L) M.fitShort(D); }, 150); });
  function getDef(name) {
    if (defs[name]) return Promise.resolve(defs[name]);
    var file = ROUTES[name];
    if (!file) return Promise.reject(new Error('sayfa yok: ' + name));
    return needFile(file).then(function () { if (!defs[name]) throw new Error('sayfa tanımsız: ' + name); return defs[name]; });
  }
  M.def = getDef;

  M.href = function (name) {
    var a = Array.prototype.slice.call(arguments, 1).filter(function (x) { return x != null && x !== ''; });
    return '#/' + name + (a.length ? '/' + a.map(function (x) { return encodeURIComponent(String(x)); }).join('/') : '');
  };
  M.go = function () { var h = M.href.apply(null, arguments); if (location.hash !== h) location.hash = h; };
  /** Aynı derinlikte sayfa değiştirir (geçmişe yeni kayıt eklemez) */
  M.replace = function () {
    var h = M.href.apply(null, arguments), top = stack[stack.length - 1];
    if (!top || top.hash === h) return;
    history.replaceState(history.state, '', h);
    var p = parse(h);
    mount(p, 'fade', top);
  };
  M.back = function () { if (popHandlers.length) return popHandlers[popHandlers.length - 1](); if (stack.length > 1) history.back(); };

  function parse(h) {
    h = (h || '').replace(/^#/, '');
    // eski paylaşım bağlantısı: #2026-12-06/T1|2026-12-06|Ev|Dep
    var m = /^(\d{4}-\d{2}-\d{2})\/(.+)$/.exec(h);
    if (m) return { name: 'mac', args: [m[1], decodeURIComponent(m[2])], hash: M.href('mac', m[1], decodeURIComponent(m[2])) };
    if (/^\d{4}-\d{2}-\d{2}$/.test(h)) return { name: '', args: [h], hash: '' , day: h };
    if (h.charAt(0) !== '/') return { name: '', args: [], hash: '' };
    var parts = h.slice(1).split('/');
    var name = parts.shift();
    if (!(name in ROUTES)) return { name: '', args: [], hash: '' };
    return { name: name, args: parts.map(function (x) { try { return decodeURIComponent(x); } catch (e) { return x; } }), hash: '#' + h };
  }

  var root, stage, topBar, stack = [];
  M.stack = stack;
  /** Sayfayı kurar (yeni sayfa ya da aynı kayıt yerinde) */
  function mount(p, anim, reuse) {
    var entry = reuse || { hash: p.hash, state: {} };
    var old = reuse && reuse.el;
    entry.hash = p.hash; entry.p = p; entry.gen = (entry.gen || 0) + 1;
    if (reuse && reuse.p && reuse.p.name !== p.name) entry.state = {};
    var el = D.createElement('div');
    el.className = 'm-page';
    entry.el = el;
    entry.title = ''; entry.actions = [];
    var gen = entry.gen;
    var ctx = {
      p: p, el: el, state: entry.state, entry: entry,
      alive: function () { return entry.gen === gen && stack.indexOf(entry) >= 0; },
      setTitle: function (t) { entry.title = t; if (stack[stack.length - 1] === entry) renderTop(); },
      setActions: function (a) { entry.actions = a || []; if (stack[stack.length - 1] === entry) renderTop(); },
    };
    entry.ctx = ctx;
    stage.appendChild(el);
    if (old) {
      old.classList.add('fade-out'); el.classList.add('fade-in');
      setTimeout(function () { old.remove(); }, 160);
      old.style.opacity = '0';
    }
    getDef(p.name).then(function (def) {
      if (!ctx.alive()) return;
      entry.def = def;
      entry.title = def.title ? def.title(p, ctx) : '';
      entry.actions = def.actions ? def.actions(p, ctx) || [] : [];
      if (stack[stack.length - 1] === entry) renderTop();
      var r = def.render(ctx);
      if (r && r.catch) r.catch(function (e) { console.error(e); if (ctx.alive()) el.innerHTML = failHtml(); });
    }).catch(function (e) { console.error(e); el.innerHTML = failHtml(); });
    if (stack[stack.length - 1] === entry) renderTop();
    return entry;
  }
  function failHtml() { return '<div class="list">' + M.empty('warn', 'Yüklenemedi', 'Bağlantını kontrol edip tekrar dene.', ['Tekrar dene', 'reload']) + '</div>'; }
  M.failHtml = failHtml;

  function animate(inEl, outEl, dir) {
    var ci = dir > 0 ? 'in-fwd' : 'in-back', co = dir > 0 ? 'out-fwd' : 'out-back';
    inEl.classList.remove('below'); inEl.classList.add(ci);
    if (outEl) outEl.classList.add(co);
    setTimeout(function () {
      inEl.classList.remove(ci);
      if (outEl) { outEl.classList.remove(co); }
    }, 430);
    return 430;
  }

  function route() {
    var p = parse(location.hash);
    var top = stack[stack.length - 1];
    if (top && top.hash === p.hash) { if (p.day && top.ctx) emit('day', p.day); return; }
    // geri: yığında daha aşağıdaki bir sayfa
    for (var i = stack.length - 2; i >= 0; i--) {
      if (stack[i].hash === p.hash) {
        var gone = stack.splice(i + 1);
        var back = stack[i];
        back.el.classList.remove('below');
        var out = gone[gone.length - 1].el;
        animate(back.el, out, -1);
        setTimeout(function () { gone.forEach(function (g) { g.el.remove(); if (g.def && g.def.leave) try { g.def.leave(g.ctx); } catch (e) {} }); }, 230);
        renderTop();
        if (back.def && back.def.resume) try { back.def.resume(back.ctx); } catch (e) {}
        return;
      }
    }
    // ileri
    var prev = stack[stack.length - 1];
    var entry = { hash: p.hash, state: {} };
    stack.push(entry);
    mount(p, null, entry);
    if (prev) {
      animate(entry.el, prev.el, 1);
      setTimeout(function () { if (stack.indexOf(prev) >= 0 && stack[stack.length - 1] !== prev) prev.el.classList.add('below'); }, 230);
    }
    renderTop();
  }

  // ---------------------------------------------------------------- üst çubuk
  function installHref() {
    var ios = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
    return '/kurulum-' + (ios ? 'iphone' : 'android');
  }
  /** iPhone / iPad'de ana ekrana eklenmiş (web uygulaması olarak açık): "Uygulamayı indir" gösterilmez, zaten kurulu */
  function iosHome() {
    var ios = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
    return ios && (navigator.standalone === true || !!(window.matchMedia && matchMedia('(display-mode: standalone)').matches));
  }
  M.iosHome = iosHome;
  // yakınlaştırma yok (kullanıcı kararı, uygulamadaki gibi): Safari iki parmak hareketini viewport ayarına rağmen
  // yakınlaştırır; hareket olayları ve çok parmaklı kaydırma engellenir (çift dokunma app.css touch-action ile kapalı)
  (function noZoom() {
    var stop = function (e) { e.preventDefault(); };
    ['gesturestart', 'gesturechange', 'gestureend'].forEach(function (t) { document.addEventListener(t, stop, { passive: false }); });
    document.addEventListener('touchmove', function (e) { if (e.touches.length > 1 || (e.scale && e.scale !== 1)) e.preventDefault(); }, { passive: false });
  })();
  function renderTop() {
    var e = stack[stack.length - 1];
    if (!e) return;
    var home = e.p && e.p.name === '';
    var h = '<div class="bar">';
    if (home) {
      h += '<button type="button" class="home" data-top="today" aria-label="Bugünün maçlarına dön"><span class="logo"><img src="assets/logo.svg" alt=""></span><span class="homett">Santra Live</span></button><span class="sp"></span>';
    } else {
      h += '<button type="button" class="ib bk" data-top="back" aria-label="Geri">' + M.icon('back') + '</button><div class="ttl">' + M.esc(e.title || '') + '</div>';
    }
    var acts = (e.actions || []);
    acts.forEach(function (a, i) {
      if (a.html) h += '<span data-ai="' + i + '" style="display:contents">' + a.html + '</span>';
      else h += '<button type="button" class="ib" data-ai="' + i + '" aria-label="' + M.esc(a.label || '') + '"' + (a.color ? ' style="color:' + a.color + '"' : '') + '>' + M.icon(a.icon) + '</button>';
    });
    // tek fark (kullanıcı kuralı): ana sayfada arama düğmesinin solunda "Uygulamayı indir"
    if (home) h += (iosHome() ? '' : '<a class="dl" href="' + installHref() + '">' + M.icon('download') + 'Uygulamayı indir</a>') +
      '<button type="button" class="ib" data-top="forum" aria-label="Forum">' + M.icon('forum') + '</button>' +
      '<button type="button" class="ib" data-top="search" aria-label="Takım ara">' + M.icon('search') + '</button>';
    // tema üst çubukta değil, yalnızca menüde (App.kt ile aynı)
    h += '<button type="button" class="ib" data-top="menu" aria-label="Menü">' + M.icon('menu') + '</button></div>';
    topBar.innerHTML = h;
    acts.forEach(function (a, i) {
      var el = topBar.querySelector('[data-ai="' + i + '"]');
      if (a.bind && el) a.bind(el.firstElementChild || el);
    });
  }
  function topClick(e) {
    var b = e.target.closest('[data-top],[data-ai]'); if (!b) return;
    var k = b.getAttribute('data-top');
    if (k === 'back') return M.back();
    if (k === 'search') return M.go('ara');
    if (k === 'forum') return openSection('forum');
    if (k === 'menu') return openMenu();
    if (k === 'today') return emit('today');
    var i = b.getAttribute('data-ai');
    if (i != null) { var e2 = stack[stack.length - 1], a = e2 && e2.actions[+i]; if (a && a.on) a.on(b, e); }
  }

  // ---------------------------------------------------------------- yan menü (ui/SideMenu.kt)
  var menuEl, scrim;
  function menuOpen() { return !!(menuEl && menuEl.classList.contains("open")); }
  function item(icon, title, act, opt) {
    opt = opt || {};
    return '<button type="button" class="it' + (opt.dis ? ' dis' : '') + '" data-m="' + act + '"' + (opt.dis ? ' disabled' : '') + '><span class="ico">' + M.icon(icon) + '</span>' +
      '<span class="f1"><span class="tt">' + M.esc(title) + '</span>' + (opt.sw ? '<span class="sw">' + M.icon('sun') + '<i></i>' + M.icon('moon') + '</span>' : '') + '</span>' +
      (opt.val ? '<span class="val"' + (opt.valColor ? ' style="color:' + opt.valColor + '"' : '') + '>' + M.esc(opt.val) + '</span>' : '') +
      (opt.badge ? '<span class="bdg">' + M.esc(M.upper(opt.badge)) + '</span>' : M.icon('right', null, 'chev')) + '</button>';
  }
  function sec(title, inner) { return '<div class="sec"><div class="h">' + M.esc(title) + '</div>' + inner + '<hr class="dv"></div>'; }
  function menuHtml() {
    var name = M.username();
    var head = '<div class="mh"><div class="r1"><span class="t">Menü</span><button type="button" class="ib" data-m="close" aria-label="Menüyü kapat">' + M.icon('close') + '</button></div>' +
      '<div class="who"><span class="av">' + (name ? M.esc(M.upper(name.charAt(0))) : M.icon('account')) + '</span><span class="f1"><div class="n ell">' + M.esc(name || 'Misafir') + '</div>' +
      '<div class="s">' + (name ? 'Oturum açık' : 'Yorum yapmak ve bildirim almak için giriş yap') + '</div></span></div>' +
      '<div class="acts">' + (name ? '<button type="button" class="wb" data-m="account">Hesabım</button><button type="button" class="ob" data-m="logout">' + M.icon('exit') + 'Çıkış yap</button>'
        : '<button type="button" class="wb" data-m="login">Giriş yap</button>') + '</div></div>';
    var body = '<div class="ms">' +
      sec('Kısayollar', item('star', 'Favorilerim', 'fav') + item('search', 'Takım ve oyuncu ara', 'search') + item('list', 'Puan durumları', 'table') +
        item('checkCircle', 'Tahmin karnesi', 'record') + item('forum', 'Forum', 'forum') + (name ? item('edit', 'Yorumlarım', 'comments') : '') + item('news', 'Yenilikler', 'about')) +
      sec('Ayarlar', item('bell', 'Bildirim ayarları', 'notif', { val: 'Uygulamada', valColor: 'var(--on-surface-variant)' }) +
        item(M.theme.dark() ? 'moon' : 'sun', 'Tema', 'theme', { val: M.theme.label() }) +
        item('palette', 'Renk paleti', 'palette', { dis: true, badge: 'Yakında', sw: true }) + (M.isAdmin ? item('settings', 'Yönetim paneli', 'admin') : '')) +
      sec('KVKK', item('lock', 'KVKK, gizlilik ve koşullar', 'legal')) +
      sec('Destek', item('email', 'Hata bildir', 'bug') + item('share', 'Uygulamayı paylaş', 'shareapp') + (iosHome() ? '' : item('download', 'Uygulamayı indir', 'install'))) +
      '</div><div class="ver">Santra Live' + (appVer() ? ' ' + M.esc(appVer()) : '') + '</div>';
    return head + body;
  }
  // menünün altındaki sürüm: uygulamanın yayındaki son sürümü (GitHub, 6 saat saklanır; SideMenu.kt "Santra Live 1.2.66")
  function appVer() {
    try { var v = JSON.parse(localStorage.getItem('santra-appver') || 'null'); if (v && v.v) return v.v; } catch (e) {}
    return '';
  }
  function fetchAppVer() {
    try { var v = JSON.parse(localStorage.getItem('santra-appver') || 'null'); if (v && Date.now() - v.t < 6 * 3600e3) return; } catch (e) {}
    fetch('https://api.github.com/repos/oguzkazankaya/mactahmin-app/releases/latest').then(function (r) { return r.ok ? r.json() : null; }).then(function (j) {
      var t = j && String(j.tag_name || '').replace(/^v/, '');
      if (!t) return;
      try { localStorage.setItem('santra-appver', JSON.stringify({ v: t, t: Date.now() })); } catch (e) {}
      var el = menuEl && menuEl.querySelector('.ver'); if (el) el.textContent = 'Santra Live ' + t;
    }).catch(function () {});
  }
  function openMenu() {
    fetchAppVer();
    menuEl.innerHTML = menuHtml();
    scrim.classList.add('open'); menuEl.classList.add('open');
    menuEl.setAttribute('aria-hidden', 'false');
    popHandlers.push(closeMenu);
    // menü açıkken hesap bilgisi güncellenirse yeniden çiz
  }
  function closeMenu() {
    if (!menuEl.classList.contains('open')) return;
    scrim.classList.remove('open'); menuEl.classList.remove('open'); menuEl.setAttribute('aria-hidden', 'true');
    var i = popHandlers.indexOf(closeMenu); if (i >= 0) popHandlers.splice(i, 1);
  }
  function openSection(name) {
    // menüden açılan bölüm zaten yığında ise oraya dönülür, değilse açılır
    for (var i = stack.length - 1; i >= 0; i--) if (stack[i].p && stack[i].p.name === name) { history.go(i - (stack.length - 1)); return; }
    M.go(name);
  }
  M.openSection = openSection;
  function legal() {
    M.dialog({ title: 'Gizlilik ve koşullar', body: '<p style="margin:0 0 8px">Kişisel verilerin KVKK kapsamında korunur. Ayrıntılar:</p>' +
      '<div class="col" style="align-items:flex-start"><button type="button" class="btn txt" data-doc="belge/gizlilik">Gizlilik politikası</button><button type="button" class="btn txt" data-doc="belge/forum-kurallari">Kullanım koşulları ve forum kuralları</button><button type="button" class="btn txt" data-doc="uyelik">Hesap ve veri silme</button></div>',
      // metinler kabuğun içinde açılır (masaüstü sayfası ana ekrandan açılmış web uygulamasında geri dönüşsüz kalıyordu)
      mount: function (box, close) {
        M.on(box, 'click', '[data-doc]', function (e, b) { var a = b.getAttribute('data-doc').split('/'); close(); M.go.apply(null, a); });
      } });
  }
  function themeDialog() {
    var cur = M.theme.get();
    var opts = [['auto', 'Cihaz varsayılanı', 'Telefonun koyu / açık moduna uyar'], ['light', 'Açık'], ['dark', 'Koyu']];
    M.dialog({
      title: 'Tema', body: opts.map(function (o) {
        return '<button type="button" class="opt' + (o[0] === cur ? ' on' : '') + '" data-t="' + o[0] + '"><span class="rd"></span><span class="col"><span style="color:var(--on-surface)">' + o[1] + '</span>' +
          (o[2] ? '<span class="t-ls c-var">' + o[2] + '</span>' : '') + '</span></button>';
      }).join(''),
      mount: function (dlg, close) { M.on(dlg, 'click', '[data-t]', function (e, b) { M.theme.set(b.getAttribute('data-t')); close(); }); },
    });
  }
  function menuClick(e) {
    var b = e.target.closest('[data-m]'); if (!b) return;
    var k = b.getAttribute('data-m');
    closeMenu();
    switch (k) {
      case 'close': return;
      case 'login': case 'account': return openSection('uyelik');
      case 'logout':
        if (M.sb()) M.sb().auth.signOut().then(function () { M.toast('Çıkış yapıldı.'); });
        return;
      case 'fav': return openSection('favorilerim');
      case 'search': return openSection('ara');
      case 'table': return openSection('puan');
      case 'record': return openSection('karne');
      case 'comments': return openSection('yorumlarim');
      case 'forum': return openSection('forum');
      case 'notif': return M.dialog({ title: 'Bildirimler', body: 'Favori takımlarının gol, kırmızı kart, ilk 11 ve maç sonu bildirimleri Android uygulamasında gelir.', buttons: (iosHome() ? [] : [{ text: 'Uygulamayı indir', on: function () { location.href = installHref(); } }]).concat([{ text: 'Kapat' }]) });
      case 'theme': return themeDialog();
      case 'admin': return openSection('yonetim');
      case 'legal': return legal();
      case 'about': return openSection('hakkinda');
      case 'bug': return needFile('account').then(function () { M.bugReport && M.bugReport(); });
      case 'shareapp':
        var url = 'https://santralive.com/';
        if (navigator.share) navigator.share({ title: 'Santra Live', text: 'Canlı skorlar ve tahminler: Santra Live', url: url }).catch(function () {});
        else if (navigator.clipboard) navigator.clipboard.writeText(url).then(function () { M.toast('Bağlantı kopyalandı.'); });
        return;
      case 'install': location.href = installHref(); return;
    }
  }

  // ---------------------------------------------------------------- kenardan geri kaydırma (App.kt edgeSwipeBack)
  // Uygulamadaki değerler: kenardan 28dp içinde başlar, dokunma eşiğinden (8px) sonra yatay sürüklenirse yakalanır
  // (dikey başlayan hareket listeye kalır); üstteki sayfa parmağın altında kayar (solunda gölge), alttaki sayfa
  // revealStyle: %6 soldan, %30 soluk, 6px bulanık -> parmak ilerledikçe netleşir. Bırakınca genişliğin %30'unu geçtiyse
  // ya da hızlı fırlatıldıysa (900 px/sn) 160 ms'de çıkar; yoksa yumuşak yayla (softSpring) yerine döner.
  function edgeSwipe() {
    var EDGE = 28, SLOP = 8;
    var sx = 0, sy = 0, armed = false, drag = false, top = null, below = null, dx = 0, w = 1, samples = [];
    function under(p) {
      var q = Math.max(0, Math.min(1, 1 - p));
      below.style.transform = q ? 'translateX(' + (-6 * q) + '%)' : 'none';
      below.style.opacity = String(1 - 0.3 * q);
      below.style.filter = q * 6 >= 0.5 ? 'blur(' + (6 * q) + 'px)' : 'none';
    }
    stage.addEventListener('touchstart', function (e) {
      if (stack.length < 2 || e.touches.length !== 1 || menuOpen()) return;
      var t = e.touches[0];
      if (t.clientX > EDGE) return;
      // sayfanın sekmeleri istiyor (M.swipeTabs edge: yönetim panelinde önceki sekme)
      if (e.santraTabEdge) return;
      sx = t.clientX; sy = t.clientY; armed = true; drag = false; dx = 0; w = stage.clientWidth;
      samples = [[e.timeStamp, t.clientX]];
      top = stack[stack.length - 1].el; below = stack[stack.length - 2].el;
    }, { passive: true });
    stage.addEventListener('touchmove', function (e) {
      if (!armed) return;
      var t = e.touches[0];
      dx = t.clientX - sx;
      var dy = t.clientY - sy;
      samples.push([e.timeStamp, t.clientX]); if (samples.length > 6) samples.shift();
      if (!drag) {
        if (Math.abs(dy) > SLOP && Math.abs(dy) > dx) { armed = false; return; }
        if (dx > SLOP) {
          drag = true;
          below.classList.remove('below');
          [top, below].forEach(function (x) { x.style.transition = 'none'; });
          top.style.zIndex = '3'; top.style.boxShadow = '-12px 0 24px rgba(0,0,0,.22)';
        } else return;
      }
      if (e.cancelable) e.preventDefault();
      var p = Math.max(0, Math.min(1, dx / w));
      top.style.transform = 'translateX(' + (p * w) + 'px)';
      under(p);
    }, { passive: false });
    function reset() {
      if (!top) return;
      [top, below].forEach(function (x) { x.style.transform = x.style.filter = x.style.opacity = x.style.zIndex = x.style.boxShadow = x.style.transition = ''; });
      if (stack.length > 1 && stack[stack.length - 2].el === below) below.classList.add('below');
    }
    function end() {
      if (!armed) return; armed = false;
      if (!drag) return;
      drag = false;
      var v = 0, a = samples[0], z = samples[samples.length - 1];
      if (a && z && z[0] > a[0]) v = (z[1] - a[1]) / (z[0] - a[0]) * 1000 * (window.devicePixelRatio || 1);
      var go = dx / w > 0.3 || (v > 900 && dx > 0);
      var t2 = top, b2 = below;
      if (go) {
        var tr = 'transform .16s cubic-bezier(.4,0,.2,1), opacity .16s, filter .16s';
        t2.style.transition = b2.style.transition = tr;
        t2.style.transform = 'translateX(' + w + 'px)'; under(1);
        // geri gidişte ayrıca geçiş animasyonu yapılmaz (sayfa zaten kaydı, alttaki net)
        skipAnim = true;
        setTimeout(function () { reset(); history.back(); }, 165);
      } else {
        // softSpring (sönüm 0,82, sertlik orta-düşük) karşılığı
        var sp = 'transform .32s cubic-bezier(.25,.9,.3,1.02), opacity .32s, filter .32s';
        t2.style.transition = b2.style.transition = sp;
        t2.style.transform = 'translateX(0)'; under(0);
        setTimeout(reset, 340);
      }
    }
    stage.addEventListener('touchend', end);
    stage.addEventListener('touchcancel', function () { dx = 0; end(); });
  }
  var skipAnim = false;
  var _animate = animate;
  animate = function (a, b, d) { if (skipAnim) { skipAnim = false; a.classList.remove('below'); return 0; } return _animate(a, b, d); };

  // ---------------------------------------------------------------- başlat

  // ---------------------------------------------------------------- ilk açılış (Tutorial.kt ile aynı sıra, adımlar ve metinler)
  // Önce favori takım seçimi (takim-sec, "Şimdi değil" ile geçilir), ardından uygulama öğreticisi: çizim yok, sitenin kendi ekranı
  // karartılır, anlatılan gerçek öğe (gün şeridi, maç satırı, yıldız, menü) aydınlık bir pencereyle açılır, yanında balon.
  // Ekranda olmayan öğenin adımı atlanır.
  var TUT = [
    [null, 'Santra Live\'a hoş geldin', 'Canlı skorlar, maç analizleri ve tahmin motorumuzun tahminleri tek yerde. Birkaç adımda nelerin nerede olduğunu gösterelim.'],
    ['.ml-bar', 'Gün şeridi', 'Buradan tarihi seç; liste o günün maçlarıyla açılır. Yanlardaki oklarla bir gün ileri, bir gün geri gidebilirsin.'],
    ['.ml-list .mr', 'Maçlar', 'Bir maça dokununca analizi açılır: skor, maç olayları, istatistikler, kadrolar ve tahmin motorumuzun Altın, İdeal, Sürpriz ve Joker tahminleri.'],
    ['.ml-list .mr-fs', 'Favoriler', 'Yıldıza dokunarak maçı favorilerine ekle: listenin en başında görünür; gol, kırmızı kart ve maç sonu bildirimleri Android uygulamasında telefonuna gelir. Üyelik gerekmez.'],
    ['[data-top="forum"]', 'Forum', 'Maçları diğer taraftarlarla konuş: bütün maçların yorumları burada bir arada. Bir maçın yorumlarını maç sayfasının Forum sekmesinde de okuyabilirsin.'],
    ['[data-top="menu"]', 'Menü', 'Puan durumları, tahmin karnesi, favori takımların ve ligler, ayarlar burada. Bir sayfadan çıkmak için ekranın sol kenarından sağa kaydırabilirsin.'],
  ];
  /** Öğenin ekranda tamamen görünen ilki (TutorialTargets.best) */
  function tutTarget(sel) {
    var els = M.$$(sel), vh = window.innerHeight, vw = window.innerWidth;
    for (var i = 0; i < els.length; i++) {
      var r = els[i].getBoundingClientRect();
      // yalnızca ekranda tamamen görünen (yandaki sekme / alttaki sayfa sayılmaz)
      if (r.height > 0 && r.width > 0 && r.top >= 0 && r.bottom <= vh && r.left >= -1 && r.right <= vw + 1) return r;
    }
    return null;
  }
  function tutSeen() { try { return !!localStorage.getItem('santra-ogretici'); } catch (e) { return true; } }
  /** İlk ziyarette bir kez (bu cihazda); açılış karşılaması kapandıktan sonra */
  function tutorial() {
    if (tutSeen()) return;
    if (H.classList.contains('intro')) { setTimeout(tutorial, 250); return; }
    // önce favori takımlar (bir kez sorulur)
    var asked = true;
    try { asked = !!localStorage.getItem('santra-takim-soruldu'); if (!asked) localStorage.setItem('santra-takim-soruldu', '1'); } catch (e) {}
    if (!asked) M.go('takim-sec', 'ilk');
    // takım seçimi kapanıp ana liste yerleşince (maç yoksa en geç 6 sn sonra); seçim sayfası geç açılırsa yeniden beklenir
    var waited = 0;
    function home() { return stack.length === 1 && !(menuEl && menuEl.classList.contains('open')); }
    (function wait() {
      if (tutSeen()) return;
      if (!home() || (!M.$('.ml-list .mr') && waited < 6000)) { if (home()) waited += 300; setTimeout(wait, 300); return; }
      setTimeout(function () { if (home()) coach(); else wait(); }, 350);
    })();
  }
  function coach() {
    if (tutSeen()) return;
    tour(TUT, { label: 'Uygulama öğreticisi', finish: 'Başla', done: function () { try { localStorage.setItem('santra-ogretici', '1'); } catch (e) {} } });
  }
  /**
   * Ekran üzerinde adım adım anlatım (ui/Tutorial.kt TutorialOverlay): adım [seçici, başlık, metin, kurallar?].
   * o: { label, finish (son düğme), done() (bitince), cancel() (ilk adımda geri; yoksa geri de bitirir) }.
   * Kurallar adımı: kural listesi + "Okudum, anladım" kutusu; işaretlenmeden bitmez, "Geç" bu adıma atlar.
   * Döner: kapatma işlevi (bitirmeden, ör. sayfa kapanınca).
   */
  function tour(steps, o) {
    var avail = steps.filter(function (t) { return !t[0] || tutTarget(t[0]); });
    var rulesAt = -1; avail.forEach(function (t, i) { if (t[3] && rulesAt < 0) rulesAt = i; });
    var w = M.h('<div class="m-tut" role="dialog" aria-label="' + M.esc(o.label) + '"><div class="tu-hole none"></div><div class="tu-bub"><div class="tu-bar"></div><h2></h2><p></p>' +
      '<div class="tu-rl hide"><ol class="tu-rules">' + M.FORUM_RULES.map(function (r) { return '<li><b>' + M.esc(r[0]) + '</b> ' + M.esc(r[1]) + '</li>'; }).join('') + '</ol>' +
      '<div class="tu-note">' + M.esc(M.FORUM_SANCTION) + '</div><label class="tu-ok"><input type="checkbox"><span>Okudum, anladım</span></label></div>' +
      '<div class="tu-bt"><span class="tu-dots">' + avail.map(function () { return '<i></i>'; }).join('') + '</span>' +
      '<button type="button" class="tu-skip">Geç</button><button type="button" class="tu-next">İleri</button></div></div></div>');
    D.body.appendChild(w);
    var hole = w.querySelector('.tu-hole'), bub = w.querySelector('.tu-bub'), dots = M.$$('.tu-dots i', w), next = w.querySelector('.tu-next'), skip = w.querySelector('.tu-skip'), cur = 0;
    var rl = w.querySelector('.tu-rl'), ok = w.querySelector('.tu-ok input'), closed = false;
    function show(i) {
      cur = i;
      var t = avail[i], r = t[0] ? tutTarget(t[0]) : null, pad = 6, vw = window.innerWidth, vh = window.innerHeight;
      bub.querySelector('h2').textContent = t[1];
      bub.querySelector('p').textContent = t[2];
      dots.forEach(function (d, j) { d.classList.toggle('on', j === i); });
      var last = i === avail.length - 1, rules = !!t[3];
      rl.classList.toggle('hide', !rules);
      next.textContent = last ? o.finish : 'İleri';
      next.disabled = rules && !ok.checked;
      skip.style.display = last || rules ? 'none' : '';
      hole.classList.toggle('none', !r);
      var hr = r ? { l: r.left - pad, t: r.top - pad, w: r.width + 2 * pad, h: r.height + 2 * pad } : { l: vw / 2, t: vh / 2, w: 0, h: 0 };
      hole.style.left = hr.l + 'px'; hole.style.top = hr.t + 'px'; hole.style.width = hr.w + 'px'; hole.style.height = hr.h + 'px';
      // balon: pencere ekranın üst yarısındaysa altında, değilse üstünde; karşılama adımında ortada
      bub.classList.toggle('mid', !r);
      bub.style.top = bub.style.bottom = '';
      if (r && hr.t + hr.h / 2 < vh / 2) bub.style.top = (hr.t + hr.h + 14) + 'px';
      else if (r) bub.style.bottom = (vh - hr.t + 14) + 'px';
    }
    function close() {
      if (closed) return; closed = true;
      var k = popHandlers.indexOf(back); if (k >= 0) popHandlers.splice(k, 1);
      window.removeEventListener('resize', onResize);
      w.classList.add('out');
      setTimeout(function () { if (w.parentNode) w.parentNode.removeChild(w); }, 220);
    }
    function finish() { close(); if (o.done) o.done(); }
    // alttaki sayfaya dokunuş geçmez
    w.addEventListener('click', function (e) { e.stopPropagation(); });
    ok.addEventListener('change', function () { next.disabled = !ok.checked; });
    next.addEventListener('click', function () { if (next.disabled) return; if (cur === avail.length - 1) finish(); else show(cur + 1); });
    // "Geç": kurallar adımı varsa ona atlanır (kurallar okunmadan bitmez)
    skip.addEventListener('click', function () { if (rulesAt > cur) show(rulesAt); else finish(); });
    // geri: önceki adım; ilk adımda öğreticiden çıkılır (forum öğreticisinde forumdan da)
    function back() { if (cur > 0) show(cur - 1); else if (o.cancel) { close(); o.cancel(); } else finish(); }
    popHandlers.push(back);
    function onResize() { if (!closed) show(cur); }
    window.addEventListener('resize', onResize);
    show(0);
    return close;
  }
  // ---------------------------------------------------------------- forum kuralları (ui/ForumFeedPage.kt FORUM_RULES ile birebir)
  M.FORUM_RULES = [
    ['Saygılı ol.', 'Rakip taraftara, oyunculara, hakemlere ve birbirimize hakaret, küfür ve aşağılama yok. Fikre itiraz et, kişiye değil.'],
    ['Nefret söylemine yer yok.', 'Irk, din, dil, cinsiyet, köken, engellilik ya da memleket üzerinden ayrımcı söz yazılmaz.'],
    ['Tehdit ve taciz yok.', 'Kimseyi hedef gösterme, ısrarla rahatsız etme, kavgayı başka maça taşıma.'],
    ['Kişisel bilgi paylaşma.', 'Kimsenin adını, adresini, telefonunu ya da fotoğrafını izni olmadan paylaşma; kendi bilgilerini de yazma.'],
    ['Reklam ve spam yok.', 'Bağlantı paylaşarak üye toplamak, bahis sitesi ya da kupon tanıtmak, aynı mesajı tekrar tekrar yazmak yasaktır. Kısa sürede çok yorum yazan önce uyarılır, sürerse bir süre yorum yazamaz.'],
    ['Yanıltma.', '“Şike”, “garanti maç”, “kesin kazanç” gibi asılsız iddialar ve sahte haberler paylaşılmaz.'],
    ['Konuda kal.', 'Yorumunu konuştuğun maçın forumuna yaz; siyaset ve futbol dışı tartışmalar forumun konusu değil.'],
    ['Uygun ad ve fotoğraf.', 'Küfürlü, müstehcen, şiddet içeren ya da başkasını taklit eden kullanıcı adı ve profil fotoğrafı kullanılmaz.'],
    ['Seviye için hile yok.', 'Puan toplamak için anlamsız yorum yazmak ya da beğeni alışverişi yapmak yasaktır.'],
    ['Tartışmaya girme, bildir.', 'Kurala aykırı bir şey görürsen yorumun yanındaki ⋮ menüsünden şikâyet et ya da üyeyi engelle.'],
  ];
  M.FORUM_SANCTION = 'Kurallara uymayan yorumlar kaldırılır; tekrarında ya da ağır ihlalde hesap süreli veya kalıcı olarak engellenir.';
  // ---------------------------------------------------------------- forum öğreticisi (ui/Tutorial.kt ForumTutorial ile aynı adımlar)
  var FTOUR = [
    [null, 'Foruma hoş geldin', 'Maçları burada birlikte konuşuyoruz. Kısaca nelerin nerede olduğunu gösterelim.'],
    ['.fo-rules', 'Forum kuralları', 'Kurallar forumun en üstünde sabit; dokununca hepsini okursun. Saygılı ol: küfür, hakaret ve reklam yok.'],
    ['.fo-avw', 'Seviye çerçevesi', 'Profil fotoğrafının çerçevesi seviyenin renginde, altındaki numara seviyen. Yorum yaparak ve beğeni toplayarak seviye atlarsın; fotoğrafa ya da ada dokununca üye kartı açılır.'],
    ['.fo-a', 'Beğen ve yanıtla', 'Beğendiğin yoruma kalp bırak, Yanıtla ile sohbete katıl.'],
    ['.fo-mo', 'Şikâyet ve engelleme', 'Kurala aykırı bir yorum, uygunsuz ad ya da fotoğraf gördüğünde tartışmaya girme: buradan şikâyet et ya da yazanı engelle.'],
    ['.ff-h', 'Maçın forumu', 'Maç adına dokununca o maçın forumu açılır; yorumunu orada yazarsın.'],
    ['.fo-in', 'Yorum yaz', 'Yorumunu buraya yaz. Yazmak, beğenmek ve yanıtlamak için üye girişi gerekir; profil fotoğrafını Hesabım\'dan eklersin.'],
    [null, 'Son adım: forum kuralları', 'Foruma devam etmeden önce kuralları bir kez oku.', true],
  ];
  var ftDone = false, ftClose = null;
  M.forumTourSeen = function () { if (ftDone) return true; try { return !!localStorage.getItem('santra-forum-ogretici'); } catch (e) { return false; } };
  /** Foruma ilk girişte (üye, yorumlar yüklenince) bir kez; ilk adımda geri forumdan çıkarır. Döner: kapatma işlevi */
  M.forumTour = function () {
    if (ftClose) return ftClose;
    if (M.forumTourSeen() || D.querySelector('.m-tut')) return function () {};
    var c = tour(FTOUR, {
      label: 'Forum öğreticisi', finish: 'Foruma devam et',
      done: function () { ftDone = true; ftClose = null; try { localStorage.setItem('santra-forum-ogretici', '1'); } catch (e) {} },
      cancel: function () { ftClose = null; M.back(); },
    });
    ftClose = function () { c(); ftClose = null; };
    return ftClose;
  };
  M.tutorial = tutorial;
  function start() {
    H.classList.add('mapp');
    // logo yüklenemeyince yerine çizilen arma, logonun boyutunu (satır içi stil) korur
    if (window.CREST && !window.CREST._m) {
      window.CREST.swap = function (el) {
        var st = el.getAttribute('style') || '', w = el.offsetWidth || parseInt(el.style.width, 10) || 20;
        var t = M.h(window.CREST.html(el.getAttribute('data-n'), el.getAttribute('data-k'), (el.className || 'crest') + ' ph'));
        if (!t) return;
        t.setAttribute('style', (t.getAttribute('style') || '') + ';' + st + ';font-size:' + Math.max(8, Math.round(w * 0.42)) + 'px');
        el.replaceWith(t);
      };
      window.CREST._m = true;
    }
    // masaüstü sitenin stil dosyası kabuğun sınıflarını (.tabs, .btn, .crest, .top ...) ezmesin: mobil kipte kapalı
    M.$$('link[rel="stylesheet"]').forEach(function (l) { if ((l.getAttribute('href') || '').indexOf('/assets/style.css') >= 0) l.disabled = true; });
    apply();
    root = M.h('<div id="mroot"><header class="m-top"></header><main class="m-stage"></main></div>');
    D.body.appendChild(root);
    topBar = root.querySelector('.m-top'); stage = root.querySelector('.m-stage');
    topBar.addEventListener('click', topClick);
    scrim = M.h('<div class="m-scrim"></div>'); menuEl = M.h('<aside class="m-menu" aria-hidden="true"></aside>');
    root.appendChild(scrim); root.appendChild(menuEl);
    scrim.addEventListener('click', closeMenu); menuEl.addEventListener('click', menuClick);
    // sayfadaki "tekrar dene" düğmeleri
    M.on(stage, 'click', '[data-act="reload"]', function () { var e = stack[stack.length - 1]; if (e) mount(e.p, 'fade', e); });
    // ilk adres: alt sayfaysa geri oku ana sayfaya dönsün diye önce ana sayfa yığına konur
    var first = parse(location.hash);
    if (first.name) {
      history.replaceState(null, '', location.pathname + location.search + '#');
      stack.push(mount({ name: '', args: [], hash: '' }, null, { hash: '', state: {} }));
      stack[0].el.classList.add('below');
      history.pushState(null, '', first.hash);
      skipAnim = true;
    } else if (first.day) {
      M.initialDay = first.day;
      history.replaceState(null, '', location.pathname + location.search);
    }
    route();
    window.addEventListener('hashchange', route);
    edgeSwipe();
    if (window.SantraSync) window.SantraSync.on(function () {
      emit('account');
      if (menuEl.classList.contains('open')) menuEl.innerHTML = menuHtml();
      var sb = M.sb(), u = M.user();
      if (sb && u && !M._adminChecked) {
        M._adminChecked = true;
        // yöneticilik sonradan gelir: menü ve açık yönetim paneli (admin.js) yeniden çizilir
        sb.rpc('is_admin').then(function (r) {
          var was = M.isAdmin; M.isAdmin = !!(r && r.data);
          if (was !== M.isAdmin) { emit('account'); if (menuEl.classList.contains('open')) menuEl.innerHTML = menuHtml(); }
          if (M.isAdmin) M.refreshAdmin();
        });
      }
      if (!u) { M._adminChecked = false; M.isAdmin = false; M.isSupervisor = false; M.adminPerms = []; M.adminRole = null; }
    });
    // giriş / çıkışta menü ve sayfalar yeniden çizilir
    if (M.sb()) M.sb().auth.onAuthStateChange(function () { setTimeout(function () { emit('account'); }, 0); });
    D.addEventListener('keydown', function (e) { if (e.key === 'Escape' && popHandlers.length) popHandlers[popHandlers.length - 1](); });
    tutorial();
  }
  M.start = start;
})();
