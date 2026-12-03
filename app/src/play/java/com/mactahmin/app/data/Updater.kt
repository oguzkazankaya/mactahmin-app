package com.mactahmin.app.data

import android.content.Context
import android.content.Intent
import com.mactahmin.app.BuildConfig
import java.io.File

/**
 * Google Play dağıtımı: güncellemeleri Play yapar. Uygulama kendini güncellemez, APK indirmez,
 * "bilinmeyen uygulamaları yükle" izni istemez (Play politikası). Arayüz site dağıtımındakiyle aynı.
 */
class Updater(@Suppress("UNUSED_PARAMETER") context: Context) {
    val currentVersion: String get() = BuildConfig.VERSION_NAME

    suspend fun check(): UpdateInfo? = null

    suspend fun download(info: UpdateInfo, onProgress: (Float) -> Unit): File =
        throw UnsupportedOperationException("Play sürümünde güncellemeyi Google Play yapar")

    fun canInstall(): Boolean = false

    fun permissionIntent(): Intent = Intent()

    fun installIntent(apk: File): Intent = Intent()
}
