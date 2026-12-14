# Ayna – Çoklu Hesap

Telefondaki bir uygulamanın birden fazla kopyasını, her biri ayrı hesapla çalıştıran Android uygulaması.
Paket: `com.karakas.ayna`. Sanallaştırma motoru [NewBlackbox](https://github.com/ALEX5402/NewBlackbox)
(Apache 2.0) projesinden türetilmiş ve değiştirilmiştir; motorun özgün belgeleri `MOTOR-README.md` ve
`MOTOR-DOCS.md` dosyalarında. Proje planı: `AYNA-PROJE.md`.

## Gizli dosyalar (repoya ASLA girmez)

Hepsi `ayna-gizli` klasöründe:

| Dosya | Ne işe yarar | Kaybolursa |
|---|---|---|
| `ayna-release.jks` | APK'yı imzalayan anahtar (keystore) | Güncelleme çıkaramazsın, tüm müşterilerin cihaz kodu değişir |
| `ayna-lisans-gizli-anahtar.pem` | Lisans anahtarı üretir | Yeni lisans üretemezsin |
| `lisanslar.csv` | Verilen lisansların kaydı | Kimde ne lisans var bilinmez |

Ek olarak repo kökünde `keystore.properties` (keystore şifresi; `.gitignore`'da).

**Yedekleme:** `ayna-gizli` klasörünü en az iki yere kopyala: USB bellek ve şifreli bulut (ör. şifreli bir
zip ya da VeraCrypt kabı). Keystore şifresini ayrıca bir şifre yöneticisinde sakla. Her yeni lisanstan sonra
`lisanslar.csv`'yi de yedekle.

## Gerekenler

- JDK 21 (Temurin). JDK 17 ve Android Studio'nun JBR'si (Java 25) bu Gradle sürümüyle çalışmaz.
- Android SDK (API 34 + 35), NDK `29.0.13846066`
- Python 3 ve `python -m pip install cryptography` (lisans üretici için)
- Windows'ta proje kısa bir yolda durmalı (`C:\dev\klon`): NDK uzun yollarda hata veriyor.

## Derleme

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
cd C:\dev\klon
.\gradlew.bat assembleRelease    # müşteriye verilecek: app\build\outputs\apk\release\ayna-<sürüm>.apk
.\gradlew.bat assembleDebug      # test: "Ayna Test" (com.karakas.ayna.test), release'in yanına kurulur
.\gradlew.bat :app:testDebugUnitTest
```

Release derlemesi için `keystore.properties` gerekir (şablon: `keystore.properties.ornek`).

İlk kez keystore oluşturmak (bir kere yapılır, sonra hep aynısı kullanılır):

```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -v -keystore ayna-gizli\ayna-release.jks -alias ayna -keyalg RSA -keysize 4096 -validity 36500
```

**Kurallar:** `targetSdk` (28) yükseltilmez: motor yeni hedef sürümlerde bozulabiliyor. Repodaki Gradle sürümü
değiştirilmez. Sadece `arm64-v8a` derlenir.

## Yeni sürüm çıkarma

1. `app/build.gradle` içinde `versionCode`'u 1 artır, `versionName`'i değiştir (ör. `1.0.1`).
2. `.\gradlew.bat assembleRelease`
3. Telefonda dene (en az: kopya ekle, aç, kısayol, lisans).
4. SHA-256 özetini al: `Get-FileHash app\build\outputs\apk\release\ayna-1.0.1.apk -Algorithm SHA256`
5. APK'yı siteye yükle; indirme sayfasında sürüm, boyut ve SHA-256'yı güncelle.
6. Müşterilere WhatsApp'tan duyur (uygulama internete bağlanmadığı için kendisi haber veremez).

## Lisans üretme

Müşteri Ayna'yı açınca lisans ekranındaki cihaz kodunu (`XXXX-XXXX-XXXX-XXXX`) gönderir:

```powershell
python C:\dev\klon\tools\lisans_uret.py ABCD-EFGH-JKMN-PQRS                       # 365 gün
python C:\dev\klon\tools\lisans_uret.py ABCD-EFGH-JKMN-PQRS --gun 30 --not "Ahmet"
python C:\dev\klon\tools\lisans_uret.py ABCD-EFGH-JKMN-PQRS --bitis 2028-01-15     # kalan süre kadar (telefonu sıfırlanan müşteri)
```

Çıkan uzun anahtarı müşteriye gönder; Ayna'da yapıştırıp "Aktifleştir"e basar. Her lisans
`lisanslar.csv`'ye eklenir (Excel'de açılır).

- Lisans yalnızca **release APK** için ver: debug sürümü farklı imzalı olduğundan cihaz kodu farklıdır.
- Uygulamayı silip yeniden kurmak cihaz kodunu değiştirmez (aynı anahtar çalışır); fabrika ayarları değiştirir.
- Script, gizli anahtar ile APK'daki açık anahtar (`AcikAnahtar.kt`) eşleşmezse durur. `--yeni-anahtar` yalnızca
  gizli anahtar gerçekten kaybolduysa kullanılır ve **tüm eski lisansları geçersiz kılar**.

Anahtar biçimi `tools/lisans_uret.py` başında anlatılıyor; `app/.../Lisans.kt` ile birebir aynı olmalı
(uyum `LisansTest` ile sınanıyor).

## Gizlilik

Ayna'nın kendi kodu hiçbir sunucuya bağlanmaz, analytics yoktur. Hata günlüğü telefonda kalır (en fazla
~1 MB); müşteri "Hata raporunu paylaş" ile kendisi gönderir. Motorun özgün sürümündeki otomatik log
gönderici, cihaz taklidi, sahte konum ve Telegram'a APK gönderen GitHub workflow'u kaldırıldı
(ayrıntılar: git geçmişi, Aşama 1 ve 3).

## Lisanslar

Ayna'nın motoru Apache 2.0 lisanslı NewBlackbox'tan türetilmiştir (`LICENSE`). Kullanılan açık kaynak
bileşenlerin lisansları uygulamada Hakkında → Açık kaynak lisansları ekranında ve
`app/src/main/assets/acik_kaynak_lisanslari.txt` dosyasında.
