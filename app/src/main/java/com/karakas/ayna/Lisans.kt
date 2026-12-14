package com.karakas.ayna

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

sealed interface LisansDurumu {
    val saatGeriAlinmis: Boolean

    data class Gecerli(val bitisGunu: Long, val kalanGun: Long, override val saatGeriAlinmis: Boolean) : LisansDurumu

    /** neden == null: hiç anahtar girilmemiş. */
    data class Gecersiz(val neden: String?, override val saatGeriAlinmis: Boolean) : LisansDurumu
}

/**
 * Çevrimdışı, cihaza özel lisans. Anahtarı tools/lisans_uret.py üretir; biçim orada anlatılıyor
 * ve buradakiyle birebir aynı olmalı. APK'da yalnızca açık anahtar var.
 */
object Lisans {
    private const val ALFABE = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val SURUM: Byte = 1
    private const val YUK = 13 // sürüm + 10 bayt cihaz kodu + 2 bayt bitiş günü
    const val GUN_MS = 86_400_000L
    private const val SAAT_TOLERANSI = 60 * 60 * 1000L
    private const val GECERSIZ = "Anahtar geçersiz. Size gönderilen anahtarı eksiksiz kopyalayıp yapıştırın."

    private val acikAnahtar: PublicKey by lazy {
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(hexCoz(ACIK_ANAHTAR_HEX)))
    }

    sealed interface Dogrulama {
        data class Tamam(val bitisGunu: Long) : Dogrulama
        data class Hata(val mesaj: String) : Dogrulama
    }

    /** ANDROID_ID + paket adının SHA-256'sının ilk 80 biti, XXXX-XXXX-XXXX-XXXX. Telefon sıfırlanınca değişir. */
    @SuppressLint("HardwareIds")
    fun cihazKodu(ctx: Context): String {
        val androidId = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val ozet = MessageDigest.getInstance("SHA-256").digest((androidId + ctx.packageName).toByteArray())
        return grupla(b32Yaz(ozet.copyOf(10)))
    }

    fun durum(ctx: Context): LisansDurumu {
        val p = ctx.getSharedPreferences("lisans", Context.MODE_PRIVATE)
        val (simdi, saatGeri) = zamaniDegerlendir(System.currentTimeMillis(), p.getLong("son_gorulen", 0))
        p.edit().putLong("son_gorulen", simdi).apply()
        val anahtar = p.getString("anahtar", null) ?: return LisansDurumu.Gecersiz(null, saatGeri)
        val bugun = simdi / GUN_MS
        return when (val d = dogrula(anahtar, cihazKodu(ctx), bugun)) {
            is Dogrulama.Tamam -> LisansDurumu.Gecerli(d.bitisGunu, d.bitisGunu - bugun, saatGeri)
            is Dogrulama.Hata -> LisansDurumu.Gecersiz(d.mesaj, saatGeri)
        }
    }

    /** Anahtar geçerliyse kaydeder ve null döner; değilse kullanıcıya gösterilecek hata. */
    fun etkinlestir(ctx: Context, metin: String): String? {
        val p = ctx.getSharedPreferences("lisans", Context.MODE_PRIVATE)
        val (simdi, _) = zamaniDegerlendir(System.currentTimeMillis(), p.getLong("son_gorulen", 0))
        return when (val d = dogrula(metin, cihazKodu(ctx), simdi / GUN_MS)) {
            is Dogrulama.Tamam -> {
                p.edit().putString("anahtar", temizle(metin)).apply()
                AynaLog.bilgi("Lisans", "Etkinleştirildi, bitiş ${tarih(d.bitisGunu)}")
                null
            }
            is Dogrulama.Hata -> d.mesaj
        }
    }

    /**
     * Saat geri alınarak süre uzatılmasın: şimdiye kadar görülen en ileri zaman kullanılır.
     * Döner: (kullanılacak zaman, saat geri alınmış mı).
     */
    fun zamaniDegerlendir(simdi: Long, sonGorulen: Long): Pair<Long, Boolean> =
        maxOf(simdi, sonGorulen) to (simdi + SAAT_TOLERANSI < sonGorulen)

    fun dogrula(metin: String, cihazKodu: String, bugunGun: Long, anahtar: PublicKey = acikAnahtar): Dogrulama {
        val b = b32Coz(temizle(metin)) ?: return Dogrulama.Hata(GECERSIZ)
        if (b.size <= YUK || b[0] != SURUM) return Dogrulama.Hata(GECERSIZ)
        val yuk = b.copyOfRange(0, YUK)
        val imzaDogru = runCatching {
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(anahtar)
                update(yuk)
                verify(b.copyOfRange(YUK, b.size))
            }
        }.getOrDefault(false)
        if (!imzaDogru) return Dogrulama.Hata(GECERSIZ)
        if (!yuk.copyOfRange(1, 11).contentEquals(b32Coz(temizle(cihazKodu)))) {
            return Dogrulama.Hata("Bu anahtar başka bir cihaz için üretilmiş. Bu ekrandaki cihaz kodunu gönderip yeni anahtar isteyin.")
        }
        val bitis = ((yuk[11].toLong() and 0xFF) shl 8) or (yuk[12].toLong() and 0xFF)
        if (bugunGun > bitis) return Dogrulama.Hata("Bu anahtarın süresi ${tarih(bitis)} tarihinde doldu.")
        return Dogrulama.Tamam(bitis)
    }

    /** 31.12.2099 ve sonrası bitişler "süresiz" sayılır (ömür boyu lisans). */
    const val SURESIZ_GUN = 47481L

    fun bitisYazisi(bitisGunu: Long): String =
        if (bitisGunu >= SURESIZ_GUN) "Süresiz lisans" else "Lisans ${tarih(bitisGunu)} tarihine kadar geçerli"

    fun tarih(gun: Long): String =
        SimpleDateFormat("dd.MM.yyyy", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(gun * GUN_MS)

    // Karışan harfler düzeltilir: O→0, I/L→1; tire ve boşluklar atılır.
    fun temizle(metin: String): String =
        metin.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.map {
            when (it) { 'O' -> '0'; 'I', 'L' -> '1'; else -> it }
        }.joinToString("")

    private fun grupla(s: String) = s.chunked(4).joinToString("-")

    private fun b32Yaz(veri: ByteArray): String {
        val sb = StringBuilder()
        var tampon = 0
        var bit = 0
        for (b in veri) {
            tampon = (tampon shl 8) or (b.toInt() and 0xFF)
            bit += 8
            while (bit >= 5) {
                sb.append(ALFABE[(tampon shr (bit - 5)) and 31])
                bit -= 5
            }
        }
        if (bit > 0) sb.append(ALFABE[(tampon shl (5 - bit)) and 31])
        return sb.toString()
    }

    private fun b32Coz(metin: String): ByteArray? {
        val cikti = java.io.ByteArrayOutputStream()
        var tampon = 0
        var bit = 0
        for (c in metin) {
            val v = ALFABE.indexOf(c)
            if (v < 0) return null
            tampon = (tampon shl 5) or v
            bit += 5
            if (bit >= 8) {
                cikti.write((tampon shr (bit - 8)) and 0xFF)
                bit -= 8
            }
        }
        return cikti.toByteArray()
    }

    private fun hexCoz(hex: String) = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
