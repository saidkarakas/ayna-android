package com.karakas.ayna

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Günlükleri tek dosyada toplayıp Android paylaşım menüsünü açar. Otomatik hiçbir yere gönderilmez. */
object HataRaporu {

    fun paylas(ctx: Context) {
        val klasor = File(ctx.cacheDir, "rapor").apply { mkdirs() }
        val dosya = File(klasor, "ayna-hata-raporu.txt")
        dosya.writeText(olustur(ctx))
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.rapor", dosya)
        val gonder = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Ayna hata raporu")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(gonder, "Hata raporunu paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun olustur(ctx: Context) = buildString {
        appendLine("Ayna hata raporu")
        appendLine("Tarih: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
        appendLine("Uygulama sürümü: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Cihaz: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine()
        appendLine("--- Ayna günlüğü ---")
        AynaLog.dosyalar().forEach { append(it.readText()) }
        appendLine()
        appendLine("--- Motor çökme kayıtları (son 10, yalnızca hata türü ve kod satırları) ---")
        File(ctx.filesDir, "crash_logs").listFiles().orEmpty()
            .sortedBy { it.name }.takeLast(10)
            .forEach { appendLine(it.name); appendLine(motorKaydiniTemizle(it.readText())) }
    }

    /**
     * Motor kayıtları klonlanan uygulamaların hata mesajlarını da içerir; bunlarda kişisel veri
     * olabilir. Bu yüzden mesajları atıp yalnızca zaman, tür, paket ve kod satırlarını tutar.
     */
    internal fun motorKaydiniTemizle(metin: String): String = metin.lines().mapNotNull { satir ->
        val s = satir.trim()
        when {
            s.startsWith("Timestamp:") || s.startsWith("Crash Type:") || s.startsWith("Package:") -> s
            s.startsWith("at ") -> "    $s"
            s.startsWith("Caused by:") -> "Caused by: " + s.removePrefix("Caused by:").trim().substringBefore(':')
            Regex("^[\\w.$]+(Exception|Error|Throwable)(:.*)?$").matches(s) -> s.substringBefore(':')
            else -> null
        }
    }.joinToString("\n")
}
