package com.karakas.ayna

import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Test vektörleri tools/lisans_uret.py ile, gerçek anahtardan AYRI bir test anahtarıyla üretildi.
 * Python'un ürettiğini Kotlin'in doğrulayabildiğini (biçim uyumunu) kanıtlar.
 */
class LisansTest {
    private val testAnahtari = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(hex(
        "3059301306072a8648ce3d020106082a8648ce3d03010703420004eb640bf33b51a8a62b0b9c726277ce27c46e070d1375374ab01cf0f75c62d374e359595cbda35043dea93d7a2f5dc82096f214e6e21c07b9f352677abcc46583"
    )))
    private val kod = "ABCD-EFGH-JKMN-PQRS"
    private val bitis = 20831L // 13.01.2027
    private val lisans = "059D-HNSY-26AE-JPTZ-358N-YC25-08G1-3NRJ-N3PQ-5T69-HP49-S3EE-PP87-ZQ9Y-EHE3-V373-8H4M-JQPJ-8H3T-6AR2-440C-2ZSS-CVCQ-8KAP-FPP8-8WQ4-V5K3-8E4Y-C4GM-PZNF-K2QN-VQNX-YVC2-WA0"
    private val baskaCihazinLisansi = "0400-0044-4488-88CC-CD8N-YC25-08GG-1DYG-KGQV-5PQW-FSNM-H40R-S4VA-XHZ7-ZC4R-F8P5-Q1MA-GZB8-J20G-FB7W-08G6-KZ61-QQ7F-EC9J-M75D-WK3G-0HCH-B35Z-JMBT-C76Y-MFMN-PGDZ-5K15-SEG"

    private fun dogrula(metin: String, bugun: Long = bitis, cihaz: String = kod) =
        Lisans.dogrula(metin, cihaz, bugun, testAnahtari)

    private fun hataMi(d: Lisans.Dogrulama, parca: String) =
        assertTrue("$d içinde '$parca' yok", d is Lisans.Dogrulama.Hata && d.mesaj.contains(parca))

    @Test fun dogruAnahtarSonGuneKadarGecerli() {
        assertEquals(Lisans.Dogrulama.Tamam(bitis), dogrula(lisans, bugun = bitis))
        assertEquals("13.01.2027", Lisans.tarih(bitis))
    }

    @Test fun kucukHarfBoslukVeKarisanHarflerKabulEdilir() {
        val elleYazilmis = lisans.lowercase().replace("-", " ").replace('0', 'o')
        assertEquals(Lisans.Dogrulama.Tamam(bitis), dogrula(elleYazilmis, cihaz = "abcd efgh jkmn pqrs"))
    }

    @Test fun suresizLisansYazisi() {
        assertEquals("31.12.2099", Lisans.tarih(Lisans.SURESIZ_GUN))
        assertEquals("Süresiz lisans", Lisans.bitisYazisi(Lisans.SURESIZ_GUN))
        assertEquals("Lisans 30.12.2099 tarihine kadar geçerli", Lisans.bitisYazisi(Lisans.SURESIZ_GUN - 1))
    }

    @Test fun suresiDolmus() = hataMi(dogrula(lisans, bugun = bitis + 1), "süresi")

    @Test fun baskaCihaz() = hataMi(dogrula(baskaCihazinLisansi), "başka bir cihaz")

    @Test fun degistirilmisAnahtar() {
        val i = 25 // imza değil, yükteki bir karakter: süreyi uzatma denemesi gibi
        val bozuk = lisans.substring(0, i) + (if (lisans[i] == 'Z') 'Y' else 'Z') + lisans.substring(i + 1)
        hataMi(dogrula(bozuk), "geçersiz")
    }

    @Test fun anlamsizMetin() {
        hataMi(dogrula("merhaba!"), "geçersiz")
        hataMi(dogrula(""), "geçersiz")
    }

    @Test fun baskaAnahtarlaImzalanmisReddedilir() =
        hataMi(Lisans.dogrula(lisans, kod, bitis), "geçersiz") // gerçek açık anahtarla

    @Test fun saatGeriAlinirsaSureKazanilmaz() {
        val saat = 60 * 60 * 1000L
        assertEquals(1000L to false, Lisans.zamaniDegerlendir(1000L, 0L))
        assertEquals(5 * saat to true, Lisans.zamaniDegerlendir(2 * saat, 5 * saat))
        assertEquals(5 * saat to false, Lisans.zamaniDegerlendir(5 * saat - saat / 2, 5 * saat)) // küçük sapma uyarı değil
    }

    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
