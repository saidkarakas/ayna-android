package com.karakas.ayna

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val DESTEK_WHATSAPP = "905000000000" // destek numarası (ülke koduyla, + olmadan)

class MainActivity : ComponentActivity() {
    private var lisans by mutableStateOf<LisansDurumu?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val depo = KopyaDeposu(applicationContext)
        setContent {
            AynaTema {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (val l = lisans) {
                        is LisansDurumu.Gecerli -> {
                            AynaUygulama(depo)
                            LisansUyarilari(l)
                        }
                        is LisansDurumu.Gecersiz -> LisansEkrani(l) { lisans = Lisans.durum(this) }
                        null -> {}
                    }
                }
            }
        }
    }

    // Uygulama arka plandan dönünce de bakılsın: süre açıkken dolabilir
    override fun onResume() {
        super.onResume()
        lisans = Lisans.durum(this)
    }
}

@Composable
fun AynaUygulama(depo: KopyaDeposu) {
    var ekran by rememberSaveable { mutableStateOf("liste") }
    BackHandler(enabled = ekran != "liste") { ekran = if (ekran == "lisanslar") "hakkinda" else "liste" }
    when (ekran) {
        "ekle" -> EkleEkrani(depo) { ekran = "liste" }
        "hakkinda" -> HakkindaEkrani(onGeri = { ekran = "liste" }, onLisanslar = { ekran = "lisanslar" })
        "lisanslar" -> LisanslarEkrani { ekran = "hakkinda" }
        else -> ListeEkrani(depo, onEkle = { ekran = "ekle" }, onHakkinda = { ekran = "hakkinda" })
    }
}

// ---------- Uygulama bilgileri ----------

class UygulamaBilgisi(val paket: String, val ad: String, val ikon: ImageBitmap?)

fun uygulamaBilgisi(pm: PackageManager, paket: String): UygulamaBilgisi = try {
    val ai = pm.getApplicationInfo(paket, 0)
    UygulamaBilgisi(paket, ai.loadLabel(pm).toString(), ai.loadIcon(pm).toBitmap(96, 96).asImageBitmap())
} catch (e: PackageManager.NameNotFoundException) {
    UygulamaBilgisi(paket, paket, null) // asıl uygulama telefondan silinmiş
}

fun yukluUygulamalar(ctx: Context): List<UygulamaBilgisi> {
    val pm = ctx.packageManager
    val baslatici = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(baslatici, 0)
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { it != ctx.packageName }
        .map { uygulamaBilgisi(pm, it) }
        .sortedBy { it.ad.lowercase() }
}

// ---------- Kopya listesi ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeEkrani(depo: KopyaDeposu, onEkle: () -> Unit, onHakkinda: () -> Unit) {
    val ctx = LocalContext.current
    val kapsam = rememberCoroutineScope()
    val bildirim = remember { SnackbarHostState() }
    val kopyalar by depo.akis.collectAsState(initial = null)
    var mesgul by remember { mutableStateOf<String?>(null) }
    var adlandirilan by remember { mutableStateOf<Kopya?>(null) }
    var sifirlanan by remember { mutableStateOf<Kopya?>(null) }
    var silinen by remember { mutableStateOf<Kopya?>(null) }

    fun duyur(mesaj: String) {
        kapsam.launch { bildirim.showSnackbar(mesaj) }
    }

    fun ac(k: Kopya) = kapsam.launch {
        mesgul = "“${k.ad}” açılıyor…"
        val acildi = depo.ac(k)
        mesgul = null
        if (!acildi) duyur("“${k.ad}” açılamadı")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ayna") },
                actions = { IconButton(onClick = onHakkinda) { Icon(Icons.Filled.Info, "Hakkında") } }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onEkle, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Kopya ekle") })
        },
        snackbarHost = { SnackbarHost(bildirim) }
    ) { ic ->
        val liste = kopyalar
        when {
            liste == null -> Ortada(ic) { CircularProgressIndicator() }
            liste.isEmpty() -> Ortada(ic) {
                Text(
                    "Henüz kopya yok.\n“Kopya ekle” ile bir uygulamanın ikinci hesabını oluşturun.",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(32.dp)
                )
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = ic) {
                items(liste, key = { it.id }) { k ->
                    KopyaSatiri(
                        k,
                        onAc = { ac(k) },
                        onAdlandir = { adlandirilan = k },
                        onKisayol = {
                            if (Kisayol.ekle(ctx, k)) duyur("Kısayol istendi. Görünmezse ayarlardan Ayna için “Ana ekran kısayolları” iznini açın.")
                            else duyur("Başlatıcınız kısayol eklemeyi desteklemiyor")
                        },
                        onSifirla = { sifirlanan = k },
                        onSil = { silinen = k }
                    )
                }
            }
        }
    }

    adlandirilan?.let { k ->
        AdDialog("Yeniden adlandır", k.ad, onIptal = { adlandirilan = null }) { ad ->
            adlandirilan = null
            kapsam.launch { depo.yenidenAdlandir(k.id, ad) }
        }
    }
    sifirlanan?.let { k ->
        OnayDialog(
            "“${k.ad}” sıfırlansın mı?",
            "Bu kopyadaki hesap ve ayarlar silinir, uygulama kalır. Diğer kopyalar etkilenmez.",
            "Sıfırla",
            onIptal = { sifirlanan = null }
        ) {
            sifirlanan = null
            kapsam.launch {
                mesgul = "Sıfırlanıyor…"
                runCatching { depo.sifirla(k) }
                    .onSuccess { duyur("“${k.ad}” sıfırlandı") }
                    .onFailure { AynaLog.hata("Kopya", "Sıfırlanamadı: ${k.paket}, kopya ${k.id}", it); duyur("Sıfırlanamadı") }
                mesgul = null
            }
        }
    }
    silinen?.let { k ->
        OnayDialog(
            "“${k.ad}” silinsin mi?",
            "Kopya ve içindeki tüm veriler kalıcı olarak silinir. Telefondaki asıl uygulama etkilenmez.",
            "Sil",
            onIptal = { silinen = null }
        ) {
            silinen = null
            kapsam.launch {
                mesgul = "Siliniyor…"
                depo.sil(k)
                mesgul = null
                duyur("“${k.ad}” silindi")
            }
        }
    }
    mesgul?.let { MesgulDialog(it) }
}

@Composable
fun KopyaSatiri(
    k: Kopya,
    onAc: () -> Unit,
    onAdlandir: () -> Unit,
    onKisayol: () -> Unit,
    onSifirla: () -> Unit,
    onSil: () -> Unit
) {
    val pm = LocalContext.current.packageManager
    val bilgi = remember(k.paket) { uygulamaBilgisi(pm, k.paket) }
    var menu by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(k.ad) },
        supportingContent = { Text(bilgi.ad) },
        leadingContent = { UygulamaIkonu(bilgi.ikon, Color(k.renk)) },
        trailingContent = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Seçenekler") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Aç") }, onClick = { menu = false; onAc() })
                    DropdownMenuItem(text = { Text("Yeniden adlandır") }, onClick = { menu = false; onAdlandir() })
                    DropdownMenuItem(text = { Text("Ana ekrana kısayol ekle") }, onClick = { menu = false; onKisayol() })
                    DropdownMenuItem(text = { Text("Sıfırla") }, onClick = { menu = false; onSifirla() })
                    DropdownMenuItem(
                        text = { Text("Sil", color = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onSil() }
                    )
                }
            }
        },
        modifier = Modifier.clickable(onClick = onAc)
    )
}

// ---------- Kopya ekleme ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EkleEkrani(depo: KopyaDeposu, onGeri: () -> Unit) {
    val ctx = LocalContext.current
    val kapsam = rememberCoroutineScope()
    val uygulamalar by produceState<List<UygulamaBilgisi>?>(null) {
        value = withContext(Dispatchers.IO) { yukluUygulamalar(ctx) }
    }
    var arama by rememberSaveable { mutableStateOf("") }
    var secili by remember { mutableStateOf<UygulamaBilgisi?>(null) }
    var mesgul by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }

    Scaffold(topBar = { TopAppBar(title = { Text("Uygulama seç") }, navigationIcon = { GeriDugmesi(onGeri) }) }) { ic ->
        Column(Modifier.padding(ic).fillMaxSize()) {
            OutlinedTextField(
                value = arama,
                onValueChange = { arama = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Uygulama ara") },
                singleLine = true
            )
            val liste = uygulamalar
            if (liste == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                LazyColumn {
                    items(liste.filter { arama.isBlank() || it.ad.contains(arama, ignoreCase = true) }, key = { it.paket }) { u ->
                        ListItem(
                            headlineContent = { Text(u.ad) },
                            supportingContent = { Text(u.paket) },
                            leadingContent = { UygulamaIkonu(u.ikon, null) },
                            modifier = Modifier.clickable { secili = u }
                        )
                    }
                }
            }
        }
    }

    secili?.let { u ->
        YeniKopyaDialog(u, onIptal = { secili = null }) { ad, renk ->
            secili = null
            mesgul = true
            kapsam.launch {
                depo.ekle(u.paket, ad, renk)
                    .onSuccess { onGeri() }
                    .onFailure { hata = it.message }
                mesgul = false
            }
        }
    }
    // Kurulum bitmeden geri dönülmesin: yarıda kalırsa motorda kayıtsız kopya kalır
    if (mesgul) MesgulDialog("Kopya hazırlanıyor…")
    hata?.let {
        AlertDialog(
            onDismissRequest = { hata = null },
            confirmButton = { TextButton(onClick = { hata = null }) { Text("Tamam") } },
            title = { Text("Kopya eklenemedi") },
            text = { Text("Bu uygulama kopya içinde çalışmayı desteklemiyor olabilir.\n\nAyrıntı: $it") }
        )
    }
}

@Composable
fun YeniKopyaDialog(u: UygulamaBilgisi, onIptal: () -> Unit, onEkle: (String, Long) -> Unit) {
    var ad by remember { mutableStateOf(u.ad) }
    var renk by remember { mutableStateOf(RENKLER.first()) }
    AlertDialog(
        onDismissRequest = onIptal,
        title = { Text("${u.ad} kopyası") },
        text = {
            Column {
                OutlinedTextField(
                    value = ad,
                    onValueChange = { ad = it.take(30) },
                    label = { Text("Kopya adı (ör. İş, Kişisel)") },
                    singleLine = true
                )
                Spacer(Modifier.height(16.dp))
                Text("Renk", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                RenkSecici(renk) { renk = it }
            }
        },
        confirmButton = { TextButton(onClick = { onEkle(ad.trim(), renk) }, enabled = ad.isNotBlank()) { Text("Ekle") } },
        dismissButton = { TextButton(onClick = onIptal) { Text("Vazgeç") } }
    )
}

@Composable
fun RenkSecici(secili: Long, onSec: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RENKLER.chunked(4).forEach { satir ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                satir.forEach { r ->
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color(r)).clickable { onSec(r) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (r == secili) Icon(Icons.Filled.Check, "Seçili", tint = Color.White)
                    }
                }
            }
        }
    }
}

// ---------- Hakkında ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HakkindaEkrani(onGeri: () -> Unit, onLisanslar: () -> Unit) {
    val ctx = LocalContext.current
    Scaffold(topBar = { TopAppBar(title = { Text("Hakkında") }, navigationIcon = { GeriDugmesi(onGeri) }) }) { ic ->
        Column(Modifier.padding(ic).fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(24.dp)) {
                Text("Ayna – Çoklu Hesap", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Sürüm ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val lisans = remember { Lisans.durum(ctx) }
                Text(
                    "Cihaz kodu: ${Lisans.cihazKodu(ctx)}" +
                        if (lisans is LisansDurumu.Gecerli) "\nLisans ${Lisans.tarih(lisans.bitisGunu)} tarihine kadar geçerli" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Ayna'nın kendi kodu internete bağlanmaz ve hiçbir veriyi otomatik göndermez. " +
                        "Kopyalardaki hesap bilgileri yalnızca bu telefonda, her kopya için ayrı klasörde durur.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Hata raporunu paylaş") },
                supportingContent = { Text("Sorun yaşarsanız bu dosyayı destek için siz gönderirsiniz") },
                leadingContent = { Icon(Icons.Filled.Share, null) },
                modifier = Modifier.clickable {
                    runCatching { HataRaporu.paylas(ctx) }.onFailure {
                        AynaLog.hata("Rapor", "Hazırlanamadı", it)
                        Toast.makeText(ctx, "Rapor hazırlanamadı", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            ListItem(
                headlineContent = { Text("WhatsApp destek") },
                leadingContent = { Icon(Icons.Filled.Phone, null) },
                modifier = Modifier.clickable {
                    whatsappAc(ctx, "Merhaba, Ayna uygulamasından yazıyorum. (Sürüm ${BuildConfig.VERSION_NAME}, cihaz kodu ${Lisans.cihazKodu(ctx)})")
                }
            )
            ListItem(
                headlineContent = { Text("Kullanım koşulları") },
                leadingContent = { Icon(Icons.Filled.Info, null) },
                modifier = Modifier.clickable { adresAc(ctx, KOSULLAR_ADRESI) }
            )
            ListItem(
                headlineContent = { Text("Açık kaynak lisansları") },
                leadingContent = { Icon(Icons.Filled.Info, null) },
                modifier = Modifier.clickable(onClick = onLisanslar)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LisanslarEkrani(onGeri: () -> Unit) {
    val ctx = LocalContext.current
    val metin = remember { ctx.assets.open("acik_kaynak_lisanslari.txt").bufferedReader().use { it.readText() } }
    Scaffold(topBar = { TopAppBar(title = { Text("Açık kaynak lisansları") }, navigationIcon = { GeriDugmesi(onGeri) }) }) { ic ->
        Text(
            metin,
            Modifier.padding(ic).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp
        )
    }
}

// ---------- Ortak parçalar ----------

@Composable
fun Ortada(ic: PaddingValues, icerik: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(ic), contentAlignment = Alignment.Center) { icerik() }
}

@Composable
fun GeriDugmesi(onGeri: () -> Unit) {
    IconButton(onClick = onGeri) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
}

@Composable
fun UygulamaIkonu(ikon: ImageBitmap?, renk: Color?) {
    val cerceve = if (renk != null) Modifier.border(3.dp, renk, CircleShape) else Modifier
    Box(Modifier.size(52.dp).then(cerceve).padding(6.dp), contentAlignment = Alignment.Center) {
        if (ikon != null) Image(ikon, null, Modifier.size(40.dp))
        else Box(Modifier.size(40.dp).clip(CircleShape).background(renk ?: Color.Gray))
    }
}

@Composable
fun AdDialog(baslik: String, ilkAd: String, onIptal: () -> Unit, onKaydet: (String) -> Unit) {
    var ad by remember { mutableStateOf(ilkAd) }
    AlertDialog(
        onDismissRequest = onIptal,
        title = { Text(baslik) },
        text = { OutlinedTextField(value = ad, onValueChange = { ad = it.take(30) }, label = { Text("Kopya adı") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onKaydet(ad.trim()) }, enabled = ad.isNotBlank()) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onIptal) { Text("Vazgeç") } }
    )
}

@Composable
fun OnayDialog(baslik: String, metin: String, onayYazisi: String, onIptal: () -> Unit, onOnay: () -> Unit) {
    AlertDialog(
        onDismissRequest = onIptal,
        title = { Text(baslik) },
        text = { Text(metin) },
        confirmButton = {
            TextButton(onClick = onOnay, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(onayYazisi)
            }
        },
        dismissButton = { TextButton(onClick = onIptal) { Text("Vazgeç") } }
    )
}

/** Kapatılamaz bekleme penceresi (geri tuşu da kapatmaz). */
@Composable
fun MesgulDialog(metin: String) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                Text(metin)
            }
        }
    )
}
