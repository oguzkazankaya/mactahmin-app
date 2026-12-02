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
private const val SUPABASE_URL = "https://pvthsrzrurautohnwhnn.supabase.co"
private const val SUPABASE_ANON_KEY = "sb_publishable_l12kiNmhEIgm8R8c6f3iIw_ArDiXGBJ"

data class Session(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val username: String,
    /** saniye (epoch) */
    val expiresAt: Long,
)

data class Comment(
    val id: Long,
    val userId: String,
    val username: String,
    val body: String,
    val createdAt: String,
)

class ForumException(message: String) : Exception(message)

/**
 * Üyelik ve maç forumu (Supabase). Kullanıcı adı ve şifre ile kayıt; kullanıcı adı arka planda
 * yalnızca girişte kullanılan bir e-posta adresine çevrilir (e-posta gönderilmez).
 * Her maçın forumu kendi anahtarıyla ayrıdır.
 */
object Forum {
    val configured: Boolean get() = SUPABASE_URL.isNotEmpty() && SUPABASE_ANON_KEY.isNotEmpty()

    var session by mutableStateOf<Session?>(null)
        private set

    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("hesap", Context.MODE_PRIVATE)
        prefs = p
        val at = p.getString("at", null)
        val rt = p.getString("rt", null)
        val id = p.getString("id", null)
        val un = p.getString("un", null)
        if (at != null && rt != null && id != null && un != null) session = Session(at, rt, id, un, p.getLong("exp", 0))
    }

    private fun save(s: Session?) {
        session = s
        prefs?.edit()?.apply {
            if (s == null) clear() else {
                putString("at", s.accessToken); putString("rt", s.refreshToken)
                putString("id", s.userId); putString("un", s.username); putLong("exp", s.expiresAt)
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

    private fun emailOf(u: String) = "${u.lowercase()}@uye.mactahmin.app"

    suspend fun signUp(username: String, password: String) {
        val u = username.trim()
        usernameError(u)?.let { throw ForumException(it) }
        if (password.length < 6) throw ForumException("Şifre en az 6 karakter olmalı")
        val body = JSONObject()
            .put("email", emailOf(u))
            .put("password", password)
            .put("data", JSONObject().put("username", u).put("adult", true))
        val js = JSONObject(call("POST", "/auth/v1/signup", body.toString()))
        if (!js.has("access_token")) {
            // e-posta onayı açıksa oturum gelmez; doğrudan girişi dene
            signIn(u, password)
            return
        }
        save(sessionOf(js, u))
    }

    suspend fun signIn(username: String, password: String) {
        val u = username.trim()
        val body = JSONObject().put("email", emailOf(u)).put("password", password)
        val js = JSONObject(call("POST", "/auth/v1/token?grant_type=password", body.toString()))
        save(sessionOf(js, u))
    }

    fun signOut() = save(null)

    private fun sessionOf(js: JSONObject, fallbackName: String): Session {
        val user = js.optJSONObject("user")
        val name = user?.optJSONObject("user_metadata")?.optString("username")?.takeIf { it.isNotEmpty() } ?: fallbackName
        return Session(
            accessToken = js.getString("access_token"),
            refreshToken = js.getString("refresh_token"),
            userId = user?.optString("id").orEmpty(),
            username = name,
            expiresAt = js.optLong("expires_at", System.currentTimeMillis() / 1000 + js.optLong("expires_in", 3600)),
        )
    }

    /** Geçerli erişim anahtarı (süresi dolmak üzereyse yenilenir). */
    private suspend fun token(): String {
        val s = session ?: throw ForumException("Yorum yazmak için giriş yapmalısın")
        if (s.expiresAt - 60 > System.currentTimeMillis() / 1000) return s.accessToken
        return try {
            val js = JSONObject(call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", s.refreshToken).toString()))
            val n = sessionOf(js, s.username)
            save(n)
            n.accessToken
        } catch (e: ForumException) {
            save(null)
            throw ForumException("Oturumun süresi doldu, yeniden giriş yap")
        }
    }

    suspend fun comments(matchKey: String): List<Comment> {
        val q = "/rest/v1/comments?select=id,user_id,username,body,created_at&match_key=eq.${enc(matchKey)}&order=created_at.asc&limit=500"
        val arr = JSONArray(call("GET", q, null))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Comment(o.getLong("id"), o.optString("user_id"), o.optString("username"), o.optString("body"), o.optString("created_at"))
        }
    }

    suspend fun post(matchKey: String, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        if (t.length > 1000) throw ForumException("Yorum en fazla 1000 karakter olabilir")
        val body = JSONObject().put("match_key", matchKey).put("body", t)
        call("POST", "/rest/v1/comments", body.toString(), token(), prefer = "return=minimal")
    }

    suspend fun delete(id: Long) {
        call("DELETE", "/rest/v1/comments?id=eq.$id", null, token(), prefer = "return=minimal")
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
                if (code !in 200..299) throw ForumException(errorText(code, text))
                text
            } catch (e: IOException) {
                throw ForumException("Bağlantı kurulamadı, internetini kontrol et")
            } finally {
                c.disconnect()
            }
        }

    private fun errorText(code: Int, body: String): String {
        val js = runCatching { JSONObject(body) }.getOrNull()
        val raw = listOfNotNull(js?.optString("msg"), js?.optString("message"), js?.optString("error_description"), js?.optString("error_code"))
            .joinToString(" ").lowercase()
        return when {
            "already registered" in raw || "user_already_exists" in raw || "duplicate" in raw -> "Bu kullanıcı adı alınmış"
            "invalid login" in raw || "invalid_credentials" in raw -> "Kullanıcı adı ya da şifre yanlış"
            "password" in raw && ("6" in raw || "weak" in raw) -> "Şifre en az 6 karakter olmalı"
            "adult_required" in raw -> "Üye olmak için 18 yaşından büyük olmalısın"
            "too_fast" in raw -> "Çok hızlı yazıyorsun, birkaç saniye bekle"
            "rate limit" in raw || code == 429 -> "Çok fazla deneme yapıldı, biraz sonra tekrar dene"
            code == 401 || code == 403 -> "Bu işlem için yetkin yok, yeniden giriş yap"
            else -> "Bir hata oluştu ($code)"
        }
    }
}
