// Santra Live — hesap eşitleme (uygulamayla aynı hesap verisi; biri değişince öbürü en geç yarım dakikada, sekmeye /
// uygulamaya dönülünce hemen görür):
//  - favori takımlar (üyelik gerekmez): bu tarayıcıda; girişliyken sunucudaki favorite_teams tablosu (uygulamayla aynı;
//    maçları listenin başında, bildirimleri uygulamada hep açık). Girişsiz yapılan ekleme / çıkarmalar girişte hesaba
//    yazılır (bekleyenler sırayla, MainViewModel.flushFollow gibi); başka hesapla girilince önceki liste bırakılır.
//  - favori maçlar (üyelik gerekmez): bu tarayıcıda; girişliyken sunucudaki favorites tablosu. Girişte telefondakiler
//    hesaba yazılır, çıkışta hesaptaki yaklaşan favoriler tarayıcıda kalır.
//  - favori ligler / turnuvalar: hesabın user_metadata.fav_ligler alanı (+ fav_ligler_at, son değişiklik kazanır);
//    giriş yapılmamışsa yalnızca bu tarayıcıda.
//  - engellenen üyeler: user_blocks (my_blocks); forumda yorumları gösterilmez.
//  - tema (açık / koyu / cihaz varsayılanı): user_metadata.tema (+ tema_at).
// Değişince SantraSync.on(cb) ile kaydolan sayfalar yeniden çizilir.
window.SantraSync = (function () {
  var S = window.SANTRA, sb = S && S.client;
  var LK = 'santra-fav-ligler', TK = 'santra-fav-takim', MK = 'santra-fav-mac', THK = 'santra-tema-at';
  // pend: girişte hesaba yazılacak takım ekleme (a: ad -> kimlik) ve çıkarmaları (r); owner: listenin sahibi üye
  var st = { user: null, teams: {}, matches: {}, comps: [], compsAt: 0, blocked: {}, ready: false, pend: { a: {}, r: [] }, owner: null };
  var subs = [];
  function read(k, d) { try { var v = JSON.parse(localStorage.getItem(k) || 'null'); return v == null ? d : v; } catch (e) { return d; } }
  function write(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} }
  // hızlı ilk çizim: son bilinen hâl bu tarayıcıda saklı
  (function () {
    var l = read(LK, null); if (l && l.c) { st.comps = l.c; st.compsAt = l.at || 0; }
    var t = read(TK, null);
    if (t) { st.teams = t.t || {}; st.owner = t.u || null; if (t.p && t.p.a) st.pend = { a: t.p.a, r: t.p.r || [] }; }
    var m = read(MK, null); if (Array.isArray(m)) m.forEach(function (k) { st.matches[k] = 1; });
  })();
  /** İstanbul tarihi (bugün + n gün), YYYY-MM-DD */
  function M_DATE(n) { return new Date(Date.now() + n * 864e5).toLocaleDateString('en-CA', { timeZone: 'Europe/Istanbul' }); }
  function emit() { subs.forEach(function (f) { try { f(st); } catch (e) {} }); }
  function saveComps() { write(LK, { c: st.comps, at: st.compsAt }); }
  function saveTeams() { write(TK, { u: st.user ? st.user.id : st.owner, t: st.teams, p: st.pend }); }
  /** girişsizken favori maçlar (girişliyken hesaptakiler gösterilir, tarayıcıdaki liste boş tutulur) */
  function saveMatches() { write(MK, st.user ? [] : Object.keys(st.matches)); }
  /** maç anahtarından (KOD|tarih|ev|deplasman) favorites satırı */
  function favRow(key, fx) {
    var p = key.split('|'), o = { match_key: key, home: p[2] || '', away: p[3] || '' };
    if (fx) o.espn_id = fx;
    return o;
  }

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
          // çıkış yapılmış (ya da oturum süresi dolmuş): favoriler tarayıcıda kalır (yaklaşan favori maçlar dahil)
          if (st.user) {
            st.owner = st.user.id; st.user = null; st.blocked = {};
            var from = M_DATE(-1);
            Object.keys(st.matches).forEach(function (k) { if ((k.split('|')[1] || '') < from) delete st.matches[k]; });
            saveTeams(); saveMatches();
          }
          st.ready = true; emit(); return;
        }
        // güncel hesap bilgisi (uygulamanın yazdığı favori ligler / tema)
        var gu = await sb.auth.getUser();
        if (gu.data && gu.data.user) u = gu.data.user;
        var changedUser = !st.user || st.user.id !== u.id;
        // başka bir üyenin listesi (bu tarayıcıda önce o girmişti) yeni üyeye karışmaz; girişsiz eklenenler hesaba yazılır
        if (st.owner && st.owner !== u.id) { st.teams = {}; st.pend = { a: {}, r: [] }; }
        st.owner = u.id;
        var anonMatches = st.user ? [] : Object.keys(st.matches);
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
          sb.from('favorites').select('match_key').limit(2000),
        ]);
        if (!res[0].error) {
          // sunucudaki liste esas; bekleyen ekleme / çıkarmalar üstüne uygulanır ve yazılır
          var t = {};
          (res[0].data || []).forEach(function (r) { t[r.team] = r.team_id; });
          Object.keys(st.pend.a).forEach(function (k) { t[k] = st.pend.a[k]; });
          st.pend.r.forEach(function (k) { delete t[k]; });
          st.teams = t; saveTeams();
          flushTeams();
        }
        if (!res[2].error) {
          var mk = {};
          (res[2].data || []).forEach(function (r) { if (r.match_key) mk[r.match_key] = 1; });
          // girişsizken eklenen favori maçlar hesaba yazılır
          var up = anonMatches.filter(function (k) { return !mk[k]; });
          up.forEach(function (k) { mk[k] = 1; });
          Object.keys(busy).forEach(function (k) { if (busy[k] === 1) mk[k] = 1; else delete mk[k]; });
          st.matches = mk; saveMatches();
          if (up.length) sb.from('favorites').insert(up.map(function (k) { return favRow(k); })).then(function () {}, function () {});
        } else if (changedUser) { st.matches = {}; anonMatches.forEach(function (k) { st.matches[k] = 1; }); }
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
  // favori takım: önce tarayıcıda (üyelik gerekmez), girişliyse sırayla hesaba yazılır; yazılamazsa sonra yeniden denenir
  async function toggleTeam(team, teamId) {
    var on = !(team in st.teams);
    if (on && !(teamId > 0)) return { error: 'Takım bilgisi bulunamadı.' };
    if (on) { st.teams[team] = teamId; st.pend.a[team] = teamId; st.pend.r = st.pend.r.filter(function (x) { return x !== team; }); }
    else { delete st.teams[team]; delete st.pend.a[team]; if (st.pend.r.indexOf(team) < 0) st.pend.r.push(team); }
    saveTeams(); emit();
    flushTeams();
    return { on: on };
  }
  var flushing = false;
  async function flushTeams() {
    if (!sb || !st.user || flushing) return;
    flushing = true;
    var uid = st.user.id;
    try {
      while (st.user && st.user.id === uid) {
        var rm = st.pend.r[0], r;
        if (rm != null) {
          r = await sb.from('favorite_teams').delete().eq('team', rm);
          if (r.error) break;
          st.pend.r = st.pend.r.filter(function (x) { return x !== rm; }); saveTeams(); continue;
        }
        var add = Object.keys(st.pend.a)[0];
        if (add == null) break;
        r = await sb.from('favorite_teams').insert({ team: add, team_id: st.pend.a[add] });
        if (r.error && r.error.code !== '23505') break;
        delete st.pend.a[add]; saveTeams();
      }
    } catch (e) {} finally { flushing = false; }
  }
  // favori maç: girişsizken tarayıcıda, girişliyken hesapta (yazılırken yenileme eski hâli geri getirmesin: busy)
  var busy = {};
  async function toggleMatch(key, fx) {
    var on = !st.matches[key];
    if (on) st.matches[key] = 1; else delete st.matches[key];
    saveMatches(); emit();
    if (!st.user || !sb) return { on: on };
    busy[key] = on ? 1 : 2;
    var r = on ? await sb.from('favorites').insert(favRow(key, fx))
      : await sb.from('favorites').delete().eq('match_key', key);
    delete busy[key];
    if (r.error && !(on && r.error.code === '23505')) {
      if (on) delete st.matches[key]; else st.matches[key] = 1;
      emit();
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
    else if (e.key === TK || e.key === MK) {
      var t = read(TK, null); if (t) { st.teams = t.t || {}; if (t.p && t.p.a) st.pend = { a: t.p.a, r: t.p.r || [] }; }
      if (!st.user) { st.matches = {}; (read(MK, []) || []).forEach(function (k) { st.matches[k] = 1; }); }
      emit();
    }
    else if (e.key === 'santra-auth') refresh();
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
    isMatch: function (k) { return !!st.matches[k]; },
    toggleMatch: toggleMatch,
    isComp: function (c) { return st.comps.indexOf(c) >= 0; },
    isBlocked: function (id) { return id in st.blocked; },
    toggleTeam: toggleTeam, toggleComp: toggleComp, block: block, unblock: unblock, themeChanged: themeChanged,
  };
})();
