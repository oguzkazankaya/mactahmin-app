package com.mactahmin.app.data

/** Yeni sürüm bilgisi (yalnızca site dağıtımında, uygulama içi güncelleyici doldurur) */
data class UpdateInfo(
    /** Sürümün sıralama değeri (bkz. [Versions.order]) */
    val order: Long,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
)

/** Sürüm adlarının karşılaştırılması: "v1.1.2" / "1.0.83" → sıralanabilir sayı */
object Versions {
    fun parts(v: String): List<Int>? {
        val p = v.trim().removePrefix("v").split('.')
        if (p.size != 3) return null
        return p.map { it.toIntOrNull() ?: return null }
    }

    fun order(v: String): Long? = parts(v)?.let { (a, b, c) -> a * 1_000_000_000L + b * 1_000_000L + c }
}
