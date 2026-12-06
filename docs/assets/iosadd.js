// iPhone / iPad: "Ana Ekrana Ekle" ekranını site açamaz (Apple izin vermiyor). [data-iosadd] düğmesine basılınca
// ekranın altında dokunulacak Safari düğmesinin üstünde zıplayan ok ve kısa adımlar gösterilir.
// iOS 26 Safari: adres çubuğunun solundaki ≡ → Paylaş → Ana Ekrana Ekle; eski sürümler: alttaki Paylaş → Ana Ekrana Ekle.
(function () {
  var ua = navigator.userAgent;
  var ios = /iPhone|iPad|iPod/.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  var standalone = navigator.standalone === true || (window.matchMedia && matchMedia('(display-mode: standalone)').matches);
  var safari = ios && !/CriOS|FxiOS|EdgiOS|OPiOS/.test(ua);
  var v = +((ua.match(/Version\/(\d+)/) || [])[1] || 0);
  var ipad = /iPad/.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  var nu = v >= 26;
  document.querySelectorAll('.ios-here').forEach(function (e) { e.hidden = !(ios && !standalone); });
  function show() {
    var old = document.querySelector('.iosx'); if (old) old.remove();
    var share = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2.5 7.8 6.7l1.4 1.4L11 6.3V15h2V6.3l1.8 1.8 1.4-1.4zM6 10h2v2H6v8h12v-8h-2v-2h2a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z" fill="currentColor"/></svg>';
    var add = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3zm0 2a1 1 0 0 0-1 1v12a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V6a1 1 0 0 0-1-1zm5 3h2v3h3v2h-3v3h-2v-3H8v-2h3z" fill="currentColor"/></svg>';
    var steps = !safari ? ['Adres çubuğundaki <b>Paylaş</b> ' + share + ' simgesine dokun', '<b>Ana Ekrana Ekle</b> ' + add + '\'ye dokun', 'Sağ üstte <b>Ekle</b>'] :
      nu ? ['Aşağıdaki <b>≡</b> düğmesine dokun', '<b>Paylaş</b> ' + share + '\'a dokun', '<b>Ana Ekrana Ekle</b> ' + add + ' → <b>Ekle</b>'] :
      ['Aşağıdaki <b>Paylaş</b> ' + share + ' düğmesine dokun', '<b>Ana Ekrana Ekle</b> ' + add + '\'ye dokun', 'Sağ üstte <b>Ekle</b>'];
    // ok nerede: iOS 26'da ≡ adres çubuğunun solunda, eski iPhone'da Paylaş ortada; iPad'de ve Chrome'da sağ üstte
    var top = ipad || !safari, left = top ? 'calc(100% - 64px)' : nu ? '27%' : '50%';
    var box = document.createElement('div');
    box.className = 'iosx' + (top ? ' top' : '');
    box.setAttribute('role', 'dialog'); box.setAttribute('aria-label', 'Ana ekrana ekle');
    box.innerHTML = '<div class="iosx-card"><img src="/assets/apple-touch-icon.png?v=2" alt=""><b>Santra Live\'ı ana ekranına ekle</b>' +
      '<ol>' + steps.map(function (s) { return '<li>' + s + '</li>'; }).join('') + '</ol>' +
      '<button type="button" class="btn green">Tamam</button></div><div class="iosx-arrow" style="left:' + left + '" aria-hidden="true">' + (top ? '↑' : '↓') + '</div>';
    box.addEventListener('click', function (e) { if (e.target === box || e.target.closest('button')) box.remove(); });
    document.body.appendChild(box);
  }
  document.querySelectorAll('[data-iosadd]').forEach(function (b) {
    b.addEventListener('click', function (e) { if (ios && !standalone) { e.preventDefault(); show(); } });
  });
})();
