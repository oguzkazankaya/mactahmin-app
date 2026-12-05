// Santra Live — hesap eşitleme (uygulamayla aynı hesap verisi; biri değişince öbürü en geç yarım dakikada, sekmeye /
// uygulamaya dönülünce hemen görür):
//  - favori takımlar: sunucudaki favorite_teams tablosu (uygulamayla aynı; maçları bültenin başında, bildirimleri
//    uygulamada hep açık). Eklemek için giriş gerekir.
//  - favori ligler / turnuvalar: hesabın user_metadata.fav_ligler alanı (+ fav_ligler_at, son değişiklik kazanır);
//    giriş yapılmamışsa yalnızca bu tarayıcıda.
//  - engellenen üyeler: user_blocks (my_blocks); forumda yorumları gösterilmez.
//  - tema (açık / koyu / cihaz varsayılanı): user_metadata.tema (+ tema_at).
// Değişince SantraSync.on(cb) ile kaydolan sayfalar yeniden çizilir.
window.SantraSync = (function () {
  var S = window.SANTRA, sb = S && S.client;
  var LK = 'santra-fav-ligler', TK = 'santra-fav-takim', THK = 'santra-tema-at';
  var st = { user: null, teams: {}, comps: [], compsAt: 0, blocked: {}, ready: false };
  var subs = [];
  function read(k, d) { try { var v = JSON.parse(localStorage.getItem(k) || 'null'); return v == null ? d : v; } catch (e) { return d; } }
  function write(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} }
  // hızlı ilk çizim: son bilinen hâl bu tarayıcıda saklı
  (function () {
    var l = read(LK, null); if (l && l.c) { st.comps = l.c; st.compsAt = l.at || 0; }
    var t = read(TK, null); if (t && t.u) { st.teams = t.t || {}; }
  })();
  function emit() { subs.forEach(function (f) { try { f(st); } catch (e) {} }); }
  function saveComps() { write(LK, { c: st.comps, at: st.compsAt }); }
  function saveTeams() { write(TK, { u: st.user ? st.user.id : null, t: st.teams }); }

  function themeNow() { try { var t = localStorage.getItem('santra-tema'); return t === 'light' || t === 'dark' ? t : 'auto'; } catch (e) { return 'auto'; } }
  function applyTheme(t) {
    try { if (t === 'auto') localStorage.removeItem('santra-tema'); else localStorage.setItem('santra-tema', t); } catch (e) {}
    if (t === 'auto') document.documentElement.removeAttribute('data-theme'); else document.documentElement.setAttribute('data-theme', t);
    if (window.SANTRA_THEME) window.SANTRA_THEME();
  }

  var loading = null;
  async function refresh() {
    if (!sb) return;
    if (loading) return loading;
    loading = (async function () {
      try {
        var ses = (await sb.auth.getSession()).data.session;
        var u = ses && ses.user;
        if (!u) {
          // çıkış yapılmış (ya da oturum süresi dolmuş): hesaba bağlı listeler bırakılır
          if (st.user || Object.keys(st.teams).length) { st.user = null; st.teams = {}; st.blocked = {}; saveTeams(); }
          st.ready = true; emit(); return;
        }
        // güncel hesap bilgisi (uygulamanın yazdığı favori ligler / tema)
        var gu = await sb.auth.getUser();
        if (gu.data && gu.data.user) u = gu.data.user;
        var changedUser = !st.user || st.user.id !== u.id;
        st.user = u;
        var meta = u.user_metadata || {};
        // favori ligler: son değişiklik kazanır (bu tarayıcıdaki daha yeniyse hesaba yazılır)
        var mAt = +meta.fav_ligler_at || 0;
        if (Array.isArray(meta.fav_ligler) && mAt >= st.compsAt) { st.comps = meta.fav_ligler.slice(); st.compsAt = mAt; saveComps(); }
        else if (st.compsAt > mAt) pushMeta({ fav_ligler: st.comps, fav_ligler_at: st.compsAt });
        // tema
        var tAt = +meta.tema_at || 0, myAt = +(read(THK, 0)) || 0;
        if (meta.tema && tAt > myAt) { applyTheme(meta.tema); write(THK, tAt); }
        else if (myAt > tAt) pushMeta({ tema: themeNow(), tema_at: myAt });
        var res = await Promise.all([
          sb.from('favorite_teams').select('team,team_id').limit(200),
          sb.rpc('my_blocks'),
        ]);
        if (!res[0].error) {
          var t = {};
          (res[0].data || []).forEach(function (r) { t[r.team] = r.team_id; });
          st.teams = t; saveTeams();
        } else if (changedUser) { st.teams = {}; }
        if (!res[1].error) {
          var b = {};
          (res[1].data || []).forEach(function (r) { b[r.blocked_id] = r.username; });
          st.blocked = b;
        }
      } catch (e) {}
      st.ready = true;
      emit();
    })();
    try { await loading; } finally { loading = null; }
  }
  function pushMeta(data) { if (sb && st.user) sb.auth.updateUser({ data: data }).catch(function () {}); }

  // ---------------------------------------------------------------- değişiklikler
  async function toggleTeam(team, teamId) {
    if (!st.user) return { login: true };
    var on = !(team in st.teams);
    if (on && !(teamId > 0)) return { error: 'Takım bilgisi bulunamadı.' };
    if (on) st.teams[team] = teamId; else delete st.teams[team];
    saveTeams(); emit();
    var r = on ? await sb.from('favorite_teams').insert({ team: team, team_id: teamId })
      : await sb.from('favorite_teams').delete().eq('team', team);
    if (r.error && !(on && r.error.code === '23505')) {
      if (on) delete st.teams[team]; else st.teams[team] = teamId;
      saveTeams(); emit();
      return { error: S.tr(r.error) };
    }
    return { on: on };
  }
  function toggleComp(code) {
    var i = st.comps.indexOf(code), on = i < 0;
    if (on) st.comps.push(code); else st.comps.splice(i, 1);
    st.compsAt = Date.now(); saveComps(); emit();
    pushMeta({ fav_ligler: st.comps, fav_ligler_at: st.compsAt });
    return on;
  }
  async function block(id, name) {
    if (!st.user || !id || id === st.user.id) return;
    st.blocked[id] = name; emit();
    var r = await sb.from('user_blocks').insert({ blocked_id: id });
    if (r.error && r.error.code !== '23505') { delete st.blocked[id]; emit(); return { error: S.tr(r.error) }; }
    return {};
  }
  async function unblock(id) {
    var name = st.blocked[id]; if (name == null) return;
    delete st.blocked[id]; emit();
    var r = await sb.from('user_blocks').delete().eq('blocked_id', id);
    if (r.error) { st.blocked[id] = name; emit(); return { error: S.tr(r.error) }; }
    return {};
  }
  // tema menüsünden seçilince (sayfa şablonu çağırır): hesaba yazılır, uygulama da aynı temaya geçer
  function themeChanged(t) { var at = +(read(THK, 0)) || Date.now(); pushMeta({ tema: t, tema_at: at }); }

  // ---------------------------------------------------------------- eşzamanlılık
  var timer = null;
  function arm() { clearTimeout(timer); timer = setTimeout(function () { if (!document.hidden) refresh(); arm(); }, 30000); }
  document.addEventListener('visibilitychange', function () { if (!document.hidden) refresh(); });
  window.addEventListener('focus', function () { refresh(); });
  // başka sekmede değişince
  window.addEventListener('storage', function (e) {
    if (e.key === LK) { var l = read(LK, null); if (l && l.c) { st.comps = l.c; st.compsAt = l.at || 0; emit(); } }
    else if (e.key === TK || e.key === 'santra-auth') refresh();
  });
  if (sb) {
    sb.auth.onAuthStateChange(function (ev) { if (ev === 'SIGNED_IN' || ev === 'SIGNED_OUT' || ev === 'USER_UPDATED') setTimeout(refresh, 0); });
    refresh(); arm();
  }

  return {
    state: st,
    on: function (f) { subs.push(f); if (st.ready) f(st); },
    refresh: refresh,
    isTeam: function (t) { return t in st.teams; },
    isComp: function (c) { return st.comps.indexOf(c) >= 0; },
    isBlocked: function (id) { return id in st.blocked; },
    toggleTeam: toggleTeam, toggleComp: toggleComp, block: block, unblock: unblock, themeChanged: themeChanged,
  };
})();
