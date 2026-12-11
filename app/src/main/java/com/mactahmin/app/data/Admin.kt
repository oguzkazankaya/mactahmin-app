package com.mactahmin.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.OffsetDateTime

/**
 * Yönetim paneli (ui/AdminPage.kt, site docs/assets/m/admin.js ve masaüstü admin.html ile aynı işlemler):
 * şikâyet edilen yorumlar, istek / öneri / hata bildirimleri, üyeler, engelli üyeler, son yorumlar.
 * Yetki sunucuda: tablolar RLS ile, işlemler is_admin() denetleyen fonksiyonlarla korunur.
 */
/** Yönetici yetkileri (supabase/roles_v51.sql; site core.js M.PERMS aynı sıra ve adlar) */
enum class AdminPerm(val key: String, val label: String, val note: String?, val short: String) {
    HIDE("gizle", "Yorumları gizle / göster", "şikâyetleri temizlemek dahil", "gizleme"),
    DELETE("sil", "Yorumları sil", null, "silme"),
    BAN("engel", "Üyeleri engelle", "engeli kaldırmak dahil", "engelleme"),
    NAME("ad", "Uygunsuz adı değiştir", null, "ad değiştirme"),
    PHOTO("foto", "Profil fotoğrafını kaldır", null, "fotoğraf kaldırma"),
    BUGS("istek", "İstek, öneri ve hatalar", "durum, not, silme", "istekler"),
    MEMBERS("uyeler", "Üye listesi", "e-posta adresleriyle", "üye listesi"),
    ASSIGN("atama", "Moderatör ata / kaldır", "yalnızca \"Supervisor verebilir\" işaretli roller", "moderatör atama");

    companion object {
        val ALL = entries.toList()

        /** "gizleme, silme" / "Bütün yetkiler" */
        fun summary(perms: Set<String>): String =
            if (ALL.all { it.key in perms }) "Bütün yetkiler"
            else ALL.filter { it.key in perms }.joinToString(", ") { it.short }.ifEmpty { "Yetki yok" }
    }
}

object Admin {
    const val BUCKET = "hata-ekleri"
    val STATUSES = listOf("yeni", "inceleniyor", "çözüldü", "kapandı")

    data class Report(
        val id: Long, val matchKey: String, val userId: String, val username: String, val body: String,
        val hidden: Boolean, val createdAt: OffsetDateTime?, val reportCount: Int, val reasons: List<String>,
        val banned: Boolean, val authorAdmin: Boolean, val authorSupervisor: Boolean = false,
    )

    data class Bug(
        val id: Long, val createdAt: OffsetDateTime?, val body: String, val contact: String?, val source: String,
        val appVersion: String?, val device: String?, val status: String, val note: String?,
        val attachments: List<String>, val closedAt: OffsetDateTime?,
    )

    data class Member(
        val id: String, val username: String, val email: String, val createdAt: OffsetDateTime?, val confirmed: Boolean,
        val isAdmin: Boolean, val commentCount: Int,
        /** engel bitişi; kalıcı engelde [OffsetDateTime.MAX] */
        val bannedUntil: OffsetDateTime?, val banReason: String?, val lastSignIn: OffsetDateTime?, val deleteAt: OffsetDateTime?,
        val isSupervisor: Boolean = false,
        /** yöneticinin rolü (supabase/roles_v51.sql); üyede null */
        val roleId: Long? = null,
        val roleName: String? = null,
        /** ad çerçevesi: Admin "altin", yetkilide rolünün rengi */
        val frame: String? = null,
        /** moderatörü atayan Supervisor (null: Admin atadı); Supervisor yalnızca kendi atadıklarına dokunur */
        val appointedBy: String? = null,
        val appointedByName: String? = null,
    )

    /** Yönetici rolü: adı, ad çerçevesinin rengi, yetkileri, kaç yöneticide (roller tablosu yalnızca Supervisor'da) */
    data class Role(
        val id: Long, val name: String, val frame: String, val perms: Set<String>, val members: Int = 0,
        /** yöneticiler ("atama" yetkisiyle) bu rolü verebilir */
        val assignable: Boolean = false,
    )

    /**
     * Oturumdaki yönetici bu üyeye işlem yapabilir mi (sunucuda admin_can_touch ile aynı; supabase/admin_v48.sql):
     * Supervisor herkese (kendisi hariç), yönetici yalnızca yönetici olmayan üyelere.
     */
    fun canTouch(uid: String, staff: Boolean, supervisor: Boolean, me: String? = Forum.myId): Boolean =
        uid != me && !supervisor && (Forum.isSupervisor || !staff)

    data class AdminComment(
        val id: Long, val userId: String, val username: String, val body: String, val matchKey: String,
        val hidden: Boolean, val createdAt: OffsetDateTime?, val reply: Boolean,
    )

    private fun JSONObject.str(k: String): String? = optString(k).takeIf { !isNull(k) && it.isNotEmpty() }
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun ts(o: JSONObject, k: String) = Forum.ts(o, k)

    /** Maç anahtarından okunur ad: "KOD|tarih|Ev|Dep" -> "Ev - Dep (KOD)" */
    fun matchName(key: String): String {
        Forum.tribuneTeam(key)?.let { return "${com.mactahmin.app.core.Names.display(it)} Tribünü" }
        val p = key.split('|')
        return if (p.size >= 4) "${p[2]} - ${p[3]} (${p[0]})" else key
    }

    suspend fun reports(): List<Report> = withContext(Dispatchers.Default) {
        Forum.adminArr("POST", "/rest/v1/rpc/admin_reported_comments", "{}").objects().map { o ->
            val rs = o.optJSONArray("reasons")
            Report(
                o.optLong("id"), o.str("match_key").orEmpty(), o.str("user_id").orEmpty(), o.str("username").orEmpty(),
                o.str("body").orEmpty(), o.optBoolean("hidden"), ts(o, "created_at"), o.optInt("report_count"),
                rs?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() && s != "null" } } }.orEmpty(),
                o.optBoolean("banned"), o.optBoolean("author_admin"), o.optBoolean("author_supervisor"),
            )
        }
    }

    suspend fun bugs(): List<Bug> = withContext(Dispatchers.Default) {
        Forum.adminArr("GET", "/rest/v1/bug_reports?select=*&order=created_at.desc&limit=300", null).objects().map { o ->
            val at = o.optJSONArray("attachments")
            Bug(
                o.optLong("id"), ts(o, "created_at"), o.str("body").orEmpty(), o.str("contact"), o.str("source").orEmpty(),
                o.str("app_version"), o.str("device"), o.str("status") ?: "yeni", o.str("admin_note"),
                at?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } } }.orEmpty(),
                ts(o, "closed_at"),
            )
        }
    }

    suspend fun members(): List<Member> = withContext(Dispatchers.Default) {
        Forum.adminArr("POST", "/rest/v1/rpc/admin_members", "{}").objects().map { o ->
            Member(
                o.str("id").orEmpty(), o.str("username").orEmpty(), o.str("email").orEmpty(), ts(o, "created_at"),
                o.optBoolean("confirmed"), o.optBoolean("is_admin"), o.optInt("comment_count"),
                ts(o, "banned_until"), o.str("ban_reason"), ts(o, "last_sign_in"), ts(o, "delete_scheduled_for"),
                o.optBoolean("is_supervisor"),
                o.optLong("role_id").takeIf { !o.isNull("role_id") && it > 0 }, o.str("role_name"), o.str("frame"),
                o.str("appointed_by"), o.str("appointed_by_name"),
            )
        }
    }

    /** Yetkili (panel → Yetkililer, yalnızca Admin): rolü, yetkiyi kim ne zaman verdi, işlem sayıları (supabase/roles_v51.sql admin_staff) */
    data class Staff(
        val id: String, val username: String,
        /** hâlâ yetkili mi (eski yetkililer de işlem geçmişiyle listelenir) */
        val active: Boolean,
        /** en üst hesap (Admin) */
        val isTop: Boolean,
        val roleName: String?, val frame: String?,
        val appointedBy: String?, val appointedByName: String?, val appointedAt: OffsetDateTime?,
        val total: Int, val last30: Int, val lastAt: OffsetDateTime?,
        /** son 30 gün, işleme göre */
        val counts: Map<String, Int>,
    )

    /** İşlem kaydının bir satırı (admin_log) */
    data class LogEntry(
        val id: Long, val actor: String?, val actorName: String?, val action: String, val target: String?, val targetName: String?,
        val detail: String?, val ref: String?, val at: OffsetDateTime?,
    )

    suspend fun staff(): List<Staff> = withContext(Dispatchers.Default) {
        Forum.adminArr("POST", "/rest/v1/rpc/admin_staff", "{}").objects().map { o ->
            val c = o.optJSONObject("counts")
            Staff(
                o.str("id").orEmpty(), o.str("username").orEmpty(), o.optBoolean("active"), o.optBoolean("is_supervisor"),
                o.str("role_name"), o.str("frame"), o.str("appointed_by"), o.str("appointed_by_name"), ts(o, "appointed_at"),
                o.optInt("total"), o.optInt("last30"), ts(o, "last_at"),
                c?.keys()?.asSequence()?.associateWith { c.optInt(it) }.orEmpty(),
            )
        }
    }

    /** Yetkilinin işlem geçmişi ([before]: sayfalama), [received]: ona yapılan yetki işlemleri */
    suspend fun staffLog(uid: String, before: Long? = null, received: Boolean = false, limit: Int = 50): List<LogEntry> =
        withContext(Dispatchers.Default) {
            val js = JSONObject().put("uid", uid).put("before_id", before ?: JSONObject.NULL).put("lim", limit).put("received", received)
            Forum.adminArr("POST", "/rest/v1/rpc/admin_staff_log", js.toString()).objects().map { o ->
                LogEntry(
                    o.optLong("id"), o.str("actor"), o.str("actor_name"), o.str("action").orEmpty(), o.str("target"), o.str("target_name"),
                    o.str("detail"), o.str("ref"), ts(o, "created_at"),
                )
            }
        }

    /** Roller tablosu: Supervisor'a hepsi, "atama" yetkili yöneticiye verebileceği roller */
    suspend fun roles(): List<Role> = withContext(Dispatchers.Default) {
        Forum.adminArr("POST", "/rest/v1/rpc/admin_roles_list", "{}").objects().map { o ->
            val ps = o.optJSONArray("perms")
            Role(
                o.optLong("id"), o.str("name").orEmpty(), o.str("frame") ?: "safir",
                ps?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } } }.orEmpty().toSet(),
                o.optInt("members"), o.optBoolean("assignable"),
            )
        }
    }

    /** Rol ekle ([id] null) / düzenle */
    suspend fun saveRole(id: Long?, name: String, frame: String, perms: Set<String>, assignable: Boolean) {
        val js = JSONObject().put("rid", id ?: JSONObject.NULL).put("rname", name.trim()).put("rframe", frame)
            .put("rperms", JSONArray(AdminPerm.ALL.map { it.key }.filter { it in perms })).put("rassign", assignable)
        Forum.adminCall("POST", "/rest/v1/rpc/admin_save_role", js.toString())
    }

    suspend fun deleteRole(id: Long) {
        Forum.adminCall("POST", "/rest/v1/rpc/admin_delete_role", JSONObject().put("rid", id).toString())
    }

    /** Yönetici yap / rolünü değiştir ([roleId]) ya da yöneticiliği al (null) */
    /** Görsel anahtarı (yalnızca Admin; supabase/media_v52.sql): key "logos" / "photos" */
    suspend fun setFlag(key: String, on: Boolean) {
        Forum.adminCall("POST", "/rest/v1/rpc/admin_set_flag", JSONObject().put("k", key).put("v", on).toString())
    }

    suspend fun setRole(uid: String, roleId: Long?) {
        Forum.adminCall("POST", "/rest/v1/rpc/admin_set_role", JSONObject().put("uid", uid).put("rid", roleId ?: JSONObject.NULL).toString())
        Forum.dropStats(uid)
    }

    suspend fun comments(): List<AdminComment> = withContext(Dispatchers.Default) {
        Forum.adminArr(
            "GET",
            "/rest/v1/comments?select=id,user_id,username,body,match_key,hidden,created_at,parent_id&order=created_at.desc&limit=150",
            null,
        ).objects().map { o ->
            AdminComment(
                o.optLong("id"), o.str("user_id").orEmpty(), o.str("username").orEmpty(), o.str("body").orEmpty(),
                o.str("match_key").orEmpty(), o.optBoolean("hidden"), ts(o, "created_at"), !o.isNull("parent_id"),
            )
        }
    }

    /** Yorumu gizle / göster; gösterilince şikâyetleri de temizlenir (masaüstü panelle aynı) */
    suspend fun setHidden(id: Long, hidden: Boolean) {
        if (!hidden) Forum.adminCall("DELETE", "/rest/v1/comment_reports?comment_id=eq.$id", null)
        Forum.adminCall("PATCH", "/rest/v1/comments?id=eq.$id", JSONObject().put("hidden", hidden).toString(), "return=minimal")
    }

    suspend fun deleteComment(id: Long) {
        Forum.adminCall("DELETE", "/rest/v1/comments?id=eq.$id", null)
    }

    suspend fun clearReports(id: Long) = setHidden(id, false)

    /** [days] null: engeli kaldır, 0: kalıcı, diğer: gün sayısı */
    suspend fun setBan(uid: String, days: Int?, reason: String?) {
        val until: Any = when (days) {
            null -> JSONObject.NULL
            0 -> "infinity"
            else -> java.time.Instant.now().plus(java.time.Duration.ofDays(days.toLong())).toString()
        }
        val js = JSONObject().put("uid", uid).put("until", until)
        if (days != null) js.put("reason", reason?.trim()?.takeIf { it.isNotEmpty() } ?: JSONObject.NULL)
        Forum.adminCall("POST", "/rest/v1/rpc/admin_set_ban", js.toString())
    }

    /** Uygunsuz profil fotoğrafını kaldırır (supabase/forum_v47.sql) */
    suspend fun clearAvatar(uid: String) {
        Forum.adminCall("POST", "/rest/v1/rpc/admin_clear_avatar", JSONObject().put("uid", uid).toString())
        Forum.dropStats(uid)
    }

    /** Uygunsuz adı "uye123456" biçiminde yeni bir adla değiştirir (yorumlardaki ad da); yeni adı döner */
    suspend fun resetUsername(uid: String): String =
        Forum.adminCall("POST", "/rest/v1/rpc/admin_reset_username", JSONObject().put("uid", uid).toString()).trim().trim('"')

    suspend fun setStatus(id: Long, status: String) {
        Forum.adminCall("PATCH", "/rest/v1/bug_reports?id=eq.$id", JSONObject().put("status", status).toString(), "return=minimal")
    }

    suspend fun setNote(id: Long, note: String) {
        val v: Any = note.trim().takeIf { it.isNotEmpty() } ?: JSONObject.NULL
        Forum.adminCall("PATCH", "/rest/v1/bug_reports?id=eq.$id", JSONObject().put("admin_note", v).toString(), "return=minimal")
    }

    /** Bildirim silinir; fotoğrafları silinemezse bildirim de silinmez (masaüstü panelle aynı) */
    suspend fun deleteBug(bug: Bug) {
        if (bug.attachments.isNotEmpty()) removeFiles(bug.attachments)
        Forum.adminCall("DELETE", "/rest/v1/bug_reports?id=eq.${bug.id}", null)
    }

    /** Dosyalar tek tek silinir (gövdeli DELETE isteği her Android sürümünde güvenilir değil); zaten silinmiş dosya hata sayılmaz */
    private suspend fun removeFiles(paths: List<String>) {
        for (p in paths) {
            try {
                Forum.adminCall("DELETE", "/storage/v1/object/$BUCKET/" + p.split('/').joinToString("/") { enc(it) }, null)
            } catch (e: ForumException) {
                if (e.code != 404 && e.code != 400) throw e
            }
        }
    }

    /** Eklerin geçici (1 saatlik) bağlantıları: yol -> adres */
    suspend fun signedUrls(paths: List<String>): Map<String, String> {
        if (paths.isEmpty()) return emptyMap()
        val body = JSONObject().put("expiresIn", 3600).put("paths", JSONArray(paths)).toString()
        val arr = Forum.adminArr("POST", "/storage/v1/object/sign/$BUCKET", body)
        return arr.objects().mapNotNull { o ->
            val path = o.str("path") ?: return@mapNotNull null
            val rel = o.str("signedURL") ?: o.str("signedUrl") ?: return@mapNotNull null
            path to (if (rel.startsWith("http")) rel else "$SUPABASE_URL/storage/v1" + (if (rel.startsWith("/")) rel else "/$rel"))
        }.toMap()
    }

    private var swept = false

    /**
     * Masaüstü panelle aynı bakım (oturum başına bir kez): kapatılalı 7 günü geçen bildirimlerin fotoğrafları ve hiçbir
     * bildirime bağlı olmayan (gönderimi yarıda kalan) 2 günden eski fotoğraflar silinir. Dönen liste: güncel bildirimler.
     */
    suspend fun maintain(list: List<Bug>): List<Bug> {
        val now = System.currentTimeMillis()
        val out = list.map { b ->
            val closed = b.closedAt
            if (closed != null && b.attachments.isNotEmpty() && now - closed.toInstant().toEpochMilli() > 7 * 86_400_000L) {
                runCatching {
                    removeFiles(b.attachments)
                    Forum.adminCall("PATCH", "/rest/v1/bug_reports?id=eq.${b.id}", """{"attachments":[]}""", "return=minimal")
                    b.copy(attachments = emptyList())
                }.getOrDefault(b)
            } else b
        }
        if (!swept) {
            swept = true
            runCatching { sweepOrphans() }
        }
        return out
    }

    private suspend fun sweepOrphans() {
        // sunucu bir yanıtta en fazla 1000 satır verir: hepsi sayfa sayfa okunur (eksik liste kullanılan fotoğrafı sildirmesin)
        val refs = HashSet<String>()
        var from = 0
        while (true) {
            val page = Forum.adminArr(
                "GET",
                "/rest/v1/bug_reports?select=id,attachments&attachments=neq.${enc("{}")}&order=id&offset=$from&limit=1000",
                null,
            ).objects()
            page.forEach { o -> o.optJSONArray("attachments")?.let { a -> for (i in 0 until a.length()) refs += a.optString(i) } }
            if (page.size < 1000) break
            from += 1000
        }
        val cutoff = java.time.LocalDate.now().minusDays(2).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
        val dirs = list("")
        for (d in dirs) {
            if (!Regex("^[0-9]{8}$").matches(d) || d >= cutoff) continue
            val gone = list(d).map { "$d/$it" }.filter { it !in refs }
            if (gone.isNotEmpty()) removeFiles(gone)
        }
    }

    private suspend fun list(prefix: String): List<String> =
        Forum.adminArr("POST", "/storage/v1/object/list/$BUCKET", JSONObject().put("prefix", prefix).put("limit", 1000).toString())
            .objects().mapNotNull { it.str("name") }
}

/**
 * İşlem kaydındaki işlemler (supabase/roles_v51.sql admin_log; site admin.js ACTS aynı): anahtar, geçmişte görünen fiil,
 * profildeki sayı kutucuğunun grubu.
 */
enum class AdminAction(val key: String, val verb: String, val group: Int) {
    HIDE("yorum_gizle", "Yorumu gizledi", 0),
    SHOW("yorum_goster", "Yorumu yeniden gösterdi", 0),
    DELETE("yorum_sil", "Yorumu sildi", 0),
    CLEAR("sikayet_temizle", "Şikâyetleri temizledi", 0),
    BAN("engel", "Engelledi", 1),
    UNBAN("engel_kaldir", "Engelini kaldırdı", 1),
    NAME("ad_degistir", "Adını değiştirdi", 1),
    PHOTO("foto_kaldir", "Profil fotoğrafını kaldırdı", 1),
    GIVE("yetki_ver", "Yetki verdi", 2),
    CHANGE("rol_degistir", "Rolünü değiştirdi", 2),
    TAKE("yetki_kaldir", "Yetkisini kaldırdı", 2),
    BUG_STATUS("istek_durum", "Bildirimin durumunu değiştirdi", 3),
    BUG_NOTE("istek_not", "Bildirime not yazdı", 3),
    BUG_DELETE("istek_sil", "Bildirimi sildi", 3),
    ROLE_ADD("rol_ekle", "Rol ekledi", 2),
    ROLE_EDIT("rol_duzenle", "Rolü düzenledi", 2),
    ROLE_DELETE("rol_sil", "Rolü sildi", 2),
    MEDIA_ON("gorsel_ac", "Görselleri açtı", 2),
    MEDIA_OFF("gorsel_kapat", "Görselleri kapattı", 2);

    companion object {
        private val byKey = entries.associateBy { it.key }
        fun of(key: String): AdminAction? = byKey[key]

        /** profildeki kutucuklar: yorum, üye, yetki, istek işlemleri */
        val GROUPS = listOf("Yorum işlemi", "Üye işlemi", "Yetki işlemi", "İstek işlemi")
        fun grouped(counts: Map<String, Int>): List<Int> =
            GROUPS.indices.map { g -> counts.entries.sumOf { (k, n) -> if (of(k)?.group == g) n else 0 } }
    }
}
