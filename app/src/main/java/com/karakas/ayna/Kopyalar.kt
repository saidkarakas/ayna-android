package com.karakas.ayna

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.niunaijun.blackbox.BlackBoxCore

/** Bir kopya = motorda ayrı bir sanal kullanıcı (id) içine kurulmuş bir uygulama. */
data class Kopya(val id: Int, val paket: String, val ad: String, val renk: Long)

private val Context.kopyaDeposu by preferencesDataStore("kopyalar")
private val ANAHTAR = stringPreferencesKey("liste")

class KopyaDeposu(private val ctx: Context) {
    private val motor get() = BlackBoxCore.get()

    val akis: Flow<List<Kopya>> = ctx.kopyaDeposu.data.map { coz(it[ANAHTAR]) }

    suspend fun bul(id: Int): Kopya? = akis.first().find { it.id == id }

    suspend fun ekle(paket: String, ad: String, renk: Long): Result<Kopya> = withContext(Dispatchers.IO) {
        val mevcut = akis.first()
        // Motorda daha önce açılmış (ör. silinmiş kopyadan kalan) kullanıcılarla çakışmasın
        val id = ((mevcut.map { it.id } + motor.users.map { it.id }).maxOrNull() ?: -1) + 1
        val sonuc = runCatching { motor.installPackageAsUser(paket, id) }
        // Motorun "başarılı" demesine tek başına güvenme: gerçekten kuruldu mu bak
        if (sonuc.getOrNull()?.success == true && motor.isInstalled(paket, id)) {
            googleHizmetleriniHazirla(id)
            val kopya = Kopya(id, paket, ad, renk)
            kaydet(mevcut + kopya)
            AynaLog.bilgi("Kopya", "Eklendi: $paket, kopya $id")
            Result.success(kopya)
        } else {
            val neden = sonuc.exceptionOrNull()?.toString() ?: sonuc.getOrNull()?.msg ?: "Motor yanıt vermedi"
            AynaLog.hata("Kopya", "Eklenemedi: $paket, kopya $id: $neden", sonuc.exceptionOrNull())
            runCatching { motor.deleteUser(id) }
            Result.failure(Exception(neden))
        }
    }

    suspend fun yenidenAdlandir(id: Int, ad: String) = guncelle { liste -> liste.map { if (it.id == id) it.copy(ad = ad) else it } }

    /** Uygulama kalır, yalnızca bu kopyanın verisi (hesap, ayarlar) silinir. */
    suspend fun sifirla(k: Kopya) = withContext(Dispatchers.IO) {
        motor.stopPackage(k.paket, k.id)
        motor.clearPackage(k.paket, k.id)
        AynaLog.bilgi("Kopya", "Sıfırlandı: ${k.paket}, kopya ${k.id}")
    }

    suspend fun sil(k: Kopya) = withContext(Dispatchers.IO) {
        runCatching { motor.uninstallPackageAsUser(k.paket, k.id) }
            .onFailure { AynaLog.hata("Kopya", "Kaldırılamadı: ${k.paket}, kopya ${k.id}", it) }
        runCatching { motor.deleteUser(k.id) }
        guncelle { liste -> liste.filterNot { it.id == k.id } }
        AynaLog.bilgi("Kopya", "Silindi: ${k.paket}, kopya ${k.id}")
    }

    /** Kopyayı başlatır; açılamazsa false. */
    suspend fun ac(k: Kopya): Boolean = withContext(Dispatchers.IO) {
        googleHizmetleriniHazirla(k.id) // bu düzeltmeden önce eklenmiş kopyalar için
        runCatching { motor.launchApk(k.paket, k.id) }
            .onFailure { AynaLog.hata("Kopya", "Açılamadı: ${k.paket}, kopya ${k.id}", it) }
            .getOrDefault(false)
    }

    /**
     * Motor, telefondaki Google Play hizmetlerini kopyanın alanına kendiliğinden koymaz; koyulmazsa
     * kopyalar "Google Play hizmetlerini edinin" der. Telefonda yoksa ya da kurulamazsa kopya yine açılır.
     */
    private fun googleHizmetleriniHazirla(id: Int) {
        if (!motor.isSupportGms) { AynaLog.bilgi("Kopya", "Telefonda Google hizmetleri yok, kopya $id"); return }
        if (motor.isInstallGms(id)) return
        runCatching { motor.installGms(id) }
            .onSuccess { r -> if (r.success) AynaLog.bilgi("Kopya", "Google hizmetleri kuruldu, kopya $id")
                              else AynaLog.hata("Kopya", "Google hizmetleri kurulamadı, kopya $id: ${r.msg}", null) }
            .onFailure { AynaLog.hata("Kopya", "Google hizmetleri kurulamadı, kopya $id", it) }
    }

    private suspend fun guncelle(degistir: (List<Kopya>) -> List<Kopya>) {
        ctx.kopyaDeposu.edit { it[ANAHTAR] = yaz(degistir(coz(it[ANAHTAR]))) }
    }

    private suspend fun kaydet(liste: List<Kopya>) {
        ctx.kopyaDeposu.edit { it[ANAHTAR] = yaz(liste) }
    }

    private fun coz(json: String?): List<Kopya> {
        if (json.isNullOrEmpty()) return emptyList()
        val dizi = JSONArray(json)
        return (0 until dizi.length()).map {
            val o = dizi.getJSONObject(it)
            Kopya(o.getInt("id"), o.getString("paket"), o.getString("ad"), o.getLong("renk"))
        }
    }

    private fun yaz(liste: List<Kopya>): String = JSONArray(liste.map {
        JSONObject().put("id", it.id).put("paket", it.paket).put("ad", it.ad).put("renk", it.renk)
    }).toString()
}
