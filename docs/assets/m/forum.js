// Santra Live mobil site: maç forumu (uygulamada ui/ForumViews.kt ForumPane + CommentBubble; veri data/Forum.kt).
// Sayfa değil, modül: detay ekranının Forum sekmesi çağırır.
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

  var REPORT_REASONS = ['Hakaret / küfür', 'Spam / reklam', 'Yanıltıcı ya da zararlı', 'Diğer'];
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
    if (/profanity/.test(raw)) return 'Yorumunda uygunsuz bir ifade var; düzenleyip tekrar gönderebilirsin';
    if (/no_links/.test(raw)) return 'Yorumlarda bağlantı paylaşılamaz (santralive.com bağlantıları hariç)';
    if (/repeat_comment/.test(raw)) return 'Aynı yorumu kısa süre önce gönderdin';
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

  function load(sb, key) {
    return sb.from('comments').select('id,user_id,username,body,created_at,parent_id,hidden,comment_likes(count)')
      .eq('match_key', key).order('created_at', { ascending: false }).limit(500)
      .then(check).then(function (r) {
        var list = (r.data || []).filter(function (o) { return o && o.id != null; }).reverse().map(function (o) {
          return {
            id: o.id, userId: o.user_id || '', username: o.username || '', body: o.body || '', createdAt: o.created_at,
            parentId: o.parent_id == null ? null : o.parent_id, hidden: !!o.hidden, likedByMe: false,
            likes: (o.comment_likes && o.comment_likes[0] && o.comment_likes[0].count) || 0,
          };
        });
        var u = M.user();
        if (!u || !list.length) return list;
        // benim beğendiklerim
        return sb.from('comment_likes').select('comment_id').eq('user_id', u.id).in('comment_id', list.map(function (c) { return c.id; }))
          .then(function (lr) {
            if (lr.error) return list;
            var mine = {}; (lr.data || []).forEach(function (x) { mine[x.comment_id] = 1; });
            list.forEach(function (c) { if (mine[c.id]) c.likedByMe = true; });
            return list;
          }, function () { return list; });
      });
  }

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

  function mount(el, m, ctx) {
    var sb = M.sb();
    var st = ctx.state || {};
    st.forum = st.forum || {};
    var S = {
      key: null, comments: null, error: null, info: null, replyTo: null, sending: false, reload: 0,
      highlight: ctx.focus != null ? +ctx.focus : null, scrolled: false, uid: (M.user() || {}).id || null,
      stats: {}, // yazanların seviye sayıları (sunucuda yoksa boş: rozet çizilmez)
    };
    var dead = false, timer = null, infoT = null, unsub = null, inflight = 0, lastHtml = null, ro = null;
    el.innerHTML = '<div class="fo"><div class="fo-list">' + spinner() + '</div><div class="fo-bar"><hr class="fo-dv"><div class="fo-msg hide"></div><div class="fo-in"></div></div></div>';
    var root = el.firstChild, listEl = root.querySelector('.fo-list'), msgEl = root.querySelector('.fo-msg'), inEl = root.querySelector('.fo-in');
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

    function bubble(c, me) {
      var mine = me && me === c.userId, reply = c.parentId != null, st = S.stats[c.userId];
      return '<div class="fo-c' + (reply ? ' rep' : '') + (c.id === S.highlight ? ' hl' : '') + '" data-id="' + c.id + '">' +
        '<div class="fo-h"><span class="fo-av">' + M.esc(M.upper(c.username.charAt(0))) + '</span>' +
        '<span class="fo-uw"' + (st ? ' data-member' : '') + '><span class="fo-u ell">' + M.esc(c.username + (mine ? ' (sen)' : '')) + '</span>' +
        (st ? M.levels.badge(M.levels.level(st.points)) : '') + '</span>' +
        '<span class="fo-t">' + M.esc(timeText(c.createdAt)) + '</span>' +
        '<button type="button" class="fo-mo" data-more aria-label="Seçenekler">' + svg('more', 18) + '</button></div>' +
        (c.hidden ? '<div class="fo-hid">Bu yorum şikâyetler nedeniyle diğer üyelerden gizlendi.</div>' : '') +
        '<div class="fo-b">' + M.esc(c.body) + '</div>' +
        '<div class="fo-a"><button type="button" class="fo-tb fo-lk' + (c.likedByMe ? ' on' : '') + '" data-like aria-label="' + (c.likedByMe ? 'Beğeniyi kaldır' : 'Beğen') + '">' +
        svg(c.likedByMe ? HEART : HEART_O, 16) + (c.likes > 0 ? '<span>' + c.likes + '</span>' : '') + '</button>' +
        '<button type="button" class="fo-tb fo-re" data-reply>Yanıtla</button></div></div>';
    }

    function renderList() {
      if (!alive()) return;
      var me = (M.user() || {}).id;
      var items = order();
      var h;
      if (S.comments == null && S.error == null) h = spinner();
      else if (!items.some(function (c) { return c.parentId == null; })) {
        h = '<div class="fo-empty">' + M.esc(S.error || 'Bu maç için henüz yorum yok. İlk yorumu sen yaz!') + '</div>';
      } else h = items.map(function (c) { return bubble(c, me); }).join('');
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
    var ta = null, sendBtn = null, replyEl = null;
    function renderInput() {
      var u = M.user();
      S.uid = u ? u.id : null;
      if (!u) {
        S.replyTo = null;
        inEl.innerHTML = '<div class="fo-login"><span class="f1 t-bm">Yorum yazmak, beğenmek ve yanıtlamak için üye girişi yap.</span>' +
          '<button type="button" class="btn" data-login>Giriş yap</button></div>';
        ta = sendBtn = replyEl = null;
        return;
      }
      inEl.innerHTML = '<div class="fo-rto hide"><span class="f1"></span><button type="button" class="btn txt" data-cancel>Vazgeç</button></div>' +
        '<div class="fo-row"><label class="fo-tf"><textarea rows="1" maxlength="1000"></textarea></label>' +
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
      if (ta) ta.placeholder = r ? 'Yanıtını yaz…' : (M.username() || '') + ' olarak yorum yaz…';
    }

    // ------------------------------------------------ yenileme
    function fetchNow() {
      if (!S.key || !alive() || !sb) return Promise.resolve();
      var mine = ++inflight, before = S.comments ? S.comments.length : 0, rl = S.reload;
      return load(sb, S.key).then(function (c) {
        if (mine !== inflight || !alive()) return;
        S.comments = c; S.error = null;
        renderList();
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
        if (document.hidden || !el.getClientRects().length) return;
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
      if (t.length > 1000) return setError('Yorum en fazla 1000 karakter olabilir');
      var body = { match_key: S.key, body: t };
      if (S.replyTo) body.parent_id = S.replyTo.id;
      S.sending = true; syncSend();
      sb.from('comments').insert(body).then(check).then(function () {
        if (!alive()) return;
        ta.value = ''; store().text = ''; grow();
        M.dropStats((M.user() || {}).id);
        S.replyTo = null; renderReply();
        S.reload++;
        return fetchNow();
      }).catch(function (e) { if (alive()) setError(fail(e)); }).then(function () {
        S.sending = false; if (alive()) syncSend();
      });
    }
    function remove(c) {
      act(sb.from('comments').delete().eq('id', c.id).then(check), function () {
        S.comments = (S.comments || []).filter(function (x) { return x.id !== c.id && x.parentId !== c.id; });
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

    // ------------------------------------------------ iletişim kutuları (CommentBubble AlertDialog'ları)
    function askDelete(c) {
      M.dialog({
        title: 'Yorum silinsin mi?', body: M.esc(c.parentId == null ? 'Yorumun altındaki yanıtlar da silinir.' : 'Bu işlem geri alınamaz.'),
        buttons: [{ text: 'Vazgeç' }, { text: 'Sil', on: function () { remove(c); } }],
      });
    }
    function askBlock(c) {
      M.dialog({
        title: c.username + ' engellensin mi?',
        body: 'Bu üyenin yorumlarını ve yanıtlarını artık görmezsin. Engellediğin bildirilmez. Engeli Hesabım &gt; Engellenenler bölümünden kaldırabilirsin.',
        buttons: [{ text: 'Vazgeç' }, { text: 'Engelle', on: function () { if (!requireLogin()) block(c); } }],
      });
    }
    function askReport(c) {
      var reason = REPORT_REASONS[0];
      M.dialog({
        title: 'Yorumu şikâyet et',
        body: '<div class="fo-rp"><div>Neden uygunsuz?</div><div class="fo-rr">' + REPORT_REASONS.map(function (r, i) {
          return '<button type="button" class="fo-ro' + (i === 0 ? ' on' : '') + '" data-r="' + i + '"><span class="fo-rd"></span><span>' + M.esc(r) + '</span></button>';
        }).join('') + '</div><div class="t-ls">Bir yorum 3 farklı üye tarafından şikâyet edilirse otomatik olarak gizlenir.</div></div>',
        mount: function (dlg) {
          M.on(dlg, 'click', '[data-r]', function (e, b) {
            reason = REPORT_REASONS[+b.getAttribute('data-r')];
            M.$$('.fo-ro', dlg).forEach(function (x) { x.classList.toggle('on', x === b); });
          });
        },
        buttons: [{ text: 'Vazgeç' }, { text: 'Şikâyet et', on: function () { if (!requireLogin()) report(c, reason); } }],
      });
    }
    function menu(btn, c) {
      var me = (M.user() || {}).id;
      var items = me && me === c.userId ? [{ text: 'Sil', fn: function () { askDelete(c); } }]
        : [{ text: 'Şikâyet et', fn: function () { askReport(c); } }, { text: 'Kullanıcıyı engelle', fn: function () { askBlock(c); } }];
      M.dropdown(btn, items);
    }

    // ------------------------------------------------ olaylar
    root.addEventListener('click', function (e) {
      var mb = e.target.closest('[data-member]');
      if (mb && root.contains(mb)) {
        var mc = byId(+mb.closest('.fo-c').getAttribute('data-id')), ms = mc && S.stats[mc.userId];
        if (ms) M.memberCard(mc.username, ms);
        return;
      }
      var b = e.target.closest('button'); if (!b || !root.contains(b)) return;
      if (b.hasAttribute('data-login')) return M.go('uyelik');
      if (b.hasAttribute('data-send')) return send();
      if (b.hasAttribute('data-cancel')) { S.replyTo = null; return renderReply(); }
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
      dead = true; clearInterval(timer); clearTimeout(infoT);
      if (unsub) { unsub(); unsub = null; }
      window.removeEventListener('resize', onResize);
      if (ro) { ro.disconnect(); ro = null; }
    }

    renderInput();
    requestAnimationFrame(fit);
    if (!sb) { S.comments = []; setError('Bağlantı kurulamadı, internetini kontrol et'); return { reload: function () {}, destroy: destroy }; }
    // engel listesi (başka cihazda eklenenler dahil) forum açılınca alınır
    if (M.user() && window.SantraSync) window.SantraSync.refresh();
    forumKey(m).then(function (key) {
      if (!alive()) return;
      S.key = key;
      if (ta) { ta.value = store().text; grow(); syncSend(); }
      fetchNow(); loop();
    });
    return { reload: fetchNow, destroy: destroy };
  }

  M.forum = { mount: mount, key: forumKey };
})();
