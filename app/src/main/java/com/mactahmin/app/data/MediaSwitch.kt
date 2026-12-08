package com.mactahmin.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/**
 * Görsel anahtarları (supabase/media_v52.sql app_flags; kullanıcı kararı): resmi takım / lig logoları ve oyuncu
 * fotoğrafları sürüm çıkarmadan gizlenip açılır. Admin yönetim panelinden değiştirir; uygulama açılışta, ön plana
 * gelince ve ön plandayken birkaç dakikada bir okur (MainViewModel.startAccountSync). Son bilinen değer telefonda
 * saklanır (internet yokken de aynı kalır). Play sürümünde ikisi de hep kapalı (BuildConfig).
 * Kapalıyken: takım logosu yerine baş harfli arma (TeamLogo), lig logosu hiç çizilmez (CompLogo), oyuncu / teknik
 * direktör fotoğrafı yerine baş harfler (PlayerAvatar). Site aynı tabloyu okur (comps.py CREST_JS window.MEDIA).
 */
object MediaSwitch {
    private const val PREFS = "gorsel"
    private var prefs: android.content.SharedPreferences? = null

    /** sunucudaki anahtarlar (Play sürümünün kapalı olması ayrıca) */
    var remoteLogos by mutableStateOf(true)
        private set
    var remotePhotos by mutableStateOf(true)
        private set

    val logos: Boolean get() = com.mactahmin.app.BuildConfig.TEAM_LOGOS && remoteLogos
    val photos: Boolean get() = com.mactahmin.app.BuildConfig.PLAYER_PHOTOS && remotePhotos

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        remoteLogos = p.getBoolean("logos", true)
        remotePhotos = p.getBoolean("photos", true)
    }

    /** Sunucudan okur; hata olursa son bilinen değer kalır */
    suspend fun refresh() {
        val rows = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL("$SUPABASE_URL/rest/v1/app_flags?select=key,enabled").openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 10_000
                    c.readTimeout = 15_000
                    c.setRequestProperty("apikey", SUPABASE_ANON_KEY)
                    c.setRequestProperty("Accept", "application/json")
                    if (c.responseCode != 200) null else JSONArray(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
                } finally {
                    c.disconnect()
                }
            }.getOrNull()
        } ?: return
        var l = true
        var ph = true
        for (i in 0 until rows.length()) {
            val o = rows.optJSONObject(i) ?: continue
            when (o.optString("key")) {
                "logos" -> l = o.optBoolean("enabled", true)
                "photos" -> ph = o.optBoolean("enabled", true)
            }
        }
        apply(l, ph)
    }

    /** Admin panelden değiştirince ekran hemen güncellensin */
    fun apply(logos: Boolean, photos: Boolean) {
        if (logos != remoteLogos) remoteLogos = logos
        if (photos != remotePhotos) remotePhotos = photos
        prefs?.edit()?.putBoolean("logos", logos)?.putBoolean("photos", photos)?.apply()
    }
}
