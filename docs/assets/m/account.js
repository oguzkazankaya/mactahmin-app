// Santra Live mobil site: hesap ekranları.
//   'uyelik'     giriş / kayıt (ui/ForumViews.kt AuthPage) ve Hesabım (AccountView: şifre değiştirme, Engellenenler
//                BlockedUsers, çıkış, engel / silme bildirimi, DeleteCountdown, hesap silme)
//   'yorumlarim' Yorumlarım (ui/MyCommentsPage.kt)
//   'hakkinda'   Yenilikler / sürüm geçmişi (ui/ChangelogPage.kt, veri data/Changelog.kt: GitHub sürüm notları)
//   M.bugReport  "İstek, öneri ve hata bildir" penceresi (ForumViews.kt BugReportDialog)
// Sunucu: Supabase (window.SANTRA.client, docs/assets/sb.js); hesap durumu window.SantraSync (docs/assets/sync.js).
(function () {
  'use strict';
  var M = window.M;
  var ONAY = 'https://santralive.com/onay.html';
  var NOT_CONFIRMED = 'E-posta adresini henüz onaylamadın. Gelen kutunu (ve gereksiz/spam klasörünü) kontrol et.';
  var USERNAME = /^[A-Za-z0-9_.]{3,20}$/, EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]{2,}$/;
  function SS() { return window.SantraSync; }
  function sb() { return M.sb(); }
  function ls(k, v) { try { if (v === undefined) return localStorage.getItem(k); if (v === null) localStorage.removeItem(k); else localStorage.setItem(k, v); } catch (e) { return null; } }

  // ---------------------------------------------------------------- hata metinleri (data/Forum.kt errorText ile aynı)
  function errText(e) {
    if (!e) return 'Bir hata oluştu';
    var raw = [e.code, e.error_code, e.msg, e.message, e.error_description, e.details].filter(Boolean).join(' ').toLowerCase();
    var code = e.status || 0;
    if (/same_password|should be different/.test(raw)) return 'Yeni şifre eskisiyle aynı olamaz';
    if (code === 409 || /23505/.test(raw)) return 'Bu işlem zaten yapılmış';
    if (/not confirmed|email_not_confirmed/.test(raw)) return NOT_CONFIRMED;
    if (/already registered|user_already_exists|email_exists/.test(raw)) return 'Bu e-posta adresiyle zaten bir hesap var';
    if (/duplicate|database error saving|unexpected_failure/.test(raw)) return 'Kayıt tamamlanamadı, kullanıcı adı alınmış olabilir';
    if (/invalid login|invalid_credentials/.test(raw)) return 'E-posta ya da şifre yanlış';
    if (/email_address_invalid|invalid format|unable to validate email/.test(raw)) return 'Geçerli bir e-posta adresi gir';
    if (/email_send_rate|email rate/.test(raw)) return 'Çok fazla e-posta gönderildi, biraz sonra tekrar dene';
    if (/sending confirmation|error sending/.test(raw)) return 'Onay e-postası gönderilemedi, biraz sonra tekrar dene';
    if (/password/.test(raw) && /6|weak/.test(raw)) return 'Şifre en az 6 karakter olmalı';
    if (/adult_required/.test(raw)) return 'Üye olmak için 18 yaşından büyük olmalısın';
    if (/too_fast/.test(raw)) return 'Çok sık gönderiyorsun, biraz bekleyip tekrar dene';
    if (/banned/.test(raw)) return 'Hesabın kural ihlali nedeniyle engellendi; şu an yorum yazamaz, beğenemez ve şikâyet edemezsin. Engelin süresini Hesabım\'da görebilirsin';
    if (/rate limit/.test(raw) || code === 429) return 'Çok fazla deneme yapıldı, biraz sonra tekrar dene';
    if (/row-level security|42501/.test(raw)) return 'Bu işlemi şu an yapamazsın; hesabın engellenmiş olabilir';
    if (code === 401 || code === 403 || /jwt/.test(raw)) return 'Bu işlem için yetkin yok, yeniden giriş yap';
    if (/failed to fetch|network|load failed/.test(raw)) return 'Bağlantı kurulamadı, internetini kontrol et';
    return 'Bir hata oluştu' + (code ? ' (' + code + ')' : '');
  }
  function Fail(msg, status) { var x = new Error(msg); x.forum = true; x.status = status; return x; }
  function check(r) { if (r && r.error) { var e = r.error; if (r.status && !e.status) e.status = r.status; throw Fail(errText(e), e.status); } return r; }
  function msgOf(e) { return e && e.forum ? e.message : errText(e); }
  function usernameError(u) {
    if (u.length < 3) return 'Kullanıcı adı en az 3 karakter olmalı';
    if (u.length > 20) return 'Kullanıcı adı en fazla 20 karakter olabilir';
    if (!USERNAME.test(u)) return 'Yalnızca harf (Türkçe karakter hariç), rakam, nokta ve alt çizgi kullanılabilir';
    return null;
  }
  /** Sunucudaki kullanıcı adı denetimi (supabase/forum_v47.sql username_check; uygulama Forum.usernameProblem) */
  function nameProblem(u) {
    return sb().rpc('username_check', { u: u }).then(function (r) {
      if (!r.error) return r.data;
      return sb().rpc('username_available', { u: u }).then(check).then(function (r2) { return r2.data === false ? 'taken' : null; });
    }).then(function (why) {
      var m = { taken: 'Bu kullanıcı adı alınmış', team: 'Yalnızca takım adından oluşan kullanıcı adı alınamaz',
        profane: 'Bu kullanıcı adı uygun değil', reserved: 'Bu kullanıcı adı alınamaz' }[why];
      if (m) throw Fail(m);
    });
  }
  function emailError(e) { return EMAIL.test(e.trim()) ? null : 'Geçerli bir e-posta adresi gir'; }

  // ---------------------------------------------------------------- form parçaları (Material 3 OutlinedTextField, Checkbox)
  /** Dış çizgili alan: yüzen etiket, altında açıklama. opt: {type, value, support, area, max, r (köşe)} */
  function field(name, label, opt) {
    opt = opt || {};
    var attrs = ' name="' + name + '" placeholder=" " autocomplete="' + (opt.ac || 'off') + '"' + (opt.max ? ' maxlength="' + opt.max + '"' : '') + ' aria-label="' + M.esc(label) + '"';
    var input = opt.area ? '<textarea' + attrs + ' rows="4">' + M.esc(opt.value || '') + '</textarea>'
      : '<input type="' + (opt.type || 'text') + '"' + attrs + (opt.type === 'email' ? ' inputmode="email" autocapitalize="off" spellcheck="false"' : '') + ' value="' + M.esc(opt.value || '') + '">';
    return '<div class="ac-fw"><label class="ac-f' + (opt.area ? ' area' : '') + (opt.sm ? ' sm' : '') + '">' + input + '<span class="lb">' + M.esc(label) + '</span></label>' +
      (opt.support ? '<div class="ac-sup">' + M.esc(opt.support) + '</div>' : '') + '</div>';
  }
  var CHECK = 'M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z';
  function checkbox(on) { return '<span class="ac-cb' + (on ? ' on' : '') + '" aria-hidden="true">' + M.icon(CHECK, 14) + '</span>'; }
  function progress(size) { return '<span class="ac-spin" style="width:' + size + 'px;height:' + size + 'px"></span>'; }
  function notice(text) { return '<div class="ac-note t-bm">' + M.esc(text) + '</div>'; }
  function errLine(text) { return text ? '<div class="t-bs c-err ac-err">' + M.esc(text) + '</div>' : ''; }

  // ---------------------------------------------------------------- yeni hesap (MainViewModel.markNewAccount / takeNewAccount)
  function markNewAccount(email) { ls('santra-yeni-uye', email.trim().toLowerCase()); }
  function takeNewAccount(email) {
    var e = String(email || '').trim().toLowerCase();
    if (!e || ls('santra-yeni-uye') !== e) return false;
    ls('santra-yeni-uye', null); return true;
  }

  // ================================================================ Üyelik
  M.page('uyelik', {
    title: function () { return 'Üyelik'; },
    render: function (ctx) {
      var el = ctx.el, st = ctx.state, shown;
      if (st.tab == null) {
        st.tab = 0; st.username = ''; st.email = ls('santra-son-eposta') || ''; st.password = ''; st.password2 = '';
        st.remember = ls('santra-hatirla') !== '0'; st.terms = false; st.error = null; st.info = null; st.busy = false;
      }
      function who() { var u = M.user(); return u ? u.id : ''; }
      function draw() {
        shown = who();
        if (shown) accountView(ctx, el); else authView();
      }
      var off = M.sub('account', function () {
        if (!ctx.alive()) { off(); return; }
        if (who() !== shown) draw();
      });

      // ------------------------------------------------ giriş / kayıt
      function authView() {
        el.innerHTML = '<div class="ac-auth"><div class="t-bm c-var ac-intro">Hesabınla maç forumunda yorum yapabilir, favori takımlarının maçlarının bildirimlerini uygulama kapalıyken de alabilirsin.</div>' +
          '<div class="ac-tabs"></div><div class="sc ac-card"><div class="ac-form"></div></div></div>';
        el.querySelector('.ac-tabs').appendChild(M.tabs(['Giriş yap', 'Kayıt ol'], st.tab, function (i) {
          st.tab = i; st.error = null; if (i === 1) st.info = null; form();
        }, { fixed: true }));
        form();
      }
      function canSubmit() {
        return !st.busy && !!sb() && st.email.trim() !== '' && st.password !== '' && (st.tab === 0 || (st.username.trim() !== '' && st.terms));
      }
      function form() {
        var box = el.querySelector('.ac-form'); if (!box) return;
        var t = st.tab, h = '';
        if (!sb()) h += '<div class="t-bm">Üyelik sistemi yakında açılacak.</div>';
        if (st.info && t === 0) h += notice(st.info);
        if (t === 1) h += field('username', 'Kullanıcı adı', { value: st.username, support: '3-20 karakter: harf, rakam, nokta, alt çizgi. Yorumlarda görünür.', ac: 'username' });
        h += field('email', 'E-posta', { type: 'email', value: st.email, support: t === 1 ? 'Onay bağlantısı bu adrese gönderilir. Başka üyelere gösterilmez.' : null, ac: 'email' });
        h += field('password', 'Şifre', { type: 'password', value: st.password, support: t === 1 ? 'En az 6 karakter' : null, ac: t === 1 ? 'new-password' : 'current-password' });
        if (t === 1) h += field('password2', 'Şifre (tekrar)', { type: 'password', value: st.password2, ac: 'new-password' });
        if (t === 0) {
          h += '<button type="button" class="ac-chk" data-a="remember">' + checkbox(st.remember) + '<span class="col"><span class="t-bm">Beni hatırla</span>' +
            '<span class="t-ls c-var">' + (st.remember ? 'Uygulamayı kapatsan da oturumun açık kalır' : 'Uygulama kapanınca çıkış yapılır') + '</span></span></button>';
        } else {
          h += '<div class="ac-chk" role="button" data-a="terms">' + checkbox(st.terms) + '<span class="t-bs">' +
            '<a class="ac-lnk" href="#/belge/forum-kurallari">Kullanım koşullarını</a> ve <a class="ac-lnk" href="#/belge/gizlilik">gizlilik politikasını</a>' +
            ' okudum, kabul ediyorum. Hakaret, nefret söylemi ve uygunsuz içerik kabul edilmez.</span></div>';
        }
        h += errLine(st.error);
        h += '<button type="button" class="btn ac-main" data-a="submit"' + (canSubmit() ? '' : ' disabled') + '>' + (st.busy ? progress(18) : (t === 0 ? 'Giriş yap' : 'Kayıt ol')) + '</button>';
        if (t === 0) {
          h += '<div><button type="button" class="btn txt ac-tb" data-a="forgot"' + (st.busy || !sb() ? ' disabled' : '') + '>Şifremi unuttum</button></div>';
          if (st.error === NOT_CONFIRMED) h += '<div><button type="button" class="btn txt ac-tb" data-a="resend"' + (st.busy ? ' disabled' : '') + '>Onay e-postasını tekrar gönder</button></div>';
        }
        box.innerHTML = h;
      }
      function refreshButton() {
        var b = el.querySelector('[data-a="submit"]'); if (b) b.disabled = !canSubmit();
      }
      function act(fn) {
        st.busy = true; st.error = null; form();
        Promise.resolve().then(fn).catch(function (e) { st.error = msgOf(e); }).then(function () {
          st.busy = false; if (ctx.alive() && !who()) form();
        });
      }
      M.on(el, 'input', 'input, textarea', function (e, inp) {
        var n = inp.name;
        if (n === 'username') { var v = inp.value.trim().slice(0, 20); if (v !== inp.value) inp.value = v; st.username = v; }
        else if (n === 'email') { var w = inp.value.trim(); if (w !== inp.value) inp.value = w; st.email = w; }
        else if (n === 'password' || n === 'password2') st[n] = inp.value;
        refreshButton();
      });
      M.on(el, 'keydown', 'input', function (e) { if (e.key === 'Enter') { var b = el.querySelector('[data-a="submit"]'); if (b && !b.disabled) b.click(); } });
      M.on(el, 'click', '[data-a]', function (e, b) {
        var a = b.getAttribute('data-a');
        if (a === 'remember') { st.remember = !st.remember; form(); return; }
        if (a === 'terms') { if (e.target.closest('a')) return; st.terms = !st.terms; form(); return; }
        if (a === 'submit') return submit();
        if (a === 'forgot') {
          if (emailError(st.email)) { st.error = 'Şifreni sıfırlamak için önce e-posta adresini yaz'; form(); return; }
          var em = st.email.trim().toLowerCase();
          return act(function () {
            return sb().auth.resetPasswordForEmail(em, { redirectTo: ONAY }).then(check).then(function () {
              st.info = 'Şifre sıfırlama bağlantısı ' + em + ' adresine gönderildi (hesap varsa). Bağlantıya dokununca açılan sayfada yeni şifreni belirleyebilirsin.';
            });
          });
        }
        if (a === 'resend') {
          var em2 = st.email.trim().toLowerCase();
          return act(function () {
            var bad = emailError(em2); if (bad) throw Fail(bad);
            return sb().auth.resend({ type: 'signup', email: em2, options: { emailRedirectTo: ONAY } }).then(check).then(function () {
              st.info = 'Onay e-postası ' + em2 + ' adresine yeniden gönderildi.';
            });
          });
        }
      });
      function done(email) {
        // giriş / kayıt tamam: sayfa kapanır; yeni hesabın ilk girişinde favori takımlar sorulur
        st.password = ''; st.password2 = '';
        if (!ctx.alive()) return;
        if (takeNewAccount(email)) M.replace('takim-sec', 'ilk'); else M.back();
      }
      function submit() {
        if (st.tab === 0) {
          var e = st.email.trim().toLowerCase(), remember = st.remember;
          return act(function () {
            var bad = emailError(e); if (bad) throw Fail(bad);
            return sb().auth.signInWithPassword({ email: e, password: st.password }).then(check).then(function () {
              // "Beni hatırla" kapalıysa oturum yalnızca bu tarayıcı oturumunda (kabuk açılışta denetler)
              ls('santra-hatirla', remember ? '1' : '0');
              try { sessionStorage.setItem('santra-oturum', '1'); } catch (x) {}
              ls('santra-son-eposta', remember ? e : null);
              done(e);
            });
          });
        }
        var bad = usernameError(st.username) || emailError(st.email) ||
          (st.password.length < 6 ? 'Şifre en az 6 karakter olmalı' : null) || (st.password !== st.password2 ? 'Şifreler aynı değil' : null);
        if (bad) { st.error = bad; form(); return; }
        M.dialog({
          title: 'Yaş onayı', body: '18 yaşından büyük müsün?',
          buttons: [
            { text: 'Hayır', on: function () { st.error = 'Üye olmak için 18 yaşından büyük olmalısın.'; form(); } },
            { text: 'Evet', on: function () { signUp(); } },
          ],
        });
      }
      function signUp() {
        var u = st.username.trim(), e = st.email.trim().toLowerCase(), pw = st.password;
        act(function () {
          return nameProblem(u).then(function () {
            return sb().auth.signUp({ email: e, password: pw, options: { data: { username: u, adult: true }, emailRedirectTo: ONAY } });
          }).then(check).then(function (r) {
            markNewAccount(e);
            if (r.data && r.data.session) { done(e); return; }
            st.info = 'Onay bağlantısı ' + e + ' adresine gönderildi. E-postadaki bağlantıya dokunduktan sonra buradan giriş yap. E-posta gelmezse gereksiz/spam klasörüne bak.';
            st.password2 = ''; st.tab = 0;
            var tabs = el.querySelector('.tabs'); if (tabs && tabs.select) tabs.select(0, true);
          });
        });
      }
      draw();
    },
  });

  // ------------------------------------------------ Hesabım (AccountView)
  function fmtDate(d) {
    if (d === Infinity) return 'süresiz';
    var p = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric' }).format(d);
    return p + ' ' + new Intl.DateTimeFormat('tr-TR', { hour: '2-digit', minute: '2-digit' }).format(d);
  }
  function ts(v) {
    if (v == null || v === '' || v === 'null') return null;
    if (/^infinity/.test(String(v))) return Infinity;
    var d = new Date(String(v).replace(' ', 'T')); return isNaN(d) ? null : d;
  }
  function two(n) { return (n < 10 ? '0' : '') + n; }
  function countdown(end) {
    var ms = Math.max(0, end.getTime() - Date.now());
    return 'Kalan süre: ' + Math.floor(ms / 864e5) + ' gün ' + two(Math.floor(ms / 36e5) % 24) + ':' + two(Math.floor(ms / 6e4) % 60) + ':' + two(Math.floor(ms / 1e3) % 60);
  }
  function accountView(ctx, host) {
    var u = M.user(), name = M.username() || '', email = (u && u.email) || '';
    var S = { open: false, busy: false, error: null, info: null, status: null, busyId: null, blockErr: null };
    // kendi kabı: olay dinleyicileri bu kaba bağlanır (çıkış / yeniden girişte birikmez)
    host.innerHTML = '';
    var el = host.appendChild(M.h('<div class="ac-accw"></div>'));
    el.innerHTML = '<div class="ac-acc"><div class="ac-avw"></div>' +
      '<div class="t-hs w7 ac-name">' + M.esc(name) + '</div>' + (email ? '<div class="t-bm c-var">' + M.esc(email) + '</div>' : '') +
      '<div class="ac-lvl"></div><div class="ac-info"></div><div class="ac-sp"></div>' +
      '<button type="button" class="btn out ac-wide" data-a="mine">Yorumlarım</button><div class="ac-pw"></div><div class="ac-blk"></div>' +
      '<button type="button" class="btn out ac-wide" data-a="logout">Çıkış yap</button><div class="ac-sp2"></div><div class="ac-status"></div></div>';
    var timer = null;
    function info() { el.querySelector('.ac-info').innerHTML = S.info ? notice(S.info) : ''; el.querySelector('.ac-info').style.display = S.info ? '' : 'none'; }
    function pw() {
      var box = el.querySelector('.ac-pw');
      if (!S.open) { box.className = 'ac-pw'; box.innerHTML = '<button type="button" class="btn out ac-wide" data-a="pwopen">Şifremi değiştir</button>'; return; }
      var keep = {}; M.$$('input', box).forEach(function (i) { keep[i.name] = i.value; });
      box.className = 'ac-pw open';
      box.innerHTML = '<div class="sc ac-pwc"><div class="t-ts w6">Şifremi değiştir</div>' +
        field('current', 'Mevcut şifre', { type: 'password', value: keep.current, sm: true, ac: 'current-password' }) +
        field('new1', 'Yeni şifre (en az 6 karakter)', { type: 'password', value: keep.new1, sm: true, ac: 'new-password' }) +
        field('new2', 'Yeni şifre (tekrar)', { type: 'password', value: keep.new2, sm: true, ac: 'new-password' }) +
        errLine(S.error) + '<div class="ac-row"><button type="button" class="btn txt" data-a="pwcancel">Vazgeç</button>' +
        '<button type="button" class="btn ac-save" data-a="pwsave">' + (S.busy ? progress(18) : 'Kaydet') + '</button></div></div>';
      pwButton();
    }
    function val(n) { var i = el.querySelector('.ac-pw input[name="' + n + '"]'); return i ? i.value : ''; }
    function pwButton() { var b = el.querySelector('[data-a="pwsave"]'); if (b) b.disabled = S.busy || !val('current') || !val('new1'); }
    function blocked() {
      var s = SS(), list = s ? s.state.blocked || {} : {};
      var ids = Object.keys(list).sort(function (a, b) { var x = M.lower(list[a] || ''), y = M.lower(list[b] || ''); return x < y ? -1 : x > y ? 1 : 0; });
      var h = '<div class="ac-bh"><i></i><span class="f1">ENGELLENENLER</span>' + (ids.length ? '<span class="t-lm c-var">' + ids.length + '</span>' : '') + '</div>';
      if (!ids.length) h += '<div class="t-bs c-var">Engellediğin üye yok. Forumda bir üyenin yorumundaki menüden onu engelleyebilirsin; yorumlarını ve yanıtlarını artık görmezsin.</div>';
      ids.forEach(function (id) {
        var n = list[id] || '';
        h += '<div class="ac-brow"><span class="ac-bav">' + M.esc(M.upper((n || 'Ü').charAt(0))) + '</span><span class="f1 t-bm w6 ell">' + M.esc(n || 'Üye') + '</span>' +
          M.chip(S.busyId === id ? 'Kaldırılıyor…' : 'Engeli kaldır', { attrs: ' data-unblock="' + M.esc(id) + '"' }) + '</div>';
      });
      // engeli kaldırılırken satır listeden hemen düşer; düğme "Kaldırılıyor…" olarak kalır
      if (S.busyId && !(S.busyId in list)) {
        h += '<div class="ac-brow"><span class="ac-bav">' + M.esc(M.upper((S.busyName || 'Ü').charAt(0))) + '</span><span class="f1 t-bm w6 ell">' + M.esc(S.busyName || 'Üye') + '</span>' + M.chip('Kaldırılıyor…') + '</div>';
      }
      h += errLine(S.blockErr);
      el.querySelector('.ac-blk').innerHTML = '<div class="sc ac-bc">' + h + '</div>';
    }
    function status() {
      var box = el.querySelector('.ac-status'), s = S.status, h = '';
      if (s && s.bannedUntil) {
        // "Küfürlü yorum nedeniyle hesabın … tarihine kadar engellendi." (uygulama ForumViews.kt banNotice ile aynı)
        var why = String(s.banReason || '').trim().replace(/[\s.!?]+$/, ''), tail = s.bannedUntil === Infinity ? 'kalıcı olarak engellendi.' : fmtDate(s.bannedUntil) + ' tarihine kadar engellendi.';
        h += '<div class="ac-errbox t-bs">' + M.esc((why ? why + ' nedeniyle hesabın ' : 'Hesabın ') + tail + ' Bu sürede yorum yazamaz, beğenemez ve şikâyet edemezsin.') +
          (s.bannedUntil !== Infinity ? '<div class="t-tm w8 ac-cd ac-bcd">' + countdown(s.bannedUntil) + '</div>' : '') + '</div>';
      }
      if (s && (s.deleteAt || s.deleteRequested)) {
        h += '<div class="ac-errbox"><div class="t-bs">' + M.esc(s.deleteAt ? 'Hesabın ' + fmtDate(s.deleteAt) + ' tarihinde kalıcı olarak silinecek.'
          : 'Hesap silme isteğin e-posta onayı bekliyor. E-postadaki bağlantıya dokunmazsan hesabın silinmez.') + '</div>' +
          (s.deleteAt && s.deleteAt !== Infinity ? '<div class="t-tm w8 ac-cd">' + countdown(s.deleteAt) + '</div>' : '') +
          '<div><button type="button" class="btn txt ac-tb" data-a="undelete">Silmekten vazgeç</button></div></div>';
      } else {
        h += '<button type="button" class="btn txt ac-tb c-err" data-a="delete">Hesabımı sil</button>';
      }
      box.innerHTML = h;
      clearInterval(timer);
      var banEnd = s && s.bannedUntil && s.bannedUntil !== Infinity ? s.bannedUntil : null, delEnd = s && s.deleteAt && s.deleteAt !== Infinity ? s.deleteAt : null;
      if (banEnd || delEnd) timer = setInterval(function () {
        if (!ctx.alive() || !host.contains(el)) { clearInterval(timer); return; }
        var b = box.querySelector('.ac-bcd'), c = box.querySelector('.ac-cd:not(.ac-bcd)');
        if (b && banEnd) b.textContent = countdown(banEnd);
        if (c && delEnd) c.textContent = countdown(delEnd);
        // engel süresi dolunca durum yeniden okunur, uyarı kalkar
        if (banEnd && banEnd.getTime() <= Date.now()) { if (S.banDone !== banEnd.getTime()) { S.banDone = banEnd.getTime(); loadStatus(); } banEnd = null; }
      }, 1000);
    }
    function loadStatus() {
      if (!sb()) return;
      sb().rpc('my_account_status').then(function (r) {
        if (!ctx.alive() || r.error) return;
        var o = Array.isArray(r.data) ? r.data[0] : r.data;
        S.status = o ? { deleteRequested: ts(o.delete_requested_at) != null, deleteAt: ts(o.delete_scheduled_for), bannedUntil: ts(o.banned_until), banReason: o.ban_reason || null } : null;
        status();
      }, function () {});
    }
    // Seviyem (ui/LevelViews.kt MyLevelCard): sayılar alınamazsa hiç çizilmez
    var lvStats = null;
    function level() {
      var box = el.querySelector('.ac-lvl'), s = lvStats;
      if (!s) { box.innerHTML = ''; return; }
      box.innerHTML = '<div class="sc ac-bc"><div class="ac-bh"><i></i><span class="f1">SEVİYEM</span></div>' + M.memberSummary(name, s) +
        '<div class="t-bs c-var ac-lvh">Yorum yaparak ve beğeni toplayarak seviye atlayabilirsin. Çerçevenin rengi her ' + M.levels.PER + ' seviyede ' +
        'değişir; seviyeni forumda bütün üyeler görür.</div></div>';
    }
    // profil fotoğrafı (ForumViews.kt AccountAvatar): çerçeve seviyenin renginde; dokununca fotoğraf seçilir
    // seviye bilgisi gelene kadar seçici kapalı (gelince alan yeniden çizilir, açık seçicinin dosyası kaybolurdu; uygulamada da öyle)
    var avBusy = false, avErr = null, avReady = false;
    function avatar() {
      var box = el.querySelector('.ac-avw'), has = !!(lvStats && lvStats.avatar), off = avBusy || !avReady;
      box.innerHTML = '<button type="button" class="ac-avb" data-a="avpick" aria-label="Profil fotoğrafı">' + M.avatar(name, lvStats, 96) + (avBusy ? '<span class="ac-avs">' + progress(24) + '</span>' : '') + '</button>' +
        '<div class="ac-avr"><button type="button" class="btn txt ac-tb" data-a="avpick"' + (off ? ' disabled' : '') + '>' + (has ? 'Fotoğrafı değiştir' : 'Profil fotoğrafı ekle') + '</button>' +
        (has ? '<button type="button" class="btn txt ac-tb c-err" data-a="avdel"' + (avBusy ? ' disabled' : '') + '>Kaldır</button>' : '') + '</div>' + errLine(avErr) +
        '<input type="file" accept="image/*" class="hide" data-avf>';
    }
    function reloadStats() {
      if (!u) return Promise.resolve();
      return M.memberStats([u.id], true).then(function (m) { if (!ctx.alive() || !host.contains(el)) return; lvStats = m[u.id] || null; avReady = true; level(); avatar(); },
        function () { if (!ctx.alive() || !host.contains(el)) return; avReady = true; avatar(); });
    }
    /** Kare kırpılıp 256 piksel JPEG'e küçültülür (en fazla ~190 KB; uygulamadaki avatarPhoto ile aynı) */
    function shrink(file) {
      return new Promise(function (ok, bad) {
        var url = URL.createObjectURL(file), img = new Image();
        img.onload = function () {
          URL.revokeObjectURL(url);
          var side = Math.min(img.naturalWidth, img.naturalHeight);
          if (!side) return bad(new Error('Fotoğraf açılamadı'));
          var c = document.createElement('canvas'); c.width = c.height = 256;
          var g = c.getContext('2d');
          g.drawImage(img, (img.naturalWidth - side) / 2, (img.naturalHeight - side) / 2, side, side, 0, 0, 256, 256);
          (function enc(q) {
            c.toBlob(function (b) {
              if (!b) return bad(new Error('Fotoğraf açılamadı'));
              if (b.size > 190 * 1024 && q > 0.4) return enc(q - 0.1);
              ok(b);
            }, 'image/jpeg', q);
          })(0.85);
        };
        img.onerror = function () { URL.revokeObjectURL(url); bad(new Error('Fotoğraf açılamadı')); };
        img.src = url;
      });
    }
    function rid() { var a = new Uint8Array(16); (window.crypto || {}).getRandomValues ? crypto.getRandomValues(a) : a.forEach(function (x, i) { a[i] = Math.random() * 256; }); return Array.prototype.map.call(a, function (x) { return (x < 16 ? '0' : '') + x.toString(16); }).join(''); }
    /** Yükle + profile bağla (null: kaldır); eski dosyayı sunucu siler (forum_v47.sql profiles_files_gone) */
    function setAvatar(blob) {
      var c = sb(), me = u && u.id, path = blob ? me + '/' + rid() + '.jpg' : null;
      avBusy = true; avErr = null; avatar();
      var up = blob ? c.storage.from('avatars').upload(path, blob, { contentType: 'image/jpeg', upsert: false }).then(function (r) { if (r.error) throw r.error; }) : Promise.resolve();
      return up.then(function () {
        return c.rpc('set_avatar', { p: path }).then(function (r) {
          if (r.error) {
            if (path) c.storage.from('avatars').remove([path]).catch(function () {});
            throw r.error;
          }
        });
      }).then(function () { M.dropStats(me); return reloadStats(); }).catch(function (e) {
        var m = String((e && (e.message || e.error)) || '');
        avErr = /not found|404|does not exist|bucket/i.test(m) ? 'Profil fotoğrafı henüz etkin değil' : /banned/i.test(m) ? 'Hesabın engelliyken fotoğraf ekleyemezsin' : 'Fotoğraf kaydedilemedi, biraz sonra tekrar dene';
      }).then(function () { avBusy = false; if (ctx.alive() && host.contains(el)) avatar(); });
    }
    M.on(el, 'click', '[data-a="avpick"]', function () { if (!avBusy && avReady) el.querySelector('[data-avf]').click(); });
    M.on(el, 'change', '[data-avf]', function (e, inp) {
      var f = inp.files && inp.files[0]; inp.value = '';
      if (!f) return;
      shrink(f).then(setAvatar, function (x) { avErr = x.message; avatar(); });
    });
    M.on(el, 'click', '[data-a="avdel"]', function () {
      M.dialog({ title: 'Profil fotoğrafı', body: 'Profil fotoğrafın kaldırılsın mı?', buttons: [{ text: 'Vazgeç' }, { text: 'Kaldır', cls: 'txt ac-red', on: function () { setAvatar(null); } }] });
    });
    avatar();
    reloadStats();
    info(); pw(); blocked(); status(); loadStatus();
    if (SS() && SS().refresh) try { SS().refresh(); } catch (e) {}
    var off = M.sub('account', function () { if (!ctx.alive() || !host.contains(el)) { off(); clearInterval(timer); return; } blocked(); });

    M.on(el, 'input', '.ac-pw input', pwButton);
    M.on(el, 'click', '[data-unblock]', function (e, b) {
      if (S.busyId) return;
      var id = b.getAttribute('data-unblock'), s = SS();
      if (!s) return;
      S.busyId = id; S.busyName = (s.state.blocked || {})[id]; S.blockErr = null; blocked();
      Promise.resolve().then(function () { return s.unblock(id); }).then(function (r) { S.blockErr = r && r.error ? r.error.replace(/\.$/, '') : null; },
        function () { S.blockErr = 'Engel kaldırılamadı, biraz sonra yeniden dene'; }).then(function () { S.busyId = null; if (ctx.alive()) blocked(); });
    });
    M.on(el, 'click', '[data-a]', function (e, b) {
      var a = b.getAttribute('data-a');
      if (a === 'mine') return M.go('yorumlarim');
      if (a === 'pwopen') { S.open = true; S.info = null; info(); pw(); var f = el.querySelector('.ac-pw input'); if (f) f.focus(); return; }
      if (a === 'pwcancel') { S.open = false; S.error = null; pw(); return; }
      if (a === 'logout') { try { sb().auth.signOut({ scope: 'local' }); } catch (x) {} return; }
      if (a === 'delete') return askDelete();
      if (a === 'undelete') {
        sb().rpc('cancel_account_deletion').then(check).then(function () { S.info = 'Hesap silme işlemi iptal edildi.'; loadStatus(); },
          function (x) { S.info = msgOf(x); }).then(function () { if (ctx.alive()) info(); });
        return;
      }
      if (a === 'pwsave') {
        var cur = val('current'), n1 = val('new1'), n2 = val('new2');
        S.error = n1.length < 6 ? 'Yeni şifre en az 6 karakter olmalı' : n1 !== n2 ? 'Yeni şifreler aynı değil' : n1 === cur ? 'Yeni şifre eskisiyle aynı olamaz' : null;
        if (S.error) { pw(); return; }
        S.busy = true; pw();
        verify(cur, 'Mevcut şifre yanlış').then(function () {
          return sb().auth.updateUser({ password: n1 }).then(check);
        }).then(function () {
          S.info = 'Şifren değiştirildi.'; S.open = false; S.error = null;
          M.$$('.ac-pw input', el).forEach(function (i) { i.value = ''; });
        }, function (x) { S.error = msgOf(x); }).then(function () { S.busy = false; if (ctx.alive()) { info(); pw(); } });
      }
    });
    // mevcut şifreyi doğrular (yanlışsa 400)
    function verify(pass, wrong) {
      var em = email || ((M.user() || {}).email) || '';
      return sb().auth.signInWithPassword({ email: em, password: pass }).then(function (r) {
        if (r.error) { var st = r.error.status || r.status; throw Fail(st === 400 ? wrong : errText(r.error), st); }
        return r;
      });
    }
    function askDelete() {
      var deleting = false;
      M.dialog({
        title: 'Hesabın silinsin mi?',
        body: '<div class="col ac-dlg"><div class="t-bm" style="color:var(--on-surface-variant)">E-postana bir onay bağlantısı gönderilecek. Bağlantıya dokunduğunda hesabın 7 gün sonra, bütün yorumların, beğenilerin, şikâyetlerin, profil fotoğrafın ve hata bildirimlerinle birlikte kalıcı olarak silinir. Bu 7 gün içinde istediğin zaman vazgeçebilirsin.</div>' +
          field('delpw', 'Onaylamak için şifren', { type: 'password', sm: true, ac: 'current-password' }) + '<div class="ac-derr"></div></div>',
        buttons: [
          { text: 'Vazgeç', on: function () { return !deleting; } },
          { text: 'Onay e-postası gönder', cls: 'txt ac-red', on: function (close) {
            var dlg = M.$('.m-dlg'), inp = dlg && dlg.querySelector('input[name="delpw"]'), p = inp ? inp.value : '';
            if (!p || deleting) return false;
            deleting = true; busyBtn(true);
            var em = email || ((M.user() || {}).email) || '';
            verify(p, 'Şifre yanlış').then(function () {
              return sb().rpc('request_account_deletion').then(check);
            }).then(function () {
              return sb().auth.signInWithOtp({ email: em, options: { shouldCreateUser: false, emailRedirectTo: ONAY } }).then(check);
            }).then(function () {
              deleting = false; close();
              S.info = 'Onay bağlantısı e-postana gönderildi. Bağlantıya dokunduğunda hesabın 7 gün sonra silinmek üzere planlanır.';
              if (ctx.alive()) { info(); loadStatus(); }
            }, function (x) {
              deleting = false; busyBtn(false);
              var b = dlg.querySelector('.ac-derr'); if (b) b.innerHTML = errLine(msgOf(x));
            });
            return false;
          } },
        ],
        mount: function (dlg) {
          var inp = dlg.querySelector('input'), send = dlg.querySelector('[data-b="1"]');
          send.disabled = true;
          inp.addEventListener('input', function () { send.disabled = !inp.value || deleting; });
          setTimeout(function () { inp.focus(); }, 50);
        },
      });
      function busyBtn(on) {
        var dlg = M.$('.m-dlg'); if (!dlg) return;
        var send = dlg.querySelector('[data-b="1"]'), cancel = dlg.querySelector('[data-b="0"]');
        send.innerHTML = on ? progress(16) : 'Onay e-postası gönder'; send.disabled = on; cancel.disabled = on;
      }
    }
  }

  // ================================================================ Yorumlarım (ui/MyCommentsPage.kt)
  var DAYF = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Istanbul' });
  var DMF = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'short' }), HMF = new Intl.DateTimeFormat('tr-TR', { hour: '2-digit', minute: '2-digit' });
  function timeText(iso) { var d = new Date(iso); return isNaN(d) ? '' : DMF.format(d).replace('.', '') + ' ' + HMF.format(d); }
  var LON = new Intl.DateTimeFormat('en-US', { timeZone: 'Europe/London', hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' });
  /** İngiltere saatiyle "dd/mm/yyyy" + "HH:mm" -> {at: Date, date: "yyyy-mm-dd"} (core/Models.kt kickoffOf) */
  function london(dmy, hm) {
    var d = /^(\d{1,2})\/(\d{1,2})\/(\d{2}|\d{4})$/.exec(dmy || ''); if (!d) return null;
    var y = d[3].length === 2 ? 2000 + +d[3] : +d[3];
    var t = /^(\d{1,2}):(\d{2})$/.exec(hm || '') || [0, 12, 0];
    var guess = Date.UTC(y, +d[2] - 1, +d[1], +t[1], +t[2]);
    var p = {}; LON.formatToParts(new Date(guess)).forEach(function (x) { p[x.type] = x.value; });
    var off = Date.UTC(+p.year, +p.month - 1, +p.day, +p.hour % 24, +p.minute) - guess;
    return { at: new Date(guess - off), date: y + '-' + two(+d[2]) + '-' + two(+d[1]) };
  }
  function csvRows(path) {
    return M.text(path, { maxAge: 3600e3 }).then(function (t) { return M.csv(String(t || '').replace(/^﻿/, '')); }).catch(function () { return []; });
  }
  /** forum anahtarı -> maç: önce bülten (dün..+7 gün), yoksa sezon dosyası (lig: fikstür + oynanmış maçlar; kupa / Avrupa: tur + ayak) */
  var bulletinP = null;
  function bulletinMatches() {
    if (bulletinP) return bulletinP;
    bulletinP = M.bulletin.index().then(function (idx) {
      var days = (idx && idx.days || []).map(function (d) { return d.date; });
      return Promise.all(days.map(function (d) {
        return M.bulletin.day(d).then(function (x) { return ((x && x.matches) || []).map(function (m) { return { m: m, day: d }; }); }, function () { return []; });
      }));
    }).then(function (all) { return [].concat.apply([], all); }, function () { return []; });
    bulletinP.then(function (l) { if (!l.length) bulletinP = null; });
    return bulletinP;
  }
  function findMatch(key) {
    var k = String(key || '').split('|');
    if (k.length < 4) return Promise.resolve(null);
    var code = k[0], season = k[1], home = k[2], away = k[3], stage = k[4], leg = k[5] || '';
    return bulletinMatches().then(function (list) {
      var cands = list.filter(function (x) { return x.m.comp === code && x.m.homeRaw === home && x.m.awayRaw === away; });
      if (!cands.length) return null;
      return M.need('forum').then(function () {
        return Promise.all(cands.map(function (x) { return M.forum.key(x.m).then(function (fk) { return fk === key ? x : null; }, function () { return null; }); }));
      }).then(function (r) { return r.filter(Boolean)[0] || null; }, function () { return cands[0]; });
    }).then(function (hit) {
      if (hit) return { day: hit.day, key: hit.m.key, comp: code, kickoff: hit.m.kickoff, predictable: hit.m.predictable !== false };
      var c = M.comp(code);
      var files = c.domestic ? ['data/schedule/' + season + '/' + code + '.csv', 'data/' + season + '/' + code + '.csv']
        : ['data/' + c.dir + season + '/' + code + '.csv'];
      return Promise.all(files.map(csvRows)).then(function (sets) {
        var r = null;
        sets.some(function (rows) {
          r = rows.filter(function (x) {
            return x.HomeTeam === home && x.AwayTeam === away && (c.domestic || stage == null ||
              (String(x.Stage || '').trim() === stage && (isNaN(parseInt(x.Leg, 10)) ? '' : String(parseInt(x.Leg, 10))) === leg));
          })[0] || null;
          return !!r;
        });
        if (!r) return null;
        var k2 = london(r.Date, r.Time); if (!k2) return null;
        return { day: M.date.ymd(k2.at), key: code + '|' + k2.date + '|' + home + '|' + away, comp: code, kickoff: k2.at.toISOString(), predictable: k2.date >= '2026-12-01' };
      });
    }).catch(function () { return null; });
  }

  M.findForumMatch = findMatch; // ortak forum (forum.js) maç başlıkları için

  M.page('yorumlarim', {
    title: function () { return 'Yorumlarım'; },
    render: function (ctx) {
      var el = ctx.el, S = { list: null, error: null, found: {}, uid: null };
      function draw() {
        var u = M.user();
        if (!u) { el.innerHTML = '<div class="ac-guest">Yorumlarını görmek için üye girişi yap.</div>'; return; }
        var list = S.list, h = '<div class="ac-mc">';
        if (list == null && S.error == null) h += M.spinner();
        else if ((!list || !list.length) && S.error == null) h += M.empty('edit', 'Henüz yorum yazmadın', 'Maç sayfasının Forum sekmesinden yorum yazabilirsin; yazdıkların burada toplanır.');
        else if (!list || !list.length) h += '<div class="t-bm c-err ac-ce">' + M.esc(S.error) + '</div>';
        else {
          h += '<div class="t-lm c-var ac-cnt">' + list.length + ' yorum</div>' + (S.error ? '<div class="t-lm c-err">' + M.esc(S.error) + '</div>' : '');
          h += list.map(card).join('');
        }
        el.innerHTML = h + '</div>';
      }
      function card(c) {
        var p = String(c.matchKey || '').split('|'), f = S.found[c.matchKey];
        // takım tribünü (forum.js tribuneKey: "tribun|<takım>")
        var tt = p[0] === 'tribun' && p[1] ? String(c.matchKey).slice(7) : null;
        var comp = f ? f.comp : p[0], cc = comp && !tt ? M.comp(comp) : null;
        var meta = tt ? 'Tribün' : [cc && cc.title ? cc.title : null, f && f.kickoff ? DAYF.format(new Date(f.kickoff)) : null].filter(Boolean).join(' • ');
        return M.card('<div class="ac-cc"><div class="t-ts w7 ac-ct">' + M.esc(tt ? M.team(tt) + ' Tribünü' : M.team(p[2] || '') + ' – ' + M.team(p[3] || '')) + '</div>' +
          (meta ? '<div class="t-ls c-var">' + M.esc(meta) + '</div>' : '') +
          '<div class="ac-cm">' + (c.parentId != null ? '<span class="t-ls c-pri">↪ Yanıt</span>' : '') +
          (c.hidden ? '<span class="t-ls ac-hid">Şikâyetler nedeniyle gizlendi</span>' : '') +
          '<span class="t-ls c-var">' + M.esc(timeText(c.createdAt)) + '</span>' + (c.likes > 0 ? '<span class="t-ls c-var">♥ ' + c.likes + '</span>' : '') + '</div>' +
          (M.forum && M.forum.pickHtml ? M.forum.pickHtml(M.forum.pickView(c, f)) : '') +
          '<div class="t-bm ac-cb2">' + M.esc(c.body) + '</div>' +
          '<div class="ac-ca">' + (f || tt ? '<button type="button" class="btn txt" data-see="' + c.id + '">Yerinde gör</button>' : '') +
          '<button type="button" class="btn txt c-err" data-del="' + c.id + '">Sil</button></div></div>', { attrs: ' data-id="' + c.id + '"' });
      }
      function load() {
        var u = M.user(); S.uid = u ? u.id : null;
        if (!u || !sb()) { draw(); return; }
        S.list = null; S.error = null; draw();
        // tahmin başlıkları için forum.js (forum_v54.sql sütunları yoksa eski sorgu)
        M.need('forum').catch(function () {}).then(function () {
          var cols = 'id,match_key,body,created_at,parent_id,hidden,comment_likes(count)';
          var q = function (x) { return x.eq('user_id', u.id).order('created_at', { ascending: false }).limit(1000); };
          return M.forum && M.forum.select ? M.forum.select(sb(), cols, q) : q(sb().from('comments').select(cols));
        }).then(check).then(function (r) {
            S.list = (r.data || []).filter(function (o) { return o && o.id != null; }).map(function (o) {
              return { id: o.id, matchKey: o.match_key || '', body: o.body || '', createdAt: o.created_at, parentId: o.parent_id == null ? null : o.parent_id, hidden: !!o.hidden,
                likes: (o.comment_likes && o.comment_likes[0] && o.comment_likes[0].count) || 0, pick: o.pick || null, pickKo: o.pick_ko || null, pickHit: o.pick_hit == null ? null : +o.pick_hit };
            });
            S.error = null;
          }, function (e) { S.error = msgOf(e); }).then(function () {
            if (!ctx.alive()) return;
            draw();
            // maçları bul (Yerinde gör ve tarih için)
            var keys = {}; (S.list || []).forEach(function (c) { keys[c.matchKey] = 1; });
            Object.keys(keys).forEach(function (k) {
              findMatch(k).then(function (f) {
                if (!f || !ctx.alive()) return;
                S.found[k] = f;
                (S.list || []).forEach(function (c) {
                  if (c.matchKey !== k) return;
                  var old = el.querySelector('.sc[data-id="' + c.id + '"]');
                  if (old) old.replaceWith(M.h(card(c)));
                });
              });
            });
          });
      }
      var off = M.sub('account', function () { if (!ctx.alive()) { off(); return; } var u = M.user(); if ((u ? u.id : null) !== S.uid) load(); });
      M.on(el, 'click', '[data-see]', function (e, b) {
        var id = +b.getAttribute('data-see'), c = (S.list || []).filter(function (x) { return x.id === id; })[0], f = c && S.found[c.matchKey];
        if (c && c.matchKey.indexOf('tribun|') === 0) { M.go('tribun', c.matchKey.slice(7), id); return; }
        if (!f) return;
        if (!f.predictable) { M.toast('Bu maçın forumu artık açık değil.'); return; }
        // maç sayfası, Forum sekmesi bu yoruma kaydırılmış (#/mac/<gün>/<anahtar>/<yorum kimliği>, detail.js ctx.focus)
        M.go('mac', f.day, f.key, id);
      });
      M.on(el, 'click', '[data-del]', function (e, b) {
        var id = +b.getAttribute('data-del'), c = (S.list || []).filter(function (x) { return x.id === id; })[0];
        if (!c) return;
        var deleting = false;
        M.dialog({
          title: 'Yorumu sil', body: c.parentId == null ? 'Bu yorum ve altındaki yanıtlar kalıcı olarak silinecek.' : 'Bu yanıt kalıcı olarak silinecek.',
          buttons: [
            { text: 'Vazgeç', on: function () { return !deleting; } },
            { text: 'Sil', cls: 'txt ac-red', on: function (close) {
              if (deleting) return false;
              deleting = true;
              var dlg = M.$('.m-dlg'); if (dlg) M.$$('[data-b]', dlg).forEach(function (x) { x.disabled = true; });
              sb().from('comments').delete().eq('id', id).then(check).then(function () {
                S.list = (S.list || []).filter(function (x) { return x.id !== id && x.parentId !== id; }); S.error = null;
              }, function (x) { S.error = msgOf(x); }).then(function () { deleting = false; close(); if (ctx.alive()) draw(); });
              return false;
            } },
          ],
        });
      });
      load();
    },
  });

  // ================================================================ Sürüm geçmişi (ui/ChangelogPage.kt, data/Changelog.kt)
  var API = 'https://api.github.com/repos/oguzkazankaya/mactahmin-app/releases?per_page=100';
  var TECH = /^[a-z]+_v\d+\b|\.sql\b|\bv\d+\.sql/;
  var HIDE_PREFIX = ['site', 'bülten', 'derleme düzeltmesi', 'henüz uygulanmadı', 'sanal telefon', 'ekran görüntüsü testi', 'iş akışı'];
  var HIDE_ANY = ['[yayınsız]', 'derleme günlüğü', 'ekran görüntüsü testleri'];
  var HIDDEN = { 'v1.1.84': 1 };
  var CURATED = {
    2: ['İlk sürüm', ['Süper Lig, Premier League, La Liga, Bundesliga, Serie A, Ligue 1 ve Avrupa kupaları için maç tahminleri', 'Lig ve Avrupa reytingleri birbirinden ayrı hesaplanır', 'Avrupa kupalarında resmi puan tablosu, eleme turları ve kalan maçlar', 'Uygulama içinden güncelleme']],
    3: ['Ana sayfa yenilendi', ['Tarih şeridi ve oklarla günler arasında gezinme', 'Maçlar lig başlıkları altında; ligler gizlenip gösterilebilir', 'Geçmiş günlerde maç sonuçları ve şut / korner istatistikleri']],
    4: ['Olası skor', ['Olası skor önce en olası sonuca (1, X, 2) göre seçilir (ör. 1-1 yerine 2-1)']],
    6: ['Korner ve kart tahminleri', ['Korner ve kart (sarı + kırmızı) tahminleri', 'Belirgin tahmin kutusu ve olasılıklarıyla beklenen olaylar', 'Geçmiş maçlarda tutan tahminlere yeşil tik, tutmayanlara kırmızı çarpı', 'Geçmiş maç tahminleri yalnızca maç öncesi verilerle hesaplanır', 'Puan durumunda takım adının yanında reyting']],
    7: ['10.000 maçlık simülasyon', ['Her maç 10.000 kez simüle edilir (reyting + maç istatistikleri)', 'Her tahmin türünden en olası durum önerilir', 'Tek sayfa tasarım; maç analizinde o ligin puan durumu', 'Bütün takım adları düzeltildi (ör. Hull City, Leeds United, Bayern Münih)']],
    8: ['Canlı skorlar', ['Bugünün maçlarında canlı skor ve dakika (30 saniyede bir)', 'Kompakt maç listesi', 'Lig başlığına dokununca puan durumu, ok ile gizle / göster', 'MS & KG kombinasyonları']],
    10: ['Yatay maç satırı ve gol efekti', ['Maç satırı "Ev - Deplasman"; biten maçta MS, canlı maçta kırmızı skor ve dakika', 'Canlı maçta gol olunca satırda gol efekti ve "GOL!" etiketi', 'Maç analizi yatay sekmelere bölündü']],
    11: ['Takım sayfası', ['Takım adına dokununca takım sayfası: sezon özeti, sıradaki maçlar, maç geçmişi', 'Biten maçta skor ve altında tahminimiz (✓ / ✗)', 'Beklenen gol Sonuç & Gol sekmesine taşındı', 'Çifte şans önerisi kaldırıldı']],
  };
  function order(v) {
    var p = String(v || '').trim().replace(/^v/, '').split('.');
    if (p.length !== 3 || p.some(function (x) { return !/^\d+$/.test(x); })) return null;
    return +p[0] * 1e9 + +p[1] * 1e6 + +p[2];
  }
  function hidden(t) {
    var l = t.toLocaleLowerCase('tr');
    return TECH.test(t) || HIDE_PREFIX.some(function (x) { return l.indexOf(x) === 0; }) || HIDE_ANY.some(function (x) { return l.indexOf(x) >= 0; });
  }
  /** Sürüm notu -> maddeler (Changelog.kt split ile aynı kurallar) */
  function split(body) {
    var items = [], bullets = [], seen = {}, skipDetail = false;
    String(body || '').split(/\r?\n/).forEach(function (raw) {
      var tr = raw.trim(), t = tr;
      if (t.indexOf('- ') === 0) t = t.slice(2); if (t.indexOf('• ') === 0) t = t.slice(2); t = t.trim();
      if (!t) return;
      var bullet = tr.indexOf('- ') === 0;
      var paragraph = !bullet && t.length > 80 && (/\.$/.test(t) || /\.\)$/.test(t));
      if (paragraph && (items.length || skipDetail)) {
        if (!skipDetail && items[items.length - 1].detail == null) items[items.length - 1].detail = t;
        return;
      }
      if (hidden(t)) { skipDetail = true; return; }
      skipDetail = false;
      var key = t.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
      if (seen[key]) { skipDetail = true; return; }
      seen[key] = 1;
      items.push({ text: t, detail: null, heading: false }); bullets.push(bullet);
    });
    items.forEach(function (it, i) { if (!bullets[i] && bullets[i + 1]) it.heading = true; });
    return items;
  }
  function parse(arr) {
    var out = [];
    (Array.isArray(arr) ? arr : []).forEach(function (o) {
      if (!o || o.draft || o.prerelease) return;
      var tag = String(o.tag_name || '');
      if (HIDDEN[tag]) return;
      var ord = order(tag); if (ord == null) return;
      var date = o.published_at ? new Date(o.published_at) : null; if (date && isNaN(date)) date = null;
      var cur = /^v1\.0\./.test(tag) ? CURATED[parseInt(tag.split('.').pop(), 10)] : null;
      var title = cur ? cur[0] : '', items = cur ? cur[1].map(function (x) { return { text: x }; }) : split(o.body);
      out.push({ version: tag.replace(/^v/, ''), order: ord, date: date, title: title, items: items.length ? items : [{ text: 'Küçük düzeltmeler ve iyileştirmeler' }] });
    });
    return out;
  }
  function loadNotes() {
    return fetch(API, { headers: { Accept: 'application/vnd.github+json' } }).then(function (r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      return r.text();
    }).then(function (t) { ls('santra-surumler', t); return t; }).catch(function () { return ls('santra-surumler'); }).then(function (text) {
      var gh = [];
      try { gh = text ? parse(JSON.parse(text)) : []; } catch (e) { gh = []; }
      var known = {}; gh.forEach(function (n) { known[n.version] = 1; });
      Object.keys(CURATED).forEach(function (c) {
        var v = '1.0.' + c; if (known[v]) return;
        gh.push({ version: v, order: order(v) || 0, date: null, title: CURATED[c][0], items: CURATED[c][1].map(function (x) { return { text: x }; }) });
      });
      var seen = {};
      return gh.filter(function (n) { if (seen[n.version]) return false; seen[n.version] = 1; return true; }).sort(function (a, b) { return b.order - a.order; });
    });
  }
  var NOTEF = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Istanbul' });
  var NOTEH = new Intl.DateTimeFormat('tr-TR', { hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Istanbul' });
  var notesP = null;

  // ---------------------------------------------------------------- yasal metinler (gizlilik, kullanım koşulları)
  // Masaüstü sayfası açılınca ana ekrandan açılmış web uygulamasında geri dönülemiyordu: metin sitedeki sayfadan
  // alınıp kabuğun içinde, geri oklu kendi sayfasında gösterilir (tek kaynak: tools/site/build.py)
  var DOCS = { gizlilik: 'Gizlilik politikası', 'forum-kurallari': 'Kullanım koşulları' };
  var LINKS = { '/gizlilik': '#/belge/gizlilik', '/forum-kurallari': '#/belge/forum-kurallari', '/hesap-sil': '#/uyelik', '/hesap': '#/uyelik' };
  M.page('belge', {
    title: function (p) { return DOCS[p.args[0]] || 'Gizlilik ve koşullar'; },
    render: function (ctx) {
      var el = ctx.el, slug = DOCS[ctx.p.args[0]] ? ctx.p.args[0] : 'gizlilik';
      el.innerHTML = '<div class="center" style="height:100%;padding:0">' + progress(40) + '</div>';
      return M.text('/' + slug + '.html', { maxAge: 3600e3 }).then(function (html) {
        if (!ctx.alive()) return;
        var doc = new DOMParser().parseFromString(html, 'text/html'), body = doc.querySelector('.prose');
        if (!body) throw new Error('metin yok');
        M.$$('script,style,form,button,input', body).forEach(function (x) { x.parentNode.removeChild(x); });
        M.$$('a[href]', body).forEach(function (a) {
          var h = a.getAttribute('href'), k = h.replace(/\.html$/, '').replace(/^https:\/\/santralive\.com/, '');
          if (LINKS[k]) { a.setAttribute('href', LINKS[k]); a.removeAttribute('target'); }
          else if (/^https?:/.test(h)) { a.setAttribute('target', '_blank'); a.setAttribute('rel', 'noopener'); }
        });
        var lead = doc.querySelector('.page-head p');
        el.innerHTML = '<div class="ac-cl"><div class="sc ac-doc">' + (lead ? '<p class="ac-lead">' + M.esc(lead.textContent) + '</p>' : '') + body.innerHTML + '</div></div>';
      }).catch(function () {
        if (ctx.alive()) el.innerHTML = '<div class="ac-cl">' + M.infoCard('Metin yüklenemedi. İnternet bağlantını kontrol et.') + '</div>';
      });
    },
  });

  M.page('hakkinda', {
    title: function () { return 'Yenilikler'; },
    render: function (ctx) {
      var el = ctx.el, st = ctx.state;
      el.innerHTML = '<div class="center" style="height:100%;padding:0">' + progress(40) + '</div>';
      if (!notesP) { notesP = loadNotes(); notesP.then(function (l) { if (!l.length) notesP = null; }); }
      return notesP.then(function (list) {
        if (!ctx.alive()) return;
        var credits = '<div class="t-ls c-var ac-cred">Bildirim sesleri: gol sevinci "Crowd Cheering Sounds" – Gregor Quendel (CC BY 4.0, OpenGameArt), bitiş düdüğü – splicesound (CC0, Freesound). Seslerin kısaltılmış hâlleri kullanılmaktadır.<br>' +
          'Yazı tipi: Plus Jakarta Sans – The Plus Jakarta Sans Project Authors (SIL Open Font License 1.1).</div>';
        if (!list.length) { el.innerHTML = '<div class="ac-cl">' + M.infoCard('Yenilikler yüklenemedi. İnternet bağlantını kontrol et.') + credits + '</div>'; return; }
        el.innerHTML = '<div class="ac-cl"><div class="sc ac-vp"></div><div class="ac-nw"></div>' + credits + '</div>';
        function idx() { var i = -1; list.some(function (n, j) { if (n.version === st.sel) { i = j; return true; } return false; }); return i >= 0 ? i : 0; }
        function picker() {
          var i = idx(), n = list[i];
          el.querySelector('.ac-vp').innerHTML = '<button type="button" class="ib" data-v="-1" aria-label="Daha yeni sürüm"' + (i > 0 ? '' : ' disabled') + '>' + M.icon('left') + '</button>' +
            '<div class="f1 ac-vc"><button type="button" class="ac-vb" data-v="pick" aria-label="Sürüm seç"><span class="ac-vt"><span class="t-tm w7">Sürüm ' + M.esc(n.version) + '</span>' + M.icon('drop', 24) + '</span>' +
            '<span class="t-ls c-var">' + (i === 0 ? 'en yeni  ·  ' : '') + (i + 1) + ' / ' + list.length + '</span></button></div>' +
            '<button type="button" class="ib" data-v="1" aria-label="Daha eski sürüm"' + (i < list.length - 1 ? '' : ' disabled') + '>' + M.icon('right') + '</button>';
        }
        function note(anim) {
          var n = list[idx()], h = '<div class="t-tm w7">Sürüm ' + M.esc(n.version) + '</div>';
          if (n.date) h += '<div class="t-ls c-var">' + M.esc(NOTEF.format(n.date) + ', ' + NOTEH.format(n.date)) + '</div>';
          if (n.title) h += '<div class="t-ts c-pri ac-nt">' + M.esc(n.title) + '</div>';
          h += '<div class="ac-ni">' + n.items.map(function (it, i) {
            if (it.heading) return '<div class="t-ts c-pri ac-nh' + (i === 0 ? ' first' : '') + '">' + M.esc(it.text) + '</div>';
            return '<div class="ac-nb"><span class="t-bm c-pri">•  </span><div class="f1"><div class="t-bm">' + M.esc(it.text) + '</div>' +
              (it.detail ? '<div class="t-bs c-var ac-nd">' + M.esc(it.detail) + '</div>' : '') + '</div></div>';
          }).join('') + '</div>';
          var w = el.querySelector('.ac-nw');
          w.innerHTML = '<div class="sc ac-note2' + (anim ? ' ac-fade' : '') + '">' + h + '</div>';
        }
        function pick(i) { st.sel = list[Math.max(0, Math.min(list.length - 1, i))].version; picker(); note(true); }
        picker(); note(false);
        M.on(el, 'click', '[data-v]', function (e, b) {
          var v = b.getAttribute('data-v'), i = idx();
          if (v !== 'pick') return pick(i + +v);
          var dayF = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Istanbul' });
          M.dropdown(b, list.map(function (r, j) {
            return { html: '<span class="col" style="align-items:flex-start;text-align:left"><span' + (j === i ? ' class="w7"' : '') + '>Sürüm ' + M.esc(r.version) + '</span>' +
              (r.date ? '<span class="t-ls c-var">' + M.esc(dayF.format(r.date)) + '</span>' : '') + '</span>', fn: function () { pick(j); } };
          }));
          // DropdownMenu heightIn(max = 420.dp), seçicinin altında ortada
          var pop = M.$('.m-pop'); if (pop) {
            var r = b.getBoundingClientRect();
            pop.style.maxHeight = Math.min(420, innerHeight - r.bottom - 20) + 'px';
            var on = pop.querySelectorAll('.pi')[i]; if (on) on.scrollIntoView({ block: 'center' });
          }
        });
      });
    },
  });

  // ================================================================ İstek, öneri ve hata bildir (BugReportDialog)
  function shrink(file) {
    return new Promise(function (ok, bad) {
      var url = URL.createObjectURL(file), img = new Image();
      img.onload = function () {
        URL.revokeObjectURL(url);
        var k = Math.min(1, 1600 / Math.max(img.width, img.height)), c = document.createElement('canvas');
        c.width = Math.max(1, Math.round(img.width * k)); c.height = Math.max(1, Math.round(img.height * k));
        c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
        c.toBlob(function (b) { b ? ok(b) : bad(new Error('blob')); }, 'image/jpeg', 0.82);
      };
      img.onerror = function () { URL.revokeObjectURL(url); bad(new Error('img')); };
      img.src = url;
    });
  }
  function uuid() {
    if (window.crypto && crypto.randomUUID) return crypto.randomUUID();
    var b = new Uint8Array(16); crypto.getRandomValues(b); b[6] = (b[6] & 15) | 64; b[8] = (b[8] & 63) | 128;
    var h = Array.prototype.map.call(b, function (x) { return (x + 256).toString(16).slice(1); }).join('');
    return h.slice(0, 8) + '-' + h.slice(8, 12) + '-' + h.slice(12, 16) + '-' + h.slice(16, 20) + '-' + h.slice(20);
  }
  M.bugReport = function () {
    var photos = [], sending = false, error = null, u = M.user();
    M.dialog({
      title: 'İstek, öneri ve hata bildir',
      body: '<div class="col ac-dlg ac-bug"><div class="t-bs">İsteğini, önerini ya da gördüğün hatayı yaz (hata ise hangi ekranda ve hangi maçta gördüğünü de ekle). Uygulama sürümü ve telefon modeli otomatik eklenir.</div>' +
        field('body', 'Mesajın', { area: true, max: 3000, sm: true }) +
        field('contact', 'E-posta (isteğe bağlı, dönüş için)', { type: 'email', value: (u && u.email) || '', max: 200, sm: true, ac: 'email' }) +
        '<div class="ac-ph"></div><input type="file" accept="image/*" multiple hidden><div class="ac-berr"></div></div>',
      buttons: [
        { text: 'Vazgeç', on: function () { return !sending; } },
        { text: 'Gönder', on: function (close) { send(close); return false; } },
      ],
      mount: function (dlg) {
        var ta = dlg.querySelector('textarea'), file = dlg.querySelector('input[type=file]'), btn = dlg.querySelector('[data-b="1"]');
        function upd() { btn.disabled = sending || ta.value.trim().length < 5; }
        ta.addEventListener('input', upd); upd();
        // en fazla 8 satır büyür (minLines 4, maxLines 8)
        ta.addEventListener('input', function () { ta.style.height = 'auto'; ta.style.height = Math.min(ta.scrollHeight, 8 * 24 + 32) + 'px'; });
        dlg.addEventListener('click', function (e) {
          if (e.target.closest('[data-ph="add"]')) { if (!sending) file.click(); return; }
          var x = e.target.closest('[data-rm]'); if (x) { photos.splice(+x.getAttribute('data-rm'), 1); thumbs(); }
        });
        file.addEventListener('change', function () {
          var files = Array.prototype.slice.call(file.files || []), room = Math.max(0, 3 - photos.length), take = files.slice(0, room);
          file.value = '';
          Promise.all(take.map(function (f) { return shrink(f).then(function (b) { return b; }, function () { return null; }); })).then(function (bs) {
            var added = bs.filter(Boolean);
            error = files.length > take.length ? 'En fazla 3 fotoğraf eklenebilir' : added.length < take.length ? 'Bazı fotoğraflar açılamadı' : null;
            photos = photos.concat(added).slice(0, 3); thumbs();
          });
        });
        thumbs();
        setTimeout(function () { ta.focus(); }, 50);
      },
    });
    function dlgEl() { return M.$('.m-dlg'); }
    function thumbs() {
      var d = dlgEl(); if (!d) return;
      d.querySelector('.ac-ph').innerHTML = photos.map(function (b, i) {
        if (!b._url) b._url = URL.createObjectURL(b);
        return '<span class="ac-th"><img src="' + b._url + '" alt="Eklenen fotoğraf ' + (i + 1) + '"><button type="button" data-rm="' + i + '" aria-label="Kaldır">✕</button></span>';
      }).join('') + (photos.length < 3 ? '<button type="button" class="btn out ac-addph" data-ph="add"' + (sending ? ' disabled' : '') + '>' + (photos.length ? '+ Fotoğraf' : 'Fotoğraf ekle (en fazla 3)') + '</button>' : '');
      d.querySelector('.ac-berr').innerHTML = errLine(error);
    }
    function busy(on) {
      var d = dlgEl(); if (!d) return;
      var send = d.querySelector('[data-b="1"]'), cancel = d.querySelector('[data-b="0"]');
      send.innerHTML = on ? progress(16) : 'Gönder'; send.disabled = on; cancel.disabled = on;
      var add = d.querySelector('[data-ph="add"]'); if (add) add.disabled = on;
    }
    function send(close) {
      var d = dlgEl(); if (!d || sending) return;
      var body = d.querySelector('textarea').value.trim(), contact = d.querySelector('input[name="contact"]').value.trim();
      if (body.length < 5) return;
      if (!sb()) { error = 'Bağlantı kurulamadı, internetini kontrol et'; thumbs(); return; }
      sending = true; error = null; busy(true); thumbs();
      var day = new Date(), stamp = day.getFullYear() + two(day.getMonth() + 1) + two(day.getDate()), paths = [];
      photos.reduce(function (p, b) {
        return p.then(function () {
          var path = stamp + '/' + uuid() + '.jpg';
          return sb().storage.from('hata-ekleri').upload(path, b, { contentType: 'image/jpeg' }).then(function (r) {
            if (r.error) { var raw = String(r.error.message || '').toLowerCase(); throw Fail(r.error.statusCode == 413 || /size/.test(raw) ? 'Fotoğraf çok büyük' : 'Fotoğraf yüklenemedi'); }
            paths.push(path);
          }, function (x) { throw x && x.forum ? x : Fail('Fotoğraf yüklenemedi, internetini kontrol et'); });
        });
      }, Promise.resolve()).then(function () {
        var row = { body: body.slice(0, 3000), source: 'web', device: navigator.userAgent.slice(0, 120), attachments: paths };
        if (contact) row.contact = contact.slice(0, 200);
        return sb().from('bug_reports').insert(row).then(check);
      }).then(function () {
        sending = false; close();
        M.toast('Mesajın alındı, teşekkürler!');
      }, function (x) {
        sending = false; error = msgOf(x); busy(false); thumbs();
      });
    }
  };
})();
