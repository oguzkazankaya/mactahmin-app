package com.mactahmin.app.ui

import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.AccountCircle
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.vectorResource
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.animation.Crossfade
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Competition

/** Ana sayfanın üstüne açılan sayfalar (geri tuşuyla sırayla kapanır). */
sealed interface Page {
    data class Detail(val analysis: Analysis, val focusComment: Long? = null) : Page
    data class Table(val comp: Competition) : Page
    /** [season] null ise güncel sezon */
    /** [tab]: geri dönüldüğünde açılacak sekme (oyuncu sayfasından dönüşte kadro sekmesi korunur) */
    data class Team(val name: String, val season: String? = null, val tab: Int = 0) : Page
    data object Changelog : Page
    /** Üye girişi / kayıt */
    data object Auth : Page
    /** Üyenin kendi yorumları */
    data object MyComments : Page
    /** Ortak forum: bütün maçların yorumları tek akışta */
    data object ForumFeed : Page
    /** Eski sezon maçı: tahminsiz maç bilgisi */
    data class Info(val match: com.mactahmin.app.core.Match) : Page
    /** Takım ve oyuncu arama */
    data object Search : Page
    /** Oyuncu profili ([teamId]: verisinin okunacağı takım dosyası) */
    data class Player(val id: String, val teamId: String?, val name: String) : Page
    /** Favori takımların maçları (bütün günler) */
    data object Favorites : Page
    /** Favorilerim: takımlar (maçlarının bildirimleri hep açık) ve ligler / turnuvalar */
    data object FavoriteTeams : Page
    /** Favori takım seçme ([onboarding]: üye olunca açıldı) */
    data class PickTeams(val onboarding: Boolean = false) : Page
    /** Tahmin karnesi (son günlerde tahminlerin isabeti) */
    data object Record : Page
    /** Bir tahmin türünün öneri geçmişi (karnede türün kartına dokununca) */
    data class RecordHistory(val kind: TrackKind) : Page
    /** Teknik direktör profili ([team]: açılırken yönettiği takım) */
    data class Coach(val name: String, val team: String) : Page
    /** Hakem profili ([raw]: kaynaktaki ad, "Ad Soyad, Ülke") */
    data class Referee(val raw: String) : Page
    /** Yönetim paneli (yalnızca yönetici; menü → AYARLAR) */
    data object Admin : Page
    /** Yetkili profili (yalnızca Admin; panel → Yetkililer) */
    data class Staff(val id: String, val name: String) : Page
    /** takım tribünü (takıma özel sohbet); [focus] Yorumlarım / ortak forumdan gelen yorum */
    data class Tribune(val team: String, val focus: Long? = null) : Page
}

/**
 * Kenardan geri kaydırmayı o an sayfanın kendi sekmelerine bırakmak için: en üstteki sayfa [page] ise ve [test] doğruysa
 * kenardan başlayan hareket geri gitmez, sayfanın sekmelerine kalır (yönetim paneli: ilk sekmede değilken önceki sekmeye;
 * site `core.js` `M.swipeTabs` `edge`).
 */
internal class EdgeYield {
    var page: Page? = null
    var test: () -> Boolean = { false }
}

internal val LocalEdgeYield = androidx.compose.runtime.staticCompositionLocalOf { EdgeYield() }

/** Tek sayfalık uygulama: maç listesi; maça dokununca analiz ve o ligin puan durumu. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MacTahminApp(vm: MainViewModel = viewModel()) {
    // sayfa yığını ViewModel'de: ekran döndürme, tema ya da yazı boyutu değişince kaybolmaz
    val stack = vm.stack
    var matchDay by rememberSaveable { mutableStateOf<String?>(null) }
    // sayfa değişince (key(page)) kaybolmasın diye burada: maç listesindeki "Yalnızca canlı" ve takım aramasındaki metin
    var onlyLive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val appScope = androidx.compose.runtime.rememberCoroutineScope()
    val matchesList = rememberLazyListState()
    val pageStates = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // yığından çıkan sayfanın saklanan durumu silinir (aynı sayfa yeniden açılınca baştan başlasın)
    val liveKeys = stack.mapIndexed { i, p -> pageStateKey(p, i + 1) }.toSet() + pageStateKey(null, 0)
    val savedKeys = remember { mutableSetOf<String>() }
    LaunchedEffect(liveKeys) {
        savedKeys.filter { it !in liveKeys }.forEach { pageStates.removeState(it); savedKeys.remove(it) }
        savedKeys += liveKeys
    }
    // sayfa gövdeleri taşınabilir: kenardan geri kaydırırken altta çizilen önceki sayfa, geri onaylanınca
    // sekmesi ve kaydırma konumuyla birlikte sayfa geçişine aynen taşınır (yeniden kurulmaz)
    val pageHosts = remember { HashMap<String, @Composable (Page?, @Composable (Page?) -> Unit) -> Unit>() }
    fun pageHost(key: String) = pageHosts.getOrPut(key) {
        androidx.compose.runtime.movableContentOf { p: Page?, body: @Composable (Page?) -> Unit ->
            pageStates.SaveableStateProvider(key) { body(p) }
        }
    }
    LaunchedEffect(liveKeys) {
        // çıkış geçişi bitince yığında olmayan sayfaların gövdesi bırakılır
        kotlinx.coroutines.delay(Motion.PAGE_IN + 400L)
        pageHosts.keys.retainAll(liveKeys)
    }
    val snackbar = remember { SnackbarHostState() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // uygulama öne gelince bekleyen güncelleme kurulumu açılır
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> { vm.appInForeground = true; vm.openPendingInstall(); vm.startAccountSync() }
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> { vm.appInForeground = false; vm.stopAccountSync() }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var analyzing by remember { mutableStateOf(false) }
    // maçı aç: tahmin yapılabilen maçta analiz (model + 10.000 simülasyon arka planda), eski sezonda maç bilgisi
    val openMatch: (com.mactahmin.app.core.Engine, com.mactahmin.app.core.Match, Long?) -> Unit = { engine, m, focus ->
        if (!engine.predictable(m)) stack.add(Page.Info(m))
        // ana iş parçacığını kilitlemesin; çift dokunuş iki sayfa açmasın
        else if (!analyzing) {
            analyzing = true
            val from = stack.lastOrNull()
            appScope.launch {
                try {
                    val an = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { engine.analyze(m) }
                    // bu arada geri çıkıldıysa açma
                    if (stack.lastOrNull() == from) stack.add(Page.Detail(an, focusComment = focus))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // beklenmedik veri: uygulama kapanmasın, maç bilgisi sayfası açılsın
                    if (stack.lastOrNull() == from) stack.add(Page.Info(m))
                } finally {
                    analyzing = false
                }
            }
        }
    }
    var bugDialog by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    var legalDialog by remember { mutableStateOf(false) }
    if (legalDialog) LegalDialog { legalDialog = false }
    if (themeDialog) {
        AlertDialog(
            onDismissRequest = { themeDialog = false },
            title = { Text("Tema") },
            text = {
                Column {
                    ThemeMode.entries.forEach { m ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(selected = ThemePrefs.mode == m, role = Role.RadioButton) {
                                    ThemePrefs.set(m)
                                    themeDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = ThemePrefs.mode == m, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(m.label)
                                if (m == ThemeMode.SYSTEM) Text(
                                    "Telefonun koyu / açık moduna uyar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { themeDialog = false }) { Text("Kapat") } },
        )
    }
    if (bugDialog) {
        BugReportDialog(
            onDismiss = { bugDialog = false },
            onSent = {
                bugDialog = false
                appScope.launch { snackbar.showSnackbar("Mesajın alındı, teşekkürler!") }
            },
        )
    }
    // yönetici mi? (menüde Yönetim paneli için)
    LaunchedEffect(com.mactahmin.app.data.Forum.session?.userId) {
        com.mactahmin.app.data.Forum.refreshAdmin()
        vm.loadFavorites()
        // üye girişi varsa bu telefon favori maç bildirimlerini alır
        com.mactahmin.app.data.Push.register()
    }
    // Android 13+: favori eklenince bildirim izni istenir
    val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { ok ->
        if (!ok) appScope.launch { snackbar.showSnackbar("Bildirim izni verilmedi; favori maç bildirimleri gelmeyecek.") }
    }

    // mesaj tüketilince efekt iptal olmasın diye akış olarak dinlenir (yoksa snackbar hemen kaybolur)
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { vm.message }.collect { m ->
            if (m != null) {
                vm.consumeMessage()
                appScope.launch { snackbar.showSnackbar(m) }
            }
        }
    }
    // e-posta onay bağlantısından dönüş gibi üyelik bildirimleri
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { com.mactahmin.app.data.Forum.notice }.collect { n ->
            if (n != null) {
                com.mactahmin.app.data.Forum.notice = null
                appScope.launch { snackbar.showSnackbar(n) }
            }
        }
    }
    // önizlemeli geri hareketi (Android 14+): kenardan çekerken sayfa parmağı izler; eski sürümlerde düz geri tuşu
    var backGesture by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var backEdgeLeft by remember { mutableStateOf(true) }
    // sol kenardan elle kaydırma: sayfa küçülmez, parmakla birlikte sağa kayar
    var backSlide by remember { mutableStateOf(false) }
    var backFrozen by remember { mutableStateOf<Pair<Page?, Float>>(null to 0f) }
    // geri hareketiyle açılan sayfa ve bulanıklığının açılması (0: alttaki hâli, 1: net)
    var reveal by remember { mutableStateOf<NavTarget?>(null) }
    val popReveal = remember { androidx.compose.animation.core.Animatable(1f) }
    val revealScope = androidx.compose.runtime.rememberCoroutineScope()
    // önceki sayfa son çizilen karede altta görünüyor muydu (görünmediyse geri, olağan geçişle yapılır:
    // düğmeli gezinmede geri tuşu, ya da ileri geçiş sürerken onaylanan hareket)
    val underShown = remember { booleanArrayOf(false) }
    val revealSeq = remember { intArrayOf(0) }
    // geri onaylandı: alttaki önceki sayfa yerinde kalır, bulanıklığı açılarak netleşir
    suspend fun startReveal(g: Float) {
        if (!underShown[0] || g <= 0f) return
        val target = NavTarget(stack.getOrNull(stack.size - 2), stack.size - 1)
        val seq = ++revealSeq[0]
        popReveal.snapTo(g.coerceIn(0f, 1f))
        reveal = target
        revealScope.launch {
            try {
                popReveal.animateTo(1f, androidx.compose.animation.core.tween(Motion.PAGE_IN, easing = Motion.EmphasizedDecelerate))
            } finally {
                // yarıda kesilse de sayfa bulanık kalmasın (yeni bir açılış başladıysa onunkine dokunulmaz)
                if (revealSeq[0] == seq) reveal = null
            }
        }
    }
    // vazgeçilen hareketin geri dönüş animasyonu; yeni hareket başlayınca durdurulur (ikisi aynı değeri yazmasın)
    val settleScope = androidx.compose.runtime.rememberCoroutineScope()
    val settle = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    androidx.activity.compose.PredictiveBackHandler(enabled = stack.isNotEmpty()) { events ->
        settle[0]?.cancel()
        settle[0] = null
        // yarıda kalan kenar kaydırmasının ilerlemesi yeni harekete taşınmasın
        backSlide = false
        backGesture = 0f
        try {
            events.collect { e ->
                backEdgeLeft = e.swipeEdge == androidx.activity.BackEventCompat.EDGE_LEFT
                backGesture = e.progress
            }
            // onaylandı: sayfa küçülmüş hâliyle kayarak çıkar
            if (stack.isNotEmpty()) startReveal(backGesture)
            backFrozen = stack.lastOrNull() to backGesture
            backGesture = 0f
            if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            // vazgeçildi: sayfa yumuşakça eski hâline döner (iptal edilmiş eşyordamda da çalışsın)
            val from = backGesture
            settle[0] = settleScope.launch {
                androidx.compose.animation.core.animate(from, 0f, animationSpec = Motion.softSpring()) { v, _ -> backGesture = v }
            }
            throw e
        }
    }

    // geri onaylanan sayfanın donmuş hâli yalnızca çıkış geçişi boyunca geçerli (aynı sayfa sonra yeniden açılınca küçük görünmesin)
    LaunchedEffect(backFrozen) {
        if (backFrozen.first != null) {
            kotlinx.coroutines.delay(Motion.PAGE_IN + 200L)
            backFrozen = null to 0f
        }
    }

    UpdateDialog(vm)

    // favori eklenince (üyelik gerekmez) Android 13+ bildirim izni istenir; giriş varsa cihaz üyeye de kaydedilir
    val askNotif: () -> Unit = {
        if (!com.mactahmin.app.data.Push.permitted(ctx) && android.os.Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        com.mactahmin.app.data.Push.register()
    }
    // favoriler (takımlar, maçlar, ligler ve turnuvalar) bütün sayfalarda; her canlı skor turunda yeni nesne olmasın
    val favState = remember(vm.followedTeams, vm.favoriteComps, vm.favorites, vm.state) {
        val eng = (vm.state as? UiState.Ready)?.engine
        FavState(
            vm.followedTeams, vm.favoriteComps, vm.favorites,
            toggleMatch = eng?.let { e ->
                { a: com.mactahmin.app.core.Analysis ->
                    a.match?.let { m ->
                        if (m.key !in vm.favorites && !favStateTeam(vm.followedTeams, m)) askNotif()
                        vm.toggleMatchFavorite(e, m)
                    }
                    Unit
                }
            },
        ) { c -> vm.toggleFavoriteComp(c) }
    }
    val page = stack.lastOrNull()
    val sub = page != null
    // puan durumu sekmesi son bakılan lige / Avrupa kupasına döner (yerel kupa sayfası maç başlığından açılır, sekmede yer almaz)
    LaunchedEffect(page) { if (page is Page.Table && page.comp.kind != com.mactahmin.app.core.Kind.CUP) vm.lastTableComp = page.comp }
    var intro by rememberSaveable { mutableStateOf(true) }
    // ilk kurulumda bir kez: açılış karşılamasından sonra öğretici (Tutorial.kt)
    var tutorial by rememberSaveable { mutableStateOf(Tutorial.shouldShow(ctx)) }
    // ilk kurulum sırası: karşılama → favori takım seçimi → öğretici (0: seçim açılacak, 1: seçim açık, 2: öğretici)
    var onboard by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(intro, tutorial, vm.state is UiState.Ready, stack.size) {
        if (intro || !tutorial || vm.state !is UiState.Ready) return@LaunchedEffect
        if (onboard == 0) { stack.add(Page.PickTeams(onboarding = true)); onboard = 1 }
        else if (onboard == 1 && stack.none { it is Page.PickTeams }) onboard = 2
    }
    ProvideLogos(vm.logos) {
    // menü kısayolu: sayfa yığında zaten açıksa ona dönülür (her dokunuşta yığın büyümesin), değilse açılır
    fun openSection(match: (Page) -> Boolean, make: () -> Page) {
        val i = stack.indexOfLast(match)
        if (i < 0) stack.add(make())
        else while (stack.size > i + 1) stack.removeAt(stack.lastIndex)
    }
    val openPlayer: (String, String?, String) -> Unit = remember(stack) { { id, teamId, name -> stack.add(Page.Player(id, teamId, name)) } }
    val openCoach: (String, String) -> Unit = remember(stack) { { name, team -> stack.add(Page.Coach(name, team)) } }
    val openReferee: (String) -> Unit = remember(stack) { { raw -> stack.add(Page.Referee(raw)) } }
    // maç forumundan ortak foruma (yığında varsa oraya geri dönülür)
    val openForum: () -> Unit = remember(stack) { { openSection({ it == Page.ForumFeed }) { Page.ForumFeed } } }
    // maçtaki tahmin kartına dokununca o türün sayfası (öneri geçmişi)
    val openTrackKind: (TrackKind) -> Unit = remember(stack) { { k -> stack.add(Page.RecordHistory(k)) } }
    val edgeYield = remember { EdgeYield() }
    androidx.compose.runtime.CompositionLocalProvider(LocalEdgeYield provides edgeYield, LocalOpenTrackKind provides openTrackKind, LocalFavorites provides favState, LocalOpenPlayer provides openPlayer, LocalOpenCoach provides openCoach, LocalOpenReferee provides openReferee, LocalOpenForum provides openForum, LocalMatchAlerts provides vm.alerts) {
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            // sitedeki gibi yeşil degrade bant; yazı ve simgeler beyaz (durum çubuğunun altına da uzanır)
            TopAppBar(
                modifier = Modifier.background(BrandGradient),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
                title = {
                    // başlık sayfayla birlikte yumuşakça değişir
                    androidx.compose.animation.AnimatedContent(
                        targetState = page,
                        transitionSpec = {
                            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(Motion.SHORT, delayMillis = 60))
                                .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)))
                        },
                        contentKey = { p -> titleKey(p) },
                        label = "başlık",
                    ) { page ->
                        if (page == null) {
                            // ana sayfa: logo + ad
                            // logoya / ada dokununca bugünün bülteni ve listenin en üstü
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClickLabel = "Bugünün bültenine dön") {
                                        onlyLive = false
                                        matchDay = null
                                        appScope.launch { matchesList.animateScrollToItem(0) }
                                    }
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppBarLogo()
                                Spacer(Modifier.width(10.dp))
                                Text(APP_NAME, fontWeight = FontWeight.Bold)
                            }
                        } else Text(
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            text = when (page) {
                                is Page.Detail -> "Maç Detayları"
                                is Page.Table -> if (page.comp.kind == com.mactahmin.app.core.Kind.CUP) page.comp.label else "Puan durumları"
                                is Page.Team -> com.mactahmin.app.core.Names.display(page.name)
                                is Page.Changelog -> "Yenilikler"
                                is Page.Auth -> "Üyelik"
                                is Page.MyComments -> "Yorumlarım"
                                is Page.ForumFeed -> "Forum"
                                is Page.Info -> "Maç Detayları"
                                is Page.Search -> "Ara"
                                is Page.Player -> page.name
                                is Page.Favorites -> "Favori maçlar"
                                is Page.FavoriteTeams -> "Favorilerim"
                                is Page.PickTeams -> "Favori takımlarını seç"
                                is Page.Record -> "Tahmin karnesi"
                                is Page.RecordHistory -> page.kind.title
                                is Page.Coach -> page.name
                                is Page.Referee -> page.raw.substringBefore(',').trim()
                                is Page.Admin -> "Yönetim paneli"
                                is Page.Staff -> page.name
                                is Page.Tribune -> "Tribün"
                                null -> APP_NAME
                            }
                        )
                    }
                },
                navigationIcon = {
                    // maç listesi dışındaki her sayfada geri oku var
                    if (sub) {
                        IconButton(onClick = {
                            // kenar kaydırmasının çıkış animasyonu sürüyorsa durdurulur (yeni sayfa kaymış açılmasın)
                            settle[0]?.cancel()
                            settle[0] = null
                            backSlide = false
                            backGesture = 0f
                            if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                        }
                    }
                },
                actions = {
                    val readyEngine = (vm.state as? UiState.Ready)?.engine
                    if (page == null && readyEngine != null) {
                        // ortak forum (kullanıcı isteği: ana ekrandan doğrudan)
                        IconButton(onClick = openForum, modifier = Modifier.tutorialTarget("forum")) {
                            Icon(ThemeIcons.Forum, contentDescription = "Forum")
                        }
                        IconButton(onClick = { stack.add(Page.Search) }) {
                            Icon(Icons.Filled.Search, contentDescription = "Takım ara")
                        }
                    }
                    // lig / turnuva sayfasında favori yıldızı (favoriler maç listesinde en üstte sıralanır)
                    if (page is Page.Table) {
                        key(page.comp) {
                            FavStar(page.comp.code in favState.comps, Modifier, 24.dp, Color.White, onColor = Color(0xFFFFD54F)) {
                                vm.toggleFavoriteComp(page.comp)
                            }
                        }
                    }
                    if (page is Page.Detail) {
                        val a = page.analysis
                        // maçı favorilere ekle (üyelik gerekmez; favori takımın maçında hep dolu)
                        favState.toggleMatch?.let { toggle ->
                            key(a.key) { FavStar(favState.isFav(a), Modifier, 24.dp, Color.White, onColor = Color(0xFFFFD54F)) { toggle(a) } }
                        }
                        IconButton(onClick = { shareMatch(ctx, a) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Paylaş")
                        }
                    }
                    if (page is Page.Team && readyEngine != null) {
                        val loaded = remember(readyEngine, page.name) { readyEngine.teamSeasons(page.name) }
                        // arşiv sezonları (2010-11'den bu yana; dizin bir kez indirilir)
                        val older by androidx.compose.runtime.produceState(emptyList<String>(), readyEngine, page.name) {
                            value = vm.archiveSeasons(readyEngine, page.name)
                        }
                        val seasons = remember(loaded, older) { (loaded + older).distinct().sortedByDescending { it.take(2).toIntOrNull() ?: -1 } }
                        val current = page.season ?: readyEngine.currentSeason
                        var seasonMenu by remember { mutableStateOf(false) }
                        Box {
                            SeasonPill(seasonLabel(current), seasonMenu) { seasonMenu = true }
                            DropdownMenu(expanded = seasonMenu, onDismissRequest = { seasonMenu = false }, shape = MaterialTheme.shapes.medium) {
                                seasons.forEach { code ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${seasonLabel(code)} sezonu",
                                                fontWeight = if (code == current) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        trailingIcon = if (code == current) {
                                            { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = {
                                            seasonMenu = false
                                            if (stack.isNotEmpty()) stack[stack.lastIndex] = Page.Team(page.name, code)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (vm.update != null) {
                        IconButton(onClick = { vm.showUpdateDialog = true }) {
                            Icon(
                                Icons.Filled.Notifications,
                                contentDescription = "Yeni sürüm var",
                                tint = Color(0xFFFFD54F),
                            )
                        }
                    }
                    // çekerek yenilenen sayfalarda gösterge zaten listenin üstünde: ikisi birden dönmesin
                    if (vm.refreshing && !(vm.state is UiState.Ready && pullable(stack.lastOrNull()))) {
                        CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), color = Color.White, strokeWidth = 2.dp)
                    }
                    // tema üst çubukta değil, yalnızca menüde (AYARLAR → Tema; kullanıcı kararı)
                    // menü: sağdan açılan panel (SideMenu, sayfanın önünde)
                    IconButton(onClick = { menu = true }, modifier = Modifier.tutorialTarget("menu")) {
                        Icon(Icons.Filled.Menu, contentDescription = "Menü")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(pad)
                // üst/alt çubuk boşluğu klavye boşluğundan düşülsün (yazma kutusu klavyenin hemen üstünde kalsın)
                .consumeWindowInsets(pad)
                // ekranın sol kenarından sağa kaydırınca önceki sayfaya dönülür (düğmeli gezinmede de);
                // sayfa sistemin geri hareketindeki gibi parmağı izler
                .edgeSwipeBack(
                    enabled = stack.isNotEmpty(),
                    // hareketli gezinmede sistemin geri hareketi kenarı kullanır; uygulamanınki onun hemen içinden başlar
                    // (iki hareket aynı dokunuşu yakalayıp iki sayfa geri gitmesin)
                    systemEdge = androidx.compose.foundation.layout.WindowInsets.systemGestures
                        .getLeft(androidx.compose.ui.platform.LocalDensity.current, androidx.compose.ui.unit.LayoutDirection.Ltr),
                    yieldNow = { edgeYield.page != null && edgeYield.page == stack.lastOrNull() && edgeYield.test() },
                    onProgress = { p ->
                        settle[0]?.cancel()
                        settle[0] = null
                        backEdgeLeft = true
                        backSlide = true
                        backGesture = p
                    },
                    onRelease = { go ->
                        if (go && stack.isNotEmpty()) {
                            // sayfa parmağın bıraktığı yerden sağa kayarak tamamen çıkar, sonra önceki sayfaya geçilir
                            val from = backGesture
                            val top = stack.lastOrNull()
                            settle[0] = settleScope.launch {
                                androidx.compose.animation.core.animate(from, 1f, animationSpec = androidx.compose.animation.core.tween(160)) { v, _ -> backGesture = v }
                                if (stack.isNotEmpty() && stack.last() == top) startReveal(1f)
                                backFrozen = top to 1f
                                backGesture = 0f
                                if (stack.isNotEmpty() && stack.last() == top) stack.removeAt(stack.lastIndex)
                            }
                        } else {
                            val from = backGesture
                            settle[0] = settleScope.launch {
                                androidx.compose.animation.core.animate(from, 0f, animationSpec = Motion.softSpring()) { v, _ -> backGesture = v }
                            }
                        }
                    },
                )
        ) {
            // maç analizi hazırlanıyor (takım sayfası, yorumlarım, form satırından açılırken)
            if (analyzing) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter).zIndex(1f))
            }
            when (val st = vm.state) {
                is UiState.Loading -> LoadingLogo()
                is UiState.Error -> Centered {
                    Text(st.message, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { vm.load(force = true) }) { Text("Tekrar dene") }
                }
                is UiState.Ready -> {
                    val engine = st.engine
                    // bildirime dokunulduysa o maçın analizini aç
                    val openKey = com.mactahmin.app.data.Push.pendingOpen
                    LaunchedEffect(openKey, engine) {
                        val k = openKey ?: return@LaunchedEffect
                        // anahtar iş bitince temizlenir: önce temizlenirse efekt kendi kendini iptal eder
                        // tahmin yapılan maçta analiz sayfası, diğerlerinde (paylaşılan eski maç bağlantısı) maç bilgisi sayfası
                        val an: Page? = try {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                engine.calendar.values.asSequence().flatten().firstOrNull { it.key == k }
                                    ?.let { if (engine.predictable(it)) Page.Detail(engine.analyze(it)) else Page.Info(it) }
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                        if (an != null) stack.add(an)
                        if (com.mactahmin.app.data.Push.pendingOpen == k) com.mactahmin.app.data.Push.pendingOpen = null
                    }
                    // Canlı skorlar: hangi sayfada olursa olsun, uygulama ekrandayken 10 saniyede bir
                    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
                    LaunchedEffect(engine) {
                        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                            while (true) {
                                // gün değiştiyse (uygulama gece yarısını geçtiyse) veriler yeni güne göre yeniden hazırlanır
                                // bir adımdaki beklenmedik hata (sunucudan gelen bozuk veri) uygulamayı kapatmaz,
                                // döngü de durmaz: 10 saniye sonra yeniden denenir
                                try {
                                    val today = java.time.LocalDate.now(com.mactahmin.app.core.ISTANBUL)
                                    if (today != engine.today) vm.load(force = false)
                                    // önce canlı skorlar (açılışta veri kontrolünün ağ isteğini beklemesin)
                                    vm.refreshLive(engine, today)
                                    // veri deposu (ve site bülteni) güncellendiyse veriler sessizce yenilenir (5 dakikada bir bakılır)
                                    vm.checkDataUpdate(engine)
                                    vm.fixFavoriteIds(engine)
                                    vm.fixFavoriteKeys(engine)
                                    vm.syncFollowed(engine)
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    android.util.Log.w("SantraLive", "canlı yenileme", e)
                                }
                                kotlinx.coroutines.delay(10_000)
                            }
                        }
                    }
                    // sayfanın gövdesi (geçişte ve kenardan kaydırırken alttaki önceki sayfada aynı)
                    val pageBody: @Composable (Page?) -> Unit = { page ->
                    when (page) {
                        is Page.Detail -> androidx.compose.runtime.CompositionLocalProvider(
                            LocalOpenMatch provides { m -> if (m.key != page.analysis.key) openMatch(engine, m, null) },
                        ) { DetailScreen(
                            engine = engine,
                            a = page.analysis,
                            liveAll = vm.live,
                            loadEvents = { m -> vm.loadEvents(engine, m) },
                            loadSummary = { m -> vm.loadSummary(engine, m) },
                            loadCoaches = { m -> vm.loadCoaches(engine, m) },
                            liveSim = vm.liveRecs[page.analysis.key],
                            goal = vm.goals[page.analysis.key],
                            penalty = vm.penalties[page.analysis.key],
                            onTeam = { team -> stack.add(Page.Team(team)) },
                            onLogin = { stack.add(Page.Auth) },
                            focusComment = page.focusComment,
                        ) }
                        is Page.Table -> StandingsPage(
                            engine, page.comp, vm.live,
                            onTeam = { stack.add(Page.Team(it)) },
                            // seçiciden başka yarışma: aynı sayfa yerinde değişir (geri tuşu yığını büyümesin)
                            onComp = { c -> if (stack.isNotEmpty()) stack[stack.lastIndex] = Page.Table(c) },
                            onPlayer = { id, teamId, name -> openPlayer(id, teamId, name) },
                        )
                        is Page.Favorites -> FavoritesPage(
                            engine, vm.live, vm.goals, vm.penalties,
                            followed = vm.followedTeams,
                            onTeam = { stack.add(Page.Team(it)) },
                        ) { stack.add(Page.Detail(it)) }
                        is Page.FavoriteTeams -> FavoriteTeamsPage(
                            engine = engine,
                            teams = vm.followedTeams,
                            onTeam = { stack.add(Page.Team(it)) },
                            onRemove = { vm.toggleFollow(engine, it) },
                            onAdd = { stack.add(Page.PickTeams()) },
                            comps = vm.favoriteComps,
                            onToggleComp = { vm.toggleFavoriteComp(it) },
                            onComp = { stack.add(Page.Table(it)) },
                        )
                        is Page.PickTeams -> TeamPickerPage(
                            engine = engine,
                            selected = vm.followedTeams,
                            onboarding = page.onboarding,
                            onToggle = { team ->
                                // ilk seçimde bildirim izni istenir (takımın maç bildirimleri gelsin)
                                if (team !in vm.followedTeams && vm.followedTeams.isEmpty()) askNotif()
                                vm.toggleFollow(engine, team, quiet = true)
                            },
                        ) {
                            if (stack.lastOrNull() == page) stack.removeAt(stack.lastIndex)
                            if (page.onboarding && vm.followedTeams.isNotEmpty()) {
                                appScope.launch { snackbar.showSnackbar("Favori takımların kaydedildi: maçları listenin başında, bildirimleri hep açık.") }
                            }
                        }
                        is Page.RecordHistory -> RecordHistoryPage(
                            page.kind, { vm.refreshTrackRecord(); vm.trackHistory() },
                            // canlı skorda biten maçların kümesi değişince bitmemiş öneriler yeniden değerlendirilir
                            liveKey = vm.live.filterValues { it.state == "post" }.keys,
                            judgeLive = { h -> judgeHistoryLive(engine, vm.live, page.kind, h) },
                        ) { h ->
                            // maç motorun verisindeyse sayfası açılır
                            val m = engine.calendar[h.date].orEmpty().firstOrNull {
                                com.mactahmin.app.core.Names.display(it.home) == h.home && com.mactahmin.app.core.Names.display(it.away) == h.away
                            }
                            if (m != null) openMatch(engine, m, null)
                        }
                        is Page.Record -> RecordPage(
                            engine, { vm.refreshTrackRecord(); vm.trackKarne() },
                            // canlı skorda biten maçların kümesi değişince günlerin sayımı yeniden bakılır
                            liveKey = vm.live.filterValues { it.state == "post" }.keys,
                            judgeLive = { k, h -> judgeHistoryLive(engine, vm.live, k, h) },
                            onKind = { stack.add(Page.RecordHistory(it)) },
                        ) { d ->
                            // o günün maç listesi: ana sayfaya dönülür
                            onlyLive = false
                            matchDay = d.toString()
                            stack.clear()
                        }
                        is Page.Search -> SearchPage(engine, searchQuery, { searchQuery = it }, onPlayer = openPlayer) { stack.add(Page.Team(it)) }
                        is Page.Coach -> CoachPage(
                            engine = engine,
                            name = page.name,
                            team = page.team,
                            live = vm.live,
                            loadGames = { seasons -> vm.coachGames(engine, page.name, seasons) },
                            onTeam = { team, season -> stack.add(Page.Team(team, season.takeIf { it != engine.currentSeason })) },
                        ) { m -> openMatch(engine, m, null) }
                        is Page.Referee -> RefereePage(page.raw, { vm.referees() }) { d, h, a ->
                            // maç motorun verisindeyse sayfası açılır (Londra tarihi: Türkiye'de ertesi güne geçmiş olabilir)
                            val m = (engine.calendar[d].orEmpty() + engine.calendar[d.plusDays(1)].orEmpty()).firstOrNull { it.home == h && it.away == a }
                            if (m != null) openMatch(engine, m, null)
                        }
                        is Page.Player -> PlayerPage(
                            engine = engine,
                            playerId = page.id,
                            teamId = page.teamId,
                            fallbackName = page.name,
                            onTeam = { stack.add(Page.Team(it)) },
                        ) { m -> openMatch(engine, m, null) }
                        is Page.Team -> TeamPage(
                            engine = engine,
                            team = page.name,
                            season = page.season ?: engine.currentSeason,
                            live = vm.live,
                            followed = page.name in vm.followedTeams,
                            onFollow = {
                                // favori takım eklenirken bildirim izni de istenir (maçlar favoriye eklenir, bildirimleri gelsin)
                                if (page.name !in vm.followedTeams) askNotif()
                                vm.toggleFollow(engine, page.name)
                            },
                            onTribune = if (com.mactahmin.app.data.Forum.configured) { { stack.add(Page.Tribune(page.name)) } } else null,
                            onPlayer = { p, teamId ->
                                if (stack.lastOrNull() == page) stack[stack.lastIndex] = page.copy(tab = 1)
                                stack.add(Page.Player(p.id, teamId, p.name))
                            },
                            initialTab = page.tab,
                            loadArchive = { season -> vm.archiveMatches(engine, page.name, season) },
                            loadCoach = { vm.currentCoach(engine, page.name) },
                        ) { m -> openMatch(engine, m, null) }
                        is Page.Info -> MatchInfoScreen(
                            engine = engine,
                            m = page.match,
                            loadEvents = { m -> vm.loadEvents(engine, m) },
                            loadSummary = { m -> vm.loadSummary(engine, m) },
                            onTeam = { team -> stack.add(Page.Team(team, page.match.season)) },
                            loadCoaches = { m -> vm.loadCoaches(engine, m) },
                        )
                        is Page.Tribune -> TribunePage(
                            page.team,
                            onLogin = { if (stack.lastOrNull() != Page.Auth) stack.add(Page.Auth) },
                            focus = page.focus,
                            // takım sayfasından gelindiyse ona dönülür, değilse açılır
                            onTeam = {
                                val below = stack.getOrNull(stack.lastIndex - 1)
                                // yalnızca güncel sezonun takım sayfasına dönülür (site forum.js tribun ile aynı)
                                if (stack.lastOrNull() == page && below is Page.Team && below.name == page.team &&
                                    (below.season == null || below.season == engine.currentSeason)) stack.removeAt(stack.lastIndex)
                                else stack.add(Page.Team(page.team))
                            },
                        )
                        is Page.Staff -> StaffPage(page.id, { id, n -> stack.add(Page.Staff(id, n)) })
                        is Page.Admin -> AdminPage({ id, n -> stack.add(Page.Staff(id, n)) }) { url ->
                            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                        }
                        is Page.Changelog -> ChangelogPage(vm.currentVersion, listOfNotNull(vm.startupInfo, vm.introStats).joinToString("\n").ifEmpty { null }) { vm.loadChangelog() }
                        is Page.Auth -> AuthPage(
                            onMyComments = { if (stack.lastOrNull() == Page.Auth) stack.add(Page.MyComments) },
                            onSignUp = { vm.markNewAccount(it) },
                        ) { email ->
                            if (stack.lastOrNull() == Page.Auth) stack.removeAt(stack.lastIndex)
                            // yeni hesabın ilk girişi: favori takımları sorulur
                            if (vm.takeNewAccount(email)) stack.add(Page.PickTeams(onboarding = true))
                        }
                        is Page.ForumFeed -> ForumFeedPage(
                            engine,
                            liveAll = vm.live,
                            onOpen = { m, id -> openMatch(engine, m, id) },
                            onTribune = { team, id -> stack.add(Page.Tribune(team, id)) },
                            onLogin = { if (stack.lastOrNull() != Page.Auth) stack.add(Page.Auth) },
                            onClosed = { appScope.launch { snackbar.showSnackbar("Bu maçın forumu artık açık değil.") } },
                        )
                        is Page.MyComments -> MyCommentsPage(engine, onTribune = { team, id -> stack.add(Page.Tribune(team, id)) }) { m, id ->
                            if (!engine.predictable(m)) appScope.launch { snackbar.showSnackbar("Bu maçın forumu artık açık değil.") }
                            else openMatch(engine, m, id)
                        }
                        null -> {
                        MatchesScreen(
                            engine = engine,
                            day = matchDay?.let { java.time.LocalDate.parse(it) } ?: vm.bulletinDay(engine),
                            onDay = { if (it.toString() != matchDay) onlyLive = false; matchDay = it.toString() },
                            onlyLive = onlyLive,
                            onOnlyLive = { onlyLive = it },
                            collapsed = vm.collapsedLeagues,
                            onToggle = { vm.toggleLeague(it) },
                            listState = matchesList,
                            onOpen = { stack.add(Page.Detail(it)) },
                            live = vm.live,
                            goals = vm.goals,
                            liveRecs = vm.liveRecs,
                            cards = vm.cards,
                            penalties = vm.penalties,
                            onTable = { stack.add(Page.Table(it)) },
                            onAllFavorites = { stack.add(Page.Favorites) },
                        )
                        }
                    }
                    }
                    // sayfa en üstteyken aşağı çekince veriler yenilenir 
                    PullRefresh(
                        enabled = pullable(page),
                        refreshing = vm.refreshing,
                        onRefresh = { vm.load(force = true) },
                    ) {
                    // sayfa geçişi: ileri giderken yeni sayfa sağdan kayarak, geri dönerken eski sayfa soldan belirir;
                    // her sayfanın kendi durumu olur (ör. sekme seçimi)
                    val navTransition = androidx.compose.animation.core.updateTransition(NavTarget(page, stack.size), label = "sayfa")
                    Box(Modifier.fillMaxSize()) {
                    // kenardan geri kaydırırken önceki sayfa altta görünür: kaydırma ilerledikçe bulanıklığı azalarak belirir
                    // (yalnızca geçiş bitmişken: aynı sayfa iki yerde birden çizilmesin)
                    val under = remember(navTransition) {
                        androidx.compose.runtime.derivedStateOf {
                            if (backGesture > 0f && stack.isNotEmpty() && navTransition.currentState == navTransition.targetState) {
                                NavTarget(stack.getOrNull(stack.size - 2), stack.size - 1)
                            } else null
                        }
                    }.value
                    androidx.compose.runtime.SideEffect { underShown[0] = under != null }
                    // kapsayıcı hep yerinde kalır, yalnızca içi değişir: geri onaylanınca sayfa buradan geçişe taşınırken
                    // kapsayıcısı aynı karede kaldırılırsa Compose çöküyor (SwipeRevealTest)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(
                                if (under != null) Modifier.graphicsLayer { revealStyle(backGesture) }.background(MaterialTheme.colorScheme.background)
                                else Modifier,
                            ),
                    ) {
                        if (under != null) {
                            pageHost(pageStateKey(under.page, under.depth))(under.page, pageBody)
                            // alttaki sayfa dokunuş almaz
                            Box(
                                Modifier.matchParentSize().pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
                                    }
                                },
                            )
                        }
                    }
                    navTransition.AnimatedContent(
                        transitionSpec = {
                            // geri hareketiyle dönülen sayfa zaten altta görünüyordu: yeniden kayarak gelmez, bulanıklığı açılır
                            if (reveal != null && targetState == reveal && targetState.depth < initialState.depth) {
                                (androidx.compose.animation.EnterTransition.None togetherWith
                                    (slideOutHorizontally(tween(Motion.PAGE_OUT, easing = Motion.EmphasizedAccelerate)) { it / 6 } + fadeOut(tween(Motion.PAGE_OUT))))
                                    .apply { targetContentZIndex = targetState.depth.toFloat() }
                                    .using(androidx.compose.animation.SizeTransform(clip = false))
                            } else pageTransition(initialState.depth, targetState.depth)
                        },
                        // içerik anahtarı sayfa durumunun anahtarıyla aynı: aynı sayfanın yeni hâli (takımda sezon / sekme,
                        // maçta yorum odağı) yerinde güncellenir; iki kopya aynı anda çizilip aynı durum anahtarını
                        // kullanmaz (SaveableStateProvider aynı anahtarı iki kez görünce uygulama çöküyordu)
                        contentKey = { pageStateKey(it.page, it.depth) },
                    ) { nav ->
                    val page = nav.page
                    val isTop = page != null && page == stack.lastOrNull()
                    // çıkmakta olan sayfa dokunuş almaz (hızlı dokunuş alttaki yığını değiştirmesin)
                    val exiting = transition.targetState == androidx.compose.animation.EnterExitState.PostExit
                    Box(
                        Modifier
                            .fillMaxSize()
                            // geri hareketi sürerken üstteki sayfa parmağa göre küçülür ve köşeleri yuvarlanır;
                            // geri onaylanınca bu hâliyle çıkış geçişine devam eder (yalnızca katman yeniden çizilir)
                            .graphicsLayer {
                                val g = when {
                                    isTop -> backGesture
                                    page != null && page == backFrozen.first -> backFrozen.second
                                    else -> 0f
                                }
                                if (g > 0f && backSlide) {
                                    // elle kaydırma: sayfa parmağın altında sağa kayar, sol kenarında gölge
                                    translationX = size.width * g
                                    shadowElevation = 24.dp.toPx()
                                } else if (g > 0f) {
                                    val s = 1f - 0.1f * g
                                    scaleX = s; scaleY = s
                                    translationX = (if (backEdgeLeft) 1f else -1f) * 16.dp.toPx() * g
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp * g)
                                    clip = true
                                } else if (nav == reveal) {
                                    // geri hareketiyle açılan sayfa: alttayken kalan bulanıklık yumuşakça açılır
                                    revealStyle(popReveal.value)
                                }
                            }
                            // sayfalar opak: kayan sayfanın altından önceki sayfa görünsün, içinden görünmesin
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                    // sayfanın durumu (sekme, kaydırma konumu) sayfa yığında durduğu sürece saklanır: üstüne açılan
                    // sayfadan (ör. oyuncu profili) geri dönünce kalınan sekmeye ve yere dönülür
                    pageHost(pageStateKey(page, nav.depth))(page, pageBody)
                    if (exiting) Box(
                        Modifier.matchParentSize().pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        },
                    )
                    }
                    }
                    }
                    }
                }
            }
        }
    }
    SideMenu(
        open = menu,
        onClose = { menu = false },
        username = com.mactahmin.app.data.Forum.session?.username,
        isAdmin = com.mactahmin.app.data.Forum.isAdmin,
        notificationsOn = com.mactahmin.app.data.Push.permitted(ctx),
        themeLabel = ThemePrefs.mode.label,
        version = vm.currentVersion,
        onLogin = { menu = false; if (stack.lastOrNull() != Page.Auth) stack.add(Page.Auth) },
        onAccount = { menu = false; if (stack.lastOrNull() != Page.Auth) stack.add(Page.Auth) },
        onLogout = {
            com.mactahmin.app.data.Forum.signOut()
            appScope.launch { snackbar.showSnackbar("Çıkış yapıldı.") }
        },
        onNotifications = {
            menu = false
            runCatching {
                ctx.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                )
            }
        },
        onTheme = { menu = false; themeDialog = true },
        onAdmin = {
            menu = false
            // uygulamanın içinde açılır (eskiden sitedeki panel tarayıcıda açılıyordu)
            openSection({ it == Page.Admin }) { Page.Admin }
        },
        onPrivacy = { menu = false; legalDialog = true },
        onAbout = { menu = false; if (stack.lastOrNull() != Page.Changelog) stack.add(Page.Changelog) },
        onBug = { menu = false; bugDialog = true },
        onMyComments = { menu = false; openSection({ it == Page.MyComments }) { Page.MyComments } },
        onForum = { menu = false; openSection({ it == Page.ForumFeed }) { Page.ForumFeed } },
        onSearch = { menu = false; openSection({ it == Page.Search }) { Page.Search } },
        onFavoriteTeams = { menu = false; openSection({ it == Page.FavoriteTeams }) { Page.FavoriteTeams } },
        onRecord = { menu = false; openSection({ it == Page.Record }) { Page.Record } },
        onStandings = {
            menu = false
            openSection({ it is Page.Table && it.comp.kind != com.mactahmin.app.core.Kind.CUP }) {
                Page.Table(vm.lastTableComp ?: com.mactahmin.app.core.Competition.T1)
            }
        },
        onShareApp = {
            menu = false
            runCatching {
                ctx.startActivity(
                    android.content.Intent.createChooser(
                        android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, "Santra Live: canlı skorlar, maç analizleri ve tahminler\nhttps://santralive.com/indir"),
                        "Uygulamayı paylaş",
                    )
                )
            }
        },
        onWebsite = {
            menu = false
            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://santralive.com"))) }
        },
    )
    // hangi sayfada olursa olsun canlı bir maçta gol: alttan küçük skor tabelası (açık maçın golünü o sayfadaki skor kartı kutlar)
    (vm.state as? UiState.Ready)?.engine?.let { eng ->
        if (!intro && !tutorial) GoalToast(eng, vm.goals, vm.live, skip = (page as? Page.Detail)?.analysis?.key) { m -> openMatch(eng, m, null) }
    }
    if (intro) IntroOverlay(
        ready = vm.state !is UiState.Loading,
        settled = vm.state is UiState.Error || (vm.liveSettled && vm.logosSettled),
        onStats = { vm.introStats = it },
    ) { intro = false }
    // öğretici ana listenin üstünde (takım seçimi kapandıktan sonra)
    if (!intro && tutorial && onboard == 2 && stack.isEmpty() && !menu) TutorialOverlay { Tutorial.markSeen(ctx); tutorial = false }
    // forum öğreticisi: foruma ilk girişte (maç forumu ya da ortak forum ister), bütün ekranın üstünde
    else if (!intro && ForumTutorial.pending && !menu) TutorialOverlay(
        steps = ForumTutorial.steps,
        finish = "Foruma devam et",
        // kurallar onaylanmadan geri: öğretici kapanır, forumdan çıkılır; bir sonraki girişte yeniden
        onCancel = { ForumTutorial.cancel(); if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) },
    ) { ForumTutorial.done(ctx) }
    // animasyon bitti (ya da ekran yeniden kurulurken zaten bitmişti): ertelenen ağır ekran değişiklikleri uygulanabilir
    LaunchedEffect(intro) { if (!intro) vm.introFinished() }
    }
    }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
private fun UpdateDialog(vm: MainViewModel) {
    val upd = vm.update
    if (!vm.showUpdateDialog || upd == null) return
    val progress = vm.downloadProgress
    AlertDialog(
        onDismissRequest = { if (progress == null) vm.showUpdateDialog = false },
        title = { Text("Yeni sürüm: ${upd.versionName}") },
        text = {
            Column {
                Text("Yüklü sürüm: ${vm.currentVersion}", style = MaterialTheme.typography.bodyMedium)
                if (upd.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Yenilikler", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Column(
                        Modifier
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(upd.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (progress != null) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text("İndiriliyor… ${pct(progress.toDouble())}", style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = progress == null, onClick = { vm.startUpdate() }) { Text("Güncelle") }
        },
        dismissButton = {
            TextButton(enabled = progress == null, onClick = { vm.showUpdateDialog = false }) { Text("Sonra") }
        },
    )
}

/** Maçın paylaşılan bağlantısı: https://santralive.com/bulten#<tarih>/<maç anahtarı> */
internal fun matchLink(date: java.time.LocalDate, key: String): String =
    "https://santralive.com/bulten#$date/" + android.net.Uri.encode(key)

/** Maçı metin olarak paylaş: takımlar, tarih, tahmin ve sitedeki bağlantı (sitede o maç açılır). */
private fun shareMatch(ctx: android.content.Context, a: com.mactahmin.app.core.Analysis) {
    val m = a.match
    val names = "${com.mactahmin.app.core.Names.display(a.home)} - ${com.mactahmin.app.core.Names.display(a.away)}"
    val text = buildString {
        append(names)
        if (m != null) {
            // saati henüz belli değilse yalnızca tarih (uydurma saat yazılmasın)
            val pattern = if (m.timeTbd) "d MMMM" else "d MMMM HH:mm"
            append(" · ").append(m.kickoff.format(java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale.forLanguageTag("tr"))))
        }
        if (!a.limited && m?.played != true) {
            // olasılık yüzdesi paylaşılmaz (motorda kalır): yalnızca tahmin
            (a.sim.recs.firstOrNull { it.sure } ?: a.sim.recs.firstOrNull())?.let { append("\nSantra Live tahmini: ${it.label}") }
        }
        // maçın bağlantısı: uygulaması olan telefonda maç uygulamada açılır (MainActivity.handleLink, App Links),
        // olmayanda sitedeki bültende o maç açılır (bülten bugünden 2 gün öncesini ve 7 gün sonrasını kapsar)
        if (m != null) append("\n").append(matchLink(m.kickoff.toLocalDate(), a.key))
    }
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
    runCatching { ctx.startActivity(android.content.Intent.createChooser(send, "Maçı paylaş")) }
}

/** Aşağı çekerek yenilenebilen sayfalar (giriş, yorumlarım, arama ve sürüm geçmişi hariç) */
private fun pullable(page: Page?): Boolean =
    page == null || page is Page.Detail || page is Page.Table || page is Page.Favorites || page is Page.Team || page is Page.Info ||
        page is Page.Record

/** Sayfa en üstteyken aşağı çekince yenileme (iç içe kaydırma: liste, sekmeler, takvim hepsi altında çalışır). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PullRefresh(enabled: Boolean, refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    // tek çağrı yeri: yenilenebilen / yenilenemeyen sayfa arasında geçerken içerik (sayfa geçişi) yeniden kurulmaz
    val state = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    Box(
        Modifier
            .fillMaxSize()
            .pullToRefresh(isRefreshing = refreshing, state = state, enabled = enabled, onRefresh = onRefresh),
    ) {
        content()
        if (enabled) androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator(
            state = state,
            isRefreshing = refreshing,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

/** Sayfa durumunun saklandığı anahtar: yığındaki yeri + sayfanın kimliği (sezon / sekme değişikliği aynı sayfa sayılır) */
private fun pageStateKey(p: Page?, depth: Int): String = "$depth|" + when (p) {
    null -> "ana"
    is Page.Detail -> "detay:" + p.analysis.key
    is Page.Team -> "takim:" + p.name
    is Page.Table -> "puan:" + p.comp.code
    is Page.Player -> "oyuncu:" + p.id
    is Page.Coach -> "td:" + p.name
    is Page.Referee -> "hakem:" + p.raw
    is Page.Staff -> "yetkili:" + p.id
    is Page.Tribune -> "tribun:" + p.team
    is Page.Info -> "bilgi:" + p.match.key
    else -> p::class.simpleName.orEmpty()
}

/** Sayfa geçişinin yönü için: gösterilen sayfa ve yığın derinliği */
private data class NavTarget(val page: Page?, val depth: Int)

/** Başlık değişmeyen sayfa değişikliklerinde (ör. aynı takımın başka sezonu) başlık geçişi olmasın */
private fun titleKey(p: Page?): Any? = when (p) {
    is Page.Detail -> "detay"
    is Page.Team -> "takim:" + p.name
    // seçiciden lig değişince başlık ("Puan durumları") yeniden kayarak gelmesin
    is Page.Table -> if (p.comp.kind == com.mactahmin.app.core.Kind.CUP) "puan:" + p.comp else "puan"
    else -> p
}

/** Gizlilik politikası, kullanım koşulları ve hesap silme bağlantıları (sitede açılır) */
@Composable
private fun LegalDialog(onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gizlilik ve koşullar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Hangi bilgileri neden topladığımızı ve uygulamanın kullanım kurallarını sitemizde okuyabilirsin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { openUrl(ctx, Links.PRIVACY) }) { Text("Gizlilik politikası") }
                TextButton(onClick = { openUrl(ctx, Links.TERMS) }) { Text("Kullanım koşulları ve forum kuralları") }
                TextButton(onClick = { openUrl(ctx, Links.DELETE_ACCOUNT) }) { Text("Hesap ve veri silme") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
    )
}

/** Takım sayfasının üst çubuğundaki sezon seçici: yeşil çubukta belirgin dursun diye açık renkli çerçeveli hap */
@Composable
internal fun SeasonPill(label: String, open: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.18f),
        contentColor = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
        modifier = Modifier.padding(horizontal = 4.dp).semantics { contentDescription = "Sezon seç: $label" },
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            ExpandChevron(!open, Modifier.size(20.dp))
        }
    }
}

/**
 * Sol kenardan (ilk 28 dp) sağa sürükleme: [onProgress] 0..1 ilerleme, bırakınca [onRelease] (yeterince çekildiyse true).
 * Hareket ilk geçişte yakalanır; böylece sekmeler arası kaydırma (pager) ya da yatay listeler araya girmez.
 * Dikey başlayan hareket bırakılır (liste kaydırma etkilenmez).
 */
private fun Modifier.edgeSwipeBack(
    enabled: Boolean,
    systemEdge: Int,
    yieldNow: () -> Boolean,
    onProgress: (Float) -> Unit,
    onRelease: (Boolean) -> Unit,
): Modifier =
    // anahtar enabled: sayfa yığını boşalınca hareket iptal edilir ve finally bloğu sayfayı yerine döndürür
    pointerInput(enabled, systemEdge) {
        if (!enabled) return@pointerInput
        val start = systemEdge.toFloat()
        val edge = start + 28.dp.toPx()
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            if (down.position.x < start || down.position.x > edge) return@awaitEachGesture
            // sayfa hareketi kendi sekmelerine istiyor (ör. yönetim panelinde önceki sekme)
            if (yieldNow()) return@awaitEachGesture
            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var dragging = false
            var released = false
            var dx = 0f
            try {
            while (true) {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                tracker.addPosition(c.uptimeMillis, c.position)
                dx = c.position.x - down.position.x
                val dy = c.position.y - down.position.y
                if (!dragging) {
                    if (kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) > dx) return@awaitEachGesture
                    if (dx > slop) dragging = true
                }
                if (dragging) {
                    c.consume()
                    onProgress((dx / size.width).coerceIn(0f, 1f))
                }
            }
            if (dragging) {
                val v = tracker.calculateVelocity().x
                released = true
                onRelease(dx / size.width > 0.3f || (v > 900f && dx > 0f))
            }
            } finally {
                // hareket yarıda kesildi (ör. sayfa yığını boşaldı): sayfa kaymış kalmasın, yerine döner
                if (dragging && !released) onRelease(false)
            }
        }
    }

/**
 * Kenardan geri kaydırırken alttaki önceki sayfanın görünümü: p (0..1) arttıkça bulanıklık ve solukluk azalır,
 * sayfa hafifçe soldan yerine kayar. p = 1'de hiçbir etki yok.
 */
internal fun androidx.compose.ui.graphics.GraphicsLayerScope.revealStyle(p: Float) {
    val q = (1f - p).coerceIn(0f, 1f)
    if (q <= 0f) return
    translationX = -size.width * 0.06f * q
    alpha = 1f - 0.3f * q
    val r = 6.dp.toPx() * q
    if (r >= 0.5f && android.os.Build.VERSION.SDK_INT >= 31) {
        renderEffect = androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Clamp)
    }
}

/** Maç favori takımın maçı mı (yıldızı kaldırılamaz) */
private fun favStateTeam(teams: Set<String>, m: com.mactahmin.app.core.Match) = m.home in teams || m.away in teams
