/* Santra Live masaüstü yönetim paneli (admin.html; uygulama ui/AdminPage.kt + ui/StaffPage.kt, mobil site assets/m/admin.js ile
   aynı sekmeler, işlemler ve yetki kuralları). Sekmeler ve düğmeler rolün yetkilerine göre (supabase/roles_v51.sql admin_me);
   yetkiyi sunucu da denetler. Kodda SUP = en üst hesap "Admin" (sunucuda is_supervisor). Telefonda bu sayfa mobil kopyadaki
   ekrana geçer (build.py M_ROUTES). */
(function () {
  'use strict';
  var S = SANTRA, sb = S.client, el = S.el, show = S.show, esc = S.esc, when = S.when;
  var BUCKET = 'hata-ekleri', STATUSES = ['yeni', 'inceleniyor', 'çözüldü', 'kapandı'];
  // ad çerçeveleri ve yetkiler (mobil core.js M.FRAMES / M.PERMS, data/Levels.kt NameFrames, data/Admin.kt AdminPerm aynı)
  var FRAMES = {
    altin: ['Altın', '#FFE08A', '#C8962E', '#3A2A05'],
    kizil: ['Kızıl', '#FF5A4E', '#B3121B', '#FFFFFF'], zumrut: ['Zümrüt', '#34D399', '#047857', '#FFFFFF'],
    safir: ['Safir', '#60A5FA', '#1D4ED8', '#FFFFFF'], ametist: ['Ametist', '#C084FC', '#7E22CE', '#FFFFFF'],
    gul: ['Gül', '#F472B6', '#BE185D', '#FFFFFF'], platin: ['Platin', '#F8FAFC', '#94A3B8', '#1E293B'],
    gece: ['Gece', '#334155', '#0B1220', '#5EEAD4']
  };
  var ROLE_FRAMES = ['kizil', 'zumrut', 'safir', 'ametist', 'gul', 'platin', 'gece'];
  var PERMS = [
    ['gizle', 'Yorumları gizle / göster', 'şikâyetleri temizlemek dahil', 'gizleme'], ['sil', 'Yorumları sil', '', 'silme'],
    ['engel', 'Üyeleri engelle', 'engeli kaldırmak dahil', 'engelleme'], ['ad', 'Uygunsuz adı değiştir', '', 'ad değiştirme'],
    ['foto', 'Profil fotoğrafını kaldır', '', 'fotoğraf kaldırma'], ['istek', 'İstek, öneri ve hatalar', 'durum, not, silme', 'istekler'],
    ['uyeler', 'Üye listesi', 'e-posta adresleriyle', 'üye listesi'],
    ['atama', 'Moderatör ata / kaldır', 'yalnızca "Supervisor verebilir" işaretli roller', 'moderatör atama']
  ];
  // işlem kaydı: anahtar → [fiil, kutucuk grubu]
  var ACTS = {
    yorum_gizle: ['Yorumu gizledi', 0], yorum_goster: ['Yorumu yeniden gösterdi', 0], yorum_sil: ['Yorumu sildi', 0], sikayet_temizle: ['Şikâyetleri temizledi', 0],
    engel: ['Engelledi', 1], engel_kaldir: ['Engelini kaldırdı', 1], ad_degistir: ['Adını değiştirdi', 1], foto_kaldir: ['Profil fotoğrafını kaldırdı', 1],
    yetki_ver: ['Yetki verdi', 2], rol_degistir: ['Rolünü değiştirdi', 2], yetki_kaldir: ['Yetkisini kaldırdı', 2],
    istek_durum: ['Bildirimin durumunu değiştirdi', 3], istek_not: ['Bildirime not yazdı', 3], istek_sil: ['Bildirimi sildi', 3],
    rol_ekle: ['Rol ekledi', 2], rol_duzenle: ['Rolü düzenledi', 2], rol_sil: ['Rolü sildi', 2],
    gorsel_ac: ['Görselleri açtı', 2], gorsel_kapat: ['Görselleri kapattı', 2]
  };
  var GROUPS = ['Yorum işlemi', 'Üye işlemi', 'Yetki işlemi', 'İstek işlemi'];
  var CROWN = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 7l4.5 4L12 4l4.5 7L21 7l-2 11H5L3 7zM5 20h14v2H5z"/></svg>';
  var SHIELD = '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill-rule="evenodd" d="M12 2l8 3v6c0 5-3.4 9.4-8 11-4.6-1.6-8-6-8-11V5l8-3zm-1.2 13.6l6-6-1.4-1.4-4.6 4.6-2.2-2.2-1.4 1.4 3.6 3.6z"/></svg>';
  var DAY = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Istanbul' });

  var me = null, SUP = false, MY = [], tab = null, busy = false, D = null, swept = false;
  function can(p) { return SUP || MY.indexOf(p) >= 0; }
  function canComments() { return can('gizle') || can('sil') || can('engel'); }
  var TABDEFS = [
    ['reports', 'Şikâyetler', function () { return canComments() || can('ad') || can('foto'); }],
    ['bugs', 'İstek, öneri ve hatalar', function () { return can('istek'); }],
    ['members', 'Üyeler', function () { return can('uyeler') || can('atama'); }],
    ['banned', 'Engelli üyeler', function () { return can('engel') || can('uyeler'); }],
    ['comments', 'Son yorumlar', canComments],
    ['roles', 'Roller', function () { return SUP; }],
    ['staff', 'Yetkililer', function () { return SUP; }],
    ['media', 'Görseller', function () { return SUP; }]
  ];
  function tabs() { return TABDEFS.filter(function (t) { return t[2](); }); }

  // ---------------------------------------------------------------- yardımcılar
  function check(r) { if (r && r.error) throw r.error; return r; }
  function errText(e) { return S.tr(e) || (e && e.message) || 'Bir hata oluştu'; }
  function permanent(iso) { return /^infinity/.test(String(iso)) || new Date(iso).getFullYear() > 9000; }
  function matchName(k) { var p = String(k || '').split('|'), tn = String(k).slice(7); if (p[0] === 'tribun' && p[1]) return ((window.SANTRA_TEAMS || {})[tn] || tn) + ' Tribünü'; return p.length >= 4 ? p[2] + ' - ' + p[3] + ' (' + p[0] + ')' : String(k || ''); }
  function permSummary(ps) {
    ps = ps || [];
    if (PERMS.every(function (p) { return ps.indexOf(p[0]) >= 0; })) return 'Bütün yetkiler';
    return PERMS.filter(function (p) { return ps.indexOf(p[0]) >= 0; }).map(function (p) { return p[3]; }).join(', ') || 'Yetki yok';
  }
  // ad rozeti (LevelViews.kt NamePlate): Admin taçlı Altın, yetkili rolünün renginde kalkanlı
  function plate(name, frame, crown) {
    var f = FRAMES[frame];
    if (!f) return '<b>' + esc(name) + '</b>';
    return '<span class="np" style="--np-a:' + f[1] + ';--np-b:' + f[2] + ';color:' + f[3] + '">' + (crown ? CROWN : SHIELD) + '<span>' + esc(name) + '</span></span>';
  }
  function dot(f) { var x = FRAMES[f]; return x ? '<span class="adm-dot" style="background:linear-gradient(135deg,' + x[1] + ',' + x[2] + ');color:' + x[3] + '">' + SHIELD + '</span>' : ''; }
  function pill(t, cls) { return '<span class="pill' + (cls ? ' ' + cls : '') + '">' + esc(t) + '</span>'; }
  function btn(label, a, id, opt) {
    opt = opt || {};
    return '<button class="btn small ' + (opt.danger ? 'danger' : 'ghost') + '" type="button" data-a="' + a + '" data-id="' + esc(id) + '"' +
      (opt.v != null ? ' data-v="' + esc(String(opt.v)) + '"' : '') + '>' + esc(label) + '</button>';
  }
  function link(label, a, id, cls) { return '<a href="#" class="adm-role' + (cls ? ' ' + cls : '') + '" data-a="' + a + '" data-id="' + esc(id) + '">' + esc(label) + '</a>'; }
  function left(ms) {
    if (ms <= 0) return 'Engel süresi doldu';
    var s = Math.floor(ms / 1000), d = Math.floor(s / 86400), p = function (n) { return (n < 10 ? '0' : '') + n; };
    return 'Kalan süre: ' + d + ' gün ' + p(Math.floor(s % 86400 / 3600)) + ':' + p(Math.floor(s % 3600 / 60)) + ':' + p(s % 60);
  }
  function msg(t, ok) {
    var m = el('msg'); m.textContent = t; m.className = 'msg ' + (ok ? 'ok' : 'err');
    clearTimeout(msg.t); msg.t = setTimeout(function () { m.className = 'msg hidden'; }, 4000);
  }
  function section(title, body, trailing) {
    return '<section class="adm-sec"><div class="adm-sh"><span>' + esc(title) + '</span>' + (trailing ? '<b>' + esc(trailing) + '</b>' : '') + '</div>' + body + '</section>';
  }

  // ---------------------------------------------------------------- pencere (mobil M.dialog'un masaüstü karşılığı)
  function dialog(o) {
    var bg = document.createElement('div');
    bg.className = 'adm-dlg-bg';
    bg.innerHTML = '<div class="adm-dlg" role="dialog" aria-modal="true">' + (o.title ? '<h3>' + esc(o.title) + '</h3>' : '') +
      '<div class="adm-db">' + o.body + '</div><div class="adm-dbt">' + o.buttons.map(function (b, i) {
        return '<button type="button" class="btn small ' + (b.cls || (i === o.buttons.length - 1 ? 'green' : 'ghost')) + '" data-i="' + i + '">' + esc(b.text) + '</button>';
      }).join('') + '</div></div>';
    document.body.appendChild(bg);
    function close() { document.removeEventListener('keydown', key); bg.remove(); }
    function key(e) { if (e.key === 'Escape') close(); }
    document.addEventListener('keydown', key);
    bg.addEventListener('click', function (e) {
      if (e.target === bg) return close();
      var b = e.target.closest('[data-i]'); if (!b) return;
      var f = o.buttons[+b.getAttribute('data-i')].on;
      if (f && f(bg.querySelector('.adm-dlg')) === false) return;
      close();
    });
    var box = bg.querySelector('.adm-dlg');
    if (o.mount) o.mount(box, close);
    var first = box.querySelector('input[type=text]'); if (first) first.focus();
    return close;
  }
  function confirmThen(text, work) { dialog({ body: esc(text), buttons: [{ text: 'Vazgeç' }, { text: 'Evet', on: function () { run(work); } }] }); }
  function typedField(name) {
    return '<label class="adm-f">Onaylamak için kullanıcı adını yaz<input type="text" maxlength="40" autocomplete="off" spellcheck="false" placeholder="' + esc(name) + '" data-typed></label>';
  }
  function typedOk(box, name) {
    var inp = box.querySelector('[data-typed]');
    if (!inp || inp.value.trim() !== name) { if (inp) inp.classList.add('bad'); return false; }
    return true;
  }

  // ---------------------------------------------------------------- veri
  async function load() {
    var none = Promise.resolve({ data: [] });
    var safe = function (p) { return p.then(check).catch(function () { return { data: [] }; }); };
    var rs = await Promise.all([
      canComments() || can('ad') || can('foto') ? sb.rpc('admin_reported_comments').then(check) : none,
      can('istek') ? sb.from('bug_reports').select('*').order('created_at', { ascending: false }).limit(300).then(check) : none,
      sb.rpc('admin_members').then(check),
      canComments() ? sb.from('comments').select('id,user_id,username,body,match_key,hidden,created_at,parent_id').order('created_at', { ascending: false }).limit(150).then(check) : none,
      can('atama') ? safe(sb.rpc('admin_roles_list')) : none,
      SUP ? safe(sb.rpc('admin_staff')) : none,
      SUP ? safe(sb.from('app_flags').select('key,enabled')) : none
    ]);
    var bugs = can('istek') ? await maintain(rs[1].data || []) : [];
    var flags = { logos: true, photos: true };
    (rs[6].data || []).forEach(function (x) { if (x.key in flags) flags[x.key] = x.enabled !== false; });
    var photos = {}, paths = [];
    bugs.forEach(function (x) { (x.attachments || []).forEach(function (p) { paths.push(p); }); });
    if (paths.length) {
      var sg = await sb.storage.from(BUCKET).createSignedUrls(paths, 3600);
      (sg.data || []).forEach(function (o) { if (o.signedUrl) photos[o.path] = o.signedUrl; });
    }
    // şikâyet edilen üyelerin profil fotoğrafı var mı ("Fotoğrafı kaldır" yalnızca fotoğrafı olana)
    var avatars = {}, ids = (rs[0].data || []).map(function (x) { return x.user_id; }).filter(function (x, i, a) { return x && a.indexOf(x) === i; });
    if (ids.length) {
      var ms = await sb.rpc('member_stats', { uids: ids });
      (ms.data || []).forEach(function (x) { if (x.avatar) avatars[x.user_id] = x.avatar; });
    }
    return { reports: rs[0].data || [], bugs: bugs, photos: photos, avatars: avatars, members: rs[2].data || [], comments: rs[3].data || [], roles: rs[4].data || [], staff: rs[5].data || [], flags: flags };
  }
  // kapatılalı 7 günü geçen bildirimlerin fotoğrafları silinir; hiçbir bildirime bağlı olmayan 2 günden eski fotoğraflar süpürülür
  async function maintain(list) {
    var old = list.filter(function (x) { return x.closed_at && (x.attachments || []).length && Date.now() - new Date(x.closed_at).getTime() > 7 * 864e5; });
    for (var i = 0; i < old.length; i++) {
      var rm = await sb.storage.from(BUCKET).remove(old[i].attachments);
      if (!rm.error) { var u = await sb.from('bug_reports').update({ attachments: [] }).eq('id', old[i].id); if (!u.error) old[i].attachments = []; }
    }
    if (!swept) { swept = true; sweepOrphans().catch(function () {}); }
    return list;
  }
  async function sweepOrphans() {
    // sunucu bir yanıtta en fazla 1000 satır verir: hepsi sayfa sayfa okunur (eksik liste kullanılan fotoğrafı sildirmesin)
    var refs = {};
    for (var from = 0; ; from += 1000) {
      var all = await sb.from('bug_reports').select('id, attachments').neq('attachments', '{}').order('id').range(from, from + 999);
      if (all.error) return;
      all.data.forEach(function (x) { (x.attachments || []).forEach(function (p) { refs[p] = 1; }); });
      if (all.data.length < 1000) break;
    }
    var dirs = await sb.storage.from(BUCKET).list('', { limit: 1000 });
    if (dirs.error) return;
    var cutoff = new Date(Date.now() - 2 * 864e5).toISOString().slice(0, 10).replace(/-/g, '');
    for (var i = 0; i < dirs.data.length; i++) {
      var d = dirs.data[i].name;
      if (!/^[0-9]{8}$/.test(d) || d >= cutoff) continue;
      var files = await sb.storage.from(BUCKET).list(d, { limit: 1000 });
      if (files.error) continue;
      var gone = files.data.map(function (f) { return d + '/' + f.name; }).filter(function (p) { return !refs[p]; });
      if (gone.length) await sb.storage.from(BUCKET).remove(gone);
    }
  }

  // ---------------------------------------------------------------- yetki kuralları (data/Admin.kt canTouch / AdminScope.canAssign)
  // Admin herkese (kendisi hariç), diğer yetkililer yalnızca yetkili olmayan üyelere
  function canTouch(uid, staff, sup) { return uid !== me && !sup && (SUP || !staff); }
  // Admin herkese yetki verir; "atama" yetkili (Supervisor) yalnızca engelsiz üyelere ve kendi atadığı moderatörlere, verebileceği rollerle
  function canAssign(m) {
    if (m.id === me || m.is_supervisor) return false;
    if (SUP) return true;
    if (!can('atama') || !D.roles.some(function (r) { return r.assignable; })) return false;
    if (m.banned_until && new Date(m.banned_until).getTime() > Date.now()) return false;
    if (m.is_admin) return m.appointed_by === me && D.roles.some(function (r) { return r.id === m.role_id && r.assignable; });
    return true;
  }
  function choices() { return D.roles.filter(function (r) { return SUP || r.assignable; }); }

  // ---------------------------------------------------------------- sekmeler
  function count(k) {
    if (!D) return 0;
    if (k === 'reports') return D.reports.length;
    if (k === 'bugs') return D.bugs.filter(function (b) { return b.status === 'yeni'; }).length;
    if (k === 'members') return D.members.filter(function (m) { return !m.banned_until; }).length;
    if (k === 'banned') return D.members.filter(function (m) { return m.banned_until; }).length;
    return 0;
  }
  function drawTabs() {
    var ts = tabs();
    if (!ts.some(function (t) { return t[0] === tab; })) tab = ts.length ? ts[0][0] : null;
    el('tabs').innerHTML = ts.map(function (t) {
      var n = count(t[0]);
      return '<button type="button" data-t="' + t[0] + '"' + (t[0] === tab && !profileId() ? ' class="on"' : '') + '>' + esc(t[1]) + (n ? ' <span class="pill">' + n + '</span>' : '') + '</button>';
    }).join('');
  }
  function profileId() { var m = /^#yetkili\/([0-9A-Za-z_-]+)$/.exec(location.hash); return m && SUP ? m[1] : null; }

  function reportsHtml() {
    if (!D.reports.length) return '<p class="note">Şikâyet edilen yorum yok.</p>';
    return '<table class="adm"><tr><th>Yorum</th><th>Şikâyet</th><th>Durum</th><th>İşlem</th></tr>' + D.reports.map(function (c) {
      var why = c.reasons || [], touch = canTouch(c.user_id, c.author_admin, c.author_supervisor), own = c.user_id === me, a = '';
      // gizleme / şikâyet temizleme kendi yorumunda da yalnızca Admin'e (sunucuda yetkili yorumuna yalnızca Admin)
      var hide = (touch || (own && SUP)) && can('gizle');
      if (hide) a += btn(c.hidden ? 'Göster' : 'Gizle', 'hide', c.id, { v: !c.hidden });
      if (own || (touch && can('sil'))) a += btn('Sil', 'delc', c.id, { danger: true });
      if (hide) a += btn('Şikâyetleri temizle', 'clr', c.id);
      if (touch && can('foto') && why.indexOf('Uygunsuz profil fotoğrafı') >= 0 && D.avatars[c.user_id]) a += btn('Fotoğrafı kaldır', 'avatar', c.user_id);
      if (touch && can('ad') && why.indexOf('Uygunsuz ad') >= 0) a += btn('Adı değiştir', 'rename', c.user_id, { v: c.username });
      if (touch && can('engel')) a += c.banned ? btn('Engeli kaldır', 'unban', c.user_id) : btn('Üyeyi engelle', 'ban', c.user_id, { danger: true, v: c.username });
      return '<tr><td><b>' + esc(c.username) + '</b> · ' + esc(matchName(c.match_key)) + ' · ' + esc(when(c.created_at)) + '<br>' + esc(c.body) + '</td>' +
        '<td><b>' + c.report_count + '</b><br>' + why.filter(Boolean).map(function (x) { return pill(x); }).join(' ') + '</td>' +
        '<td>' + (c.hidden ? pill('Gizli', 'red') : pill('Görünür', 'green')) + (c.banned ? ' ' + pill('Üye engelli', 'red') : '') + '</td>' +
        '<td><div class="adm-actions">' + a + '</div></td></tr>';
    }).join('') + '</table>';
  }
  function bugsHtml() {
    if (!D.bugs.length) return '<p class="note">İstek, öneri ya da hata bildirimi yok.</p>';
    return '<table class="adm"><tr><th>Bildirim</th><th>Gönderen</th><th>Durum / not</th><th></th></tr>' + D.bugs.map(function (x) {
      var pics = (x.attachments || []).map(function (p) {
        var u = D.photos[p];
        return u ? '<a href="' + esc(u) + '" target="_blank" rel="noopener"><img class="adm-pic" src="' + esc(u) + '" alt="Ek fotoğraf"></a>' : '<span class="note">(görsel silindi)</span> ';
      }).join('');
      var opts = STATUSES.map(function (s) { return '<option' + (s === x.status ? ' selected' : '') + '>' + s + '</option>'; }).join('');
      return '<tr><td style="min-width:240px">' + esc(when(x.created_at)) + '<br><span class="adm-pre">' + esc(x.body) + '</span>' + (pics ? '<div>' + pics + '</div>' : '') + '</td>' +
        '<td>' + esc(x.contact || '') + '<br><span class="note">' + esc(x.source) + (x.app_version ? ' · v' + esc(x.app_version) : '') + '<br>' + esc(x.device || '') + '</span></td>' +
        '<td class="form" style="min-width:180px"><select data-status="' + x.id + '">' + opts + '</select>' +
        (x.closed_at && (x.attachments || []).length ? '<span class="note">Fotoğraflar ' + esc(when(new Date(new Date(x.closed_at).getTime() + 7 * 864e5).toISOString())) + ' sonrasında silinir</span>' : '') +
        '<textarea placeholder="Not" maxlength="2000" data-note="' + x.id + '" style="min-height:60px">' + esc(x.admin_note || '') + '</textarea></td>' +
        '<td>' + btn('Sil', 'delb', x.id, { danger: true }) + '</td></tr>';
    }).join('') + '</table>';
  }
  function membersHtml(banned) {
    var rows = D.members.filter(function (m) { return banned ? m.banned_until : !m.banned_until; }); // engelliler yalnızca kendi sekmesinde
    if (!rows.length) return '<p class="note">' + (banned ? 'Engelli üye yok.' : 'Üye yok.') + '</p>';
    var mail = can('uyeler');
    return '<table class="adm"><tr><th>Kullanıcı</th>' + (mail ? '<th>E-posta</th>' : '') + '<th>Kayıt / son giriş</th><th>Yorum</th><th>Durum</th><th>İşlem</th></tr>' + rows.map(function (m) {
      var st = [];
      if (m.banned_until) {
        var perm = permanent(m.banned_until);
        st.push(pill('Engelli · ' + (perm ? 'kalıcı' : DAY.format(new Date(m.banned_until)) + ' tarihine kadar'), 'red') +
          (perm ? '' : '<br><b class="adm-cd" data-until="' + new Date(m.banned_until).getTime() + '">' + left(new Date(m.banned_until).getTime() - Date.now()) + '</b>') +
          (m.ban_reason ? '<br><span class="note">Sebep: ' + esc(m.ban_reason) + '</span>' : ''));
      }
      if (m.delete_scheduled_for) st.push(pill(DAY.format(new Date(m.delete_scheduled_for)) + ' silinecek', 'red'));
      var a = '';
      if (canTouch(m.id, m.is_admin, m.is_supervisor) && can('engel')) a = m.banned_until ? btn('Engeli kaldır', 'unban', m.id) : btn('Engelle', 'ban', m.id, { danger: true, v: m.username });
      // yetki işlemi göze batmasın, yanlışlıkla basılmasın: kullanıcı adının altında küçük bağlantı, onayda kullanıcı adı yazılır
      var role = '';
      if (canAssign(m)) {
        var ls = [];
        if (!m.is_admin || choices().some(function (r) { return r.id !== m.role_id; })) ls.push(link(m.is_admin ? 'rolünü değiştir' : 'yetki ver', 'assign', m.id));
        if (m.is_admin) ls.push(link('yetkisini kaldır', 'unassign', m.id, 'bad'));
        role = '<div class="adm-links">' + ls.join(' · ') + '</div>';
      }
      var name = plate(m.username, m.frame || (m.is_supervisor ? 'altin' : null), m.is_supervisor) +
        (m.is_admin && !m.is_supervisor ? ' ' + pill(m.role_name || 'yetkili', 'green') : '') + (m.id === me ? ' <span class="note">(sen)</span>' : '');
      return '<tr><td>' + name + role + '</td>' + (mail ? '<td>' + esc(m.email || '') + '</td>' : '') +
        '<td>' + esc(when(m.created_at)) + (m.last_sign_in ? '<br><span class="note">son giriş ' + esc(when(m.last_sign_in)) + '</span>' : '') + '<br>' + (m.confirmed ? pill('onaylı', 'green') : pill('onaysız')) + '</td>' +
        '<td>' + (m.comment_count | 0) + '</td><td>' + st.join('<br>') + '</td><td><div class="adm-actions">' + a + '</div></td></tr>';
    }).join('') + '</table>';
  }
  function commentsHtml() {
    if (!D.comments.length) return '<p class="note">Henüz yorum yok.</p>';
    var by = {}; D.members.forEach(function (m) { by[m.id] = m; });
    return '<table class="adm"><tr><th>Yorum</th><th>Maç</th><th>Durum</th><th></th></tr>' + D.comments.map(function (c) {
      var a = by[c.user_id], touch = c.user_id === me || !a || canTouch(c.user_id, a.is_admin, a.is_supervisor);
      var acts = touch ? (can('gizle') && (c.user_id !== me || SUP) ? btn(c.hidden ? 'Göster' : 'Gizle', 'hide', c.id, { v: !c.hidden }) : '') + (can('sil') ? btn('Sil', 'delc', c.id, { danger: true }) : '') : '';
      return '<tr><td><b>' + esc(c.username) + '</b> · ' + esc(when(c.created_at)) + (c.parent_id != null ? ' · <span class="note">yanıt</span>' : '') + '<br>' + esc(c.body) + '</td>' +
        '<td>' + esc(matchName(c.match_key)) + '</td><td>' + (c.hidden ? pill('Gizli', 'red') : pill('Görünür', 'green')) + '</td>' +
        '<td><div class="adm-actions">' + acts + '</div></td></tr>';
    }).join('') + '</table>';
  }
  // satırlarda yetkiler, sütunlarda roller (başlığa tıklayınca düzenlenir); kaç kişide olduğu Yetkililer'de, Supervisor'ın verip veremeyeceği rol penceresinde
  function rolesHtml() {
    var h = '<p class="note">🔒 Bu tabloyu yalnızca Admin görür. Bir rolü düzenlemek için adına tıkla.</p>';
    if (!D.roles.length) h += '<p class="note">Henüz rol yok.</p>';
    else h += '<div class="adm-wrap"><table class="adm adm-rt"><tr><th>Yetki</th>' + D.roles.map(function (r) {
      return '<th><button type="button" class="adm-rh" data-a="role" data-id="' + r.id + '">' + dot(r.frame) + '<span>' + esc(r.name) + '</span></button></th>';
    }).join('') + '</tr>' + PERMS.map(function (p) {
      return '<tr><td>' + esc(p[1]) + (p[2] ? '<br><span class="note">' + esc(p[2]) + '</span>' : '') + '</td>' + D.roles.map(function (r) {
        return '<td class="c">' + ((r.perms || []).indexOf(p[0]) >= 0 ? '<span class="adm-ok">✓</span>' : '<span class="note">—</span>') + '</td>';
      }).join('') + '</tr>';
    }).join('') + '</table></div>';
    return h + '<p><button type="button" class="btn small green" data-a="role" data-id="">+ Yeni rol</button></p>';
  }
  // yetkili satırı: rozetli ad, altında rolü (kimin verdiği yalnızca profilde), sağda son 30 günün işlem sayısı
  function staffRow(x, indent) {
    var sub = !x.active ? 'eski yetkili' : x.is_supervisor ? '' : (x.role_name || '');
    return '<a class="adm-sr' + (indent ? ' in' : '') + '" href="#yetkili/' + esc(x.id) + '"><span class="adm-sn">' + plate(x.username, x.active ? x.frame : null, x.is_supervisor) +
      (sub ? '<span class="note">' + esc(sub) + '</span>' : '') + '</span><span class="adm-n"><b>' + (x.last30 | 0) + '</b> işlem / 30 gün</span><span class="adm-chev">›</span></a>';
  }
  // ekipler: Admin, rollere göre sayılar, her Supervisor ("atama" yetkili rol) kendi ekibiyle, Admin tarafından seçilenler, eski yetkililer
  function staffHtml() {
    var staff = D.staff, roles = D.roles;
    if (!staff.length) return '<p class="note">Henüz yetkili yok.</p>';
    var lead = {}; roles.forEach(function (r) { if ((r.perms || []).indexOf('atama') >= 0) lead[r.name] = 1; });
    var act = staff.filter(function (x) { return x.active; });
    var leads = act.filter(function (x) { return !x.is_supervisor && lead[x.role_name]; }), ids = {};
    leads.forEach(function (l) { ids[l.id] = 1; });
    var h = act.filter(function (x) { return x.is_supervisor; }).map(function (a) { return '<section class="adm-sec">' + staffRow(a) + '</section>'; }).join('');
    var counted = act.filter(function (x) { return !x.is_supervisor; });
    if (roles.length) h += section('Rollere göre', roles.slice().sort(function (a, b) { return (b.perms || []).length - (a.perms || []).length; }).map(function (r) {
      var n = counted.filter(function (x) { return x.role_name === r.name; }).length;
      return '<div class="adm-rc">' + dot(r.frame) + '<span>' + esc(r.name) + '</span><b>' + n + ' kişi</b></div>';
    }).join(''), counted.length + ' yetkili');
    leads.forEach(function (l) {
      var mods = act.filter(function (x) { return x.appointed_by === l.id; });
      h += section(l.username + ' ekibi', staffRow(l) + mods.map(function (m) { return staffRow(m, true); }).join('') +
        (mods.length ? '' : '<p class="note adm-none">Henüz kimseye yetki vermedi.</p>'), mods.length + ' kişi');
    });
    var byAdmin = act.filter(function (x) { return !x.is_supervisor && !ids[x.id] && (!x.appointed_by || !ids[x.appointed_by]); });
    if (byAdmin.length) h += section('Admin tarafından seçilenler', byAdmin.map(function (x) { return staffRow(x); }).join(''), byAdmin.length + ' kişi');
    var former = staff.filter(function (x) { return !x.active; });
    if (former.length) h += section('Eski yetkililer', former.map(function (x) { return staffRow(x); }).join(''), former.length + ' kişi');
    return '<div class="adm-grid">' + h + '</div>';
  }
  // Görseller (AdminPage.kt MediaSwitches): API'den gelen resmi görseller sürüm çıkarmadan gizlenir / açılır
  function mediaHtml() {
    var rows = [['logos', 'Takım ve lig logoları', 'Gizli: takımlarda baş harfli arma'], ['photos', 'Oyuncu fotoğrafları', 'Gizli: baş harfler']];
    return '<div class="adm-narrow">' + section('Resmi görseller', rows.map(function (r) {
      var on = D.flags[r[0]];
      return '<button type="button" class="adm-tg" data-a="media" data-id="' + r[0] + '" aria-pressed="' + on + '"><span class="adm-sn"><b>' + r[1] + '</b>' +
        '<span class="' + (on ? 'note' : 'adm-red') + '">' + (on ? 'Gösteriliyor' : r[2]) + '</span></span><span class="adm-sw' + (on ? ' on' : '') + '"><i></i></span></button>';
    }).join('')) + '<p class="note">Uygulamada ve sitede sürüm çıkarmadan, birkaç dakika içinde değişir. Üyelerin profil fotoğrafları etkilenmez.</p></div>';
  }

  // ---------------------------------------------------------------- yetkili profili (ui/StaffPage.kt; yalnızca Admin)
  var P = null;
  function logRow(e, byActor) {
    var a = ACTS[e.action], verb = a ? a[0] : e.action;
    var head = (byActor ? (e.actor_name || 'Admin') + ': ' : '') + verb + (!byActor && e.target_name ? ' · ' + e.target_name : '');
    var quoted = /^yorum_/.test(e.action) || e.action === 'sikayet_temizle';
    return '<div class="adm-lr"><div class="adm-lh"><b>' + esc(head) + '</b><span class="note">' + esc(when(e.created_at)) + '</span></div>' +
      (e.detail ? '<div class="note">' + esc(quoted ? '“' + e.detail + '”' : e.detail) + '</div>' : '') +
      (e.ref ? '<div class="note">' + esc(matchName(e.ref)) + '</div>' : '') + '</div>';
  }
  function lg(uid, before, received) { return sb.rpc('admin_staff_log', { uid: uid, before_id: before || null, lim: 50, received: !!received }).then(check).then(function (r) { return r.data || []; }); }
  async function loadProfile(uid) {
    P = { uid: uid, x: null, all: null, received: [], log: [], more: false, busy: false };
    var r = await Promise.all([sb.rpc('admin_staff').then(check), lg(uid, null, true), lg(uid, null)]);
    P.all = r[0].data || []; P.x = P.all.filter(function (y) { return y.id === uid; })[0] || null; P.received = r[1]; P.log = r[2]; P.more = r[2].length === 50;
  }
  function profileHtml() {
    var h = '<p><a href="#" data-a="back" class="adm-back">‹ Yetkililer</a></p>';
    var x = P.x;
    if (!x) return h + '<p class="note">Bu yetkilinin kaydı bulunamadı.</p>';
    var sub = !x.active ? 'Artık yetkili değil' : x.is_supervisor ? 'Bütün yetkiler' :
      [x.role_name, (x.appointed_by_name || 'Admin') + ' verdi', x.appointed_at ? DAY.format(new Date(x.appointed_at)) : null].filter(Boolean).join(' · ');
    h += '<div class="adm-band"><span class="adm-ov">' + (x.is_supervisor ? 'ADMİN' : 'YETKİLİ') + '</span><div class="adm-big">' + plate(x.username, x.active ? x.frame : null, x.is_supervisor) + '</div><span>' + esc(sub) + '</span></div>';
    var c = x.counts || {}, g = [0, 0, 0, 0];
    Object.keys(c).forEach(function (k) { if (ACTS[k]) g[ACTS[k][1]] += c[k] | 0; });
    h += '<div class="adm-grid">' + section('Son 30 gün', '<div class="adm-stats">' + GROUPS.map(function (l, i) { return '<div><span>' + l + '</span><b>' + g[i] + '</b></div>'; }).join('') + '</div>' +
      '<p class="note">' + esc(['Toplam ' + (x.total | 0) + ' işlem', x.last_at ? 'son işlem ' + when(x.last_at) : null].filter(Boolean).join(' · ')) + '</p>', (x.last30 | 0) + ' işlem');
    var team = P.all.filter(function (y) { return y.active && y.appointed_by === x.id; });
    if (team.length) h += section('Ekibi', team.map(function (y) { return staffRow(y); }).join(''), team.length + ' kişi');
    if (P.received.length) h += section('Yetki geçmişi', P.received.map(function (e) { return logRow(e, true); }).join(''));
    h += '</div>' + section('İşlem geçmişi', P.log.length ? P.log.map(function (e) { return logRow(e, false); }).join('') : '<p class="note adm-none">Henüz bir işlem yapmadı.</p>');
    if (P.more) h += '<p>' + (P.busy ? '<span class="note">Yükleniyor…</span>' : '<button type="button" class="btn small ghost" data-a="older">Daha eski işlemler</button>') + '</p>';
    return h;
  }

  // ---------------------------------------------------------------- çizim
  function draw() {
    drawTabs();
    var v = el('view'), h = '';
    if (!tabs().length) { v.innerHTML = '<p class="note">Rolünde henüz bir yetki yok. Admin açabilir.</p>'; return; }
    if (!D) { v.innerHTML = '<p class="note">Yükleniyor…</p>'; return; }
    if (!SUP && !PERMS.every(function (p) { return can(p[0]); })) h += '<p class="note">Yetkilerin: ' + esc(permSummary(MY).toLocaleLowerCase('tr')) + '. Diğer işleri Admin açabilir.</p>';
    var pid = profileId();
    if (pid) { v.innerHTML = P && P.uid === pid ? profileHtml() : '<p class="note">Yükleniyor…</p>'; return; }
    h += tab === 'reports' ? reportsHtml() : tab === 'bugs' ? bugsHtml() : tab === 'members' ? membersHtml(false) : tab === 'banned' ? membersHtml(true) :
      tab === 'roles' ? rolesHtml() : tab === 'staff' ? staffHtml() : tab === 'media' ? mediaHtml() : commentsHtml();
    v.innerHTML = h;
  }
  async function refresh() {
    try { await refreshMe(); D = await load(); } catch (e) { msg(errText(e)); }
    draw();
  }
  // işlem: sunucuya yazılır, sonra bütün liste yenilenir (sayaçlar da)
  async function run(work) {
    if (busy) return; busy = true;
    try { msg(await work(), true); } catch (e) { msg(errText(e)); }
    await refresh();
    busy = false;
  }
  async function route() {
    var pid = profileId();
    draw();
    if (pid && (!P || P.uid !== pid)) {
      try { await loadProfile(pid); } catch (e) { msg(errText(e)); P = { uid: pid, x: null, all: [], received: [], log: [] }; }
      draw();
    }
  }
  window.addEventListener('hashchange', route);

  // ---------------------------------------------------------------- pencereler
  function banDialog(uid, name) {
    dialog({
      title: name + ' engellensin',
      body: '<label class="adm-f">Engel süresi (gün)<input type="text" inputmode="numeric" maxlength="5" value="7" data-days></label><p class="note">Kalıcı engel için 0 yaz</p>' +
        '<label class="adm-f">Engel sebebi (üye görür, isteğe bağlı)<input type="text" maxlength="300" placeholder="Küfürlü yorum" data-reason></label>' +
        '<p class="note">Üye şöyle görür: "… nedeniyle hesabın … engellendi."</p>',
      buttons: [{ text: 'Vazgeç' }, {
        text: 'Engelle', cls: 'danger', on: function (box) {
          var raw = box.querySelector('[data-days]').value.trim(), days = /^\d{1,5}$/.test(raw) ? parseInt(raw, 10) : NaN;
          if (isNaN(days) || days > 36500) { box.querySelector('[data-days]').classList.add('bad'); return false; }
          var reason = box.querySelector('[data-reason]').value.trim() || null;
          var until = days === 0 ? 'infinity' : new Date(Date.now() + days * 864e5).toISOString();
          run(function () { return sb.rpc('admin_set_ban', { uid: uid, until: until, reason: reason }).then(check).then(function () { return days === 0 ? 'Üye kalıcı olarak engellendi.' : 'Üye ' + days + ' gün engellendi.'; }); });
        }
      }]
    });
  }
  // yetki ver / rolünü değiştir: listeden rol (ön izlemede o rolün renginde ad, altında yetkileri); yetki verirken kullanıcı adı yazılır
  function assignDialog(m) {
    var roles = choices(), make = !m.is_admin, pick = roles.some(function (r) { return r.id === m.role_id; }) ? m.role_id : (roles[0] && roles[0].id);
    if (!roles.length) { dialog({ title: 'Yetki ver', body: 'Önce Roller sekmesinden bir rol ekle.', buttons: [{ text: 'Kapat' }] }); return; }
    dialog({
      title: make ? 'Yetki ver' : 'Rolünü değiştir',
      body: '<p>' + esc(m.username) + ' için bir rol seç:</p>' + roles.map(function (r) {
        return '<label class="adm-pick"><input type="radio" name="adm-role" value="' + r.id + '"' + (r.id === pick ? ' checked' : '') + '><span>' +
          plate(m.username, r.frame, false) + '<b>' + esc(r.name) + '</b><span class="note">' + esc(permSummary(r.perms)) + '</span></span></label>';
      }).join('') + (make ? typedField(m.username) : ''),
      buttons: [{ text: 'Vazgeç' }, {
        text: make ? 'Yetki ver' : 'Kaydet', on: function (box) {
          var sel = box.querySelector('input[name="adm-role"]:checked'), rid = sel ? +sel.value : null;
          if (!rid || (!make && rid === m.role_id)) return false;
          if (make && !typedOk(box, m.username)) return false;
          run(function () { return sb.rpc('admin_set_role', { uid: m.id, rid: rid }).then(check).then(function () { return make ? 'Üyeye yetki verildi.' : 'Rolü değiştirildi.'; }); });
        }
      }]
    });
  }
  function removeDialog(m) {
    dialog({
      title: 'Yetkisini kaldır',
      body: '<p>' + esc(m.username + ' artık bu paneli kullanamayacak; adındaki çerçeve de kalkar.') + '</p>' + typedField(m.username),
      buttons: [{ text: 'Vazgeç' }, {
        text: 'Kaldır', cls: 'danger', on: function (box) {
          if (!typedOk(box, m.username)) return false;
          run(function () { return sb.rpc('admin_set_role', { uid: m.id, rid: null }).then(check).then(function () { return 'Yetkisi kaldırıldı.'; }); });
        }
      }]
    });
  }
  // rol ekle / düzenle: ad, renk (ön izlemeli), yetkiler, Supervisor verebilir mi; kullanılmayan rol silinebilir
  function roleDialog(r) {
    var frame = r ? r.frame : 'safir';
    var toggle = function (key, label, note, on) {
      return '<button type="button" class="adm-tg" data-k="' + key + '" aria-pressed="' + (on ? 'true' : 'false') + '"><span class="adm-sn"><span>' + esc(label) + '</span>' +
        (note ? '<span class="note">' + esc(note) + '</span>' : '') + '</span><span class="adm-sw' + (on ? ' on' : '') + '"><i></i></span></button>';
    };
    var close = dialog({
      title: r ? 'Rolü düzenle' : 'Yeni rol',
      body: '<label class="adm-f">Rolün adı<input type="text" maxlength="30" placeholder="Moderatör" value="' + esc(r ? r.name : '') + '" data-name></label>' +
        '<p class="note">Forumda üye kartında görünür</p><div class="adm-cap">RENGİ</div><div class="adm-sws">' +
        ROLE_FRAMES.map(function (f) { var x = FRAMES[f]; return '<button type="button" class="adm-swc' + (f === frame ? ' on' : '') + '" data-f="' + f + '" title="' + x[0] + '" aria-label="' + x[0] + '" style="background:linear-gradient(135deg,' + x[1] + ',' + x[2] + ')"></button>'; }).join('') +
        '</div><div class="adm-prev"></div><div class="adm-cap">YETKİLER</div>' +
        PERMS.map(function (p) { return toggle(p[0], p[1], p[2], r ? (r.perms || []).indexOf(p[0]) >= 0 : (p[0] === 'gizle' || p[0] === 'sil')); }).join('') +
        '<div class="adm-cap">KİM VEREBİLİR</div>' + toggle('_assign', 'Supervisor bu rolü verebilir', 'kapalıysa yalnızca Admin verir', !!(r && r.assignable)) +
        (r ? (r.members > 0 ? '<p class="note">Bu rolde ' + r.members + ' kişi var; silmek için önce rollerini değiştir.</p>' : '<p><button type="button" class="btn small danger" data-del>Rolü sil</button></p>') : ''),
      buttons: [{ text: 'Vazgeç' }, {
        text: 'Kaydet', on: function (box) {
          var nm = box.querySelector('[data-name]'), name = nm.value.trim();
          if (name.length < 2) { nm.classList.add('bad'); return false; }
          var perms = [], assign = false;
          box.querySelectorAll('.adm-tg').forEach(function (b) {
            var on = b.getAttribute('aria-pressed') === 'true', k = b.getAttribute('data-k');
            if (k === '_assign') assign = on; else if (on) perms.push(k);
          });
          run(function () {
            return sb.rpc('admin_save_role', { rid: r ? r.id : null, rname: name, rframe: frame, rperms: perms, rassign: assign }).then(check)
              .then(function () { return r ? 'Rol kaydedildi.' : 'Rol eklendi.'; });
          });
        }
      }],
      mount: function (box) {
        var prev = box.querySelector('.adm-prev'), nm = box.querySelector('[data-name]');
        function paint() { prev.innerHTML = plate(nm.value.trim() || 'Örnek ad', frame, false); }
        nm.addEventListener('input', function () { nm.classList.remove('bad'); paint(); });
        box.addEventListener('click', function (e) {
          var f = e.target.closest('[data-f]');
          if (f) { frame = f.getAttribute('data-f'); box.querySelectorAll('[data-f]').forEach(function (b) { b.classList.toggle('on', b === f); }); paint(); return; }
          var tg = e.target.closest('.adm-tg');
          if (tg) { var on = tg.getAttribute('aria-pressed') !== 'true'; tg.setAttribute('aria-pressed', on ? 'true' : 'false'); tg.querySelector('.adm-sw').classList.toggle('on', on); return; }
          if (e.target.closest('[data-del]')) {
            close();
            confirmThen('"' + r.name + '" rolü silinsin mi?', function () { return sb.rpc('admin_delete_role', { rid: r.id }).then(check).then(function () { return 'Rol silindi.'; }); });
          }
        });
        paint();
      }
    });
  }

  // ---------------------------------------------------------------- işlemler
  function member(uid) { return D && D.members.filter(function (x) { return x.id === uid; })[0]; }
  var A = {
    hide: function (id, v) {
      v = v === 'true';
      run(async function () {
        if (!v) check(await sb.from('comment_reports').delete().eq('comment_id', id));
        check(await sb.from('comments').update({ hidden: v }).eq('id', id));
        return v ? 'Yorum gizlendi.' : 'Yorum yeniden görünür (şikâyetleri de temizlendi).';
      });
    },
    delc: function (id) { confirmThen('Yorum (ve yanıtları) silinsin mi?', async function () { check(await sb.from('comments').delete().eq('id', id)); return 'Yorum silindi.'; }); },
    clr: function (id) {
      run(async function () {
        check(await sb.from('comment_reports').delete().eq('comment_id', id));
        check(await sb.from('comments').update({ hidden: false }).eq('id', id));
        return 'Şikâyetler temizlendi, yorum yeniden görünür.';
      });
    },
    avatar: function (uid) { confirmThen('Üyenin profil fotoğrafı kaldırılsın mı?', async function () { check(await sb.rpc('admin_clear_avatar', { uid: uid })); return 'Profil fotoğrafı kaldırıldı.'; }); },
    rename: function (uid, name) {
      confirmThen((name || 'Üyenin') + ' adı "uye123456" biçiminde yeni bir adla değiştirilsin mi? Yorumlarındaki ad da değişir.', async function () {
        var r = check(await sb.rpc('admin_reset_username', { uid: uid })); return 'Yeni adı: ' + r.data;
      });
    },
    ban: function (uid, name) { if (uid === me) return msg('Kendini engelleyemezsin.'); banDialog(uid, name || ''); },
    unban: function (uid) { run(async function () { check(await sb.rpc('admin_set_ban', { uid: uid, until: null })); return 'Engel kaldırıldı.'; }); },
    assign: function (uid) { var m = member(uid); if (m) assignDialog(m); },
    unassign: function (uid) { var m = member(uid); if (m) removeDialog(m); },
    role: function (id) { roleDialog(id === '' || id == null ? null : (D.roles.filter(function (x) { return x.id === id; })[0] || null)); },
    // görsel anahtarı: sunucuya yazılır, bu tarayıcı hemen uyar (MEDIA.set sayfayı yeniler), uygulama birkaç dakikada
    media: function (k) {
      var on = !D.flags[k];
      run(async function () {
        check(await sb.rpc('admin_set_flag', { k: k, v: on }));
        setTimeout(function () { if (window.MEDIA) MEDIA.set(); }, 1200);
        return (k === 'logos' ? 'Takım ve lig logoları' : 'Oyuncu fotoğrafları') + (on ? ' açıldı.' : ' gizlendi.');
      });
    },
    delb: function (id) {
      confirmThen('Bildirim (ve fotoğrafları) silinsin mi?', async function () {
        var r = check(await sb.from('bug_reports').select('attachments').eq('id', id).single()), at = (r.data && r.data.attachments) || [];
        if (at.length) { var rm = await sb.storage.from(BUCKET).remove(at); if (rm.error) throw new Error('Fotoğraflar silinemedi, bildirim silinmedi'); }
        check(await sb.from('bug_reports').delete().eq('id', id));
        return 'Bildirim silindi.';
      });
    },
    back: function () { location.hash = ''; tab = 'staff'; draw(); },
    older: async function () {
      if (!P || P.busy || !P.log.length) return;
      P.busy = true; draw();
      try { var n = await lg(P.uid, P.log[P.log.length - 1].id); P.log = P.log.concat(n); P.more = n.length === 50; } catch (e) {}
      P.busy = false; draw();
    }
  };
  el('view').addEventListener('click', function (e) {
    var b = e.target.closest('[data-a]'); if (!b) return;
    e.preventDefault();
    var a = b.getAttribute('data-a'), id = b.getAttribute('data-id'), v = b.getAttribute('data-v');
    if (A[a]) A[a](/^\d+$/.test(id || '') ? +id : id, v);
  });
  el('view').addEventListener('change', function (e) {
    var s = e.target.closest('[data-status]'), n = e.target.closest('[data-note]');
    if (s) { var id = +s.getAttribute('data-status'), v = s.value; run(async function () { check(await sb.from('bug_reports').update({ status: v }).eq('id', id)); return 'Durum güncellendi.'; }); }
    if (n) { var nid = +n.getAttribute('data-note'), t = n.value.trim(); run(async function () { check(await sb.from('bug_reports').update({ admin_note: t || null }).eq('id', nid)); return 'Not kaydedildi.'; }); }
  });
  el('tabs').addEventListener('click', function (e) {
    var b = e.target.closest('[data-t]'); if (!b) return;
    tab = b.getAttribute('data-t');
    if (location.hash) history.replaceState(null, '', location.pathname + location.search);
    draw();
  });
  // geri sayım saniyede bir; süresi dolan engel için liste bir kez yenilenir
  var expired = {};
  setInterval(function () {
    var now = Date.now();
    document.querySelectorAll('.adm-cd').forEach(function (c) {
      var u = +c.getAttribute('data-until'), t = left(u - now);
      if (c.textContent !== t) c.textContent = t;
      if (u <= now && !expired[u]) { expired[u] = 1; if (!busy) refresh(); }
    });
  }, 1000);

  // ---------------------------------------------------------------- oturum
  // rolün yetkileri (admin_me); sunucuda yoksa (v51 öncesi) yönetici her şeye yetkili, Admin admin_role ile anlaşılır
  async function refreshMe() {
    var r = await sb.rpc('admin_me');
    if (!r.error && r.data && typeof r.data === 'object') { SUP = !!r.data.supervisor; MY = Array.isArray(r.data.perms) ? r.data.perms : []; return; }
    if (r.error && !/admin_me|PGRST202|404/i.test((r.error.code || '') + ' ' + (r.error.message || ''))) return;
    var q = await sb.rpc('admin_role');
    SUP = !q.error && q.data === 'supervisor';
    MY = PERMS.map(function (p) { return p[0]; });
  }
  el('f-login').onsubmit = async function (e) {
    e.preventDefault();
    var r = await sb.auth.signInWithPassword({ email: el('l-email').value.trim().toLowerCase(), password: el('l-pw').value });
    if (r.error) return msg(S.tr(r.error));
    start();
  };
  async function start() {
    var s = (await sb.auth.getSession()).data.session;
    show('loading', false);
    if (!s) { show('f-login', true); return; }
    show('f-login', false);
    me = s.user.id;
    var a = await sb.rpc('is_admin');
    try { localStorage.setItem('santra-admin', a.data === true ? '1' : '0'); } catch (x) {}
    if (window.SANTRA_NAV) SANTRA_NAV();
    if (a.data !== true) { show('denied', true); return; }
    await refreshMe();
    show('panel', true);
    draw();
    await refresh();
    route();
  }
  start();
})();
