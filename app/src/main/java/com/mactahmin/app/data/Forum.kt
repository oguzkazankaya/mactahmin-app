package com.mactahmin.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Supabase projesi (anon anahtarı herkese açık olacak şekilde tasarlanmıştır; yetkiyi veritabanı kuralları verir). */
internal const val SUPABASE_URL = "https://pvthsrzrurautohnwhnn.supabase.co"
internal const val SUPABASE_ANON_KEY = "sb_publishable_l12kiNmhEIgm8R8c6f3iIw_ArDiXGBJ"

data class Session(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val username: String,
    /** saniye (epoch) */
    val expiresAt: Long,
    val email: String = "",
)

data class Comment(
    val id: Long,
    val userId: String,
    val username: String,
    val body: String,
    val createdAt: String,
    /** yanıtsa ana yorumun kimliği */
    val parentId: Long? = null,
    val likes: Int = 0,
    val likedByMe: Boolean = false,
    /** şikâyetler nedeniyle gizlendi (yalnızca yazarı görür) */
    val hidden: Boolean = false,
    /** maçın forum anahtarı (yalnızca ortak forumda dolu) */
    val matchKey: String = "",
    /** paylaşılan maç tahmini ([ForumPick] kodu, supabase/forum_v54.sql) ve maçın sunucunun bildiği başlama zamanı */
    val pick: String? = null,
    val pickKo: String? = null,
    /** oyuncu tahmininin sunucunun yazdığı sonucu (supabase/forum_v55.sql): 1 tuttu, 0 tutmadı, 2 iade (oynamadı); yoksa null */
    val pickHit: Int? = null,
)

class ForumException(message: String, val code: Int = 0, val raw: String = "") : Exception(message) {
    /** PostgREST "sütun yok" hatası (42703): sunucuda dosya henüz uygulanmadı */
    val missingColumn get() = code == 400 && ("42703" in raw || "does not exist" in raw)
}

/**
 * Üyelik ve maç forumu (Supabase). Kayıt: kullanıcı adı, e-posta ve şifre; e-posta onaylanınca
 * e-posta ve şifreyle giriş yapılır.
 * Her maçın forumu kendi anahtarıyla ayrıdır.
 */
object Forum {
    const val NOT_CONFIRMED = "E-posta adresini henüz onaylamadın. Gelen kutunu (ve gereksiz/spam klasörünü) kontrol et."

    val configured: Boolean get() = SUPABASE_URL.isNotEmpty() && SUPABASE_ANON_KEY.isNotEmpty()

    var session by mutableStateOf<Session?>(null)
        private set

    private var prefs: android.content.SharedPreferences? = null

    /** "Beni hatırla": açıksa oturum telefona kaydedilir, kapalıysa uygulama kapanınca çıkış yapılmış olur */
    var rememberMe: Boolean = true
        private set

    /** Beni hatırla ile son giriş yapılan e-posta (giriş ekranında hazır gelir) */
    val lastEmail: String get() = prefs?.getString("last_email", "").orEmpty()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("hesap", Context.MODE_PRIVATE)
        prefs = p
        rememberMe = p.getBoolean("remember", true)
        val at = p.getString("at", null)
        val rt = p.getString("rt", null)
        val id = p.getString("id", null)
        val un = p.getString("un", null)
        if (at != null && rt != null && id != null && un != null) session = Session(at, rt, id, un, p.getLong("exp", 0), p.getString("em", "").orEmpty())
        loadLocalBlocks()
    }

    private val SESSION_KEYS = listOf("at", "rt", "id", "un", "exp", "em")

    private fun save(s: Session?) {
        session = s
        if (s == null) { isAdmin = false; isSupervisor = false; adminPerms = emptySet() }
        loadLocalBlocks()
        prefs?.edit()?.apply {
            if (s == null || !rememberMe) SESSION_KEYS.forEach { remove(it) } else {
                putString("at", s.accessToken); putString("rt", s.refreshToken)
                putString("id", s.userId); putString("un", s.username); putLong("exp", s.expiresAt); putString("em", s.email)
            }
        }?.apply()
    }

    private val USERNAME = Regex("^[A-Za-z0-9_.]{3,20}$")

    fun usernameError(u: String): String? = when {
        u.length < 3 -> "Kullanıcı adı en az 3 karakter olmalı"
        u.length > 20 -> "Kullanıcı adı en fazla 20 karakter olabilir"
        !USERNAME.matches(u) -> "Yalnızca harf (Türkçe karakter hariç), rakam, nokta ve alt çizgi kullanılabilir"
        else -> null
    }

    /**
     * Sunucudaki kullanıcı adı denetimi (supabase/forum_v47.sql username_check): alınmış, küfürlü, yönetici / site adına
     * benzeyen ya da yalnızca takım adından oluşan ad. Sunucuda fonksiyon yoksa eski "alınmış mı" sorusu.
     */
    private suspend fun usernameProblem(u: String): String? {
        val body = JSONObject().put("u", u).toString()
        val why = try {
            call("POST", "/rest/v1/rpc/username_check", body).trim().trim('"')
        } catch (e: ForumException) {
            if (call("POST", "/rest/v1/rpc/username_available", body).trim() == "false") "taken" else "null"
        }
        return when (why) {
            "taken" -> "Bu kullanıcı adı alınmış"
            "team" -> "Yalnızca takım adından oluşan kullanıcı adı alınamaz"
            "profane" -> "Bu kullanıcı adı uygun değil"
            "reserved" -> "Bu kullanıcı adı alınamaz"
            else -> null
        }
    }

    private const val ONAY_URL = "https://santralive.com/onay.html"
    private val REDIRECT = "redirect_to=" + URLEncoder.encode(ONAY_URL, "UTF-8")

    private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$")

    fun emailError(e: String): String? = if (EMAIL.matches(e.trim())) null else "Geçerli bir e-posta adresi gir"

    /**
     * Kayıt. E-posta onayı açık olduğu için oturum hemen açılmaz: true dönerse onay e-postası gönderilmiştir,
     * false dönerse (onay kapalıysa) doğrudan giriş yapılmıştır.
     */
    suspend fun signUp(username: String, email: String, password: String): Boolean {
        val u = username.trim()
        val e = email.trim().lowercase()
        usernameError(u)?.let { throw ForumException(it) }
        emailError(e)?.let { throw ForumException(it) }
        if (password.length < 6) throw ForumException("Şifre en az 6 karakter olmalı")
        usernameProblem(u)?.let { throw ForumException(it) }
        val body = JSONObject()
            .put("email", e)
            .put("password", password)
            .put("data", JSONObject().put("username", u).put("adult", true))
        val js = obj(call("POST", "/auth/v1/signup?$REDIRECT", body.toString()))
        if (js.has("access_token")) {
            save(sessionOf(js, u))
            return false
        }
        markPendingConfirm(e)
        return true
    }

    suspend fun signIn(email: String, password: String, remember: Boolean = true) {
        val e = email.trim().lowercase()
        emailError(e)?.let { throw ForumException(it) }
        val body = JSONObject().put("email", e).put("password", password)
        val js = obj(call("POST", "/auth/v1/token?grant_type=password", body.toString()))
        rememberMe = remember
        prefs?.edit()?.apply {
            putBoolean("remember", remember)
            if (remember) putString("last_email", e) else remove("last_email")
        }?.apply()
        save(sessionOf(js, e.substringBefore('@')))
    }

    /** Onay e-postasını yeniden gönderir. */
    suspend fun resendConfirmation(email: String) {
        val e = email.trim().lowercase()
        emailError(e)?.let { throw ForumException(it) }
        call("POST", "/auth/v1/resend?$REDIRECT", JSONObject().put("type", "signup").put("email", e).toString())
        markPendingConfirm(e)
    }

    fun signOut() {
        Push.unregister()
        save(null)
    }

    /** Bu cihazı oturumdaki üyenin bildirim cihazı yapar */
    suspend fun registerPushToken(t: String) {
        call("POST", "/rest/v1/rpc/register_push_token", JSONObject().put("t", t).put("platform", "android").toString(), token())
    }

    /** Bu cihaz favori maçların konularına abone mi (abone cihaza sunucu maç başına tek konu mesajı gönderir) */
    suspend fun setPushTopics(t: String, enabled: Boolean) {
        call("POST", "/rest/v1/rpc/set_push_topics", JSONObject().put("t", t).put("enabled", enabled).toString(), token())
    }

    /**
     * Üyesiz cihazın izlediği bildirim konuları (m_<maç>, t_<takım>; push_v42): sunucu bu konulara üye favorisi
     * olmasa da gönderir. Cihaz ya da kişi bilgisi gönderilmez, yalnızca konu adları.
     */
    suspend fun watchTopics(topics: Collection<String>) {
        if (topics.isEmpty()) return
        call("POST", "/rest/v1/rpc/watch_topics", JSONObject().put("topics", org.json.JSONArray(topics.take(120))).toString())
    }

    /** Cihaz anahtarını siler (oturum gerekmez: anahtarı bilen cihazdır) */
    suspend fun dropPushToken(t: String) {
        call("POST", "/rest/v1/rpc/drop_push_token", JSONObject().put("t", t).toString())
    }

    /** Şifre sıfırlama bağlantısı gönderir (bağlantı santralive.com'daki sayfada yeni şifre sorar). */
    suspend fun recoverPassword(email: String) {
        val e = email.trim().lowercase()
        emailError(e)?.let { throw ForumException(it) }
        call("POST", "/auth/v1/recover?$REDIRECT", JSONObject().put("email", e).toString())
    }

    /** Giriş yapmış üyenin şifresini değiştirir; önce mevcut şifre doğrulanır. */
    suspend fun changePassword(current: String, new: String) {
        if (new.length < 6) throw ForumException("Yeni şifre en az 6 karakter olmalı")
        val s = session ?: throw ForumException("Önce giriş yapmalısın")
        val email = s.email.ifEmpty {
            obj(call("GET", "/auth/v1/user", null, token())).optString("email")
        }
        // mevcut şifreyi doğrula (yanlışsa "E-posta ya da şifre yanlış" döner)
        val js = try {
            obj(call("POST", "/auth/v1/token?grant_type=password", JSONObject().put("email", email).put("password", current).toString()))
        } catch (e: ForumException) {
            throw if (e.code == 400) ForumException("Mevcut şifre yanlış") else e
        }
        val fresh = sessionOf(js, s.username)
        save(fresh)
        call("PUT", "/auth/v1/user", JSONObject().put("password", new).toString(), fresh.accessToken)
    }

    /** Hesap durumu: silme planı ve engel */
    data class AccountStatus(
        val deleteRequested: Boolean,
        /** onaylanmış silme: bu tarihte silinecek (epoch saniye) */
        val deleteAt: java.time.OffsetDateTime?,
        val bannedUntil: java.time.OffsetDateTime?,
        val banReason: String?,
    )

    internal fun ts(o: JSONObject, k: String): java.time.OffsetDateTime? =
        o.optString(k).takeIf { it.isNotEmpty() && it != "null" }?.let { v ->
            if (v.startsWith("infinity")) java.time.OffsetDateTime.MAX
            else runCatching { java.time.OffsetDateTime.parse(v.replace(" ", "T").let { if (Regex("[+-]\\d\\d$").containsMatchIn(it)) "$it:00" else it }) }.getOrNull()
        }

    suspend fun accountStatus(): AccountStatus? {
        if (session == null) return null
        val arr = arr(call("POST", "/rest/v1/rpc/my_account_status", "{}", token()))
        val o = arr.optJSONObject(0) ?: return null
        return AccountStatus(
            deleteRequested = ts(o, "delete_requested_at") != null,
            deleteAt = ts(o, "delete_scheduled_for"),
            bannedUntil = ts(o, "banned_until"),
            banReason = o.optString("ban_reason").takeIf { it.isNotEmpty() && it != "null" },
        )
    }

    /**
     * Hesap silme isteği: şifre doğrulanır, istek kaydedilir ve e-postaya onay bağlantısı gönderilir.
     * Bağlantıya dokunulunca hesap 7 gün sonra silinmek üzere planlanır; bu sürede iptal edilebilir.
     */
    suspend fun requestDeletion(password: String) {
        val s = session ?: throw ForumException("Önce giriş yapmalısın")
        val email = s.email.ifEmpty { obj(call("GET", "/auth/v1/user", null, token())).optString("email") }
        val js = try {
            obj(call("POST", "/auth/v1/token?grant_type=password", JSONObject().put("email", email).put("password", password).toString()))
        } catch (e: ForumException) {
            throw if (e.code == 400) ForumException("Şifre yanlış") else e
        }
        val fresh = sessionOf(js, s.username)
        save(fresh)
        call("POST", "/rest/v1/rpc/request_account_deletion", "{}", fresh.accessToken)
        // onay bağlantısı (tek kullanımlık giriş bağlantısı) santralive.com/onay.html sayfasını açar
        call("POST", "/auth/v1/otp?$REDIRECT", JSONObject().put("email", email).put("create_user", false).toString())
    }

    suspend fun cancelDeletion() {
        call("POST", "/rest/v1/rpc/cancel_account_deletion", "{}", token())
    }

    /** Favori maçların anahtarları */
    /** favori maç anahtarı -> canlı veri maç kimliği ("a<kimlik>"; eski sürümlerin kayıtlarında başka bir kimlik; bilinmiyorsa null) */
    suspend fun favoriteKeys(): Map<String, String?> {
        val arr = arr(call("GET", "/rest/v1/favorites?select=match_key,espn_id&limit=2000", null, token()))
        return (0 until arr.length()).mapNotNull {
            val o = arr.optJSONObject(it) ?: return@mapNotNull null
            val key = o.optString("match_key").takeIf { k -> k.isNotEmpty() && !o.isNull("match_key") } ?: return@mapNotNull null
            key to (if (o.isNull("espn_id")) null else o.optString("espn_id"))
        }.toMap()
    }

    /** Sonradan bulunan maç kimliğini favoriye yazar (bildirimler bununla eşleşir; sütun adı eski sürümlerle uyum için espn_id) */
    suspend fun setFavoriteMatchId(key: String, matchId: String) {
        call("PATCH", "/rest/v1/favorites?match_key=eq.${enc(key)}", JSONObject().put("espn_id", matchId).toString(), token(), prefer = "return=minimal")
    }

    /** Tarihi değişen (ertelenen / kesinleşen) favori maçı yeni anahtara taşır */
    suspend fun moveFavorite(oldKey: String, newKey: String, kickoffIso: String?) {
        val js = JSONObject().put("match_key", newKey)
        if (kickoffIso != null) js.put("kickoff", kickoffIso)
        try {
            call("PATCH", "/rest/v1/favorites?match_key=eq.${enc(oldKey)}", js.toString(), token(), prefer = "return=minimal")
        } catch (e: ForumException) {
            // yeni anahtar zaten favoride: eskisi silinir
            if (e.code != 409) throw e
            call("DELETE", "/rest/v1/favorites?match_key=eq.${enc(oldKey)}", null, token(), prefer = "return=minimal")
        }
    }

    /** Maçı favorile / favoriden çıkar (matchId "a<kimlik>": bildirimlerin maçı tanıması için) */
    suspend fun setFavorite(key: String, on: Boolean, matchId: String?, home: String, away: String, kickoffIso: String?) {
        if (on) {
            val js = JSONObject().put("match_key", key).put("home", home).put("away", away)
            if (matchId != null) js.put("espn_id", matchId)
            if (kickoffIso != null) js.put("kickoff", kickoffIso)
            try {
                call("POST", "/rest/v1/favorites", js.toString(), token(), prefer = "return=minimal")
            } catch (e: ForumException) {
                if (e.code != 409) throw e
            }
        } else {
            call("DELETE", "/rest/v1/favorites?match_key=eq.${enc(key)}", null, token(), prefer = "return=minimal")
        }
    }

    /** Favori takımlar: takım adı -> API takım kimliği (push_v36). Tablo henüz yoksa hata fırlatır. */
    suspend fun favoriteTeams(): Map<String, Int> {
        val arr = arr(call("GET", "/rest/v1/favorite_teams?select=team,team_id&limit=200", null, token()))
        return (0 until arr.length()).mapNotNull {
            val o = arr.optJSONObject(it) ?: return@mapNotNull null
            val t = o.optString("team").takeIf { n -> n.isNotEmpty() } ?: return@mapNotNull null
            val id = o.optInt("team_id", 0).takeIf { n -> n > 0 } ?: return@mapNotNull null
            t to id
        }.toMap()
    }

    /** Takımı favori takımlara ekler / çıkarır */
    suspend fun setFavoriteTeam(team: String, teamId: Int, on: Boolean) {
        if (on) {
            try {
                call("POST", "/rest/v1/favorite_teams", JSONObject().put("team", team).put("team_id", teamId).toString(), token(), prefer = "return=minimal")
            } catch (e: ForumException) {
                if (e.code != 409) throw e
            }
        } else {
            call("DELETE", "/rest/v1/favorite_teams?team=eq.${enc(team)}", null, token(), prefer = "return=minimal")
        }
    }

    /**
     * Hesap ayarları (user_metadata; sitede de aynı alanlar, assets/sync.js): favori ligler ve tema, her biri son
     * değişiklik zamanıyla (milisaniye). Hangisi daha yeniyse o geçerli olur.
     */
    data class AccountPrefs(val comps: List<String>?, val compsAt: Long, val theme: String?, val themeAt: Long)

    suspend fun accountPrefs(): AccountPrefs {
        val m = obj(call("GET", "/auth/v1/user", null, token())).optJSONObject("user_metadata") ?: JSONObject()
        val comps = m.optJSONArray("fav_ligler")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() } }
        return AccountPrefs(comps, m.optLong("fav_ligler_at", 0L), m.optString("tema").takeIf { it.isNotEmpty() }, m.optLong("tema_at", 0L))
    }

    /** Verilen alanları hesabın ayarlarına yazar (öbür alanlar, kullanıcı adı dahil, olduğu gibi kalır) */
    suspend fun putAccountPrefs(data: JSONObject) {
        call("PUT", "/auth/v1/user", JSONObject().put("data", data).toString(), token())
    }

    /** Hata bildirimi (üye olmadan da gönderilebilir) */
    suspend fun reportBug(body: String, contact: String?, appVersion: String, device: String, photos: List<ByteArray> = emptyList()) {
        val t = body.trim()
        if (t.length < 5) throw ForumException("Lütfen sorunu biraz daha ayrıntılı yaz")
        val bearer = tokenOrNull()
        // fotoğraflar (en fazla 3, JPEG) gizli depoya yüklenir; yalnızca yönetici görür
        val day = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
        val paths = photos.take(3).map { bytes ->
            val path = "$day/${java.util.UUID.randomUUID()}.jpg"
            upload("/storage/v1/object/hata-ekleri/$path", bytes, "image/jpeg", bearer)
            path
        }
        val js = JSONObject().put("body", t.take(3000)).put("source", "app")
            .put("app_version", appVersion.take(40)).put("device", device.take(120))
            .put("attachments", JSONArray(paths))
        contact?.trim()?.takeIf { it.isNotEmpty() }?.let { js.put("contact", it.take(200)) }
        call("POST", "/rest/v1/bug_reports", js.toString(), bearer, prefer = "return=minimal")
    }

    private suspend fun upload(path: String, bytes: ByteArray, type: String, bearer: String?) = withContext(Dispatchers.IO) {
        val c = URL(SUPABASE_URL + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.doOutput = true
            c.setRequestProperty("apikey", SUPABASE_ANON_KEY)
            if (bearer != null) c.setRequestProperty("Authorization", "Bearer $bearer")
            c.setRequestProperty("Content-Type", type)
            c.setFixedLengthStreamingMode(bytes.size)
            c.outputStream.use { it.write(bytes) }
            val code = c.responseCode
            if (code !in 200..299) {
                val text = c.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                throw ForumException(if (code == 413 || "size" in text.lowercase()) "Fotoğraf çok büyük" else "Fotoğraf yüklenemedi ($code)", code)
            }
        } catch (e: IOException) {
            throw ForumException("Fotoğraf yüklenemedi, internetini kontrol et")
        } finally {
            c.disconnect()
        }
    }

    /** Giriş yapan üye yönetici mi (yönetim paneli bağlantısı için) */
    var isAdmin by mutableStateOf(false)
        private set

    /** Giriş yapan üye Supervisor mı (supabase/admin_v48.sql): yönetici yapma / yöneticiliği alma yalnızca onda */
    var isSupervisor by mutableStateOf(false)
        internal set // ekran görüntüsü testi de değiştirir

    /** Yönetim paneli (data/Admin.kt) çağrıları: yönetici oturumuyla; yetkiyi sunucu (RLS / is_admin) denetler */
    internal suspend fun adminCall(method: String, path: String, body: String?, prefer: String? = null): String =
        call(method, path, body, token(), prefer)

    internal suspend fun adminArr(method: String, path: String, body: String?): JSONArray = arr(adminCall(method, path, body))

    /** Oturumdaki üyenin kimliği (panelde kendini engelleyemez / yöneticiliğini kaldıramaz) */
    val myId: String? get() = session?.userId

    /**
     * Oturumdaki yöneticinin yetkileri (supabase/roles_v51.sql: rolün yetkileri; Supervisor'da hepsi). Panel yalnızca bunlara
     * uygun sekme ve düğmeleri gösterir; yetkiyi sunucu da denetler.
     */
    var adminPerms by mutableStateOf<Set<String>>(emptySet())
        internal set // ekran görüntüsü testi de değiştirir

    /** Oturumdaki yetkilinin rol adı ("Moderatör", "Supervisor" …; en üst hesapta "Admin") */
    var adminRole by mutableStateOf<String?>(null)
        private set

    fun can(perm: String): Boolean = isAdmin && perm in adminPerms

    suspend fun refreshAdmin() {
        // bağlantı hatasında önceki durum korunur (panel açıkken yenilemede yetki kaybolmasın)
        val adm = if (session == null) false
        else runCatching { call("POST", "/rest/v1/rpc/is_admin", "{}", token()).trim() == "true" }.getOrElse { return }
        isAdmin = adm
        if (!isAdmin) {
            isSupervisor = false
            adminPerms = emptySet()
            adminRole = null
            return
        }
        // admin_me sunucuda yoksa (v51 öncesi): yöneticinin bütün yetkileri vardır, Supervisor admin_role ile anlaşılır
        val me = try {
            call("POST", "/rest/v1/rpc/admin_me", "{}", token()).trim()
        } catch (e: ForumException) {
            if (e.code != 404) return // bağlantı hatası: önceki yetkiler kalır
            null
        }
        val o = me?.takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (o != null) {
            isSupervisor = o.optBoolean("supervisor")
            val ps = o.optJSONArray("perms")
            adminPerms = if (ps == null) emptySet() else (0 until ps.length()).map { ps.optString(it) }.filter { it.isNotEmpty() }.toSet()
            adminRole = o.optString("role").takeIf { !o.isNull("role") && it.isNotEmpty() }
        } else {
            isSupervisor = runCatching { call("POST", "/rest/v1/rpc/admin_role", "{}", token()).trim() == "\"supervisor\"" }.getOrDefault(false)
            adminPerms = AdminPerm.ALL.map { it.key }.toSet()
            adminRole = null
        }
    }

    /** Bu telefonda onay e-postası istendi mi (bağlantıyla gelen oturum yalnızca o zaman kabul edilir) */
    /** Bu telefonda kaydolunan / onay bağlantısı yeniden istenen e-posta (yalnızca onun bağlantısı oturum açar) */
    private fun markPendingConfirm(email: String) {
        prefs?.edit()?.putLong("pending_confirm", System.currentTimeMillis())?.putString("pending_email", email)?.apply()
    }

    /** Bekleyen onayın e-postası (3 gün içindeyse); bir kez kullanılır. */
    private fun takePendingConfirm(): String? {
        val t = prefs?.getLong("pending_confirm", 0L) ?: 0L
        val e = prefs?.getString("pending_email", null)
        prefs?.edit()?.remove("pending_confirm")?.remove("pending_email")?.apply()
        return e?.takeIf { t > 0 && System.currentTimeMillis() - t < 3L * 24 * 3600 * 1000 }
    }

    /** Uygulama içinde gösterilecek tek seferlik bilgi (ör. "E-postan onaylandı") */
    var notice by mutableStateOf<String?>(null)

    /**
     * Onay bağlantısının yönlendirdiği adres: santralive://onay#access_token=...&refresh_token=...
     * (hata varsa #error_description=...). Oturum açılır ve kullanıcı adı alınır.
     */
    suspend fun handleLink(uri: android.net.Uri) {
        val frag = uri.encodedFragment ?: uri.encodedQuery ?: return
        val p = frag.split('&').mapNotNull {
            val i = it.indexOf('=')
            // bozuk kaçış dizisi (ör. "%zz") olan parça atlanır: bağlantıyı her site / uygulama açabilir
            if (i <= 0) null else runCatching { it.substring(0, i) to java.net.URLDecoder.decode(it.substring(i + 1), "UTF-8") }.getOrNull()
        }.toMap()
        // bağlantıdaki metin gösterilmez (bir web sayfası buraya istediği yazıyı koyabilir)
        p["error_description"]?.let {
            notice = if ("expired" in it.lowercase()) "Onay bağlantısının süresi dolmuş. Giriş ekranından yeni bağlantı iste."
            else "Onay başarısız oldu. Giriş ekranından yeni bağlantı isteyebilirsin."
            return
        }
        val at = p["access_token"] ?: return
        val rt = p["refresh_token"] ?: return
        // başka birinin hazırladığı bir bağlantı telefonu onun hesabına sokamasın
        val pending = takePendingConfirm()
        if (pending == null) {
            notice = "E-postan onaylandı. Şimdi e-posta ve şifrenle giriş yapabilirsin."
            return
        }
        try {
            val user = obj(call("GET", "/auth/v1/user", null, at))
            // bağlantının hesabı bu telefonda kaydolunan e-posta değilse oturum açılmaz
            if (!user.optString("email").equals(pending, ignoreCase = true)) {
                notice = "E-postan onaylandı. Şimdi e-posta ve şifrenle giriş yapabilirsin."
                return
            }
            val name = user.optJSONObject("user_metadata")?.optString("username")?.takeIf { it.isNotEmpty() }
                ?: user.optString("email").substringBefore('@')
            val exp = p["expires_at"]?.toLongOrNull()
                ?: (System.currentTimeMillis() / 1000 + (p["expires_in"]?.toLongOrNull() ?: 3600))
            save(Session(at, rt, user.optString("id"), name, exp, user.optString("email")))
            notice = "E-postan onaylandı, $name olarak giriş yapıldı."
        } catch (e: ForumException) {
            notice = "E-postan onaylandı. Şimdi e-posta ve şifrenle giriş yapabilirsin."
        }
    }

    private fun sessionOf(js: JSONObject, fallbackName: String): Session {
        val user = js.optJSONObject("user")
        val name = user?.optJSONObject("user_metadata")?.optString("username")?.takeIf { it.isNotEmpty() } ?: fallbackName
        return Session(
            accessToken = js.optString("access_token").takeIf { it.isNotEmpty() && !js.isNull("access_token") }
                ?: throw ForumException("Sunucu yanıtı okunamadı, biraz sonra tekrar dene"),
            refreshToken = js.optString("refresh_token").takeIf { it.isNotEmpty() && !js.isNull("refresh_token") }
                ?: throw ForumException("Sunucu yanıtı okunamadı, biraz sonra tekrar dene"),
            userId = user?.optString("id").orEmpty(),
            username = name,
            expiresAt = js.optLong("expires_at", System.currentTimeMillis() / 1000 + js.optLong("expires_in", 3600)),
            email = user?.optString("email").orEmpty(),
        )
    }

    /** Geçerli erişim anahtarı (süresi dolmak üzereyse yenilenir). */
    private suspend fun token(): String {
        val s = session ?: throw ForumException("Yorum yazmak için giriş yapmalısın")
        if (s.expiresAt - 60 > System.currentTimeMillis() / 1000) return s.accessToken
        return try {
            val js = obj(call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", s.refreshToken).toString()))
            val n = sessionOf(js, s.username).let { if (it.email.isEmpty()) it.copy(email = s.email) else it }
            save(n)
            n.accessToken
        } catch (e: ForumException) {
            // yalnızca sunucu yenileme anahtarını reddederse çıkış yapılır; bağlantı hatasında oturum korunur
            if (e.code in 400..401) {
                Push.unregister()
                save(null)
                throw ForumException("Oturumun süresi doldu, yeniden giriş yap", e.code)
            }
            throw e
        }
    }

    /** Oturum varsa geçerli anahtar, yoksa null (okuma isteklerinde: kendi gizlenen yorumlarını da görmek için) */
    private suspend fun tokenOrNull(): String? = if (session == null) null else runCatching { token() }.getOrNull()

    /** Bir istekte gelen en fazla yorum (en yeniler); daha eskileri [comments] `before` ile sayfa sayfa */
    const val COMMENT_PAGE = 500

    /**
     * Forumun yorumları, eskiden yeniye: en yeni [COMMENT_PAGE] tanesi; [beforeId] verilirse o yorumdan eski olanların en yeni
     * sayfası (tribünler hiç kapanmaz, yorumları sayfa sayfa açılır)
     */
    suspend fun comments(matchKey: String, beforeId: Long? = null): List<Comment> {
        val bearer = tokenOrNull()
        val q = "&match_key=eq.${enc(matchKey)}" + (beforeId?.let { "&id=lt.$it" } ?: "") + "&order=id.desc&limit=$COMMENT_PAGE"
        return withMyLikes(parseComments(selectComments(COMMENT_COLS, q, bearer)).asReversed(), bearer)
    }

    /** Kimlikleri verilen yorumlar (sayfanın dışında kalan ana yorumlar: yanıtları sahipsiz görünmesin) */
    suspend fun commentsById(ids: Collection<Long>): List<Comment> {
        if (ids.isEmpty()) return emptyList()
        val bearer = tokenOrNull()
        val q = "&id=in.(${ids.distinct().take(100).joinToString(",")})&order=id.asc"
        return withMyLikes(parseComments(selectComments(COMMENT_COLS, q, bearer)), bearer)
    }

    private const val COMMENT_COLS = "id,user_id,username,body,created_at,parent_id,hidden,comment_likes(count)"

    /**
     * Sunucuda tahmin sütunları var mı (supabase/forum_v54.sql; uygulanmadıysa null/false: + düğmesi görünmez, yorumlar eski
     * sorguyla okunur). İlk okumada öğrenilir.
     */
    var picksOn by mutableStateOf<Boolean?>(null)
        private set

    /** Sunucuda oyuncu tahmini var mı (supabase/forum_v55.sql `pick_hit` sütunu; yoksa seçicide oyuncular görünmez) */
    var playerPicksOn by mutableStateOf<Boolean?>(null)
        private set

    /**
     * Sunucu İddaa'nın bütün maç pazarlarını biliyor mu (supabase/forum_v58.sql `forum_pick_version`; yoksa seçicide
     * yalnızca v54 seçenekleri). Oyuncu tahmini sütunu okunabildiğinde bir kez sorulur.
     */
    var marketsOn by mutableStateOf<Boolean?>(null)
        private set

    /**
     * Sunucu hesaplanabilen bütün pazarları biliyor mu (supabase/forum_v59.sql: `forum_pick_version` 59; yoksa seçicide
     * yalnızca v58'in bildiği seçenekler ([ForumPick.known58]), oyuncularda yalnızca gol atar / kart görür)
     */
    var allMarketsOn by mutableStateOf<Boolean?>(null)
        private set

    private suspend fun checkMarkets(bearer: String?) {
        if (marketsOn != null) return
        val v = try {
            call("POST", "/rest/v1/rpc/forum_pick_version", "{}", bearer).trim().toIntOrNull() ?: 0
        } catch (e: ForumException) {
            if (e.code == 404 || e.code == 400) 0 else return
        }
        allMarketsOn = v >= 59
        marketsOn = v >= 58
    }

    private suspend fun selectComments(cols: String, rest: String, bearer: String?): JSONArray {
        // sütun yok (PostgREST 400 / 42703): dosya henüz uygulanmadı; bir önceki sorguya inilir (o da olmazsa başka bir hatadır)
        if (picksOn != false && playerPicksOn != false) {
            try {
                return arr(call("GET", "/rest/v1/comments?select=$cols,pick,pick_ko,pick_hit$rest", null, bearer))
                    .also { picksOn = true; playerPicksOn = true; runCatching { checkMarkets(bearer) } }
            } catch (e: ForumException) {
                if (!e.missingColumn) throw e
                playerPicksOn = false
            }
        }
        if (picksOn != false) {
            try {
                return arr(call("GET", "/rest/v1/comments?select=$cols,pick,pick_ko$rest", null, bearer)).also { picksOn = true }
            } catch (e: ForumException) {
                if (!e.missingColumn) throw e
                return arr(call("GET", "/rest/v1/comments?select=$cols$rest", null, bearer)).also { picksOn = false }
            }
        }
        return arr(call("GET", "/rest/v1/comments?select=$cols$rest", null, bearer))
    }

    /** Ortak forumda bir istekte gelen yorum sayısı */
    const val FEED_PAGE = 50

    /**
     * Takım tribünü: takıma özel sohbet. Maç forumlarıyla aynı tablo (`comments`), anahtar "tribun|<takım>"
     * (veri adı; site `forum.js` `tribuneKey` aynı): moderasyon, şikâyet, yorum sınırları, seviyeler ve yönetim
     * paneli olduğu gibi geçerli, sunucuda ayrı bir şey yok. Tahmin paylaşma yok (maça bağlı değil).
     */
    const val TRIBUNE_PREFIX = "tribun|"
    fun tribuneKey(team: String): String = TRIBUNE_PREFIX + team
    /** anahtar bir tribününse takımın veri adı */
    fun tribuneTeam(key: String): String? = key.takeIf { it.startsWith(TRIBUNE_PREFIX) }?.substring(TRIBUNE_PREFIX.length)?.takeIf { it.isNotBlank() }

    /**
     * Ortak forum: bütün maçların yorumları en yeniden eskiye, [FEED_PAGE]'er [FEED_PAGE]'er
     * ([before]: son görülen yorumun zamanı; supabase/forum_v47.sql comments_created dizini sayesinde her istek yalnızca bu kadar satır okur).
     */
    suspend fun feed(before: String? = null): List<Comment> {
        val bearer = tokenOrNull()
        val q = "&hidden=is.false&order=created_at.desc&limit=$FEED_PAGE" + (before?.let { "&created_at=lt.${enc(it)}" } ?: "")
        return withMyLikes(parseComments(selectComments("id,match_key,user_id,username,body,created_at,parent_id,hidden,comment_likes(count)", q, bearer)), bearer)
    }

    private fun parseComments(arr: JSONArray): List<Comment> = (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        if (o.isNull("id") || !o.has("id")) return@mapNotNull null
        Comment(
            id = o.optLong("id"),
            userId = o.optString("user_id"),
            username = o.optString("username"),
            body = o.optString("body"),
            createdAt = o.optString("created_at"),
            parentId = if (o.isNull("parent_id")) null else o.optLong("parent_id"),
            likes = o.optJSONArray("comment_likes")?.optJSONObject(0)?.optInt("count") ?: 0,
            hidden = o.optBoolean("hidden"),
            matchKey = if (o.isNull("match_key")) "" else o.optString("match_key"),
            pick = if (o.isNull("pick")) null else o.optString("pick").takeIf { ForumPick.valid(it) },
            pickKo = if (o.isNull("pick_ko")) null else o.optString("pick_ko"),
            pickHit = if (o.isNull("pick_hit") || !o.has("pick_hit")) null else o.optInt("pick_hit"),
        )
    }

    /** benim beğendiklerim işaretlenir */
    private suspend fun withMyLikes(list: List<Comment>, bearer: String?): List<Comment> {
        val me = session?.userId
        if (me.isNullOrEmpty() || list.isEmpty()) return list
        val ids = list.joinToString(",") { it.id.toString() }
        val mine = runCatching {
            val la = arr(call("GET", "/rest/v1/comment_likes?select=comment_id&user_id=eq.$me&comment_id=in.($ids)", null, bearer))
            (0 until la.length()).mapNotNull { la.optJSONObject(it)?.takeIf { o -> o.has("comment_id") }?.optLong("comment_id") }.toSet()
        }.getOrDefault(emptySet())
        return list.map { if (it.id in mine) it.copy(likedByMe = true) else it }
    }

    /** Üye seviyeleri: kimlik -> (sayılar, alındığı an). 2 dakikadan eski olanlar yeniden istenir. */
    private val statsCache = java.util.concurrent.ConcurrentHashMap<String, Pair<MemberStats, Long>>()

    /** Üyelerin seviye sayıları (supabase/level_v46.sql member_stats); alınamazsa elde olanlar (sunucuda yoksa boş) */
    suspend fun memberStats(ids: Collection<String>, fresh: Boolean = false): Map<String, MemberStats> {
        val now = System.currentTimeMillis()
        val want = ids.filter { it.isNotBlank() }.distinct()
        val stale = want.filter { id -> fresh || statsCache[id]?.let { now - it.second > 120_000 } ?: true }.take(200)
        if (stale.isNotEmpty()) runCatching {
            val body = JSONObject().put("uids", org.json.JSONArray(stale)).toString()
            val a = arr(call("POST", "/rest/v1/rpc/member_stats", body, tokenOrNull()))
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val id = o.optString("user_id")
                if (id.isEmpty()) continue
                statsCache[id] = MemberStats(
                    userId = id,
                    comments = o.optInt("comments"),
                    likes = o.optInt("likes"),
                    points = o.optInt("points"),
                    since = o.optString("since").takeIf { it.isNotEmpty() && it != "null" },
                    avatar = o.optString("avatar").takeIf { !o.isNull("avatar") && it.isNotEmpty() },
                    supervisor = o.optBoolean("supervisor"),
                    frame = o.optString("frame").takeIf { !o.isNull("frame") && it.isNotEmpty() },
                    role = o.optString("role").takeIf { !o.isNull("role") && it.isNotEmpty() },
                ) to now
            }
        }
        return want.mapNotNull { id -> statsCache[id]?.first?.let { id to it } }.toMap()
    }

    /** Yorum yazınca kendi sayıları bir sonraki istekte yeniden alınır */
    fun dropStats(id: String) { statsCache.remove(id) }

    /**
     * Profil fotoğrafı (supabase/forum_v47.sql): [jpeg] telefonda 256 piksel kareye küçültülmüş JPEG.
     * Yeni dosya <üye>/<rastgele>.jpg olarak yüklenir, profile bağlanır, eskisi silinir. [jpeg] null: fotoğrafı kaldır.
     */
    suspend fun setAvatar(jpeg: ByteArray?, old: String?) {
        val me = session?.userId ?: throw ForumException("Önce giriş yap")
        val bearer = token()
        val path = jpeg?.let {
            val p = "$me/${java.util.UUID.randomUUID().toString().replace("-", "")}.jpg"
            upload("/storage/v1/object/avatars/$p", it, "image/jpeg", bearer)
            p
        }
        try {
            call("POST", "/rest/v1/rpc/set_avatar", JSONObject().put("p", path ?: JSONObject.NULL).toString(), bearer)
        } catch (e: ForumException) {
            path?.let { p -> runCatching { call("DELETE", "/storage/v1/object/avatars/$p", null, bearer) } }
            throw if (e.code == 404) ForumException("Profil fotoğrafı henüz etkin değil") else e
        }
        old?.takeIf { it.startsWith("$me/") && it != path }?.let { o ->
            runCatching { call("DELETE", "/storage/v1/object/avatars/$o", null, bearer) }
        }
        dropStats(me)
    }

    /** Üyenin kendi yorumu (Yorumlarım sayfası) */
    data class MyComment(
        val id: Long,
        val matchKey: String,
        val body: String,
        val createdAt: String,
        val parentId: Long?,
        val hidden: Boolean,
        val likes: Int,
        val pick: String? = null,
        val pickHit: Int? = null,
    )

    /** Oturumdaki üyenin bütün yorumları, en yeniden eskiye */
    suspend fun myComments(): List<MyComment> {
        val me = session?.userId ?: return emptyList()
        val arr = selectComments("id,match_key,body,created_at,parent_id,hidden,comment_likes(count)", "&user_id=eq.$me&order=created_at.desc&limit=1000", token())
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            if (o.isNull("id") || !o.has("id")) return@mapNotNull null
            MyComment(
                id = o.optLong("id"),
                matchKey = o.optString("match_key"),
                body = o.optString("body"),
                createdAt = o.optString("created_at"),
                parentId = if (o.isNull("parent_id")) null else o.optLong("parent_id"),
                hidden = o.optBoolean("hidden"),
                likes = o.optJSONArray("comment_likes")?.optJSONObject(0)?.optInt("count") ?: 0,
                pick = if (o.isNull("pick")) null else o.optString("pick").takeIf { ForumPick.valid(it) },
                pickHit = if (o.isNull("pick_hit") || !o.has("pick_hit")) null else o.optInt("pick_hit"),
            )
        }
    }

    /**
     * Arka arkaya yorum sınırı (forum_v47.sql): mola bitişi (epoch ms; molada değilse null) ve
     * "böyle devam edersen kısıtlanacak" uyarısı. Mola, reddedilen yorumun hatasından ya da yorumdan sonra sorulan durumdan gelir.
     */
    var cooldownUntil by mutableStateOf<Long?>(null)
    var spamWarning by mutableStateOf(false)
    /** bir sonraki yazma molasının süresi (dakika; sunucu bildirmezse null), mola ekranında "Bir dahakine" satırı */
    var nextCooldownMin by mutableStateOf<Int?>(null)
    const val PICK_CLOSED = "Maç başladı; tahmin yalnızca maç öncesinde paylaşılır"
    const val REPEAT_TEXT = "Bu mesajı daha önce gönderdin; aynı mesaj tekrar yayınlanmaz"
    const val SPAM_WARNING = "Kısa sürede çok fazla yorum gönderdin. Böyle devam edersen bir süre yorum yazman kısıtlanacak."
    const val COOLDOWN_TEXT = "Kısa sürede çok fazla yorum gönderdiğin için yorum yazman kısıtlandı."

    private fun parseInstant(s: String): Long? =
        runCatching { java.time.OffsetDateTime.parse(s.replace(" ", "T")).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { java.time.Instant.parse(s).toEpochMilli() }.getOrNull()

    /**
     * Yorumdan sonra: mola başladı mı, uyarı gerekiyor mu, yorum yayınlandı mı (supabase/forum_v49.sql: sunucu tekrar ya da
     * hızlı yorumu hata vermeden kaydetmez, sebebini "rejected" ile bildirir). Dönüş: "flood" / "repeat" / null.
     */
    private suspend fun refreshCommentStatus(): String? {
        val js = runCatching { obj(call("POST", "/rest/v1/rpc/my_comment_status", "{}", token())) }.getOrNull() ?: return null
        val until = js.optString("until").takeIf { !js.isNull("until") && it.isNotBlank() }?.let(::parseInstant)
        cooldownUntil = until?.takeIf { it > System.currentTimeMillis() }
        spamWarning = cooldownUntil == null && js.optBoolean("warn")
        nextCooldownMin = js.optInt("next", 0).takeIf { it > 0 }
        return js.optString("rejected").takeIf { !js.isNull("rejected") && it.isNotEmpty() }
    }

    /**
     * [pick]: paylaşılan tahmin ([ForumPick] kodu; yalnızca ana yorumda ve maç başlamadan), [pickFx] maçın API kimliği,
     * [pickKo] başlama zamanı (ISO; sunucu canlı skor tablosundaki zamanı esas alır).
     */
    suspend fun post(matchKey: String, text: String, parentId: Long? = null, pick: String? = null, pickFx: Long? = null, pickKo: String? = null) {
        val t = text.trim()
        if (t.isEmpty()) return
        if (t.length > 1000) throw ForumException("Yorum en fazla 1000 karakter olabilir")
        val body = JSONObject().put("match_key", matchKey).put("body", t)
        if (parentId != null) body.put("parent_id", parentId)
        if (pick != null && parentId == null && ForumPick.valid(pick)) {
            body.put("pick", pick).put("pick_ko", pickKo)
            if (pickFx != null) body.put("pick_fx", pickFx)
        }
        cooldownUntil?.let { if (it > System.currentTimeMillis()) throw ForumException(COOLDOWN_TEXT) }
        try {
            call("POST", "/rest/v1/comments", body.toString(), token(), prefer = "return=minimal")
        } catch (e: ForumException) {
            // molada: sunucu bitiş zamanını hatayla bildirir
            if (e.message == COOLDOWN_TEXT) {
                cooldownUntil = lastCooldown
                refreshCommentStatus()
            }
            throw e
        }
        when (refreshCommentStatus()) {
            "repeat" -> throw ForumException(REPEAT_TEXT)
            "flood" -> throw ForumException(COOLDOWN_TEXT)
        }
    }

    suspend fun delete(id: Long) {
        call("DELETE", "/rest/v1/comments?id=eq.$id", null, token(), prefer = "return=minimal")
    }

    /** Beğen / beğeniyi kaldır */
    suspend fun setLike(id: Long, like: Boolean) {
        val t = token()
        if (like) {
            try {
                call("POST", "/rest/v1/comment_likes", JSONObject().put("comment_id", id).toString(), t, prefer = "return=minimal")
            } catch (e: ForumException) {
                if (e.code != 409) throw e // zaten beğenilmiş
            }
        } else {
            call("DELETE", "/rest/v1/comment_likes?comment_id=eq.$id&user_id=eq.${session?.userId}", null, t, prefer = "return=minimal")
        }
    }

    /** Uygunsuz yorumu şikâyet et (3 farklı üye şikâyet edince yorum gizlenir) */
    suspend fun report(id: Long, reason: String) {
        try {
            call("POST", "/rest/v1/comment_reports", JSONObject().put("comment_id", id).put("reason", reason.take(200)).toString(), token(), prefer = "return=minimal")
        } catch (e: ForumException) {
            if (e.code == 409) throw ForumException("Bu yorumu zaten şikâyet ettin", 409) else throw e
        }
    }

    // ------------------------------------------------------------ kullanıcı engelleme

    /**
     * Engellenen üyeler (kimlik -> kullanıcı adı). Telefonda da saklanır: sunucuya ulaşılamasa da engel hemen işler;
     * sunucudaki liste (user_blocks) girişte ve forum açılınca alınır, böylece başka cihazda da geçerli olur.
     */
    var blocked by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    private fun blockKey() = "engel_" + (session?.userId ?: "")

    private fun loadLocalBlocks() {
        val raw = prefs?.getString(blockKey(), null)
        blocked = raw?.let { runCatching { JSONObject(it) }.getOrNull() }?.let { js ->
            js.keys().asSequence().associateWith { js.optString(it) }
        }.orEmpty()
    }

    private fun saveLocalBlocks(m: Map<String, String>) {
        blocked = m
        prefs?.edit()?.putString(blockKey(), JSONObject(m as Map<*, *>).toString())?.apply()
    }

    /** Sunucudaki engel listesini alır (oturum yoksa ya da sunucuda tablo yoksa telefondakiyle kalır) */
    suspend fun syncBlocks() {
        if (session == null) { blocked = emptyMap(); return }
        loadLocalBlocks()
        val arr = runCatching { arr(call("POST", "/rest/v1/rpc/my_blocks", "{}", token())) }.getOrNull() ?: return
        val server = (0 until arr.length()).associate { i -> arr.getJSONObject(i).let { it.optString("blocked_id") to it.optString("username") } }
        // sunucuya yazılamamış (çevrimdışıyken eklenen) engeller de korunur ve tekrar gönderilir
        val pending = blocked - server.keys
        saveLocalBlocks(server + pending)
        for (id in pending.keys) runCatching { postBlock(id) }
    }

    private suspend fun postBlock(userId: String) {
        try {
            call("POST", "/rest/v1/user_blocks", JSONObject().put("blocked_id", userId).toString(), token(), prefer = "return=minimal")
        } catch (e: ForumException) {
            if (e.code != 409) throw e // zaten engelli
        }
    }

    /** Üyeyi engelle: yorumları ve yanıtları artık gösterilmez (engellenen kişiye bildirilmez) */
    suspend fun block(userId: String, username: String) {
        if (session == null || userId.isBlank() || userId == session?.userId) return
        saveLocalBlocks(blocked + (userId to username))
        // sunucuya yazılamazsa da telefonda geçerli; bir sonraki eşitlemede tekrar denenir
        runCatching { postBlock(userId) }
    }

    /** Engeli kaldır */
    suspend fun unblock(userId: String) {
        val name = blocked[userId] ?: return
        saveLocalBlocks(blocked - userId)
        try {
            call("DELETE", "/rest/v1/user_blocks?blocked_id=eq.${enc(userId)}", null, token(), prefer = "return=minimal")
        } catch (e: ForumException) {
            // sunucuda engel tablosu henüz yoksa (404) yalnızca telefondaki engel vardı: kaldırıldı sayılır
            if (e.code != 404) { saveLocalBlocks(blocked + (userId to name)); throw e }
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private suspend fun call(method: String, path: String, body: String?, bearer: String? = null, prefer: String? = null): String =
        withContext(Dispatchers.IO) {
            if (!configured) throw ForumException("Forum henüz etkin değil")
            val c = URL(SUPABASE_URL + path).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = 15_000
                c.readTimeout = 20_000
                c.setRequestProperty("apikey", SUPABASE_ANON_KEY)
                // üye anahtarı yoksa yalnızca apikey gönderilir (eski anon ve yeni publishable anahtarlarla çalışır)
                if (bearer != null) c.setRequestProperty("Authorization", "Bearer $bearer")
                c.setRequestProperty("Accept", "application/json")
                if (prefer != null) c.setRequestProperty("Prefer", prefer)
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = c.responseCode
                val text = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                if (code !in 200..299) throw ForumException(errorText(code, text), code, text)
                text
            } catch (e: IOException) {
                throw ForumException("Bağlantı kurulamadı, internetini kontrol et")
            } finally {
                c.disconnect()
            }
        }

    /** Sunucu yanıtı beklenen JSON değilse (ör. vekil sunucunun HTML hata sayfası) uygulama çökmesin: ForumException */
    private fun obj(text: String): JSONObject =
        try { JSONObject(text) } catch (e: org.json.JSONException) { throw ForumException("Sunucu yanıtı okunamadı, biraz sonra tekrar dene") }

    private fun arr(text: String): JSONArray =
        try { JSONArray(text) } catch (e: org.json.JSONException) { throw ForumException("Sunucu yanıtı okunamadı, biraz sonra tekrar dene") }

    private var lastCooldown: Long? = null

    private fun errorText(code: Int, body: String): String {
        val js = runCatching { JSONObject(body) }.getOrNull()
        val raw = listOfNotNull(js?.optString("msg"), js?.optString("message"), js?.optString("error_description"), js?.optString("error_code"))
            .joinToString(" ").lowercase()
        if ("comment_timeout" in raw) {
            lastCooldown = Regex("comment_timeout\\s+(\\S+)").find(raw)?.groupValues?.get(1)?.uppercase()?.let(::parseInstant)
                ?: (System.currentTimeMillis() + 60_000)
            return COOLDOWN_TEXT
        }
        return when {
            "same_password" in raw || "should be different" in raw -> "Yeni şifre eskisiyle aynı olamaz"
            "bad_parent" in raw -> "Yanıtlanan yorum bulunamadı"
            // forumda tahmin paylaşma (supabase/forum_v54.sql)
            "pick_closed" in raw -> PICK_CLOSED
            "pick_taken" in raw -> "Bu maç için tahminini zaten paylaştın"
            "pick_reply" in raw || "comments_pick_format" in raw -> "Bu tahmin paylaşılamaz"
            "profanity" in raw -> "Yorumunda uygunsuz bir ifade var; düzenleyip tekrar gönderebilirsin"
            "no_links" in raw -> "Yorumlarda bağlantı paylaşılamaz (santralive.com bağlantıları hariç)"
            "repeat_comment" in raw -> "Bu mesajı daha önce gönderdin; aynı mesaj tekrar yayınlanmaz"
            // yönetici seviyeleri (supabase/admin_v48.sql)
            "target_supervisor" in raw -> "Admin hesabına işlem yapılamaz"
            "target_admin" in raw -> "Bu yetkiliye yalnızca Admin işlem yapabilir"
            "role_in_use" in raw -> "Bu rolde üye var; önce onların rolünü değiştir"
            "last_role" in raw -> "En az bir rol kalmalı"
            "role_name_reserved" in raw -> "\"Admin\" adı bir role verilemez"
            "role_name_taken" in raw -> "Bu adda bir rol zaten var"
            "role_name" in raw -> "Rolün adı 2-30 harf olmalı"
            "role_missing" in raw -> "Rol bulunamadı, listeyi yenile"
            "role_not_assignable" in raw -> "Bu rolü yalnızca Admin verebilir"
            "target_other" in raw -> "Bu moderatör başka bir Supervisor'ın ekibinde"
            "target_banned" in raw -> "Engelli üyeye yetki verilemez"
            "forbidden" in raw -> "Bu işlem için yetkin yok"
            code == 409 -> "Bu işlem zaten yapılmış"
            "not confirmed" in raw || "email_not_confirmed" in raw -> NOT_CONFIRMED
            "already registered" in raw || "user_already_exists" in raw || "email_exists" in raw -> "Bu e-posta adresiyle zaten bir hesap var"
            "duplicate" in raw || "database error saving" in raw || "unexpected_failure" in raw -> "Kayıt tamamlanamadı, kullanıcı adı alınmış olabilir"
            "invalid login" in raw || "invalid_credentials" in raw -> "E-posta ya da şifre yanlış"
            "email_address_invalid" in raw || "invalid format" in raw || "unable to validate email" in raw -> "Geçerli bir e-posta adresi gir"
            "email_send_rate" in raw || "email rate" in raw -> "Çok fazla e-posta gönderildi, biraz sonra tekrar dene"
            "sending confirmation" in raw || "error sending" in raw -> "Onay e-postası gönderilemedi, biraz sonra tekrar dene"
            "password" in raw && ("6" in raw || "weak" in raw) -> "Şifre en az 6 karakter olmalı"
            "adult_required" in raw -> "Üye olmak için 18 yaşından büyük olmalısın"
            "too_fast" in raw -> "Çok sık gönderiyorsun, biraz bekleyip tekrar dene"
            "banned" in raw -> "Hesabın kural ihlali nedeniyle engellendi; şu an yorum yazamaz, beğenemez ve şikâyet edemezsin. Engelin süresini Hesabım'da görebilirsin"
            "rate limit" in raw || code == 429 -> "Çok fazla deneme yapıldı, biraz sonra tekrar dene"
            "row-level security" in raw || "42501" in raw -> "Bu işlemi şu an yapamazsın; hesabın engellenmiş olabilir"
            code == 401 || code == 403 -> "Bu işlem için yetkin yok, yeniden giriş yap"
            else -> "Bir hata oluştu ($code)"
        }
    }
}
