package com.karakas.ayna

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

const val KOSULLAR_ADRESI = "https://ayna.saidkarakas.com/#kosullar"

fun adresAc(ctx: Context, adres: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(adres))) }
        .onFailure { Toast.makeText(ctx, "Tarayıcı açılamadı: $adres", Toast.LENGTH_LONG).show() }
}

fun whatsappAc(ctx: Context, mesaj: String) {
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$DESTEK_WHATSAPP?text=${Uri.encode(mesaj)}")))
    }.onFailure { Toast.makeText(ctx, "WhatsApp açılamadı", Toast.LENGTH_SHORT).show() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LisansEkrani(durum: LisansDurumu.Gecersiz, onEtkinlesti: () -> Unit) {
    val ctx = LocalContext.current
    val pano = LocalClipboardManager.current
    val cihazKodu = remember { Lisans.cihazKodu(ctx) }
    var anahtar by rememberSaveable { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    var kosullarKabul by rememberSaveable { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text("Ayna") }) }) { ic ->
        Column(
            Modifier.padding(ic).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Ayna'yı etkinleştirin", style = MaterialTheme.typography.headlineSmall)
            if (durum.neden != null) {
                Text(durum.neden, color = MaterialTheme.colorScheme.error)
            }
            Text("1. Aşağıdaki cihaz kodunu bize gönderin.\n2. Size ileteceğimiz lisans anahtarını yapıştırıp “Aktifleştir”e dokunun.")

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Cihaz kodu", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(cihazKodu, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            pano.setText(AnnotatedString(cihazKodu))
                            Toast.makeText(ctx, "Cihaz kodu kopyalandı", Toast.LENGTH_SHORT).show()
                        }) { Text("Kopyala") }
                        Button(onClick = {
                            whatsappAc(ctx, "Merhaba, Ayna için lisans almak istiyorum. Cihaz kodum: $cihazKodu")
                        }) { Text("WhatsApp ile gönder") }
                    }
                }
            }

            OutlinedTextField(
                value = anahtar,
                onValueChange = { anahtar = it; hata = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Lisans anahtarı") },
                minLines = 3,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                isError = hata != null,
                supportingText = hata?.let { { Text(it) } }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = kosullarKabul, onCheckedChange = { kosullarKabul = it })
                Column {
                    Text("Kullanım koşullarını okudum ve kabul ediyorum. Kopyaladığım uygulamaları ve hesapları kendi sorumluluğumda kullanırım.",
                        style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { adresAc(ctx, KOSULLAR_ADRESI) }) { Text("Koşulları oku") }
                }
            }
            Button(
                onClick = {
                    hata = Lisans.etkinlestir(ctx, anahtar)
                    if (hata == null) {
                        AynaLog.bilgi("Lisans", "Kullanım koşulları kabul edildi")
                        onEtkinlesti()
                    }
                },
                enabled = anahtar.isNotBlank() && kosullarKabul,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Aktifleştir") }

            Text(
                "Anahtarınızı saklayın: uygulamayı silip yeniden kurarsanız aynı anahtar çalışır. " +
                    "Telefon fabrika ayarlarına dönerse cihaz kodu değişir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    SaatUyarisi(durum)
}

/** Lisans geçerliyken açılışta gösterilen uyarılar: yakında bitiş, geri alınmış saat. */
@Composable
fun LisansUyarilari(durum: LisansDurumu.Gecerli) {
    val ctx = LocalContext.current
    var goster by rememberSaveable { mutableStateOf(durum.kalanGun < 15) }
    if (goster) {
        val ne = if (durum.kalanGun == 0L) "bugün" else "${durum.kalanGun} gün sonra"
        AlertDialog(
            onDismissRequest = { goster = false },
            title = { Text("Lisansınız $ne bitiyor") },
            text = { Text("Bitiş tarihi: ${Lisans.tarih(durum.bitisGunu)}. Yenilemek için bize WhatsApp'tan yazabilirsiniz.") },
            confirmButton = { TextButton(onClick = { goster = false }) { Text("Tamam") } },
            dismissButton = {
                TextButton(onClick = {
                    goster = false
                    whatsappAc(ctx, "Merhaba, Ayna lisansımı yenilemek istiyorum. Cihaz kodum: ${Lisans.cihazKodu(ctx)}")
                }) { Text("WhatsApp") }
            }
        )
    } else {
        SaatUyarisi(durum)
    }
}

@Composable
private fun SaatUyarisi(durum: LisansDurumu) {
    var goster by rememberSaveable { mutableStateOf(durum.saatGeriAlinmis) }
    if (goster) {
        AlertDialog(
            onDismissRequest = { goster = false },
            title = { Text("Telefonun saati geri alınmış") },
            text = { Text("Tarih ve saat ayarını “otomatik” yapın. Lisans süresi gerçek tarihe göre hesaplanır.") },
            confirmButton = { TextButton(onClick = { goster = false }) { Text("Tamam") } }
        )
    }
}
