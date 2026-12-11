/* Santra Live mobil site: yönetim paneli (ui/AdminPage.kt, ui/StaffPage.kt, data/Admin.kt; masaüstü admin.html ile aynı işlemler).
   Yalnızca yetkiliye: menü → AYARLAR → Yönetim paneli. Şikâyetler, istek / öneri / hatalar, üyeler, engelli üyeler,
   son yorumlar; Admin'de Roller ve Yetkililer (ekipler, yetkili profili: işlem geçmişi). Sekmeler ve düğmeler rolün
   yetkilerine göre (supabase/roles_v51.sql); yetkiyi sunucu da denetler. Kodda isSupervisor = en üst hesap "Admin". */
(function () {
  'use strict';
  var BUCKET = 'hata-ekleri';
  var STATUSES = ['yeni', 'inceleniyor', 'çözüldü', 'kapandı'];
  function canComments() { return M.can('gizle') || M.can('sil') || M.can('engel'); }
  // sekmeler (AdminPage.kt AdminTab / AdminScope.tabs aynı sıra ve koşullar)
  var TABDEFS = [
    ['reports', 'Şikâyetler', function () { return canComments() || M.can('ad') || M.can('foto'); }],
    ['bugs', 'İstek, öneri ve hatalar', function () { return M.can('istek'); }],
    ['members', 'Üyeler', function () { return M.can('uyeler') || M.can('atama'); }],
    ['banned', 'Engelli üyeler', function () { return M.can('engel') || M.can('uyeler'); }],
    ['comments', 'Son yorumlar', canComments],
    ['roles', 'Roller', function () { return M.isSupervisor; }],
    ['staff', 'Yetkililer', function () { return M.isSupervisor; }],
    ['media', 'Görseller', function () { return M.isSupervisor; }],
  ];
  function visibleTabs() { return TABDEFS.filter(function (t) { return t[2](); }); }
  // işlem kaydı (data/Admin.kt AdminAction aynı): anahtar → [fiil, kutucuk grubu]
  var ACTS = {
    yorum_gizle: ['Yorumu gizledi', 0], yorum_goster: ['Yorumu yeniden gösterdi', 0], yorum_sil: ['Yorumu sildi', 0], sikayet_temizle: ['Şikâyetleri temizledi', 0],
    engel: ['Engelledi', 1], engel_kaldir: ['Engelini kaldırdı', 1], ad_degistir: ['Adını değiştirdi', 1], foto_kaldir: ['Profil fotoğrafını kaldırdı', 1],
    yetki_ver: ['Yetki verdi', 2], rol_degistir: ['Rolünü değiştirdi', 2], yetki_kaldir: ['Yetkisini kaldırdı', 2],
    istek_durum: ['Bildirimin durumunu değiştirdi', 3], istek_not: ['Bildirime not yazdı', 3], istek_sil: ['Bildirimi sildi', 3],
    rol_ekle: ['Rol ekledi', 2], rol_duzenle: ['Rolü düzenledi', 2], rol_sil: ['Rolü sildi', 2],
    gorsel_ac: ['Görselleri açtı', 2], gorsel_kapat: ['Görselleri kapattı', 2],
  };
  var GROUPS = ['Yorum işlemi', 'Üye işlemi', 'Yetki işlemi', 'İstek işlemi'];
  var TIME = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Istanbul' });
  var DAY = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Istanbul' });
  var swept = false;

  function sb() { return M.sb(); }
  function t(iso) { if (!iso) return ''; var d = new Date(iso); return isNaN(d) ? '' : TIME.format(d); }
  function day(iso) { var d = new Date(iso); return isNaN(d) ? '' : DAY.format(d); }
  function permanent(iso) { return /^infinity/.test(String(iso)) || new Date(iso).getFullYear() > 9000; }
  function errText(e) { return window.SANTRA && SANTRA.tr ? SANTRA.tr(e) : (e && e.message) || 'Bir hata oluştu'; }
  function check(r) { if (r && r.error) throw r.error; return r; }
  function matchName(k) { var p = String(k || '').split('|'); if (p[0] === 'tribun' && p[1]) return M.team(String(k).slice(7)) + ' Tribünü'; return p.length >= 4 ? p[2] + ' - ' + p[3] + ' (' + p[0] + ')' : String(k || ''); }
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
  // yalnızca yetkili olunan bölümler istenir (diğerlerini sunucu zaten vermez)
  function load() {
    var c = sb(), none = Promise.resolve({ data: [] });
    return Promise.all([
      canComments() || M.can('ad') || M.can('foto') ? c.rpc('admin_reported_comments').then(check) : none,
      M.can('istek') ? c.from('bug_reports').select('*').order('created_at', { ascending: false }).limit(300).then(check).then(function (r) { return maintain(r.data || []); }) : Promise.resolve([]),
      c.rpc('admin_members').then(check),
      canComments() ? c.from('comments').select('id,user_id,username,body,match_key,hidden,created_at,parent_id').order('created_at', { ascending: false }).limit(150).then(check) : none,
      // roles_v51.sql uygulanmadan önce bu fonksiyonlar yok: panelin geri kalanı yine açılır
      M.can('atama') ? c.rpc('admin_roles_list').then(check).catch(function () { return { data: [] }; }) : none,
      M.isSupervisor ? c.rpc('admin_staff').then(check).catch(function () { return { data: [] }; }) : none,
      // görsel anahtarları (supabase/media_v52.sql; yoksa açık sayılır)
      M.isSupervisor ? c.from('app_flags').select('key,enabled').then(check).catch(function () { return { data: [] }; }) : none,
    ]).then(function (rs) {
      var bugs = rs[1], paths = [];
      bugs.forEach(function (b) { (b.attachments || []).forEach(function (p) { paths.push(p); }); });
      var photos = paths.length ? c.storage.from(BUCKET).createSignedUrls(paths, 3600).then(function (s) {
        var m = {}; (s.data || []).forEach(function (o) { if (o.signedUrl) m[o.path] = o.signedUrl; }); return m;
      }, function () { return {}; }) : Promise.resolve({});
      // şikâyet edilen üyelerin seviye / fotoğrafı (kartta fotoğraf, "Fotoğrafı kaldır")
      var authors = M.memberStats((rs[0].data || []).map(function (x) { return x.user_id; }), true).catch(function () { return {}; });
      return Promise.all([photos, authors]).then(function (x) {
        return { reports: rs[0].data || [], bugs: bugs, members: rs[2].data || [], comments: rs[3].data || [], photos: x[0], authors: x[1] || {},
          roles: rs[4].data || [], staff: rs[5].data || [], flags: flagsOf(rs[6].data) };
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
   * Oturumdaki yetkili bu üyeye işlem yapabilir mi (Admin.canTouch, sunucuda admin_can_touch):
   * Admin herkese (kendisi hariç), diğer yetkililer yalnızca yetkili olmayan üyelere.
   */
  function canTouch(uid, me, staff, sup) { return uid !== me && !sup && (M.isSupervisor || !staff); }
  function reportCard(c, me, authors) {
    var st = (authors || {})[c.user_id], why = c.reasons || [];
    // yönetici, yöneticilerin ve Supervisor'ın yorumlarına / hesabına dokunamaz (Supervisor dokunur)
    var touch = canTouch(c.user_id, me, c.author_admin, c.author_supervisor);
    // gizleme / şikâyet temizleme kendi yorumunda da yalnızca Admin'e (sunucuda yetkili yorumuna yalnızca Admin)
    var own = c.user_id === me, hide = (touch || (own && M.isSupervisor)) && M.can('gizle'), acts = '';
    if (hide) acts += chip(c.hidden ? 'Göster' : 'Gizle', 'hide', c.id, { v: !c.hidden });
    if (own || (touch && M.can('sil'))) acts += chip('Sil', 'delc', c.id, { danger: true });
    if (hide) acts += chip('Şikâyetleri temizle', 'clr', c.id);
    // uygunsuz profil fotoğrafı / ad şikâyetleri (forum_v47.sql admin_clear_avatar / admin_reset_username)
    if (touch && M.can('foto') && why.indexOf('Uygunsuz profil fotoğrafı') >= 0 && st && st.avatar) acts += chip('Fotoğrafı kaldır', 'avatar', c.user_id);
    if (touch && M.can('ad') && why.indexOf('Uygunsuz ad') >= 0) acts += chip('Adı değiştir', 'rename', c.user_id, { v: c.username });
    if (touch && M.can('engel')) acts += c.banned ? chip('Engeli kaldır', 'unban', c.user_id) : chip('Üyeyi engelle', 'ban', c.user_id, { danger: true, v: c.username });
    return M.card('<div class="ad-c"><div class="ad-who">' + M.avatar(c.username, st || null, 40) + '<div class="f1"><div class="t-ts w7 ell">' + M.esc(c.username) + '</div>' + meta(matchName(c.match_key) + ' · ' + t(c.created_at)) + '</div></div>' +
      '<div class="t-bm ad-body">' + M.esc(c.body) + '</div>' +
      '<div class="ad-row">' + pill(c.report_count + ' şikâyet', -1) + (c.reasons || []).filter(Boolean).map(function (r) { return pill(r); }).join('') +
      (c.hidden ? pill('Gizli', -1) : pill('Görünür', 1)) + (c.banned ? pill('Üye engelli', -1) : '') + '</div>' +
      (acts ? '<div class="ad-acts">' + acts + '</div>' : '') + '</div>');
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
  /**
   * Yetki ver / rolünü değiştir / yetkisini kaldır (AdminScope.canAssign, sunucuda admin_set_role): Admin herkese
   * (kendisi hariç); "atama" yetkili (Supervisor) yalnızca engelsiz üyelere ve kendi atadığı moderatörlere.
   */
  function canAssign(m, me, roles) {
    if (m.id === me || m.is_supervisor) return false;
    if (M.isSupervisor) return true;
    if (!M.can('atama') || !roles.some(function (r) { return r.assignable; })) return false;
    if (m.banned_until && new Date(m.banned_until).getTime() > Date.now()) return false;
    if (m.is_admin) return m.appointed_by === me && roles.some(function (r) { return r.id === m.role_id && r.assignable; });
    return true;
  }
  function memberCard(m, me, roles) {
    var st = [m.confirmed ? pill('onaylı', 1) : pill('onaysız'), pill(m.comment_count + ' yorum')];
    if (m.banned_until) st.push(pill('Engelli · ' + (permanent(m.banned_until) ? 'kalıcı' : day(m.banned_until) + ' tarihine kadar'), -1));
    if (m.delete_scheduled_for) st.push(pill(day(m.delete_scheduled_for) + ' silinecek', -1));
    var acts = '';
    if (canTouch(m.id, me, m.is_admin, m.is_supervisor) && M.can('engel')) acts = m.banned_until ? chip('Engeli kaldır', 'unban', m.id) : chip('Engelle', 'ban', m.id, { danger: true, v: m.username });
    // yetki işlemi göze batmasın, yanlışlıkla basılmasın: ⋮ menüsünde (onayda kullanıcı adı yazılır)
    var more = canAssign(m, me, roles) ? '<button type="button" class="ad-more" aria-label="Diğer işlemler" data-a="more" data-id="' + M.esc(m.id) + '">' + M.icon('more', 20) + '</button>' : '';
    var dates = [m.created_at ? 'Kayıt ' + t(m.created_at) : null, m.last_sign_in ? 'son giriş ' + t(m.last_sign_in) : null].filter(Boolean).join(' · ');
    // Admin taçlı Altın, yetkili rolünün renginde kalkanlı rozet; yanında rolünün adı (Admin'de yok: rozeti yeter)
    var plate = M.namePlate(m.username, m.frame || (m.is_supervisor ? 'altin' : null), m.is_supervisor, 't-ts w7');
    return M.card('<div class="ad-c"><div class="ad-top">' + plate + (m.is_admin && !m.is_supervisor ? pill(m.role_name || 'yetkili', 1) : '') + (m.id === me ? pill('sen') : '') + '<span class="f1"></span>' + more + '</div>' +
      (m.email ? meta(m.email) : '') + (dates ? meta(dates) : '') + '<div class="ad-row">' + st.join('') + '</div>' +
      (m.banned_until && !permanent(m.banned_until) ? '<div class="t-bs w6 c-err ad-cd" data-until="' + new Date(m.banned_until).getTime() + '">' + left(new Date(m.banned_until).getTime() - Date.now()) + '</div>' : '') +
      (m.ban_reason && m.banned_until ? meta('Sebep: ' + m.ban_reason) : '') + (acts ? '<div class="ad-acts">' + acts + '</div>' : '') + '</div>');
  }
  function commentCard(c, me, members) {
    var a = null;
    (members || []).some(function (m) { if (m.id === c.user_id) { a = m; return true; } return false; });
    // yetkililerin ve Admin'in yorumlarına yalnızca Admin dokunur (kendi yorumu hariç)
    var touch = c.user_id === me || !a || canTouch(c.user_id, me, a.is_admin, a.is_supervisor);
    var acts = touch ? (M.can('gizle') && (c.user_id !== me || M.isSupervisor) ? chip(c.hidden ? 'Göster' : 'Gizle', 'hide', c.id, { v: !c.hidden }) : '') + (M.can('sil') ? chip('Sil', 'delc', c.id, { danger: true }) : '') : '';
    return M.card('<div class="ad-c"><div class="ad-top"><span class="t-ts w7 ell">' + M.esc(c.username) + '</span>' + (c.parent_id != null ? pill('yanıt') : '') +
      (c.hidden ? pill('Gizli', -1) : pill('Görünür', 1)) + '</div>' + meta(matchName(c.match_key) + ' · ' + t(c.created_at)) +
      '<div class="t-bm ad-body">' + M.esc(c.body) + '</div>' + (acts ? '<div class="ad-acts">' + acts + '</div>' : '') + '</div>');
  }

  // ---------------------------------------------------------------- roller ve yetkililer (AdminPage.kt RolesTable / StaffTeams)
  function frameDot(f, size) {
    var x = M.FRAMES[f]; if (!x) return '';
    return '<span class="ad-dot2" style="width:' + size + 'px;height:' + size + 'px;background:linear-gradient(135deg,' + x[1] + ',' + x[2] + ');color:' + x[3] + '">' + M.SHIELD + '</span>';
  }
  // satırlarda yetkiler, sütunlarda roller (dokununca düzenlenir); kaç kişide olduğu Yetkililer sekmesinde, Supervisor'ın verip veremeyeceği rol penceresinde
  function rolesTable(roles) {
    var tick = function (on) { return on ? '<span class="ad-ok">✓</span>' : '<span class="ad-no">—</span>'; };
    var h = '<div class="ad-lock t-ls c-var">🔒 Bu tabloyu yalnızca Admin görür</div>';
    if (!roles.length) return M.card('<div class="ad-c">' + h + '<div class="t-bm c-var">Henüz rol yok.</div></div>');
    h += '<div class="ad-rt"><table><thead><tr><th class="ad-rk"><span class="ad-cap">YETKİ</span></th>' + roles.map(function (r) {
      return '<th><button type="button" data-a="role" data-id="' + r.id + '">' + frameDot(r.frame, 26) + '<span>' + M.esc(r.name) + '</span></button></th>';
    }).join('') + '</tr></thead><tbody>';
    M.PERMS.forEach(function (p) {
      h += '<tr><td class="ad-rk">' + M.esc(p[1]) + '</td>' + roles.map(function (r) { return '<td>' + tick((r.perms || []).indexOf(p[0]) >= 0) + '</td>'; }).join('') + '</tr>';
    });
    return M.card('<div class="ad-c">' + h + '</tbody></table></div></div>') +
      '<button type="button" class="ad-new" data-a="role" data-id="">+ Yeni rol</button>';
  }
  // yetkili satırı: rozetli ad, altında rolü (kimin verdiği yalnızca profilde), sağda son 30 günün işlem sayısı
  function staffRow(x, indent) {
    var frame = x.active ? x.frame : null, sub = !x.active ? 'eski yetkili' : x.is_supervisor ? '' : (x.role_name || '');
    return '<a class="ad-sr' + (indent ? ' in' : '') + '" href="' + M.href('yetkili', x.id, x.username) + '"><span class="f1 col">' +
      M.namePlate(x.username, frame, x.is_supervisor, 't-ll w7') + (sub ? '<span class="t-bs c-var ell">' + M.esc(sub) + '</span>' : '') + '</span>' +
      '<span class="ad-n"><b>' + (x.last30 | 0) + '</b><span>işlem / 30 gün</span></span><span class="ad-chev">›</span></a>';
  }
  function flagsOf(rows) { var f = { logos: true, photos: true }; (rows || []).forEach(function (x) { if (x.key in f) f[x.key] = x.enabled !== false; }); return f; }
  // Görseller sekmesi (AdminPage.kt MediaSwitches): API'den gelen resmi görseller sürüm çıkarmadan gizlenir / açılır
  function mediaSwitches(f) {
    var sw = function (on) { return '<span class="ad-tsw' + (on ? ' on' : '') + '"><i></i></span>'; };
    var rows = [['logos', 'Takım ve lig logoları', 'Gizli: takımlarda baş harfli arma'], ['photos', 'Oyuncu fotoğrafları', 'Gizli: baş harfler']];
    return M.section('Resmi görseller', rows.map(function (r, i) {
      var on = f[r[0]];
      return (i ? '<div class="ad-hr"></div>' : '') + '<button type="button" class="ad-tg ad-mr" data-a="media" data-id="' + r[0] + '" aria-pressed="' + on + '"><span class="col f1"><span class="t-bl w6">' + r[1] + '</span>' +
        '<span class="t-bs ' + (on ? 'c-var' : 'c-err') + '">' + (on ? 'Gösteriliyor' : r[2]) + '</span></span>' + sw(on) + '</button>';
    }).join(''), { pad: 6, flush: true }) + M.infoCard('Uygulamada ve sitede sürüm çıkarmadan, birkaç dakika içinde değişir. Üyelerin profil fotoğrafları etkilenmez.');
  }
  // ekipler: Admin, her Supervisor ("atama" yetkili rol) kendi kartında moderatörleriyle, Admin tarafından seçilenler, eski yetkililer
  function staffTeams(staff, roles) {
    if (!staff.length) return M.infoCard('Henüz yetkili yok.');
    var lead = {}; roles.forEach(function (r) { if ((r.perms || []).indexOf('atama') >= 0) lead[r.name] = 1; });
    var act = staff.filter(function (x) { return x.active; });
    var leads = act.filter(function (x) { return !x.is_supervisor && lead[x.role_name]; }), ids = {};
    leads.forEach(function (l) { ids[l.id] = 1; });
    var h = act.filter(function (x) { return x.is_supervisor; }).map(function (a) { return M.card(staffRow(a)); }).join('');
    // rollere göre kaç kişi (en yetkili rol başta); Admin tek kişi, sayılmaz
    var counted = act.filter(function (x) { return !x.is_supervisor; });
    if (roles.length) h += M.section('Rollere göre', roles.slice().sort(function (a, b) { return (b.perms || []).length - (a.perms || []).length; }).map(function (r, i) {
      var n = counted.filter(function (x) { return x.role_name === r.name; }).length;
      return (i ? '<div class="ad-hr"></div>' : '') + '<div class="ad-rc">' + frameDot(r.frame, 22) + '<span class="f1 t-bm w6 ell">' + M.esc(r.name) + '</span><b class="t-bm">' + n + ' kişi</b></div>';
    }).join(''), { pad: 6, trailing: counted.length + ' yetkili', flush: true });
    leads.forEach(function (l) {
      var mods = act.filter(function (x) { return x.appointed_by === l.id; });
      h += M.section(l.username + ' ekibi', staffRow(l) + mods.map(function (m) { return '<div class="ad-hr"></div>' + staffRow(m, true); }).join('') +
        (mods.length ? '' : '<div class="t-bs c-var ad-none">Henüz kimseye yetki vermedi.</div>'), { pad: 6, trailing: mods.length + ' kişi', flush: true });
    });
    var byAdmin = act.filter(function (x) { return !x.is_supervisor && !ids[x.id] && (!x.appointed_by || !ids[x.appointed_by]); });
    if (byAdmin.length) h += M.section("Admin tarafından seçilenler", byAdmin.map(function (x, i) { return (i ? '<div class="ad-hr"></div>' : '') + staffRow(x); }).join(''), { pad: 6, trailing: byAdmin.length + ' kişi', flush: true });
    var former = staff.filter(function (x) { return !x.active; });
    if (former.length) h += M.section('Eski yetkililer', former.map(function (x, i) { return (i ? '<div class="ad-hr"></div>' : '') + staffRow(x); }).join(''), { pad: 6, trailing: former.length + ' kişi', flush: true });
    return h;
  }
  // yetki ver / rolünü değiştir: listeden rol (rolün adı kendi renginde rozetle, altında yetkileri); yetki verirken kullanıcı adı yazılır
  function assignDialog(m, roles, run) {
    var make = !m.is_admin, pick = roles.some(function (r) { return r.id === m.role_id; }) ? m.role_id : (roles[0] && roles[0].id);
    if (!roles.length) { M.dialog({ title: 'Yetki ver', body: 'Önce Roller sekmesinden bir rol ekle.', buttons: [{ text: 'Kapat' }] }); return; }
    var body = '<div style="margin-bottom:8px">' + M.esc(m.username) + ' için bir rol seç:</div>' + roles.map(function (r) {
      return '<label class="ad-pick"><input type="radio" name="ad-role" value="' + r.id + '"' + (r.id === pick ? ' checked' : '') + '><span class="col f1">' +
        M.namePlate(r.name, r.frame, false, 't-ll w7') + '<span class="t-bs c-var" style="margin-top:6px">' + M.esc(M.permSummary(r.perms)) + '</span></span></label>';
    }).join('') + (make ? '<label class="ad-field" style="margin-top:8px"><span class="t-ls c-var">Onaylamak için kullanıcı adını yaz</span><input type="text" maxlength="40" autocomplete="off" autocapitalize="none" spellcheck="false" placeholder="' + M.esc(m.username) + '" data-typed></label>' : '');
    M.dialog({
      title: make ? 'Yetki ver' : 'Rolünü değiştir', body: body,
      buttons: [{ text: 'Vazgeç' }, {
        text: make ? 'Yetki ver' : 'Kaydet', on: function () {
          var box = M.$('.m-dlg'), sel = M.$('input[name="ad-role"]:checked', box), rid = sel ? +sel.value : null, inp = M.$('[data-typed]', box);
          if (!rid || (!make && rid === m.role_id)) return false;
          if (make && (!inp || inp.value.trim() !== m.username)) { if (inp) inp.classList.add('bad'); return false; }
          run(function () { return sb().rpc('admin_set_role', { uid: m.id, rid: rid }).then(check).then(function () { M.dropStats(m.id); return make ? 'Üyeye yetki verildi.' : 'Rolü değiştirildi.'; }); });
        },
      }],
      mount: function (box) { var inp = M.$('[data-typed]', box); if (inp) inp.addEventListener('input', function () { inp.classList.remove('bad'); }); },
    });
  }
  // yetkisini kaldırma: kullanıcı adı aynen yazılmadan onaylanamaz
  function removeDialog(m, run) {
    M.dialog({
      title: 'Yetkisini kaldır',
      body: '<div style="margin-bottom:12px">' + M.esc(m.username + ' artık bu paneli kullanamayacak; adındaki çerçeve de kalkar.') + '</div>' +
        '<label class="ad-field"><span class="t-ls c-var">Onaylamak için kullanıcı adını yaz</span><input type="text" maxlength="40" autocomplete="off" autocapitalize="none" spellcheck="false" placeholder="' + M.esc(m.username) + '" data-typed></label>',
      buttons: [{ text: 'Vazgeç' }, {
        text: 'Kaldır', cls: 'txt c-err', on: function () {
          var inp = M.$('.m-dlg [data-typed]');
          if (!inp || inp.value.trim() !== m.username) { if (inp) inp.classList.add('bad'); return false; }
          run(function () { return sb().rpc('admin_set_role', { uid: m.id, rid: null }).then(check).then(function () { M.dropStats(m.id); return 'Yetkisi kaldırıldı.'; }); });
        },
      }],
      mount: function (box) { var inp = M.$('[data-typed]', box); if (inp) inp.addEventListener('input', function () { inp.classList.remove('bad'); }); },
    });
  }
  // rol ekle / düzenle: ad, renk (ön izlemeli), yetkiler, Supervisor verebilir mi; kullanılmayan rol silinebilir
  function roleDialog(r, run, confirmThen) {
    var frame = r ? r.frame : 'safir';
    var sw = function (on) { return '<span class="ad-tsw' + (on ? ' on' : '') + '"><i></i></span>'; };
    var toggle = function (key, label, note, on) {
      return '<button type="button" class="ad-tg" data-k="' + key + '" aria-pressed="' + (on ? 'true' : 'false') + '"><span class="col f1"><span class="t-bm">' + M.esc(label) + '</span>' +
        (note ? '<span class="t-ls c-var">' + M.esc(note) + '</span>' : '') + '</span>' + sw(on) + '</button>';
    };
    var body = '<label class="ad-field"><span class="t-ls c-var">Rolün adı</span><input type="text" maxlength="30" placeholder="Moderatör" value="' + M.esc(r ? r.name : '') + '" data-name>' +
      '<span class="t-bs c-var">Forumda üye kartında görünür</span></label><div class="ad-cap">RENGİ</div><div class="ad-sws">' +
      M.ROLE_FRAMES.map(function (f) { var x = M.FRAMES[f]; return '<button type="button" class="ad-swc' + (f === frame ? ' on' : '') + '" data-f="' + f + '" aria-label="' + x[0] + '" style="background:linear-gradient(135deg,' + x[1] + ',' + x[2] + ')"></button>'; }).join('') +
      '</div><div class="ad-prev"></div><div class="ad-cap">YETKİLER</div>' +
      M.PERMS.map(function (p) { return toggle(p[0], p[1], p[2], r ? (r.perms || []).indexOf(p[0]) >= 0 : (p[0] === 'gizle' || p[0] === 'sil')); }).join('') +
      '<div class="ad-cap">KİM VEREBİLİR</div>' + toggle('_assign', 'Supervisor bu rolü verebilir', 'kapalıysa yalnızca Admin verir', !!(r && r.assignable)) +
      (r ? (r.members > 0 ? '<div class="t-bs c-var" style="margin-top:8px">Bu rolde ' + r.members + ' kişi var; silmek için önce rollerini değiştir.</div>' : '<div style="margin-top:8px">' + M.chip('Rolü sil', { attrs: ' data-del', lead: '<i class="ad-dot"></i>' }) + '</div>') : '');
    var close = M.dialog({
      title: r ? 'Rolü düzenle' : 'Yeni rol', body: body,
      buttons: [{ text: 'Vazgeç' }, {
        text: 'Kaydet', on: function () {
          var box = M.$('.m-dlg'), name = M.$('[data-name]', box).value.trim();
          if (name.length < 2) { M.$('[data-name]', box).classList.add('bad'); return false; }
          var perms = [], assign = false;
          Array.prototype.forEach.call(box.querySelectorAll('.ad-tg'), function (b) {
            var on = b.getAttribute('aria-pressed') === 'true', k = b.getAttribute('data-k');
            if (k === '_assign') assign = on; else if (on) perms.push(k);
          });
          run(function () {
            return sb().rpc('admin_save_role', { rid: r ? r.id : null, rname: name, rframe: frame, rperms: perms, rassign: assign }).then(check)
              .then(function () { return r ? 'Rol kaydedildi.' : 'Rol eklendi.'; });
          });
        },
      }],
      mount: function (box) {
        var prev = M.$('.ad-prev', box), nm = M.$('[data-name]', box);
        function paint() { prev.innerHTML = M.namePlate(nm.value.trim() || 'Örnek ad', frame, false, 't-ll w7'); }
        nm.addEventListener('input', function () { nm.classList.remove('bad'); paint(); });
        box.addEventListener('click', function (e) {
          var f = e.target.closest('[data-f]');
          if (f) { frame = f.getAttribute('data-f'); Array.prototype.forEach.call(box.querySelectorAll('[data-f]'), function (b) { b.classList.toggle('on', b === f); }); paint(); return; }
          var tg = e.target.closest('.ad-tg');
          if (tg) { var on = tg.getAttribute('aria-pressed') !== 'true'; tg.setAttribute('aria-pressed', on ? 'true' : 'false'); tg.querySelector('.ad-tsw').classList.toggle('on', on); return; }
          if (e.target.closest('[data-del]')) {
            close();
            confirmThen('"' + r.name + '" rolü silinsin mi?', function () { return sb().rpc('admin_delete_role', { rid: r.id }).then(check).then(function () { return 'Rol silindi.'; }); });
          }
        });
        paint();
      },
    });
  }

  M.page('yonetim', {
    title: function () { return 'Yönetim paneli'; },
    render: function (ctx) {
      var el = ctx.el, st = ctx.state;
      if (st.tab == null) st.tab = 0;
      var S = { data: null, error: null, msg: null, busy: false }, msgT = null;
      el.innerHTML = '<div class="ad-tabs"></div><div class="ad-sw"><div class="ad-list"></div></div>';
      var tabsEl = null;
      // sekmeler arası yana kaydırma (AdminPage.kt HorizontalPager); ilk sekmede değilken kenardan kaydırma önceki sekmeye
      M.swipeTabs(el.querySelector('.ad-list'), function () { return visibleTabs().length; }, function () { return st.tab; }, function (i) { if (tabsEl) tabsEl.select(i); else { st.tab = i; draw(); } }, { edge: true });
      function me() { var u = M.user(); return u ? u.id : null; }
      function count(k) {
        var d = S.data; if (!d) return 0;
        if (k === 'reports') return d.reports.length;
        if (k === 'bugs') return d.bugs.filter(function (b) { return b.status === 'yeni'; }).length;
        if (k === 'members') return d.members.filter(function (m) { return !m.banned_until; }).length;
        if (k === 'banned') return d.members.filter(function (m) { return m.banned_until; }).length;
        return 0;
      }
      function drawTabs() {
        var tabs = visibleTabs(), box = el.querySelector('.ad-tabs');
        if (st.tab >= tabs.length) st.tab = Math.max(0, tabs.length - 1);
        box.innerHTML = ''; tabsEl = null;
        if (!tabs.length) return;
        var titles = tabs.map(function (x) { var n = count(x[0]); return n > 0 ? x[1] + ' (' + n + ')' : x[1]; });
        tabsEl = M.tabs(titles, st.tab, function (i) { st.tab = i; draw(); });
        box.appendChild(tabsEl);
      }
      function draw() {
        var list = el.querySelector('.ad-list'), h = '';
        if (S.msg) h += '<div class="ad-msg' + (S.msg[1] ? '' : ' bad') + '" role="status">' + M.esc(S.msg[0]) + '</div>';
        if (!M.isAdmin) { list.innerHTML = M.empty('lock', 'Erişim yok', 'Bu sayfaya erişim yetkin yok.'); return; }
        if (!S.data && !S.error) { list.innerHTML = h + M.spinner(); return; }
        if (!S.data) { list.innerHTML = h + '<div class="ad-err"><div class="t-bm c-err">' + M.esc(S.error) + '</div>' + M.chip('Tekrar dene', { attrs: ' data-a="reload"' }) + '</div>'; return; }
        var tabs = visibleTabs();
        if (!tabs.length) { list.innerHTML = h + M.empty('lock', 'Yetkin yok', 'Rolünde henüz bir yetki yok. Admin açabilir.'); return; }
        var d = S.data, rows, empty, card, key = tabs[Math.min(st.tab, tabs.length - 1)][0];
        // sınırlı yetkili neler yapabildiğini görür
        if (!M.isSupervisor && !M.PERMS.every(function (p) { return M.can(p[0]); })) h += M.infoCard('Yetkilerin: ' + M.permSummary(M.adminPerms).toLocaleLowerCase('tr') + '. Diğer işleri Admin açabilir.');
        if (key === 'roles') { list.innerHTML = h + rolesTable(d.roles); return; }
        if (key === 'staff') { list.innerHTML = h + staffTeams(d.staff, d.roles); return; }
        if (key === 'media') { list.innerHTML = h + mediaSwitches(d.flags); return; }
        if (key === 'reports') { rows = d.reports; empty = 'Şikâyet edilen yorum yok.'; card = function (x) { return reportCard(x, me(), d.authors); }; }
        else if (key === 'bugs') { rows = d.bugs; empty = 'İstek, öneri ya da hata bildirimi yok.'; card = function (x) { return bugCard(x, d.photos); }; }
        else if (key === 'members') { rows = d.members.filter(function (m) { return !m.banned_until; }); empty = 'Üye yok.'; card = function (x) { return memberCard(x, me(), d.roles); }; }
        else if (key === 'banned') { rows = d.members.filter(function (m) { return m.banned_until; }); empty = 'Engelli üye yok.'; card = function (x) { return memberCard(x, me(), d.roles); }; }
        else { rows = d.comments; empty = 'Henüz yorum yok.'; card = function (x) { return commentCard(x, me(), d.members); }; }
        h += '<div class="ad-head"><span class="t-ll c-var f1">' + rows.length + ' kayıt</span>' + M.chip('Yenile', { attrs: ' data-a="reload"' }) + '</div>';
        h += rows.length ? rows.map(card).join('') : M.infoCard(empty);
        list.innerHTML = h;
      }
      function refresh() {
        if (!M.isAdmin || !sb()) { draw(); return Promise.resolve(); }
        // yetkiler değişmiş olabilir (Admin rolü değiştirdi)
        return Promise.resolve(M.refreshAdmin()).catch(function () {}).then(load).then(function (d) { S.data = d; S.error = null; }, function (e) { S.error = errText(e); }).then(function () {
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
          var d = S.data, m = d && d.members.filter(function (x) { return x.id === uid; })[0];
          if (!m) return;
          // Admin her rolü, Supervisor yalnızca verebileceği rolleri (sunucu da yalnızca onları verir)
          var choices = d.roles.filter(function (r) { return M.isSupervisor || r.assignable; }), items = [];
          if (!m.is_admin || choices.some(function (r) { return r.id !== m.role_id; })) items.push({ text: m.is_admin ? 'Rolünü değiştir' : 'Yetki ver', fn: function () { assignDialog(m, choices, run); } });
          if (m.is_admin) items.push({ html: '<span class="c-err">Yetkisini kaldır</span>', fn: function () { removeDialog(m, run); } });
          M.dropdown(b, items);
        },
        // görsel anahtarı: sunucuya yazılır, tarayıcıdaki değer güncellenip sayfa yenilenir (uygulama birkaç dakikada uyar)
        media: function (k) {
          var on = !S.data.flags[k];
          run(function () {
            return sb().rpc('admin_set_flag', { k: k, v: on }).then(check).then(function () {
              S.data.flags[k] = on;
              setTimeout(function () { if (window.MEDIA) window.MEDIA.set(); }, 1200);
              return (k === 'logos' ? 'Takım ve lig logoları' : 'Oyuncu fotoğrafları') + (on ? ' açıldı.' : ' gizlendi.');
            });
          });
        },
        role: function (id) {
          var r = id === '' || id == null ? null : (S.data.roles.filter(function (x) { return x.id === id; })[0] || null);
          roleDialog(r, run, confirmThen);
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

  // ---------------------------------------------------------------- yetkili profili (ui/StaffPage.kt; yalnızca Admin)
  var SDAY = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Istanbul' });
  function logRow(e, byActor) {
    var a = ACTS[e.action], verb = a ? a[0] : e.action;
    var head = (byActor ? (e.actor_name || 'Admin') + ': ' : '') + verb + (!byActor && e.target_name ? ' · ' + e.target_name : '');
    var quoted = /^yorum_/.test(e.action) || e.action === 'sikayet_temizle';
    return '<div class="ad-lr"><div class="ad-lh"><span class="t-bm w6 f1">' + M.esc(head) + '</span><span class="t-ls c-var">' + M.esc(t(e.created_at)) + '</span></div>' +
      (e.detail ? '<div class="t-bs c-var ad-ld">' + M.esc(quoted ? '“' + e.detail + '”' : e.detail) + '</div>' : '') +
      (e.ref ? '<div class="t-ls c-var">' + M.esc(matchName(e.ref)) + '</div>' : '') + '</div>';
  }
  function staffHeader(x) {
    var sub = !x.active ? 'Artık yetkili değil' : x.is_supervisor ? 'Bütün yetkiler' :
      [x.role_name, (x.appointed_by_name || 'Admin') + ' verdi', x.appointed_at ? SDAY.format(new Date(x.appointed_at)) : null].filter(Boolean).join(' · ');
    return '<div class="sc ad-sh"><div class="ad-band"><span class="ad-ov">' + (x.is_supervisor ? 'ADMİN' : 'YETKİLİ') + '</span>' +
      M.namePlate(x.username, x.active ? x.frame : null, x.is_supervisor, 'ad-big') + '<span class="ad-bs">' + M.esc(sub) + '</span></div></div>';
  }
  M.page('yetkili', {
    title: function (p) { return String(p.args[1] || 'Yetkili'); },
    render: function (ctx) {
      var el = ctx.el, uid = String(ctx.p.args[0] || ''), S = { all: null, x: null, received: [], log: [], more: false, busy: false, error: null };
      function lg(before, received) { return sb().rpc('admin_staff_log', { uid: uid, before_id: before || null, lim: 50, received: !!received }).then(check).then(function (r) { return r.data || []; }); }
      function draw() {
        if (!M.isSupervisor) { el.innerHTML = M.empty('lock', 'Erişim yok', 'Yetkili profillerini yalnızca Admin görür.'); return; }
        if (S.error) { el.innerHTML = '<div class="ad-list">' + M.infoCard(S.error) + '</div>'; return; }
        if (!S.all) { el.innerHTML = M.spinner(); return; }
        var x = S.x;
        if (!x) { el.innerHTML = '<div class="ad-list">' + M.infoCard('Bu yetkilinin kaydı bulunamadı.') + '</div>'; return; }
        var c = x.counts || {}, g = [0, 0, 0, 0];
        Object.keys(c).forEach(function (k) { if (ACTS[k]) g[ACTS[k][1]] += c[k] | 0; });
        var h = staffHeader(x);
        h += M.section('Son 30 gün', '<div class="ad-stats">' + GROUPS.map(function (l, i) { return '<div class="ad-stat"><span class="l">' + l + '</span><span class="v">' + g[i] + '</span></div>'; }).join('') + '</div>' +
          '<div class="t-bs c-var ad-tot">' + M.esc(['Toplam ' + (x.total | 0) + ' işlem', x.last_at ? 'son işlem ' + t(x.last_at) : null].filter(Boolean).join(' · ')) + '</div>',
          { pad: 14, trailing: (x.last30 | 0) + ' işlem' });
        var team = S.all.filter(function (y) { return y.active && y.appointed_by === x.id; });
        if (team.length) h += M.section('Ekibi', team.map(function (y, i) { return (i ? '<div class="ad-hr"></div>' : '') + staffRow(y); }).join(''), { pad: 14, trailing: team.length + ' kişi', flush: true });
        if (S.received.length) h += M.section('Yetki geçmişi', S.received.map(function (e, i) { return (i ? '<div class="ad-hr"></div>' : '') + logRow(e, true); }).join(''), { pad: 14, flush: true });
        h += '<div class="ad-cap2">İŞLEM GEÇMİŞİ</div>';
        h += S.log.length ? M.card('<div class="ad-logs">' + S.log.map(function (e, i) { return (i ? '<div class="ad-hr"></div>' : '') + logRow(e, false); }).join('') + '</div>') : M.infoCard('Henüz bir işlem yapmadı.');
        if (S.more) h += '<div class="center">' + (S.busy ? M.spinner() : M.chip('Daha eski işlemler', { attrs: ' data-a="older"' })) + '</div>';
        el.innerHTML = '<div class="ad-list ad-prof">' + h + '</div>';
      }
      M.on(el, 'click', '[data-a="older"]', function () {
        if (S.busy || !S.log.length) return; S.busy = true; draw();
        lg(S.log[S.log.length - 1].id).then(function (n) { S.log = S.log.concat(n); S.more = n.length === 50; }, function () {})
          .then(function () { S.busy = false; if (ctx.alive()) draw(); });
      });
      function load() {
        if (!M.isSupervisor || !sb()) { draw(); return Promise.resolve(); }
        return Promise.all([sb().rpc('admin_staff').then(check), lg(null, true), lg(null)]).then(function (r) {
          S.all = r[0].data || []; S.x = S.all.filter(function (y) { return y.id === uid; })[0] || null; S.received = r[1]; S.log = r[2]; S.more = r[2].length === 50; S.error = null;
        }, function (e) { S.error = errText(e); }).then(function () { if (ctx.alive()) draw(); });
      }
      var off = M.sub('account', function () { if (!ctx.alive()) { off(); return; } if (M.isSupervisor && !S.all) load(); else draw(); });
      draw();
      return load();
    },
  });
})();
