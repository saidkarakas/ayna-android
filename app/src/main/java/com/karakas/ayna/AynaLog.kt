package com.karakas.ayna

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Telefonda dönen günlük: ayna.log dolunca ayna.log.1 olur (ikisi birlikte en fazla ~1 MB).
 * Hiçbir yere gönderilmez. Buraya şifre, token, hesap bilgisi yazılmaz: yalnızca
 * paket adı, kopya numarası ve hata yığınları.
 */
object AynaLog {
    private const val SINIR = 512 * 1024L
    private var dosya: File? = null
    private val zaman = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun baslat(ctx: Context) {
        dosya = File(ctx.filesDir, "ayna.log")
        val onceki = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            hata("Çökme", "Yakalanmamış hata (${thread.name})", e)
            onceki?.uncaughtException(thread, e)
        }
        bilgi("Uygulama", "Başladı, sürüm ${BuildConfig.VERSION_NAME}")
    }

    fun bilgi(etiket: String, mesaj: String) = yaz("I", etiket, mesaj, null)

    fun hata(etiket: String, mesaj: String, t: Throwable? = null) = yaz("E", etiket, mesaj, t)

    /** Eskiden yeniye günlük dosyaları. */
    fun dosyalar(): List<File> {
        val f = dosya ?: return emptyList()
        return listOf(File(f.path + ".1"), f).filter { it.exists() }
    }

    @Synchronized
    private fun yaz(seviye: String, etiket: String, mesaj: String, t: Throwable?) {
        Log.println(if (seviye == "E") Log.ERROR else Log.INFO, "Ayna/$etiket", mesaj + (t?.let { "\n" + Log.getStackTraceString(it) } ?: ""))
        val f = dosya ?: return
        try {
            if (f.length() > SINIR) f.renameTo(File(f.path + ".1"))
            f.appendText("${zaman.format(Date())} $seviye/$etiket: $mesaj\n" + (t?.let { Log.getStackTraceString(it) + "\n" } ?: ""))
        } catch (_: Exception) {
            // günlük yazılamazsa uygulama durmasın
        }
    }
}
