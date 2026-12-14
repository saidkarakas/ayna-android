package com.karakas.ayna

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

object Kisayol {
    const val KOPYA_ID = "kopya_id"
    const val PAKET = "paket"

    /** Ana ekrana kısayol ister; başlatıcı desteklemiyorsa false. */
    fun ekle(ctx: Context, k: Kopya): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)) return false
        val ikon = runCatching {
            IconCompat.createWithBitmap(ctx.packageManager.getApplicationIcon(k.paket).toBitmap(192, 192))
        }.getOrElse { IconCompat.createWithResource(ctx, R.mipmap.ic_launcher) }
        val niyet = Intent(ctx, KisayolActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(KOPYA_ID, k.id)
            .putExtra(PAKET, k.paket)
        val kisayol = ShortcutInfoCompat.Builder(ctx, "kopya_${k.id}")
            .setShortLabel(k.ad)
            .setIcon(ikon)
            .setIntent(niyet)
            .build()
        return ShortcutManagerCompat.requestPinShortcut(ctx, kisayol, null)
    }
}

/** Kısayola basınca Ayna'yı açmadan kopyayı başlatır. Arayüzü yok. */
class KisayolActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(Kisayol.KOPYA_ID, -1)
        val paket = intent.getStringExtra(Kisayol.PAKET)
        val depo = KopyaDeposu(applicationContext)
        lifecycleScope.launch {
            // Lisans yoksa ya da bittiyse Ayna'yı (lisans ekranını) aç.
            // Yalnızca gerçekten var olan kopyalar açılır (dışarıdan gelen niyetlere güvenme).
            val kopya = depo.bul(id)?.takeIf { it.paket == paket && Lisans.durum(this@KisayolActivity) is LisansDurumu.Gecerli }
            if (kopya == null || !depo.ac(kopya)) {
                startActivity(Intent(this@KisayolActivity, MainActivity::class.java))
            }
            finish()
        }
    }
}
