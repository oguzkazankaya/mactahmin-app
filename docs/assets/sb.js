// Santra Live — Supabase bağlantısı ve ortak yardımcılar (herkese açık anahtar; yetkiyi veritabanı kuralları verir)
window.SANTRA = (function () {
  var URL = 'https://pvthsrzrurautohnwhnn.supabase.co';
  var KEY = 'sb_publishable_l12kiNmhEIgm8R8c6f3iIw_ArDiXGBJ';
  // "Beni hatırla" kapalı girildiyse (uygulamadaki gibi, mobil sitenin giriş ekranı): tarayıcı kapanıp açılınca oturum
  // bu cihazda düşer (sunucuya istek atılmaz; sessionStorage tarayıcı oturumu boyunca durur)
  try {
    if (localStorage.getItem('santra-hatirla') === '0' && !sessionStorage.getItem('santra-oturum')) localStorage.removeItem('santra-auth');
  } catch (e) {}
  var client = window.supabase.createClient(URL, KEY, {
    auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: false, storageKey: 'santra-auth' }
  });
  function tr(err) {
    if (!err) return '';
    var raw = ((err.code || '') + ' ' + (err.message || '') + ' ' + (err.error_description || '')).toLowerCase();
    if (/not confirmed|email_not_confirmed/.test(raw)) return 'E-posta adresini henüz onaylamadın. Gelen kutunu (ve spam klasörünü) kontrol et.';
    if (/invalid login|invalid_credentials/.test(raw)) return 'E-posta ya da şifre yanlış.';
    if (/already registered|user_already_exists|email_exists/.test(raw)) return 'Bu e-posta adresiyle zaten bir hesap var.';
    if (/same_password|should be different/.test(raw)) return 'Yeni şifre eskisiyle aynı olamaz.';
    if (/weak|at least 6|password should/.test(raw)) return 'Şifre en az 6 karakter olmalı.';
    if (/adult_required/.test(raw)) return 'Üye olmak için 18 yaşından büyük olmalısın.';
    if (/too_fast/.test(raw)) return 'Çok sık gönderiyorsun, biraz bekleyip tekrar dene.';
    // yetkili seviyeleri (supabase/roles_v51.sql; data/Forum.kt ile aynı)
    if (/target_supervisor/.test(raw)) return 'Admin hesabına işlem yapılamaz.';
    if (/target_admin/.test(raw)) return 'Bu yetkiliye yalnızca Admin işlem yapabilir.';
    if (/role_in_use/.test(raw)) return 'Bu rolde üye var; önce onların rolünü değiştir.';
    if (/last_role/.test(raw)) return 'En az bir rol kalmalı.';
    if (/role_name_reserved/.test(raw)) return '"Admin" adı bir role verilemez.';
    if (/role_name_taken/.test(raw)) return 'Bu adda bir rol zaten var.';
    if (/role_name/.test(raw)) return 'Rolün adı 2-30 harf olmalı.';
    if (/role_missing/.test(raw)) return 'Rol bulunamadı, listeyi yenile.';
    if (/role_not_assignable/.test(raw)) return 'Bu rolü yalnızca Admin verebilir.';
    if (/target_other/.test(raw)) return "Bu moderatör başka bir Supervisor'ın ekibinde.";
    if (/target_banned/.test(raw)) return 'Engelli üyeye yetki verilemez.';
    if (/\bself\b/.test(raw)) return 'Kendi yetkini değiştiremezsin.';
    if (/forbidden/.test(raw)) return 'Bu işlem için yetkin yok.';
    if (/rate limit|429|email_send_rate/.test(raw)) return 'Çok fazla deneme yapıldı, biraz sonra tekrar dene.';
    if (/database error saving|duplicate|unexpected_failure/.test(raw)) return 'Kayıt tamamlanamadı, kullanıcı adı alınmış olabilir.';
    if (/invalid format|unable to validate email|email_address_invalid/.test(raw)) return 'Geçerli bir e-posta adresi gir.';
    if (/failed to fetch|network/.test(raw)) return 'Bağlantı kurulamadı, internetini kontrol et.';
    return 'Bir hata oluştu: ' + (err.message || raw);
  }
  function el(id) { return document.getElementById(id); }
  function show(id, on) { var e = el(id); if (e) e.classList.toggle('hidden', on === false); }
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  function when(iso) {
    try { return new Date(iso).toLocaleString('tr-TR', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Istanbul' }); }
    catch (e) { return iso; }
  }
  return { client: client, tr: tr, el: el, show: show, esc: esc, when: when, url: URL, key: KEY };
})();
