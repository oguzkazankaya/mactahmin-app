// Santra Live mobil site: maç forumu (uygulamada ui/ForumViews.kt ForumPane + CommentBubble; veri data/Forum.kt) ve
// ortak forum sayfası 'forum' (ui/ForumFeedPage.kt). Maç forumu detay ekranının Forum sekmesinden açılır, üyeliksiz okunur;
// ortak forum yalnızca üyelere açık. Her ikisinin en üstünde sabit kurallar kartı; foruma ilk girişte (üye) forum öğreticisi
// (core.js M.forumTour, son adımı kuralları "Okudum, anladım" ile onaylatır). Arka arkaya yorumda uyarı ve artan yazma molası
// (supabase/forum_v49.sql my_comment_status / comment_timeout; tekrar ve hızlı yorum hata vermeden yayınlanmaz, sebebi 'rejected').
//
// Arayüz:
//   M.need('forum').then(function () { M.forum.mount(el, m, ctx); });
//     el : sekmenin kabı (içi bu modülce doldurulur)
//     m  : bülten maç nesnesi (key, comp, homeRaw / awayRaw, ha / aa, stage, kickoff ...)
//     ctx: sayfa bağlamı (ctx.alive(): sayfa hâlâ açık mı; ctx.state: sayfanın kalıcı durumu, yazılan taslak burada kalır).
//          İsteğe bağlı ctx.focus (yorum kimliği): Yorumlarım'dan "Yerinde gör" ile gelince o yoruma kaydırılır, 4 sn vurgulanır.
//     Döner: { reload: fn, destroy: fn }
//   M.forum.key(m) -> Promise<string>: maçın forum anahtarı (uygulamadaki forumKeyOf ile birebir aynı; aynı maçın
//     yorumları uygulamada ve sitede ortak görünür).
//
// Uygulamadaki gibi: yorumlar eskiden yeniye, her ana yorumun altında yanıtları (girintili); beğeni (anında gösterilir,
// sunucu reddederse geri alınır), yanıtla, ⋮ menüsünde kendi yorumunu sil / başkasınınkini şikâyet et ya da üyeyi engelle;
// engellenen üyelerin ve bu oturumda şikâyet edilen yorumların gösterilmemesi; açıkken 15 sn'de bir yenilenme; en altta
// yazma kutusu (giriş yapılmamışsa "Giriş yap" çağrısı, giriş ekranı account.js rota 'uyelik').
(function () {
  'use strict';
  var M = window.M;

  var REPORT_NAME = 'Uygunsuz ad', REPORT_PHOTO = 'Uygunsuz profil fotoğrafı';
  var REPORT_REASONS = ['Hakaret / küfür', 'Spam / reklam', 'Yanıltıcı ya da zararlı', REPORT_NAME, REPORT_PHOTO, 'Diğer'];
  // arka arkaya yorum sınırı (data/Forum.kt SPAM_WARNING / COOLDOWN_TEXT ile aynı)
  var SPAM_WARNING = 'Kısa sürede çok fazla yorum gönderdin. Böyle devam edersen bir süre yorum yazman kısıtlanacak.';
  var COOLDOWN_TEXT = 'Kısa sürede çok fazla yorum gönderdiğin için yorum yazman kısıtlandı.';
  var REPEAT_TEXT = 'Bu mesajı daha önce gönderdin; aynı mesaj tekrar yayınlanmaz';
  var CD = { until: 0, next: 0 }; // mola bitişi (ms) ve bir sonraki molanın süresi (dk), sayfalar arası ortak
  function lenText(m) { return m < 60 || m % 60 ? m + ' dakika' : m / 60 + ' saat'; }
  function cooling() { return CD.until > Date.now(); }
  function pad2(n) { return (n < 10 ? '0' : '') + n; }
  function leftText(ms) {
    var s = Math.max(0, Math.ceil(ms / 1000));
    return s >= 3600 ? Math.floor(s / 3600) + ':' + pad2(Math.floor(s / 60) % 60) + ':' + pad2(s % 60) : pad2(Math.floor(s / 60)) + ':' + pad2(s % 60);
  }
  function warnDialog() { M.dialog({ title: 'Biraz yavaşla', body: M.esc(SPAM_WARNING), buttons: [{ text: 'Anladım' }] }); }
  /**
   * Yorumdan sonra: mola başladı mı, uyarı gerekiyor mu, yorum yayınlandı mı (data/Forum.kt refreshCommentStatus).
   * Promise<'flood' | 'repeat' | null>; sunucuda fonksiyon yoksa sessizce null.
   */
  function commentStatus(sb) {
    return sb.rpc('my_comment_status').then(function (r) {
      if (!r || r.error || !r.data) return null;
      var d = r.data, u = d.until ? Date.parse(d.until) : 0;
      CD.until = u > Date.now() ? u : 0;
      CD.next = d.next > 0 ? d.next : 0;
      if (!CD.until && d.warn && !d.rejected) warnDialog();
      return d.rejected || null;
    }, function () { return null; });
  }
  /** Sabit kurallar kartı (ForumFeedPage.kt ForumRulesCard); dokununca açılır / kapanır */
  function rulesCard(open) {
    return '<div class="sc fo-rules' + (open ? ' open' : '') + '" data-rules role="button" aria-expanded="' + !!open + '">' +
      '<div class="fo-rh"><span class="fo-pin">' + M.icon('pin', 17) + '</span><span class="fo-rt"><b>Forum kuralları</b>' +
      (open ? '' : '<span class="fo-rs ell">Saygılı ol; küfür, hakaret ve reklam yok. Okumak için dokun.</span>') + '</span>' +
      M.icon(open ? 'up' : 'down', 22, 'fo-chev') + '</div>' +
      (open ? '<ol class="fo-rl">' + M.FORUM_RULES.map(function (r) { return '<li><b>' + M.esc(r[0]) + '</b> ' + M.esc(r[1]) + '</li>'; }).join('') + '</ol>' +
        '<div class="fo-rn">' + M.esc(M.FORUM_SANCTION) + '</div>' : '') + '</div>';
  }
  /** Maç forumunda kuralların altında: ortak foruma geç (ForumFeedPage.kt ForumFeedLink) */
  function feedLink() {
    return '<button type="button" class="fo-fl" data-feed>' + M.icon('forum', 18) + '<span class="f1 ell">Bütün maçların yorumları</span><b>Foruma geç ›</b></button>';
  }
  // ---------------------------------------------------------------- takım tribünü (ui/TribunePage.kt, data/Forum.kt tribuneKey)
  // takıma özel sohbet: maç forumlarıyla aynı yorumlar tablosu, anahtar "tribun|<takım veri adı>"; tahmin paylaşma yok
  var TRIBUNE = 'tribun|';
  function tribuneKey(team) { return TRIBUNE + team; }
  function tribuneTeam(key) { key = String(key || ''); return key.indexOf(TRIBUNE) === 0 && key.length > TRIBUNE.length ? key.slice(TRIBUNE.length) : null; }
  function teamName(raw) { return (window.MT && MT.display && MT.display(raw)) || M.team(raw); }
  /** Tribünün başı (TribuneHeader): yeşil bant, logo, "TRİBÜN", takım adı; dokununca takım sayfası */
  function tribuneHead(team) {
    return '<div class="sc fo-trb"><button type="button" class="fo-tbb" data-team><span class="fo-tbl">' + M.crest(team, 36) + '</span>' +
      '<span class="f1 fo-tbt"><span class="fo-tbo">' + M.icon('groups', 16) + 'TRİBÜN</span><span class="fo-tbn">' + M.esc(teamName(team)) + '</span></span>' +
      '<b>Takım ›</b></button></div>';
  }
  /** Ortak forum üyelere açık (ForumFeedPage.kt ForumMembersOnly) */
  function membersOnly() {
    return '<div class="fo-mo-wrap"><div class="fo-mo-ic">' + M.icon('forum', 36) + '</div><h2>Forum yalnızca üyelere açık</h2>' +
      '<p>Bütün maçların yorumlarını burada görmek, yorum yazmak, beğenmek ve seviye atlamak için üye ol ya da giriş yap. ' +
      'Bir maçın yorumlarını maç sayfasının Forum sekmesinde üye olmadan da okuyabilirsin. Üyelik ücretsiz; e-posta adresinle bir dakikada açılır.</p>' +
      '<button type="button" class="btn fo-mo-btn" data-login>Giriş yap / Üye ol</button></div>';
  }
  // Material "Favorite" / "FavoriteBorder"
  var HEART = 'M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z';
  var HEART_O = 'M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 19.58 3 16.5 3zm-4.4 15.55-.1.1-.1-.1C7.14 14.24 4 11.39 4 8.5 4 6.5 5.5 5 7.5 5c1.54 0 3.04.99 3.57 2.36h1.87C13.46 5.99 14.96 5 16.5 5c2 0 3.5 1.5 3.5 3.5 0 2.89-3.14 5.74-7.9 10.05z';

  // ---------------------------------------------------------------- forum anahtarı (ui/ForumViews.kt forumKeyOf)
  // "<lig>|<sezon>|<ev>|<dep>" + kupa / Avrupa maçında "|<tur kodu>|<1/2 ya da boş>". Tarih anahtara girmez (maç ertelense de
  // forum kaybolmaz). Sezon: maç dosyasının sezonu (Temmuz'dan başlar, core/Models.kt Seasons), tur ve ayak kupa dosyasından.
  function two(n) { return String(n % 100).padStart(2, '0'); }
  function seasonOf(ymd) { var y = +ymd.slice(0, 4), mo = +ymd.slice(5, 7), s = mo >= 7 ? y : y - 1; return two(s) + two(s + 1); }
  // core/Models.kt Stages.label tersine (kupa dosyası okunamazsa yedek)
  var STAGES = {
    'Lig Aşaması': 'league-phase', 'Ön Tur': 'preliminary-round', 'Eleme Turu': 'qualifying-round', '1. Tur': 'first-round',
    '2. Tur': 'second-round', '3. Tur': 'third-round', '4. Tur': 'fourth-round', '5. Tur': 'fifth-round', '6. Tur': 'sixth-round',
    '7. Tur': 'seventh-round', '8. Tur': 'eighth-round', 'Son 64': 'round-of-64', 'Son 32': 'round-of-32',
    'Play-off Turu': 'knockout-round-playoffs', 'Son 16': 'round-of-16', 'Çeyrek Final': 'quarterfinals', 'Yarı Final': 'semifinals',
    'Final': 'final', 'Diğer': '',
  };
  function fromLabel(label) {
    var parts = String(label || '').split(' · '), base = parts[0], suf = parts[1] || '';
    var stage = STAGES[base];
    if (stage == null) {
      var g = /^(.+) Grubu$/.exec(base);
      stage = g ? 'group-' + g[1].toLowerCase() : base.toLowerCase().replace(/ /g, '-');
    }
    return { stage: stage, leg: suf === 'İlk maç' ? '1' : suf === 'Rövanş' ? '2' : '' };
  }
  function isoOf(d) { // "dd/mm/yyyy" ya da "dd/mm/yy" -> "yyyy-mm-dd"
    var p = String(d || '').split('/'); if (p.length !== 3) return '';
    return (p[2].length === 2 ? '20' + p[2] : p[2]) + '-' + p[1].padStart(2, '0') + '-' + p[0].padStart(2, '0');
  }
  var keys = {};
  function forumKey(m) {
    if (keys[m.key]) return keys[m.key];
    var k = String(m.key || '').split('|');
    // maçı olmayan analiz: anahtar zaten "<lig>|<ev>|<dep>"
    if (k.length < 4) return (keys[m.key] = Promise.resolve(m.key));
    var code = m.comp || k[0], date = k[1], home = m.homeRaw || k[2], away = m.awayRaw || k[3];
    var season = seasonOf(date), base = code + '|' + season + '|' + home + '|' + away;
    var c = M.comp(code);
    if (c.domestic) return (keys[m.key] = Promise.resolve(base));
    var p = M.text('data/' + c.dir + season + '/' + code + '.csv').then(function (t) {
      var rows = M.csv(t).filter(function (r) { return isoOf(r.Date) === date; });
      var ha = m.ha != null ? String(m.ha) : null, aa = m.aa != null ? String(m.aa) : null;
      var r = rows.filter(function (x) { return ha && aa && x.HomeId === ha && x.AwayId === aa; })[0] ||
        rows.filter(function (x) { return (ha && x.HomeId === ha) || (aa && x.AwayId === aa); })[0];
      if (!r) throw new Error('yok');
      var leg = parseInt(r.Leg, 10);
      return { stage: String(r.Stage || '').trim(), leg: isNaN(leg) ? '' : String(leg) };
    }).catch(function () { return fromLabel(m.stage); }).then(function (s) { return base + '|' + s.stage + '|' + s.leg; });
    keys[m.key] = p;
    return p;
  }

  // ---------------------------------------------------------------- sunucu (data/Forum.kt; supabase-js oturumu kendisi taşır)
  function errText(e, status) {
    var raw = M.lower([e && e.code, e && e.message, e && e.details, e && e.hint, e && e.error_description].filter(Boolean).join(' '));
    var code = status || 0;
    if (/bad_parent/.test(raw)) return 'Yanıtlanan yorum bulunamadı';
    if (/pick_closed/.test(raw)) return PICK_CLOSED;
    if (/pick_taken/.test(raw)) return 'Bu maç için tahminini zaten paylaştın';
    if (/pick_reply|comments_pick_format/.test(raw)) return 'Bu tahmin paylaşılamaz';
    if (/profanity/.test(raw)) return 'Yorumunda uygunsuz bir ifade var; düzenleyip tekrar gönderebilirsin';
    if (/no_links/.test(raw)) return 'Yorumlarda bağlantı paylaşılamaz (santralive.com bağlantıları hariç)';
    if (/repeat_comment/.test(raw)) return REPEAT_TEXT;
    if (/comment_timeout/.test(raw)) {
      var mm = /comment_timeout\s+(\S+)/.exec(raw), u = mm ? Date.parse(mm[1].toUpperCase()) : NaN;
      CD.until = isNaN(u) ? Date.now() + 60000 : u;
      return COOLDOWN_TEXT;
    }
    if (code === 409 || /23505/.test(raw)) return 'Bu işlem zaten yapılmış';
    if (/too_fast/.test(raw)) return 'Çok sık gönderiyorsun, biraz bekleyip tekrar dene';
    if (/banned/.test(raw)) return 'Hesabın kural ihlali nedeniyle engellendi; şu an yorum yazamaz, beğenemez ve şikâyet edemezsin. Engelin süresini Hesabım\'da görebilirsin';
    if (/rate limit/.test(raw) || code === 429) return 'Çok fazla deneme yapıldı, biraz sonra tekrar dene';
    if (/row-level security|42501/.test(raw)) return 'Bu işlemi şu an yapamazsın; hesabın engellenmiş olabilir';
    if (code === 401 || code === 403 || /jwt/.test(raw)) return 'Bu işlem için yetkin yok, yeniden giriş yap';
    if (/failed to fetch|network|load failed/.test(raw)) return 'Bağlantı kurulamadı, internetini kontrol et';
    return 'Bir hata oluştu' + (code ? ' (' + code + ')' : '');
  }
  function check(r) { if (r && r.error) { var x = new Error(errText(r.error, r.status)); x.status = r.status; x.code = r.error.code; throw x; } return r; }
  function fail(e) { return e && e.message && !(e instanceof TypeError) ? e.message : errText(e); }

  // ---------------------------------------------------------------- forumda tahmin paylaşma (data/ForumPick.kt = pick.js, supabase/forum_v54..v59.sql)
  // seçenek kataloğu, birleşik pazar kuralları ve skordan sonuç pick.js'te (masaüstü yorumlarım sayfası da kullanır)
  var P = window.SantraPick;
  var PICK_CLOSED = 'Maç başladı; tahmin yalnızca maç öncesinde paylaşılır';
  /** sunucuda tahmin sütunları var mı (forum_v54.sql uygulanmadıysa false: + düğmesi yok, yorumlar eski sorguyla) */
  var pickOn = null;
  /** sunucuda oyuncu tahmini var mı (forum_v55.sql pick_hit; yoksa seçicide oyuncular yok) */
  var playerOn = null;
  /** sunucuda İddaa pazarlarının tamamı var mı (forum_v58.sql forum_pick_version() ≥ 58; yoksa yalnızca temel seçenekler) */
  var marketsOn = null, marketsAsk = false;
  /** sunucu hesaplanabilen bütün pazarları biliyor mu (forum_v59.sql: ≥ 59; yoksa yalnızca v58'in bildikleri, oyuncuda gol / kart) */
  var allOn = null;
  /**
   * maça özel oyuncu tahmini (ForumPick.kt Player, forum_v55.sql): "G<kimlik>:<kısa ad>" gol atar, "K<kimlik>:<kısa ad>" kart görür;
   * yalnızca tek başına, yalnızca oyuncu pazarı açık maçta (bültenin "pp" alanı); sonucu sunucu yazar (pick_hit: 1 / 0 / 2 iade)
   */
  function pickPlayer(code) { return P.player(code); }
  function pickValid(code) { return P.valid(code); }
  function pickParts(code) { return P.parts(code); }
  function pickLabel(code) { return P.label(code); }
  /** maçın başlama anı (ms; saat belli değilse günün sonu) */
  function koMs(m) {
    var t = m && m.kickoff ? Date.parse(m.kickoff) : NaN;
    if (isNaN(t)) return null;
    // saat belli değilse İstanbul'da günün sonu (UTC+3; uygulamadaki kickoffInstant)
    return m.timeTbd ? Math.floor((t + 108e5) / 864e5) * 864e5 + 864e5 - 108e5 : t;
  }
  /** maçın 90 dakika skoru (bitmediyse null) */
  function finalScore(m) {
    if (!m) return null;
    if (m.played && m.hg != null && m.ag != null) return [m.rhg != null ? m.rhg : m.hg, m.rag != null ? m.rag : m.ag];
    var L = M.liveJudge && M.liveJudge.of(m);
    return L ? M.liveJudge.score(L) : null;
  }
  /** yorumun tahmin başlığı: yalnızca ana yorumda ve maç başlamadan yazılmışsa (ForumPickViews.kt pickView) */
  function pickView(c, m) {
    var label = pickLabel(c.pick);
    if (!label || c.parentId != null) return null;
    var w = Date.parse(c.createdAt), ko = koMs(m);
    if (ko == null && c.pickKo) ko = Date.parse(c.pickKo);
    if (isNaN(w) || ko == null || isNaN(ko) || w >= ko) return null;
    // sonucu sunucu yazdıysa o (forum_v55 / v58 pick_hit: 1 tuttu, 0 tutmadı, 2 iade)
    if (c.pickHit != null) return { label: label, hit: c.pickHit === 1 ? true : c.pickHit === 0 ? false : null, void: c.pickHit === 2 };
    // oyuncu ve skorla belli olmayan pazarlar (yarı, korner, kart …) sunucuyu bekler; skorla belli olanlar 90 dakika skorundan
    var sc = finalScore(m);
    return { label: label, hit: sc ? P.judge(c.pick, sc[0], sc[1]) : null };
  }
  function pickHtml(v) {
    if (!v) return '';
    return '<div class="fo-pk' + (v.hit === true ? ' ok' : v.hit === false ? ' no' : '') + '"><span class="k">TAHMİN</span><b>' + M.esc(v.label) + '</b>' +
      (v.hit != null ? '<span class="r">' + (v.hit ? '✓ Tuttu' : '✕ Tutmadı') + '</span>' : v.void ? '<span class="r void">İade</span>' : '') + '</div>';
  }
  /**
   * seçicinin sekmeleri (ForumPickViews.kt pickTabs): pazarlar kapalıysa yalnızca temel seçenekler; yalnızca [open]daki (maçta
   * oranı açılmış, bültenin "pk" alanı; yoksa hepsi) seçenekler, boş kalan grup ve sekme gösterilmez; null = Oyuncu sekmesi
   */
  function pickTabs(markets, players, open, all) {
    function keep(c, ok) {
      return { title: c.title, groups: c.groups.map(function (g) {
        return { title: g.title, options: g.options.filter(function (o) { return ok(o.code); }) };
      }).filter(function (g) { return g.options.length; }) };
    }
    function avail(c) { return (!open || open[c] === 1) && (all !== false || !P.known58 || P.known58(c)); }
    var cats = markets ? P.CATEGORIES.map(function (c) { return keep(c, avail); })
      : [keep(P.CATEGORIES[0], function (c) { return P.BASIC.indexOf(c) >= 0 && avail(c); })];
    cats = cats.filter(function (c) { return c.groups.length; });
    return players && players.length ? cats.concat([null]) : cats;
  }
  /** bültenin "pk" alanı (boşlukla ayrılmış kodlar) -> küme; alan yoksa (eski bülten) null */
  function openSet(m) {
    if (!m || typeof m.pk !== 'string') return null;
    var o = {};
    m.pk.split(' ').forEach(function (c) { if (c) o[c] = 1; });
    return o;
  }
  /**
   * oyuncunun açık pazarları (ForumPick.kt PickPlayer.markets): bültenin "pp" satırının 4. alanı "G,K,PF,PS2" (eski bültende
   * "g" / "k" / "gk", daha eskisinde yok: yalnızca gol atar)
   */
  function ppMarkets(p) {
    var x = p[3];
    if (x == null) return ['G'];
    x = String(x);
    if (/^[gk]*$/.test(x)) return (x.indexOf('g') >= 0 ? ['G'] : []).concat(x.indexOf('k') >= 0 ? ['K'] : []);
    return x.split(',').filter(Boolean);
  }
  function tokType(t) { return t.replace(/[0-9]+$/, ''); }
  function tokLevel(t) { var n = /([0-9]+)$/.exec(t); return n ? +n[1] : 0; }
  /** belirteçten ("PS2") oyuncu tahmini kodu (geçersizse null) */
  function tokCode(t, id, name) {
    var ty = tokType(t), def = null;
    P.PLAYER_TYPES.forEach(function (x) { if (x[0] === ty) def = x; });
    if (!def) return null;
    var c = P.playerCode(ty, def[3] ? tokLevel(t) : 0, id, name);
    return P.player(c) ? c : null;
  }
  /** oyuncuların pazarları sunucunun bildikleriyle ([all] yoksa yalnızca gol atar / kart görür; ForumPickViews.kt pickPlayersFor) */
  function pickPlayersFor(players, all) {
    return (players || []).map(function (p) {
      var mk = ppMarkets(p).filter(function (t) { return all || t === 'G' || t === 'K'; });
      return [p[0], p[1], p[2], mk.join(',')];
    }).filter(function (p) { return p[3]; });
  }
  /**
   * tahmin seçme paneli (ForumPickViews.kt PickPicker): başlık + sekmeler üstte, seçenekler kayar, önizleme + "Ekle" altta sabit.
   * [players]: [kimlik, kısa ad, ev sahibinden mi, açık pazarlar "g" / "k" / "gk"] (oyuncu pazarları); [tabs]: [pickTabs] ile
   * süzülmüş sekmeler; [combine]: sunucu v58'i biliyor: seçenekler ve oyuncular dilediğince birleşir (kullanıcı kuralı), değilse tek seçenek
   */
  function pickSheet(home, away, initial, players, tabs, combine, done) {
    players = players || [];
    var shown = {};
    tabs.forEach(function (t) { if (t) t.groups.forEach(function (g) { g.options.forEach(function (o) { shown[o.code] = 1; }); }); });
    players.forEach(function (p) { ppMarkets(p).forEach(function (t) { var c = tokCode(t, p[0], p[1]); if (c) shown[c] = 1; }); });
    var sel = (pickParts(initial) || []).map(function (x) { return x.code; }).filter(function (c) { return shown[c]; });
    if (!combine) sel = sel.slice(0, 1);
    function tap(c) { sel = combine ? P.toggle(sel, c) : sel.indexOf(c) >= 0 ? [] : [c]; }
    // oyuncu pazarları: yalnızca oranı açık olanlar (tür düğmeleri; şut / faul / kurtarışta eşik düğmeleri "1+", "2+" …)
    var modes = P.PLAYER_TYPES.filter(function (t) { return players.some(function (p) { return ppMarkets(p).some(function (k) { return tokType(k) === t[0]; }); }); });
    var mode = modes.length ? modes[0][0] : 'G', level = 0;
    sel.forEach(function (c) { var x = pickPlayer(c); if (x) { mode = x.type; level = x.n; } });
    function levels() {
      var o = [];
      players.forEach(function (p) { ppMarkets(p).forEach(function (k) { if (tokType(k) === mode && o.indexOf(tokLevel(k)) < 0) o.push(tokLevel(k)); }); });
      return o.sort(function (a, b) { return a - b; });
    }
    function fixLevel() { var l = levels(); if (l.indexOf(level) < 0) level = l.length ? l[0] : 0; }
    fixLevel();
    var tab = 0;
    if (sel.length && pickPlayer(sel[0])) tab = tabs.length - 1;
    else if (sel.length) tabs.forEach(function (t, i) { if (t && !tab && t.groups.some(function (g) { return g.options.some(function (o) { return o.code === sel[0]; }); })) tab = i; });
    var HOME = home.toLocaleUpperCase('tr'), AWAY = away.toLocaleUpperCase('tr');
    function code() { return sel.length ? sel.join('&') : null; }
    function chip(text, on, attr) { return '<button type="button" class="chip' + (on ? ' on' : '') + '" ' + attr + '>' + M.esc(text) + '</button>'; }
    function list() {
      var cat = tabs[tab], h = '';
      if (cat) cat.groups.forEach(function (g) {
        h += '<div class="fo-psg"><i></i><span class="ell">' + M.esc(P.named(g.title, HOME, AWAY)) + '</span></div><div class="fo-psc">' + g.options.map(function (o) {
          return chip(P.named(o.chip, home, away), sel.indexOf(o.code) >= 0, 'data-pc="' + M.esc(o.code) + '"');
        }).join('') + '</div>';
      });
      else {
        h += '<div class="fo-psg"><i></i>OYUNCU</div><div class="fo-psc">' + modes.map(function (x) {
          return chip(x[1], mode === x[0], 'data-pm="' + x[0] + '"');
        }).join('') + '</div>';
        var lv = levels(), tk = level > 0 ? mode + level : mode;
        if (lv.length > 1 || (lv.length && lv[0] > 0)) h += '<div class="fo-psc">' + lv.map(function (n) {
          return chip(n + '+', level === n, 'data-pl="' + n + '"');
        }).join('') + '</div>';
        [[1, home], [0, away]].forEach(function (t) {
          var ps = players.filter(function (p) { return +p[2] === t[0] && ppMarkets(p).indexOf(tk) >= 0 && tokCode(tk, p[0], p[1]); });
          if (!ps.length) return;
          h += '<div class="fo-pst2 ell">' + M.esc(t[1]) + '</div><div class="fo-psc">' + ps.map(function (p) {
            var c = tokCode(tk, p[0], p[1]);
            return chip(p[1], sel.indexOf(c) >= 0, 'data-pc="' + M.esc(c) + '"');
          }).join('') + '</div>';
        });
      }
      return h;
    }
    function foot() {
      var chosen = code(), lb = pickLabel(chosen);
      // önizleme kendi satırında (birleşik tahmin de kesilmeden sığar), altında düğmeler
      return '<div class="fo-psp">' + (lb ? pickHtml({ label: lb, hit: null }) :
        '<span class="t-bs c-var">' + (combine ? 'Dilediğin seçenekleri birleştirebilirsin: her gruptan bir, en çok ' + P.MAX_PARTS + '.' : 'Bir seçenek seç.') + '</span>') + '</div>' +
        '<div class="fo-psf">' + (chosen ? '<button type="button" class="btn txt" data-pclear>Temizle</button>' : '') +
        '<button type="button" class="btn" data-pok' + (chosen || initial ? '' : ' disabled') + '>Ekle</button></div>';
    }
    M.dialog({
      body: '<div class="fo-psw"><div class="fo-phd"><div class="fo-grab"></div><div class="fo-ps"><div class="fo-pst">Tahminini ekle</div>' +
        '<div class="fo-psm ell">' + M.esc(home + ' - ' + away) + '</div></div></div><div class="fo-ps fo-psb">' + list() + '</div><div class="fo-pft">' + foot() + '</div></div>',
      buttons: [],
      mount: function (dlg, close) {
        dlg.parentNode.classList.add('fo-sheet');
        var lst = dlg.querySelector('.fo-psb'), ft = dlg.querySelector('.fo-pft');
        function redraw() { lst.innerHTML = list(); ft.innerHTML = foot(); }
        if (tabs.length > 1) {
          dlg.querySelector('.fo-phd').appendChild(M.tabs(tabs.map(function (t) { return t ? t.title : 'Oyuncu'; }), tab, function (i) {
            if (i === tab) return;
            tab = i; redraw(); dlg.scrollTop = 0;
          }));
        }
        dlg.addEventListener('click', function (e) {
          var b = e.target.closest('button'); if (!b || b.classList.contains('tab')) return;
          if (b.hasAttribute('data-pc')) tap(b.getAttribute('data-pc'));
          else if (b.hasAttribute('data-pm')) { mode = b.getAttribute('data-pm'); fixLevel(); }
          else if (b.hasAttribute('data-pl')) level = +b.getAttribute('data-pl');
          else if (b.hasAttribute('data-pclear')) sel = [];
          else if (b.hasAttribute('data-pok')) { close(); done(code()); return; }
          else return;
          redraw();
        });
        // aşağı çekince kapanır
        var y0 = null, dy = 0;
        dlg.addEventListener('touchstart', function (e) { if (dlg.scrollTop <= 0 && !e.target.closest('.tabs')) { y0 = e.touches[0].clientY; dy = 0; dlg.style.transition = 'none'; } }, { passive: true });
        dlg.addEventListener('touchmove', function (e) { if (y0 == null) return; dy = Math.max(0, e.touches[0].clientY - y0); if (dy > 0) dlg.style.transform = 'translateY(' + dy + 'px)'; }, { passive: true });
        dlg.addEventListener('touchend', function () { if (y0 == null) return; y0 = null; dlg.style.transition = ''; if (dy > 110) close(); else dlg.style.transform = ''; });
      },
    });
  }

  function selectComments(sb, cols, build) {
    // yalnızca "sütun yok" (dosya henüz uygulanmadı); başka bir 400 hatası tahmini oturum boyunca kapatmasın
    function missing(r) { return !!(r && r.error && (r.error.code === '42703' || r.error.code === 'PGRST204' || /does not exist|could not find/i.test(r.error.message || ''))); }
    function v54() {
      if (pickOn === false) return build(sb.from('comments').select(cols));
      return build(sb.from('comments').select(cols + ',pick,pick_ko')).then(function (r) {
        if (missing(r)) return build(sb.from('comments').select(cols)).then(function (r2) { if (!r2.error) pickOn = false; return r2; });
        if (r && !r.error) pickOn = true;
        return r;
      });
    }
    // oyuncu tahmininin sonucu (forum_v55.sql); sütun yoksa bir önceki sorgu
    if (pickOn === false || playerOn === false) return v54();
    return build(sb.from('comments').select(cols + ',pick,pick_ko,pick_hit')).then(function (r) {
      if (missing(r)) { playerOn = false; return v54(); }
      if (r && !r.error) {
        pickOn = true; playerOn = true;
        // İddaa pazarlarının tamamı (forum_v58.sql): sürüm fonksiyonu yoksa yalnızca temel seçenekler
        if (marketsOn === null && !marketsAsk) {
          marketsAsk = true;
          sb.rpc('forum_pick_version').then(function (v) {
            marketsOn = !v.error && +v.data >= 58; allOn = !v.error && +v.data >= 59;
            // açık forumun yorum kutusu yeni seçeneklerle yeniden çizilir (+ düğmesi)
            try { document.dispatchEvent(new Event('santra-pick-version')); } catch (e) {}
          }, function () { marketsAsk = false; });
        }
      }
      return r;
    });
  }

  function parseRows(data) {
    return (data || []).filter(function (o) { return o && o.id != null; }).map(function (o) {
      return {
        id: o.id, matchKey: o.match_key || '', userId: o.user_id || '', username: o.username || '', body: o.body || '', createdAt: o.created_at,
        parentId: o.parent_id == null ? null : o.parent_id, hidden: !!o.hidden, likedByMe: false,
        pick: o.pick && pickValid(o.pick) ? o.pick : null, pickKo: o.pick_ko || null, pickHit: o.pick_hit == null ? null : +o.pick_hit,
        likes: (o.comment_likes && o.comment_likes[0] && o.comment_likes[0].count) || 0,
      };
    });
  }
  /** benim beğendiklerim işaretlenir */
  function withMyLikes(sb, list) {
    var u = M.user();
    if (!u || !list.length) return Promise.resolve(list);
    return sb.from('comment_likes').select('comment_id').eq('user_id', u.id).in('comment_id', list.map(function (c) { return c.id; }))
      .then(function (lr) {
        if (lr.error) return list;
        var mine = {}; (lr.data || []).forEach(function (x) { mine[x.comment_id] = 1; });
        list.forEach(function (c) { if (mine[c.id]) c.likedByMe = true; });
        return list;
      }, function () { return list; });
  }
  /** Forumun en yeni COMMENT_PAGE yorumu (Forum.kt comments); beforeId: o yorumdan eskilerin en yeni sayfası (tribünler hiç kapanmaz) */
  var COMMENT_PAGE = 500, COLS = 'id,user_id,username,body,created_at,parent_id,hidden,comment_likes(count)';
  function load(sb, key, beforeId) {
    return selectComments(sb, COLS, function (q) {
      q = q.eq('match_key', key).order('id', { ascending: false }).limit(COMMENT_PAGE);
      return beforeId != null ? q.lt('id', beforeId) : q;
    }).then(check).then(function (r) { return withMyLikes(sb, parseRows(r.data).reverse()); });
  }
  /** kimlikleri verilen yorumlar (sayfanın dışında kalan ana yorumlar: yanıtları sahipsiz görünmesin) */
  function loadIds(sb, ids) {
    if (!ids.length) return Promise.resolve([]);
    return selectComments(sb, COLS, function (q) { return q.in('id', ids.slice(0, 100)).order('id', { ascending: true }); })
      .then(check).then(function (r) { return withMyLikes(sb, parseRows(r.data)); });
  }
  /** Ortak forum: en yeniden eskiye 50'şer (Forum.kt feed; created_at dizini, forum_v47.sql) */
  var FEED_PAGE = 50;
  function feed(sb, before) {
    return selectComments(sb, 'id,match_key,user_id,username,body,created_at,parent_id,hidden,comment_likes(count)', function (q) {
      q = q.eq('hidden', false).order('created_at', { ascending: false }).limit(FEED_PAGE);
      return before ? q.lt('created_at', before) : q;
    }).then(check).then(function (r) { return withMyLikes(sb, parseRows(r.data)); });
  }
  function blockedMap() { var s = window.SantraSync && window.SantraSync.state; return (s && s.user && s.blocked) || {}; }

  // ---------------------------------------------------------------- görünüm
  var dmF = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'short' });
  var hmF = new Intl.DateTimeFormat('tr-TR', { hour: '2-digit', minute: '2-digit' });
  function timeText(iso) { // "d MMM HH:mm" (telefonun saatiyle, uygulamadaki gibi)
    var d = new Date(iso); if (isNaN(d)) return '';
    return dmF.format(d).replace('.', '') + ' ' + hmF.format(d);
  }
  function svg(d, size, cls) { return M.icon(d, size, cls); }
  function scrollerOf(el) {
    for (var p = el.parentElement; p; p = p.parentElement) {
      var o = getComputedStyle(p).overflowY;
      if ((o === 'auto' || o === 'scroll') && p.scrollHeight >= p.clientHeight) return p;
    }
    return null;
  }

  /** Yorum balonu (ForumViews.kt CommentBubble): profil fotoğrafı seviye çerçevesiyle (rozet adı şimdilik yok) */
  function bubbleHtml(c, me, st, hl, reply, pv) {
    var mine = me && me === c.userId;
    return '<div class="fo-c' + (reply ? ' rep' : '') + (hl ? ' hl' : '') + '" data-id="' + c.id + '">' +
      '<div class="fo-h"><span class="fo-avw"' + (st ? ' data-member' : '') + '>' + M.avatar(c.username, st || null, reply ? 30 : 34) + '</span>' +
      '<span class="fo-uw"' + (st ? ' data-member' : '') + '>' + M.memberName(c.username + (mine ? ' (sen)' : ''), st, 'fo-u') + '</span>' +
      '<span class="fo-t">' + M.esc(timeText(c.createdAt)) + '</span>' +
      '<button type="button" class="fo-mo" data-more aria-label="Seçenekler">' + svg('more', 18) + '</button></div>' +
      (c.hidden ? '<div class="fo-hid">Bu yorum şikâyetler nedeniyle diğer üyelerden gizlendi.</div>' : '') +
      pickHtml(pv) +
      '<div class="fo-b">' + M.esc(c.body) + '</div>' +
      '<div class="fo-a"><button type="button" class="fo-tb fo-lk' + (c.likedByMe ? ' on' : '') + '" data-like aria-label="' + (c.likedByMe ? 'Beğeniyi kaldır' : 'Beğen') + '">' +
      svg(c.likedByMe ? HEART : HEART_O, 16) + (c.likes > 0 ? '<span>' + c.likes + '</span>' : '') + '</button>' +
      '<button type="button" class="fo-tb fo-re" data-reply>Yanıtla</button></div></div>';
  }

  // ------------------------------------------------ iletişim kutuları (CommentBubble AlertDialog'ları; iki ekran da kullanır)
  // a: { requireLogin(), remove(c), report(c, reason), block(c), stats(c) }
  function askDelete(c, a) {
    M.dialog({
      title: 'Yorum silinsin mi?', body: M.esc(c.parentId == null ? 'Yorumun altındaki yanıtlar da silinir.' : 'Bu işlem geri alınamaz.'),
      buttons: [{ text: 'Vazgeç' }, { text: 'Sil', on: function () { a.remove(c); } }],
    });
  }
  function askBlock(c, a) {
    M.dialog({
      title: c.username + ' engellensin mi?',
      body: 'Bu üyenin yorumlarını ve yanıtlarını artık görmezsin. Engellediğin bildirilmez. Engeli Hesabım &gt; Engellenenler bölümünden kaldırabilirsin.',
      buttons: [{ text: 'Vazgeç' }, { text: 'Engelle', on: function () { if (!a.requireLogin()) a.block(c); } }],
    });
  }
  function askReport(c, a) {
    var st = a.stats(c);
    // fotoğraf şikâyeti yalnızca fotoğrafı olan üyede
    var reasons = REPORT_REASONS.filter(function (r) { return r !== REPORT_PHOTO || (st && st.avatar); });
    var reason = reasons[0];
    M.dialog({
      title: 'Şikâyet et',
      body: '<div class="fo-rp"><div>Neden uygunsuz?</div><div class="fo-rr">' + reasons.map(function (r, i) {
        return '<button type="button" class="fo-ro' + (i === 0 ? ' on' : '') + '" data-r="' + i + '"><span class="fo-rd"></span><span>' + M.esc(r) + '</span></button>';
      }).join('') + '</div><div class="t-ls">Bir yorum 3 farklı üye tarafından şikâyet edilirse otomatik olarak gizlenir; ad ve fotoğraf şikâyetlerini yöneticiler inceler.</div></div>',
      mount: function (dlg) {
        M.on(dlg, 'click', '[data-r]', function (e, b) {
          reason = reasons[+b.getAttribute('data-r')];
          M.$$('.fo-ro', dlg).forEach(function (x) { x.classList.toggle('on', x === b); });
        });
      },
      buttons: [{ text: 'Vazgeç' }, { text: 'Şikâyet et', on: function () { if (!a.requireLogin()) a.report(c, reason); } }],
    });
  }
  function commentMenu(btn, c, a) {
    var me = (M.user() || {}).id;
    var items = me && me === c.userId ? [{ text: 'Sil', fn: function () { askDelete(c, a); } }]
      : [{ text: 'Şikâyet et', fn: function () { askReport(c, a); } }, { text: 'Kullanıcıyı engelle', fn: function () { askBlock(c, a); } }];
    M.dropdown(btn, items);
  }

  function mount(el, m, ctx) {
    var sb = M.sb();
    var st = ctx.state || {};
    st.forum = st.forum || {};
    var S = {
      key: null, comments: null, error: null, info: null, replyTo: null, sending: false, reload: 0,
      highlight: ctx.focus != null ? +ctx.focus : null, scrolled: false, uid: (M.user() || {}).id || null,
      stats: {}, // yazanların seviye sayıları (sunucuda yoksa boş: rozet çizilmez)
      // en yeni sayfanın dışında kalanlar ("Daha eski yorumlar" sayfaları, yanıtların dışarıda kalmış ana yorumları)
      older: [], hasOlder: false, loadingOlder: false,
      // son alınan en yeni sayfa, eski sayfaların en küçük kimliği (imleç), getirilemeyen ana yorumlar, süren eski sayfa isteği
      lastPage: [], pagedMin: null, noParent: {}, olderP: null,
    };
    var dead = false, timer = null, infoT = null, unsub = null, inflight = 0, lastHtml = null, ro = null, tourClose = null;
    el.innerHTML = '<div class="fo"><div class="fo-list">' + spinner() + '</div><div class="fo-bar"><hr class="fo-dv"><div class="fo-msg hide"></div><div class="fo-in"></div></div></div>';
    var root = el.firstChild, listEl = root.querySelector('.fo-list'), msgEl = root.querySelector('.fo-msg'), inEl = root.querySelector('.fo-in');
    // sekme ekranda mı (yandaki sekme olarak önceden kurulmuş olabilir)
    function onScreen() { var r = el.getBoundingClientRect(); return r.width > 0 && r.left > -r.width / 2 && r.left < window.innerWidth / 2; }
    function alive() { return !dead && (!ctx.alive || ctx.alive()) && el.isConnected; }
    function spinner() { return '<div class="fo-load"><div class="fo-spin"></div></div>'; }

    // yazma kutusu uygulamadaki gibi görünür alanın en altında (Column fillMaxSize + liste weight(1f))
    function fit() {
      var sc = scrollerOf(el); if (!sc) return;
      var top = el.getBoundingClientRect().top - sc.getBoundingClientRect().top + sc.scrollTop;
      var h = Math.max(160, sc.clientHeight - top) + 'px';
      if (root.style.minHeight !== h) root.style.minHeight = h;
    }

    function store() { return (st.forum[S.key] = st.forum[S.key] || { text: '', reported: [] }); }
    function blocked() { var s = window.SantraSync && window.SantraSync.state; return (s && s.user && s.blocked) || {}; }
    function visible() {
      var rep = store().reported, bl = blocked();
      return (S.comments || []).filter(function (c) { return rep.indexOf(c.id) < 0 && !(c.userId in bl); });
    }
    function order() {
      var v = visible(), roots = v.filter(function (c) { return c.parentId == null; }), out = [];
      roots.forEach(function (r) { out.push(r); v.forEach(function (c) { if (c.parentId === r.id) out.push(c); }); });
      return out;
    }

    function bubble(c, me) { return bubbleHtml(c, me, S.stats[c.userId], c.id === S.highlight, c.parentId != null, pickView(c, m)); }

    function renderList() {
      if (!alive()) return;
      var me = (M.user() || {}).id;
      var items = order();
      var h;
      if (S.comments == null && S.error == null) h = spinner();
      else if (!items.some(function (c) { return c.parentId == null; })) {
        h = '<div class="fo-empty">' + M.esc(S.error || ctx.empty || 'Bu maç için henüz yorum yok. İlk yorumu sen yaz!') + '</div>';
      } else h = (S.hasOlder ? '<div class="fo-old">' + (S.loadingOlder ? '<div class="fo-spin"></div>' : '<button type="button" class="chip" data-older>Daha eski yorumlar</button>') + '</div>' : '') +
        items.map(function (c) { return bubble(c, me); }).join('');
      // kurallar her forumun en üstünde sabit, maç forumunda altında ortak foruma geçiş (orada üyelik gerekir); tribünde üstte başlık
      h = (ctx.head ? ctx.head() : '') + rulesCard(S.rulesOpen) + (ctx.key ? '' : feedLink()) + h;
      // 15 sn'lik yenilemede değişiklik yoksa liste yeniden çizilmez
      if (h !== lastHtml) { listEl.innerHTML = h; lastHtml = h; }
      renderMsg();
    }
    function renderMsg() {
      var t = S.info || (S.error && S.comments && S.comments.length ? S.error : null);
      msgEl.classList.toggle('hide', !t);
      msgEl.classList.toggle('err', !S.info);
      msgEl.textContent = t || '';
    }
    function setInfo(t) {
      S.info = t; renderMsg(); clearTimeout(infoT);
      infoT = setTimeout(function () { S.info = null; if (alive()) renderMsg(); }, 3000);
    }
    function setError(t) { S.error = t; renderList(); }

    // ------------------------------------------------ yazma kutusu
    var ta = null, sendBtn = null, replyEl = null, cdT = null;
    function renderInput() {
      var u = M.user();
      S.uid = u ? u.id : null;
      clearInterval(cdT); cdT = null;
      if (u && cooling()) {
        // yazma molası: yorum alanının yerinde kalan süre (ForumViews.kt CooldownBar)
        inEl.innerHTML = '<div class="fo-cd"><div class="t-bm">' + M.esc(COOLDOWN_TEXT) + '</div><b>Kalan süre: <span>' + leftText(CD.until - Date.now()) + '</span></b>' +
          (CD.next ? '<div class="fo-cdn">Bir dahakine: ' + lenText(CD.next) + '</div>' : '') + '</div>';
        ta = sendBtn = replyEl = null;
        var sp = inEl.querySelector('.fo-cd span');
        cdT = setInterval(function () {
          if (!alive()) { clearInterval(cdT); return; }
          if (!cooling()) { CD.until = 0; renderInput(); return; }
          sp.textContent = leftText(CD.until - Date.now());
        }, 1000);
        return;
      }
      if (!u) {
        S.replyTo = null;
        inEl.innerHTML = '<div class="fo-login"><span class="f1 t-bm">Yorum yazmak, beğenmek ve yanıtlamak için üye girişi yap.</span>' +
          '<button type="button" class="btn" data-login>Giriş yap</button></div>';
        ta = sendBtn = replyEl = null;
        return;
      }
      inEl.innerHTML = '<div class="fo-rto hide"><span class="f1"></span><button type="button" class="btn txt" data-cancel>Vazgeç</button></div>' +
        '<div class="fo-pka hide"></div>' +
        '<div class="fo-row"><button type="button" class="ib fo-add hide" data-pick aria-label="Tahmin ekle">' + svg('add', 20) + '</button>' +
        '<label class="fo-tf"><textarea rows="1" maxlength="1000"></textarea></label>' +
        '<button type="button" class="ib fo-send" data-send aria-label="Gönder">' + svg('send', 24) + '</button></div>';
      ta = inEl.querySelector('textarea'); sendBtn = inEl.querySelector('[data-send]'); replyEl = inEl.querySelector('.fo-rto');
      ta.value = S.key ? store().text : '';
      ta.addEventListener('input', function () { if (S.key) store().text = ta.value; grow(); syncSend(); });
      renderReply(); grow(); syncSend();
    }
    function grow() { if (!ta) return; ta.style.height = 'auto'; ta.style.height = Math.min(ta.scrollHeight, 96) + 'px'; }
    function syncSend() {
      if (!sendBtn) return;
      sendBtn.disabled = !ta.value.trim() || S.sending || !S.key;
      sendBtn.innerHTML = S.sending ? '<span class="fo-spin sm"></span>' : svg('send', 24);
    }
    function renderReply() {
      if (!replyEl) return;
      var r = S.replyTo;
      replyEl.classList.toggle('hide', !r);
      replyEl.firstChild.textContent = r ? '↪ ' + r.username + ' kullanıcısına yanıt' : '';
      // tahmin paylaşma: + düğmesi ve eklenen tahmin (yalnızca maç başlamadan, ana yorumda, maç başına bir kez)
      var can = canPick(), att = can && S.pick ? pickLabel(S.pick) : null;
      var add = inEl.querySelector('[data-pick]'), pa = inEl.querySelector('.fo-pka');
      if (add) add.classList.toggle('hide', !can);
      if (pa) {
        pa.classList.toggle('hide', !att);
        pa.innerHTML = att ? '<button type="button" class="fo-pke" data-pick>' + pickHtml({ label: att, hit: null }) + '</button>' +
          '<button type="button" class="ib" data-unpick aria-label="Tahmini kaldır">' + svg('close', 18) + '</button>' : '';
      }
      if (ta) ta.placeholder = r ? 'Yanıtını yaz…' : att ? 'Tahminin hakkında yaz…' : (M.username() || '') + ' olarak yorum yaz…';
    }
    function liveRow() { try { return M.live && M.live.find ? M.live.find(m) : null; } catch (e) { return null; } }
    // seçicinin içeriği: oyuncu tahmini ve İddaa pazarlarının tamamı yalnızca sunucu hazırsa (forum_v55 / v58.sql) ve maç canlı
    // skor tablosundaysa (sonucu sunucu oradan yazar); yalnızca maçta oranı açılmış seçenekler (kullanıcı kuralı), hiçbiri yoksa + yok
    function pickCtx() {
      var lr = liveRow(), fx = !!(lr && lr.id != null), all = allOn === true;
      var pls = playerOn === true && fx && m.pp ? pickPlayersFor(m.pp, all) : [];
      return { players: pls, tabs: pickTabs(marketsOn === true && fx, pls, openSet(m), all) };
    }
    function canPick() {
      if (!m) return false; // tribün: tahmin yok
      var u = M.user(), ko = koMs(m);
      if (!u || pickOn !== true || S.replyTo || !m || m.played || ko == null || Date.now() >= ko || !S.comments) return false;
      if (!pickCtx().tabs.length) return false;
      var row = liveRow(), stt = row && M.live.state ? M.live.state(row) : null;
      if (stt && stt !== 'pre' && stt !== 'off') return false;
      return !S.comments.some(function (c) { return c.userId === u.id && c.pick && c.parentId == null; });
    }
    document.addEventListener('santra-pick-version', function onVersion() {
      if (!alive()) return document.removeEventListener('santra-pick-version', onVersion);
      renderReply();
    });

    // ------------------------------------------------ yenileme
    /** en yeni sayfa + eski sayfalar (kimliğe göre, eskiden yeniye); sayfada olmayan ana yorumlar da getirilir */
    function uniq(l) { var seen = {}; return l.filter(function (c) { if (seen[c.id]) return false; seen[c.id] = 1; return true; }); }
    function minId(l) { return l.length ? Math.min.apply(null, l.map(function (c) { return c.id; })) : null; }
    function merged(latest) {
      // eski sayfa açıldıysa en yeni sayfadan taşan yorumlar (yeni yorum geldikçe) eskilere geçer, aradan kaybolmaz
      var prev = S.lastPage; S.lastPage = latest;
      if (S.pagedMin != null && latest.length) {
        var lo = minId(latest);
        S.older = uniq(S.older.concat(prev.filter(function (c) { return c.id < lo; })));
      }
      var have = {}; S.older.concat(latest).forEach(function (c) { have[c.id] = 1; });
      // getirilemeyen (gizlenmiş / silinmiş) ana yorum her yoklamada yeniden istenmez
      var miss = []; S.older.concat(latest).forEach(function (c) {
        if (c.parentId != null && !have[c.parentId] && !S.noParent[c.parentId] && miss.indexOf(c.parentId) < 0) miss.push(c.parentId);
      });
      return (miss.length ? loadIds(sb, miss).then(function (got) {
        var g = {}; got.forEach(function (c) { g[c.id] = 1; });
        miss.forEach(function (id) { if (!g[id]) S.noParent[id] = 1; });
        return got;
      }, function () { return []; }) : Promise.resolve([])).then(function (extra) {
        S.older = uniq(S.older.concat(extra));
        var fresh = {}; latest.forEach(function (c) { fresh[c.id] = 1; });
        return S.older.filter(function (c) { return !fresh[c.id]; }).concat(latest).sort(function (a, b) { return a.id - b.id; });
      });
    }
    function loadOlder() {
      // süren istek varsa ona bağlanılır (Yorumlarım'dan gelen yorum aranırken denemeler boşa sayılmasın)
      if (S.olderP) return S.olderP;
      if (!S.comments) return Promise.resolve();
      // imleç: yalnızca sayfa isteklerinin en küçük kimliği (ayrıca getirilen eski ana yorumlar araya boşluk açmasın)
      var first = S.pagedMin != null ? S.pagedMin : minId(S.lastPage);
      if (first == null) return Promise.resolve();
      S.loadingOlder = true; renderList();
      return (S.olderP = load(sb, S.key, first).then(function (page) {
        S.hasOlder = page.length >= COMMENT_PAGE;
        var lo = minId(page);
        S.pagedMin = lo != null && lo < first ? lo : first;
        S.older = uniq(page.concat(S.older));
        return merged(S.lastPage);
      }).then(function (c) { S.olderP = null; S.loadingOlder = false; if (!alive()) return; S.comments = c; renderList(); }, function (e) {
        S.olderP = null; S.loadingOlder = false; if (alive()) setError(fail(e));
      }));
    }
    function fetchNow() {
      if (!S.key || !alive() || !sb) return Promise.resolve();
      var mine = ++inflight, before = S.comments ? S.comments.length : 0, rl = S.reload;
      return load(sb, S.key).then(function (latest) {
        if (S.pagedMin == null) S.hasOlder = latest.length >= COMMENT_PAGE;
        return merged(latest);
      }).then(function (c) {
        if (mine !== inflight || !alive()) return;
        S.comments = c; S.error = null;
        renderList(); renderReply();
        // forum öğreticisi (son adımı kuralları okutur): üyenin foruma ilk girişinde
        if (M.user() && M.forumTour && !M.forumTourSeen()) setTimeout(function () { if (alive() && onScreen()) tourClose = M.forumTour(); }, 300);
        M.memberStats(c.map(function (x) { return x.userId; })).then(function (m) {
          if (mine !== inflight || !alive()) return;
          S.stats = m; renderList();
        });
        if (c.length > before && c.length && rl > 0) scrollToLast();
        focusOnce();
      }, function (e) {
        if (mine !== inflight || !alive()) return;
        setError(fail(e));
        focusOnce();
      });
    }
    function loop() {
      clearInterval(timer);
      timer = setInterval(function () {
        if (!alive()) return destroy();
        // görünmeyen sekmede / arka plandaki sayfada istek atılmaz
        if (document.hidden || !el.getClientRects().length || el.closest('.m-page.below')) return;
        fetchNow();
      }, 15000);
    }
    function scrollToLast() {
      var all = listEl.querySelectorAll('.fo-c'), last = all[all.length - 1];
      if (last) last.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }
    // Yorumlarım'dan "Yerinde gör": yorum yüklenince ona kaydır ve bir süre vurgula
    function focusOnce() {
      if (S.scrolled || ctx.focus == null || S.comments == null) return;
      // yorum en yeni sayfada değilse eski sayfalar açılır (en çok 5 sayfa)
      if (!byId(+ctx.focus) && S.hasOlder && (S.olderTries = (S.olderTries || 0) + 1) <= 5) { loadOlder().then(focusOnce); return; }
      S.scrolled = true;
      var x = listEl.querySelector('.fo-c[data-id="' + (+ctx.focus) + '"]');
      if (!x) { S.highlight = null; setInfo('Bu yorum artık forumda yok.'); return; }
      x.scrollIntoView({ block: 'start' });
      setTimeout(function () { S.highlight = null; var y = alive() && listEl.querySelector('.fo-c.hl'); if (y) y.classList.remove('hl'); }, 4000);
    }

    // ------------------------------------------------ eylemler
    function byId(id) { return (S.comments || []).filter(function (c) { return c.id === id; })[0]; }
    function requireLogin() { if (M.user()) return false; M.go('uyelik'); return true; }
    function act(p, ok) { return p.then(ok, function (e) { if (alive()) setError(fail(e)); }); }

    function like(c) {
      if (requireLogin()) return;
      var on = !c.likedByMe, me = M.user().id;
      // anında göster, sonra sunucuya yaz
      c.likedByMe = on; c.likes = Math.max(0, c.likes + (on ? 1 : -1)); renderList();
      var q = on ? sb.from('comment_likes').insert({ comment_id: c.id })
        : sb.from('comment_likes').delete().eq('comment_id', c.id).eq('user_id', me);
      q.then(function (r) {
        if (on && r.error && (r.error.code === '23505' || r.status === 409)) return; // zaten beğenilmiş
        check(r);
      }).catch(function (e) {
        // sunucu reddettiyse görünümü geri al
        var x = byId(c.id);
        if (x) { x.likedByMe = !on; x.likes = Math.max(0, x.likes + (on ? -1 : 1)); }
        if (alive()) setError(fail(e));
      });
    }
    function reply(c) {
      if (requireLogin()) return;
      S.replyTo = c.parentId == null ? c : (byId(c.parentId) || c);
      renderReply();
      if (ta) ta.focus({ preventScroll: true });
    }
    function send() {
      if (!ta || S.sending) return;
      var t = ta.value.trim();
      if (!t) return;
      // kurallar okunup onaylanmadan yorum gönderilmez (forum öğreticisi yeniden açılır)
      if (M.forumTour && !M.forumTourSeen()) { tourClose = M.forumTour(); return; }
      if (cooling()) return renderInput();
      if (t.length > 1000) return setError('Yorum en fazla 1000 karakter olabilir');
      var body = { match_key: S.key, body: t };
      if (S.replyTo) body.parent_id = S.replyTo.id;
      // maç başladıysa ekli tahmin sessizce düşmez: söylenir, yorum gönderilmez (kullanıcı tahminsiz göndermek isterse yeniden basar)
      if (S.pick && !S.replyTo && !canPick()) { S.pick = null; renderReply(); return setError(PICK_CLOSED); }
      var sentPick = canPick() && S.pick ? S.pick : null;
      if (sentPick) {
        var row = liveRow();
        body.pick = sentPick; body.pick_ko = new Date(koMs(m)).toISOString();
        if (row && row.id != null) body.pick_fx = +row.id;
      }
      S.sending = true; syncSend();
      sb.from('comments').insert(body).then(check).then(function () {
        // sunucu tekrar / hızlı yorumu hata vermeden kaydetmez: önce sebebi sorulur (forum_v49.sql)
        return commentStatus(sb);
      }).then(function (rejected) {
        if (!alive()) return;
        if (rejected === 'repeat') throw { message: REPEAT_TEXT };
        if (rejected === 'flood') return;
        ta.value = ''; store().text = ''; grow();
        if (sentPick) S.pick = null;
        M.dropStats((M.user() || {}).id);
        S.replyTo = null; renderReply();
        S.reload++;
        return fetchNow();
      }).catch(function (e) { if (alive()) { if (cooling()) S.error = null; else setError(fail(e)); } }).then(function () {
        S.sending = false;
        if (!alive()) return;
        if (cooling()) renderInput(); else syncSend();
      });
    }
    function remove(c) {
      act(sb.from('comments').delete().eq('id', c.id).then(check), function () {
        S.comments = (S.comments || []).filter(function (x) { return x.id !== c.id && x.parentId !== c.id; });
        S.older = S.older.filter(function (x) { return x.id !== c.id && x.parentId !== c.id; });
        S.lastPage = S.lastPage.filter(function (x) { return x.id !== c.id && x.parentId !== c.id; });
        renderList();
      });
    }
    function report(c, reason) {
      act(sb.from('comment_reports').insert({ comment_id: c.id, reason: reason.slice(0, 200) }).then(function (r) {
        if (r.error && (r.error.code === '23505' || r.status === 409)) throw new Error('Bu yorumu zaten şikâyet ettin');
        return check(r);
      }), function () {
        store().reported.push(c.id);
        renderList();
        setInfo('Şikâyetin alındı, teşekkürler. Bu yorumu artık görmeyeceksin.');
      });
    }
    function block(c) {
      var p = window.SantraSync ? window.SantraSync.block(c.userId, c.username) : Promise.resolve();
      // sunucuya yazılamasa da (uygulamadaki gibi) bilgi gösterilir
      Promise.resolve(p).catch(function () {}).then(function () {
        if (!alive()) return;
        renderList();
        setInfo(c.username + ' engellendi. Yorumlarını artık görmeyeceksin (Hesabım\'dan kaldırabilirsin).');
      });
    }

    var acts = { requireLogin: requireLogin, remove: remove, report: report, block: block, stats: function (c) { return S.stats[c.userId]; } };
    function menu(btn, c) { commentMenu(btn, c, acts); }

    // ------------------------------------------------ olaylar
    root.addEventListener('click', function (e) {
      var mb = e.target.closest('[data-member]');
      if (mb && root.contains(mb)) {
        var mc = byId(+mb.closest('.fo-c').getAttribute('data-id')), ms = mc && S.stats[mc.userId];
        if (ms) M.memberCard(mc.username, ms);
        return;
      }
      var rc = e.target.closest('[data-rules]');
      if (rc && root.contains(rc)) { S.rulesOpen = !S.rulesOpen; return renderList(); }
      var b = e.target.closest('button'); if (!b || !root.contains(b)) return;
      if (b.hasAttribute('data-feed')) return M.openSection('forum');
      if (b.hasAttribute('data-older')) return loadOlder();
      if (b.hasAttribute('data-team')) { if (ctx.onTeam) ctx.onTeam(); return; }
      if (b.hasAttribute('data-login')) return M.go('uyelik');
      if (b.hasAttribute('data-send')) return send();
      if (b.hasAttribute('data-cancel')) { S.replyTo = null; return renderReply(); }
      if (b.hasAttribute('data-unpick')) { S.pick = null; return renderReply(); }
      if (b.hasAttribute('data-pick')) {
        if (requireLogin()) return;
        var pc = pickCtx();
        if (!pc.tabs.length) return;
        return pickSheet(M.team(m.homeRaw || m.home || ''), M.team(m.awayRaw || m.away || ''), S.pick, pc.players, pc.tabs, marketsOn === true, function (c) { S.pick = c; renderReply(); });
      }
      var box = b.closest('.fo-c'), c = box && byId(+box.getAttribute('data-id'));
      if (!c) return;
      if (b.hasAttribute('data-like')) return like(c);
      if (b.hasAttribute('data-reply')) return reply(c);
      if (b.hasAttribute('data-more')) return menu(b, c);
    });
    // giriş / çıkış ve engel listesi değişince
    unsub = M.sub('account', function () {
      if (!alive()) return destroy();
      var u = (M.user() || {}).id || null;
      if (u !== S.uid) { renderInput(); fetchNow(); } else renderList();
    });
    function onResize() { if (alive()) fit(); else destroy(); }
    window.addEventListener('resize', onResize);
    // gizli sekmede kurulup sonra görünürse yazma kutusu yine görünür alanın altına yerleşsin
    if (window.ResizeObserver) { ro = new ResizeObserver(function () { if (alive()) fit(); }); ro.observe(el); }

    function destroy() {
      dead = true; clearInterval(timer); clearTimeout(infoT); clearInterval(cdT);
      if (tourClose) { tourClose(); tourClose = null; }
      if (unsub) { unsub(); unsub = null; }
      window.removeEventListener('resize', onResize);
      if (ro) { ro.disconnect(); ro = null; }
    }

    renderInput();
    requestAnimationFrame(fit);
    if (!sb) { S.comments = []; setError('Bağlantı kurulamadı, internetini kontrol et'); return { reload: function () {}, destroy: destroy }; }
    // engel listesi (başka cihazda eklenenler dahil) forum açılınca alınır
    if (M.user() && window.SantraSync) window.SantraSync.refresh();
    (ctx.key ? Promise.resolve(ctx.key) : forumKey(m)).then(function (key) {
      if (!alive()) return;
      S.key = key;
      if (ta) { ta.value = store().text; grow(); syncSend(); }
      fetchNow(); loop();
    });
    return { reload: fetchNow, destroy: destroy };
  }

  // ================================================================ ortak forum sayfası (ui/ForumFeedPage.kt)
  var dayF = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'short' });
  M.page('forum', {
    title: function () { return 'Forum'; },
    render: function (ctx) {
      var el = ctx.el, sb = M.sb();
      var S = { items: null, error: null, info: null, end: false, more: false, stats: {}, reported: [], rulesOpen: false, uid: null, found: {} };
      var timer = null, infoT = null, tourClose = null, lastHtml = null, dead = false, inflight = 0;
      function alive() { return !dead && ctx.alive() && el.isConnected; }
      function visible() {
        var bl = blockedMap();
        return (S.items || []).filter(function (c) { return S.reported.indexOf(c.id) < 0 && !(c.userId in bl); });
      }
      function header(c) {
        var tt = tribuneTeam(c.matchKey);
        if (tt) {
          return '<button type="button" class="ff-h" data-open="' + c.id + '"><i></i><span class="f1"><span class="ff-c ell">TRİBÜN</span>' +
            '<span class="ff-t ell">' + M.esc(M.team(tt) + ' Tribünü') + '</span></span><b>Tribüne git ›</b></button>';
        }
        var p = c.matchKey.split('|'), f = S.found[c.matchKey], code = f ? f.comp : p[0], cc = code ? M.comp(code) : null;
        var meta = [cc && cc.title ? cc.title : null, f && f.kickoff ? dayF.format(new Date(f.kickoff)).replace('.', '') : null].filter(Boolean).join(' · ');
        return '<button type="button" class="ff-h" data-open="' + c.id + '"><i></i><span class="f1">' +
          (meta ? '<span class="ff-c ell">' + M.esc(M.upper(meta)) + '</span>' : '') +
          '<span class="ff-t ell">' + M.esc(M.team(p[2] || '') + ' – ' + M.team(p[3] || '')) + '</span></span><b>Foruma git ›</b></button>';
      }
      function draw() {
        if (!alive()) return;
        var u = M.user(); S.uid = u ? u.id : null;
        var h;
        if (!u) h = membersOnly();
        else {
          var v = visible(), msg = S.info || (S.error && S.items && S.items.length ? S.error : null);
          h = rulesCard(S.rulesOpen);
          if (msg) h += '<div class="ff-msg' + (S.info ? '' : ' err') + '">' + M.esc(msg) + '</div>';
          if (S.items == null && S.error == null) h += '<div class="fo-load"><div class="fo-spin"></div></div>';
          else if (!v.length) h += '<div class="fo-empty">' + M.esc(S.error || 'Henüz yorum yok. Bir maçın Forum sekmesinden ilk yorumu sen yaz!') + '</div>';
          else v.forEach(function (c, i) {
            // art arda aynı maçın yorumları tek başlık altında
            if (i === 0 || v[i - 1].matchKey !== c.matchKey) h += header(c);
            h += bubbleHtml(c, u.id, S.stats[c.userId], false, false, pickView(c, S.found[c.matchKey]));
          });
          if (S.more) h += '<div class="fo-load sm"><div class="fo-spin sm"></div></div>';
        }
        h = '<div class="ff">' + h + '</div>';
        if (h !== lastHtml) { el.innerHTML = h; lastHtml = h; }
      }
      function setInfo(t) {
        S.info = t; draw(); clearTimeout(infoT);
        infoT = setTimeout(function () { S.info = null; draw(); }, 3000);
      }
      function setError(t) { S.error = t; draw(); }
      // maçları bul (başlıkta tarih, dokununca maçın forumu; account.js Yorumlarım ile aynı arama)
      function resolve(list) {
        var keys = {};
        list.forEach(function (c) { if (!(c.matchKey in S.found) && !tribuneTeam(c.matchKey)) keys[c.matchKey] = 1; });
        var ks = Object.keys(keys);
        if (!ks.length) return;
        ks.forEach(function (k) { S.found[k] = null; });
        M.need('account').then(function () {
          ks.forEach(function (k) {
            if (!M.findForumMatch) return;
            M.findForumMatch(k).then(function (f) { if (f) { S.found[k] = f; draw(); } }, function () {});
          });
        }, function () {});
      }
      function stats(list) {
        M.memberStats(list.map(function (c) { return c.userId; })).then(function (m) {
          if (!alive()) return;
          Object.keys(m).forEach(function (id) { S.stats[id] = m[id]; });
          draw();
        });
      }
      // ilk sayfa ve 30 saniyede bir yenileme (yeni yorumlar üste eklenir, aşağıda yüklenmiş eskiler kalır)
      function refresh() {
        if (!M.user() || !sb) return draw();
        var mine = ++inflight;
        feed(sb).then(function (fresh) {
          if (mine !== inflight || !alive()) return;
          var old = S.items || [], oldest = fresh.length ? fresh[fresh.length - 1].createdAt : null;
          S.items = oldest == null ? (old.length ? old : fresh) : fresh.concat(old.filter(function (c) { return c.createdAt < oldest; }));
          if (!old.length) S.end = fresh.length < FEED_PAGE;
          S.error = null;
          draw(); stats(fresh); resolve(fresh);
          // forum öğreticisi (son adımı kuralları okutur): üyenin foruma ilk girişinde
          if (M.forumTour && !M.forumTourSeen()) setTimeout(function () { if (alive()) tourClose = M.forumTour(); }, 300);
          nearEnd();
        }, function (e) { if (mine === inflight && alive()) setError(fail(e)); });
      }
      // sona yaklaşınca devamı
      function nearEnd() {
        if (!alive() || S.end || S.more || !S.items || !S.items.length) return;
        // sayfanın kendisi kayan kutu (.m-page); alttaki (başka sayfanın arkasındaki) forum yüklemez
        if (el.classList.contains('below') || el.scrollHeight - el.scrollTop - el.clientHeight > 900) return;
        S.more = true; draw();
        feed(sb, S.items[S.items.length - 1].createdAt).then(function (more) {
          if (!alive()) return;
          if (more.length < FEED_PAGE) S.end = true;
          var seen = {}; S.items.forEach(function (c) { seen[c.id] = 1; });
          S.items = S.items.concat(more.filter(function (c) { return !seen[c.id]; }));
          stats(more); resolve(more);
        }, function (e) { S.error = fail(e); }).then(function () { S.more = false; draw(); });
      }
      function onScroll() { if (alive()) nearEnd(); }
      document.addEventListener('scroll', onScroll, true);

      function byId(id) { return (S.items || []).filter(function (c) { return c.id === id; })[0]; }
      function requireLogin() { if (M.user()) return false; M.go('uyelik'); return true; }
      function open(c, focus) {
        var tt = tribuneTeam(c.matchKey);
        if (tt) { if (focus != null) M.go('tribun', tt, focus); else M.go('tribun', tt); return; }
        var go = function (f) {
          if (!f || !f.predictable) { M.toast('Bu maçın forumu artık açık değil.'); return; }
          if (focus != null) M.go('mac', f.day, f.key, focus); else M.go('mac', f.day, f.key);
        };
        var f = S.found[c.matchKey];
        if (f) return go(f);
        M.need('account').then(function () { return M.findForumMatch ? M.findForumMatch(c.matchKey) : null; }).then(function (x) {
          if (x) S.found[c.matchKey] = x;
          if (alive()) go(x);
        }, function () { go(null); });
      }
      function like(c) {
        if (requireLogin()) return;
        var on = !c.likedByMe, me = M.user().id;
        function flip(v) { var x = byId(c.id); if (x) { x.likedByMe = v; x.likes = Math.max(0, x.likes + (v ? 1 : -1)); } draw(); }
        flip(on);
        var q = on ? sb.from('comment_likes').insert({ comment_id: c.id }) : sb.from('comment_likes').delete().eq('comment_id', c.id).eq('user_id', me);
        q.then(function (r) {
          if (on && r.error && (r.error.code === '23505' || r.status === 409)) return;
          check(r);
        }).catch(function (e) { flip(!on); if (alive()) setError(fail(e)); });
      }
      var acts = {
        requireLogin: requireLogin,
        stats: function (c) { return S.stats[c.userId]; },
        remove: function (c) {
          sb.from('comments').delete().eq('id', c.id).then(check).then(function () {
            S.items = (S.items || []).filter(function (x) { return x.id !== c.id && x.parentId !== c.id; }); draw();
          }, function (e) { if (alive()) setError(fail(e)); });
        },
        report: function (c, reason) {
          sb.from('comment_reports').insert({ comment_id: c.id, reason: reason.slice(0, 200) }).then(function (r) {
            if (r.error && (r.error.code === '23505' || r.status === 409)) throw new Error('Bu yorumu zaten şikâyet ettin');
            return check(r);
          }).then(function () {
            S.reported.push(c.id);
            if (alive()) setInfo('Şikâyetin alındı, teşekkürler. Bu yorumu artık görmeyeceksin.');
          }, function (e) { if (alive()) setError(fail(e)); });
        },
        block: function (c) {
          var p = window.SantraSync ? window.SantraSync.block(c.userId, c.username) : Promise.resolve();
          Promise.resolve(p).catch(function () {}).then(function () {
            if (alive()) setInfo(c.username + ' engellendi. Yorumlarını artık görmeyeceksin (Hesabım\'dan kaldırabilirsin).');
          });
        },
      };
      el.addEventListener('click', function (e) {
        var mb = e.target.closest('[data-member]');
        if (mb && el.contains(mb)) {
          var mc = byId(+mb.closest('.fo-c').getAttribute('data-id')), ms = mc && S.stats[mc.userId];
          if (ms) M.memberCard(mc.username, ms);
          return;
        }
        var rc = e.target.closest('[data-rules]');
        if (rc && el.contains(rc)) { S.rulesOpen = !S.rulesOpen; return draw(); }
        var b = e.target.closest('button'); if (!b || !el.contains(b)) return;
        if (b.hasAttribute('data-login')) return M.go('uyelik');
        if (b.hasAttribute('data-open')) { var hc = byId(+b.getAttribute('data-open')); if (hc) open(hc, null); return; }
        var box = b.closest('.fo-c'), c = box && byId(+box.getAttribute('data-id'));
        if (!c) return;
        if (b.hasAttribute('data-like')) return like(c);
        if (b.hasAttribute('data-reply')) { if (!requireLogin()) open(c, c.id); return; }
        if (b.hasAttribute('data-more')) return commentMenu(b, c, acts);
      });
      var off = M.sub('account', function () {
        if (!alive()) { off(); return; }
        var u = (M.user() || {}).id || null;
        if (u !== S.uid) { S.items = null; S.end = false; lastHtml = null; draw(); refresh(); } else draw();
      });
      ctx.leave = function () {
        dead = true; clearInterval(timer); clearTimeout(infoT); off();
        document.removeEventListener('scroll', onScroll, true);
        if (tourClose) { tourClose(); tourClose = null; }
      };
      if (M.user() && window.SantraSync) window.SantraSync.refresh();
      draw();
      if (!sb) { S.items = []; setError('Bağlantı kurulamadı, internetini kontrol et'); return; }
      refresh();
      timer = setInterval(function () {
        if (!alive()) { clearInterval(timer); return; }
        if (document.hidden || !el.getClientRects().length || el.closest('.m-page.below')) return;
        refresh();
      }, 30000);
    },
    leave: function (ctx) { if (ctx.leave) ctx.leave(); },
  });

  // ================================================================ takım tribünü sayfası (ui/TribunePage.kt): #/tribun/<takım>[/<yorum>]
  M.page('tribun', {
    title: function () { return 'Tribün'; },
    render: function (ctx) {
      var team = String(ctx.p.args[0] || ''), el = ctx.el;
      if (!team) { el.innerHTML = '<div class="list">' + M.empty('forum', 'Tribün bulunamadı', '') + '</div>'; return; }
      var box = document.createElement('div');
      el.appendChild(box);
      var h = mount(box, null, {
        state: ctx.state, alive: ctx.alive, focus: ctx.p.args[1] != null && ctx.p.args[1] !== '' ? +ctx.p.args[1] : null,
        key: tribuneKey(team), empty: 'Bu tribünde henüz yorum yok. İlk yorumu sen yaz!',
        head: function () { return tribuneHead(team); },
        // takım sayfasından gelindiyse ona dönülür, değilse açılır
        onTeam: function () {
          var prev = M.stack[M.stack.length - 2];
          if (prev && prev.p && prev.p.name === 'takim' && prev.p.args[0] === team && (!prev.p.args[1] || (window.MT && prev.p.args[1] === window.MT.cur))) M.back(); else M.go('takim', team);
        },
      });
      ctx.leave = function () { h.destroy(); };
      // takım logoları ve tam adlar (başlık) yüklenince başlık yeniden çizilir
      Promise.all([M.bulletin.logos().catch(function () {}), window.MT && MT.lib ? MT.lib().catch(function () {}) : null]).then(function () {
        var hd = ctx.alive() && box.querySelector(".fo-trb");
        if (hd) hd.outerHTML = tribuneHead(team);
      });
    },
    leave: function (ctx) { if (ctx.leave) ctx.leave(); },
  });

  M.forum = { mount: mount, key: forumKey, tribuneKey: tribuneKey, tribuneTeam: tribuneTeam, pickView: pickView, pickHtml: pickHtml, select: selectComments, pickParts: pickParts, pickValid: pickValid, pickSheet: pickSheet, pickTabs: pickTabs };
})();
