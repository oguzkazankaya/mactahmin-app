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
            )
        }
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

    suspend fun setAdmin(uid: String, make: Boolean) {
        Forum.adminCall("POST", "/rest/v1/rpc/admin_set_admin", JSONObject().put("uid", uid).put("make", make).toString())
    }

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
