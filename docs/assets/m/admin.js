/* Santra Live mobil site: yönetim paneli (ui/AdminPage.kt, data/Admin.kt; masaüstü admin.html ile aynı işlemler).
   Yalnızca yöneticiye: menü → AYARLAR → Yönetim paneli. Şikâyetler, istek / öneri / hatalar, üyeler, engelli üyeler,
   son yorumlar. Yetki sunucuda (RLS ve is_admin() denetleyen fonksiyonlar). */
(function () {
  'use strict';
  var BUCKET = 'hata-ekleri';
  var STATUSES = ['yeni', 'inceleniyor', 'çözüldü', 'kapandı'];
  var TABS = ['Şikâyetler', 'İstek, öneri ve hatalar', 'Üyeler', 'Engelli üyeler', 'Son yorumlar'];
  var TIME = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Istanbul' });
  var DAY = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Istanbul' });
  var swept = false;

  function sb() { return M.sb(); }
  function t(iso) { if (!iso) return ''; var d = new Date(iso); return isNaN(d) ? '' : TIME.format(d); }
  function day(iso) { var d = new Date(iso); return isNaN(d) ? '' : DAY.format(d); }
  function permanent(iso) { return /^infinity/.test(String(iso)) || new Date(iso).getFullYear() > 9000; }
  function errText(e) { return window.SANTRA && SANTRA.tr ? SANTRA.tr(e) : (e && e.message) || 'Bir hata oluştu'; }
  function check(r) { if (r && r.error) throw r.error; return r; }
  function matchName(k) { var p = String(k || '').split('|'); return p.length >= 4 ? p[2] + ' - ' + p[3] + ' (' + p[0] + ')' : String(k || ''); }
  function pill(text, tone) { return '<span class="ad-pill' + (tone === 1 ? ' ok' : tone === -1 ? ' bad' : '') + '">' + M.esc(text) + '</span>'; }
  // süreli engelde kalan süre (AdminPage.kt banLeft ile aynı): "2 gün 05:12:33", bir günden azsa "05:12:33"
  function left(ms) {
    if (ms <= 0) return 'Engel süresi doldu';
    var s = Math.floor(ms / 1000), d = Math.floor(s / 86400), p = function (n) { return (n < 10 ? '0' : '') + n; };
    return 'Kalan süre: ' + d + ' gün ' + p(Math.floor(s % 86400 / 3600)) + ':' + p(Math.floor(s % 3600 / 60)) + ':' + p(s % 60);
  }
  function meta(text) { return '<div class="t-bs c-var">' + M.esc(text) + '</div>'; }
  function chip(text, act, id, opt) {
    opt = opt || {};
    return M.chip(text, { on: opt.on, lead: opt.danger ? '<i class="ad-dot"></i>' : '', attrs: ' data-a="' + act + '" data-id="' + M.esc(String(id)) + '"' + (opt.v != null ? ' data-v="' + M.esc(String(opt.v)) + '"' : '') });
  }

  // ---------------------------------------------------------------- veri (data/Admin.kt)
  function load() {
    var c = sb();
    return Promise.all([
      c.rpc('admin_reported_comments').then(check),
      c.from('bug_reports').select('*').order('created_at', { ascending: false }).limit(300).then(check).then(function (r) { return maintain(r.data || []); }),
      c.rpc('admin_members').then(check),
      c.from('comments').select('id,user_id,username,body,match_key,hidden,created_at,parent_id').order('created_at', { ascending: false }).limit(150).then(check),
    ]).then(function (rs) {
      var bugs = rs[1], paths = [];
      bugs.forEach(function (b) { (b.attachments || []).forEach(function (p) { paths.push(p); }); });
      var photos = paths.length ? c.storage.from(BUCKET).createSignedUrls(paths, 3600).then(function (s) {
        var m = {}; (s.data || []).forEach(function (o) { if (o.signedUrl) m[o.path] = o.signedUrl; }); return m;
      }, function () { return {}; }) : Promise.resolve({});
      // şikâyet edilen üyelerin seviye / fotoğrafı (kartta fotoğraf, "Fotoğrafı kaldır")
      var authors = M.memberStats((rs[0].data || []).map(function (x) { return x.user_id; }), true).catch(function () { return {}; });
      return Promise.all([photos, authors]).then(function (x) {
        return { reports: rs[0].data || [], bugs: bugs, members: rs[2].data || [], comments: rs[3].data || [], photos: x[0], authors: x[1] || {} };
      });
    });
  }
  // masaüstü panelle aynı bakım: kapatılalı 7 günü geçen bildirimlerin fotoğrafları ve hiçbir bildirime bağlı
  // olmayan 2 günden eski fotoğraflar silinir
  function maintain(list) {
    var c = sb(), now = Date.now();
    var jobs = list.map(function (b) {
      if (!b.closed_at || !(b.attachments || []).length || now - new Date(b.closed_at).getTime() <= 7 * 864e5) return Promise.resolve();
      return c.storage.from(BUCKET).remove(b.attachments).then(function (rm) {
        if (rm.error) return;
        return c.from('bug_reports').update({ attachments: [] }).eq('id', b.id).then(function (u) { if (!u.error) b.attachments = []; });
      }, function () {});
    });
    if (!swept) { swept = true; sweepOrphans().catch(function () {}); }
    return Promise.all(jobs).then(function () { return list; });
  }
  function sweepOrphans() {
    var c = sb(), refs = {};
    function page(from) {
      return c.from('bug_reports').select('id, attachments').neq('attachments', '{}').order('id').range(from, from + 999).then(check).then(function (r) {
        r.data.forEach(function (x) { (x.attachments || []).forEach(function (p) { refs[p] = 1; }); });
        return r.data.length < 1000 ? null : page(from + 1000);
      });
    }
    return page(0).then(function () { return c.storage.from(BUCKET).list('', { limit: 1000 }).then(check); }).then(function (dirs) {
      var cut = new Date(Date.now() - 2 * 864e5).toISOString().slice(0, 10).replace(/-/g, '');
      return dirs.data.reduce(function (p, d) {
        if (!/^[0-9]{8}$/.test(d.name) || d.name >= cut) return p;
        return p.then(function () {
          return c.storage.from(BUCKET).list(d.name, { limit: 1000 }).then(function (f) {
            if (f.error) return;
            var gone = f.data.map(function (x) { return d.name + '/' + x.name; }).filter(function (x) { return !refs[x]; });
            if (gone.length) return c.storage.from(BUCKET).remove(gone);
          });
        });
      }, Promise.resolve());
    });
  }

  // ---------------------------------------------------------------- kartlar (AdminPage.kt ReportCard / BugCard / MemberCard / CommentCard)
  /**
   * Oturumdaki yönetici bu üyeye işlem yapabilir mi (Admin.canTouch, sunucuda admin_can_touch; supabase/admin_v48.sql):
   * Supervisor herkese (kendisi hariç), yönetici yalnızca yönetici olmayan üyelere.
   */
  function canTouch(uid, me, staff, sup) { return uid !== me && !sup && (M.isSupervisor || !staff); }
  function reportCard(c, me, authors) {
    var st = (authors || {})[c.user_id], why = c.reasons || [];
    // yönetici, yöneticilerin ve Supervisor'ın yorumlarına / hesabına dokunamaz (Supervisor dokunur)
    var touch = canTouch(c.user_id, me, c.author_admin, c.author_supervisor);
    var acts = (touch || c.user_id === me ? chip(c.hidden ? 'Göster' : 'Gizle', 'hide', c.id, { v: !c.hidden }) + chip('Sil', 'delc', c.id, { danger: true }) : '') + chip('Şikâyetleri temizle', 'clr', c.id);
    // uygunsuz profil fotoğrafı / ad şikâyetleri (forum_v47.sql admin_clear_avatar / admin_reset_username)
    if (touch && why.indexOf('Uygunsuz profil fotoğrafı') >= 0 && st && st.avatar) acts += chip('Fotoğrafı kaldır', 'avatar', c.user_id);
    if (touch && why.indexOf('Uygunsuz ad') >= 0) acts += chip('Adı değiştir', 'rename', c.user_id, { v: c.username });
    if (touch) acts += c.banned ? chip('Engeli kaldır', 'unban', c.user_id) : chip('Üyeyi engelle', 'ban', c.user_id, { danger: true, v: c.username });
    return M.card('<div class="ad-c"><div class="ad-who">' + M.avatar(c.username, st || null, 40) + '<div class="f1"><div class="t-ts w7 ell">' + M.esc(c.username) + '</div>' + meta(matchName(c.match_key) + ' · ' + t(c.created_at)) + '</div></div>' +
      '<div class="t-bm ad-body">' + M.esc(c.body) + '</div>' +
      '<div class="ad-row">' + pill(c.report_count + ' şikâyet', -1) + (c.reasons || []).filter(Boolean).map(function (r) { return pill(r); }).join('') +
      (c.hidden ? pill('Gizli', -1) : pill('Görünür', 1)) + (c.banned ? pill('Üye engelli', -1) : '') + '</div>' +
      '<div class="ad-acts">' + acts + '</div></div>');
  }
  function bugCard(b, photos) {
    var tone = b.status === 'yeni' ? -1 : b.status === 'inceleniyor' ? 0 : 1;
    var pics = (b.attachments || []).map(function (p) {
      var u = photos[p];
      return u ? '<a class="ad-pic" href="' + M.esc(u) + '" target="_blank" rel="noopener"><img src="' + M.esc(u) + '" alt="Ek fotoğraf" loading="lazy"></a>' : '<span class="t-bs c-var">(görsel silindi)</span>';
    }).join('');
    var from = [b.contact, [b.source, b.app_version ? 'v' + b.app_version : null].filter(Boolean).join(' · '), b.device].filter(Boolean);
    var closedNote = b.closed_at && (b.attachments || []).length ? meta('Fotoğraflar ' + t(new Date(new Date(b.closed_at).getTime() + 7 * 864e5).toISOString()) + ' sonrasında silinir') : '';
    return M.card('<div class="ad-c" data-bug="' + b.id + '"><div class="ad-top"><span class="t-ll c-var f1">' + M.esc(t(b.created_at)) + '</span>' + pill(b.status, tone) + '</div>' +
      '<div class="t-bm ad-body">' + M.esc(b.body) + '</div>' + (pics ? '<div class="ad-row">' + pics + '</div>' : '') + from.map(meta).join('') +
      '<div class="ad-acts">' + STATUSES.map(function (s) { return chip(s, 'status', b.id, { on: s === b.status, v: s }); }).join('') + '</div>' + closedNote +
      '<label class="ad-note"><span class="t-ls c-var">Not</span><textarea rows="2" maxlength="2000" data-note="' + b.id + '">' + M.esc(b.admin_note || '') + '</textarea></label>' +
      '<div class="ad-acts"><span class="ad-save" hidden>' + chip('Notu kaydet', 'note', b.id) + '</span>' + chip('Sil', 'delb', b.id, { danger: true }) + '</div></div>');
  }
  function memberCard(m, me) {
    var st = [m.confirmed ? pill('onaylı', 1) : pill('onaysız'), pill(m.comment_count + ' yorum')];
    if (m.banned_until) st.push(pill('Engelli · ' + (permanent(m.banned_until) ? 'kalıcı' : day(m.banned_until) + ' tarihine kadar'), -1));
    if (m.delete_scheduled_for) st.push(pill(day(m.delete_scheduled_for) + ' silinecek', -1));
    var acts = '';
    if (canTouch(m.id, me, m.is_admin, m.is_supervisor)) acts = m.banned_until ? chip('Engeli kaldır', 'unban', m.id) : chip('Engelle', 'ban', m.id, { danger: true, v: m.username });
    // yöneticilik işlemi göze batmasın, yanlışlıkla basılmasın: ⋮ menüsünde (onayda kullanıcı adı yazılır);
    // yönetici yapma / yöneticiliği alma yalnızca Supervisor'ın
    var more = m.id === me || !M.isSupervisor || m.is_supervisor ? '' : '<button type="button" class="ad-more" aria-label="Diğer işlemler" data-a="more" data-id="' + M.esc(m.id) + '" data-v="' + (m.is_admin ? '0' : '1') +
      '" data-n="' + M.esc(m.username) + '">' + M.icon('more', 20) + '</button>';
    var dates = [m.created_at ? 'Kayıt ' + t(m.created_at) : null, m.last_sign_in ? 'son giriş ' + t(m.last_sign_in) : null].filter(Boolean).join(' · ');
    return M.card('<div class="ad-c"><div class="ad-top"><span class="t-ts w7 ell">' + M.esc(m.username) + '</span>' + (m.is_supervisor ? pill('Supervisor', 1) : m.is_admin ? pill('yönetici', 1) : '') + (m.id === me ? pill('sen') : '') + '<span class="f1"></span>' + more + '</div>' +
      (m.email ? meta(m.email) : '') + (dates ? meta(dates) : '') + '<div class="ad-row">' + st.join('') + '</div>' +
      (m.banned_until && !permanent(m.banned_until) ? '<div class="t-bs w6 c-err ad-cd" data-until="' + new Date(m.banned_until).getTime() + '">' + left(new Date(m.banned_until).getTime() - Date.now()) + '</div>' : '') +
      (m.ban_reason && m.banned_until ? meta('Sebep: ' + m.ban_reason) : '') + (acts ? '<div class="ad-acts">' + acts + '</div>' : '') + '</div>');
  }
  function commentCard(c, me, members) {
    var a = null;
    (members || []).some(function (m) { if (m.id === c.user_id) { a = m; return true; } return false; });
    // yöneticilerin ve Supervisor'ın yorumlarına yalnızca Supervisor dokunur (kendi yorumu hariç)
    var touch = c.user_id === me || !a || canTouch(c.user_id, me, a.is_admin, a.is_supervisor);
    return M.card('<div class="ad-c"><div class="ad-top"><span class="t-ts w7 ell">' + M.esc(c.username) + '</span>' + (c.parent_id != null ? pill('yanıt') : '') +
      (c.hidden ? pill('Gizli', -1) : pill('Görünür', 1)) + '</div>' + meta(matchName(c.match_key) + ' · ' + t(c.created_at)) +
      '<div class="t-bm ad-body">' + M.esc(c.body) + '</div>' +
      (touch ? '<div class="ad-acts">' + chip(c.hidden ? 'Göster' : 'Gizle', 'hide', c.id, { v: !c.hidden }) + chip('Sil', 'delc', c.id, { danger: true }) + '</div>' : '') + '</div>');
  }

  M.page('yonetim', {
    title: function () { return 'Yönetim paneli'; },
    render: function (ctx) {
      var el = ctx.el, st = ctx.state;
      if (st.tab == null) st.tab = 0;
      var S = { data: null, error: null, msg: null, busy: false }, msgT = null;
      el.innerHTML = '<div class="ad-tabs"></div><div class="ad-sw"><div class="ad-list"></div></div>';
      var tabsEl = null;
      // sekmeler arası yana kaydırma (AdminPage.kt HorizontalPager)
      M.swipeTabs(el.querySelector('.ad-list'), function () { return TABS.length; }, function () { return st.tab; }, function (i) { if (tabsEl) tabsEl.select(i); else { st.tab = i; draw(); } });
      function me() { var u = M.user(); return u ? u.id : null; }
      function counts() {
        var d = S.data; if (!d) return [0, 0, 0, 0, 0];
        return [d.reports.length, d.bugs.filter(function (b) { return b.status === 'yeni'; }).length, d.members.filter(function (m) { return !m.banned_until; }).length, d.members.filter(function (m) { return m.banned_until; }).length, 0];
      }
      function drawTabs() {
        var n = counts();
        var titles = TABS.map(function (x, i) { return n[i] > 0 ? x + ' (' + n[i] + ')' : x; });
        var box = el.querySelector('.ad-tabs');
        tabsEl = M.tabs(titles, st.tab, function (i) { st.tab = i; draw(); });
        box.innerHTML = ''; box.appendChild(tabsEl);
      }
      function draw() {
        var list = el.querySelector('.ad-list'), h = '';
        if (S.msg) h += '<div class="ad-msg' + (S.msg[1] ? '' : ' bad') + '" role="status">' + M.esc(S.msg[0]) + '</div>';
        if (!M.isAdmin) { list.innerHTML = M.empty('lock', 'Erişim yok', 'Bu sayfaya erişim yetkin yok.'); return; }
        if (!S.data && !S.error) { list.innerHTML = h + M.spinner(); return; }
        if (!S.data) { list.innerHTML = h + '<div class="ad-err"><div class="t-bm c-err">' + M.esc(S.error) + '</div>' + M.chip('Tekrar dene', { attrs: ' data-a="reload"' }) + '</div>'; return; }
        var d = S.data, rows, empty, card;
        if (st.tab === 0) { rows = d.reports; empty = 'Şikâyet edilen yorum yok.'; card = function (x) { return reportCard(x, me(), d.authors); }; }
        else if (st.tab === 1) { rows = d.bugs; empty = 'İstek, öneri ya da hata bildirimi yok.'; card = function (x) { return bugCard(x, d.photos); }; }
        else if (st.tab === 2) { rows = d.members.filter(function (m) { return !m.banned_until; }); empty = 'Üye yok.'; card = function (x) { return memberCard(x, me()); }; }
        else if (st.tab === 3) { rows = d.members.filter(function (m) { return m.banned_until; }); empty = 'Engelli üye yok.'; card = function (x) { return memberCard(x, me()); }; }
        else { rows = d.comments; empty = 'Henüz yorum yok.'; card = function (x) { return commentCard(x, me(), d.members); }; }
        h += '<div class="ad-head"><span class="t-ll c-var f1">' + rows.length + ' kayıt</span>' + M.chip('Yenile', { attrs: ' data-a="reload"' }) + '</div>';
        h += rows.length ? rows.map(card).join('') : M.infoCard(empty);
        list.innerHTML = h;
      }
      function refresh() {
        if (!M.isAdmin || !sb()) { draw(); return Promise.resolve(); }
        return load().then(function (d) { S.data = d; S.error = null; }, function (e) { S.error = errText(e); }).then(function () {
          if (!ctx.alive()) return;
          drawTabs(); draw();
        });
      }
      function say(text, ok) {
        S.msg = [text, ok]; clearTimeout(msgT);
        msgT = setTimeout(function () { S.msg = null; if (ctx.alive()) draw(); }, 4000);
      }
      // işlem: sunucuya yazılır, sonra bütün liste yenilenir (sayaçlar da)
      function run(work) {
        if (S.busy) return; S.busy = true;
        Promise.resolve().then(work).then(function (text) { say(text, true); }, function (e) { say(errText(e), false); })
          .then(refresh).then(function () { S.busy = false; }, function () { S.busy = false; });
      }
      function confirmThen(text, work) {
        M.dialog({ body: M.esc(text), buttons: [{ text: 'Vazgeç' }, { text: 'Evet', on: function () { run(work); } }] });
      }
      // yönetici yapma / yöneticiliği kaldırma: üyenin kullanıcı adı aynen yazılmadan onaylanamaz (AdminPage.kt AdminRoleDialog)
      function roleDialog(uid, name, make) {
        M.dialog({
          title: make ? 'Yönetici yap' : 'Yöneticiliği kaldır',
          body: '<div style="margin-bottom:12px">' + M.esc(make ? name + ' yönetici olursa bu paneli kullanabilir: yorumları gizleyip silebilir, üyeleri engelleyebilir.' : name + ' artık bu paneli kullanamayacak.') + '</div>' +
            '<label class="ad-field"><span class="t-ls c-var">Onaylamak için kullanıcı adını yaz</span><input type="text" maxlength="40" autocomplete="off" autocapitalize="none" spellcheck="false" placeholder="' + M.esc(name) + '" data-typed></label>',
          buttons: [{ text: 'Vazgeç' }, {
            text: make ? 'Yönetici yap' : 'Kaldır', on: function () {
              var inp = M.$('.m-dlg [data-typed]');
              if (!inp || inp.value.trim() !== name) { if (inp) inp.classList.add('bad'); return false; }
              run(function () { return sb().rpc('admin_set_admin', { uid: uid, make: make }).then(check).then(function () { return make ? 'Üye yönetici yapıldı.' : 'Yöneticilik kaldırıldı.'; }); });
            },
          }],
        });
        var typed = M.$('.m-dlg [data-typed]');
        if (typed) typed.addEventListener('input', function () { typed.classList.remove('bad'); });
      }
      function banDialog(uid, name) {
        M.dialog({
          title: name + ' engellensin',
          body: '<label class="ad-field"><span class="t-ls c-var">Engel süresi (gün)</span><input type="text" inputmode="numeric" maxlength="5" value="7" data-days></label>' +
            '<div class="t-bs c-var">Kalıcı engel için 0 yaz</div>' +
            '<label class="ad-field"><span class="t-ls c-var">Engel sebebi (üye görür, isteğe bağlı)</span><input type="text" maxlength="300" placeholder="Küfürlü yorum" data-reason><span class="t-bs c-var">Üye şöyle görür: "… nedeniyle hesabın … engellendi."</span></label>',
          buttons: [{ text: 'Vazgeç' }, {
            text: 'Engelle', cls: 'txt c-err', on: function (close) {
              var box = M.$('.m-dlg'), raw = M.$('[data-days]', box).value.trim(), days = /^\d{1,5}$/.test(raw) ? parseInt(raw, 10) : NaN;
              if (isNaN(days) || days > 36500) { M.$('[data-days]', box).classList.add('bad'); return false; }
              var reason = M.$('[data-reason]', box).value.trim() || null;
              var until = days === 0 ? 'infinity' : new Date(Date.now() + days * 864e5).toISOString();
              run(function () { return sb().rpc('admin_set_ban', { uid: uid, until: until, reason: reason }).then(check).then(function () { return days === 0 ? 'Üye kalıcı olarak engellendi.' : 'Üye ' + days + ' gün engellendi.'; }); });
            },
          }],
        });
      }
      var A = {
        hide: function (id, v) {
          v = v === 'true';
          run(function () {
            var c = sb(), pre = v ? Promise.resolve() : c.from('comment_reports').delete().eq('comment_id', id).then(check);
            return pre.then(function () { return c.from('comments').update({ hidden: v }).eq('id', id).then(check); })
              .then(function () { return v ? 'Yorum gizlendi.' : 'Yorum yeniden görünür (şikâyetleri de temizlendi).'; });
          });
        },
        delc: function (id) { confirmThen('Yorum (ve yanıtları) silinsin mi?', function () { return sb().from('comments').delete().eq('id', id).then(check).then(function () { return 'Yorum silindi.'; }); }); },
        clr: function (id) {
          run(function () {
            var c = sb();
            return c.from('comment_reports').delete().eq('comment_id', id).then(check).then(function () { return c.from('comments').update({ hidden: false }).eq('id', id).then(check); })
              .then(function () { return 'Şikâyetler temizlendi, yorum yeniden görünür.'; });
          });
        },
        ban: function (uid, name) { if (uid === me()) { say('Kendini engelleyemezsin.', false); draw(); return; } banDialog(uid, name || ''); },
        avatar: function (uid) {
          confirmThen('Üyenin profil fotoğrafı kaldırılsın mı?', function () {
            return sb().rpc('admin_clear_avatar', { uid: uid }).then(check).then(function () { M.dropStats(uid); return 'Profil fotoğrafı kaldırıldı.'; });
          });
        },
        rename: function (uid, name) {
          confirmThen((name || 'Üyenin') + ' adı "uye123456" biçiminde yeni bir adla değiştirilsin mi? Yorumlarındaki ad da değişir.', function () {
            return sb().rpc('admin_reset_username', { uid: uid }).then(check).then(function (r) { return 'Yeni adı: ' + r.data; });
          });
        },
        unban: function (uid) { run(function () { return sb().rpc('admin_set_ban', { uid: uid, until: null }).then(check).then(function () { return 'Engel kaldırıldı.'; }); }); },
        more: function (uid, v, b) {
          var make = v === '1', name = b.getAttribute('data-n') || '';
          M.dropdown(b, [{ text: make ? 'Yönetici yap' : 'Yöneticiliği kaldır', fn: function () { roleDialog(uid, name, make); } }]);
        },
        status: function (id, v) {
          var b = S.data && S.data.bugs.filter(function (x) { return String(x.id) === String(id); })[0];
          if (b && b.status === v) return;
          run(function () { return sb().from('bug_reports').update({ status: v }).eq('id', id).then(check).then(function () { return 'Durum güncellendi.'; }); });
        },
        note: function (id) {
          var ta = el.querySelector('[data-note="' + id + '"]'), v = ta ? ta.value.trim() : '';
          run(function () { return sb().from('bug_reports').update({ admin_note: v || null }).eq('id', id).then(check).then(function () { return 'Not kaydedildi.'; }); });
        },
        delb: function (id) {
          confirmThen('Bildirim (ve fotoğrafları) silinsin mi?', function () {
            var c = sb();
            return c.from('bug_reports').select('attachments').eq('id', id).single().then(check).then(function (r) {
              var at = (r.data && r.data.attachments) || [];
              if (!at.length) return;
              return c.storage.from(BUCKET).remove(at).then(function (rm) { if (rm.error) throw new Error('Fotoğraflar silinemedi, bildirim silinmedi'); });
            }).then(function () { return c.from('bug_reports').delete().eq('id', id).then(check); }).then(function () { return 'Bildirim silindi.'; });
          });
        },
        reload: function () { S.error = null; if (!S.data) draw(); refresh(); },
      };
      M.on(el, 'click', '[data-a]', function (e, b) {
        var a = b.getAttribute('data-a'), id = b.getAttribute('data-id'), v = b.getAttribute('data-v');
        var num = /^\d+$/.test(id || '') ? +id : id;
        if (A[a]) A[a](num, v, b);
      });
      // not değişince "Notu kaydet" görünür
      el.addEventListener('input', function (e) {
        var ta = e.target.closest('[data-note]'); if (!ta) return;
        var b = S.data && S.data.bugs.filter(function (x) { return String(x.id) === ta.getAttribute('data-note'); })[0];
        var save = ta.closest('.ad-c').querySelector('.ad-save');
        if (save) save.hidden = !b || ta.value.trim() === (b.admin_note || '').trim();
      });
      // yöneticilik sonradan doğrulanırsa (oturum yeni açıldı) panel yüklenir
      var off = M.sub('account', function () { if (!ctx.alive()) { off(); return; } if (M.isAdmin && !S.data) refresh(); else draw(); });
      // geri sayım saniyede bir; süresi dolan engel için liste bir kez yenilenir (üye Üyeler sekmesine geçer)
      var expired = {};
      var tick = setInterval(function () {
        if (!ctx.alive()) { clearInterval(tick); return; }
        var now = Date.now();
        Array.prototype.forEach.call(el.querySelectorAll('.ad-cd'), function (c) {
          var u = +c.getAttribute('data-until'), txt = left(u - now);
          if (c.textContent !== txt) c.textContent = txt;
          if (u <= now && !expired[u]) { expired[u] = 1; if (!S.busy) refresh(); }
        });
      }, 1000);
      drawTabs(); draw();
      return refresh();
    },
  });
})();
