#!/usr/bin/env python3
"""Ayna lisans anahtarı üretici. Sadece senin bilgisayarında çalışır.

Kullanım:
    python lisans_uret.py XXXX-XXXX-XXXX-XXXX                 # 365 gün
    python lisans_uret.py XXXX-XXXX-XXXX-XXXX --gun 30        # 30 gün
    python lisans_uret.py XXXX-XXXX-XXXX-XXXX --bitis 2028-01-15
    python lisans_uret.py XXXX-XXXX-XXXX-XXXX --not "Ahmet Y."
    python lisans_uret.py                                     # sadece anahtar çiftini hazırla

İlk çalıştırmada anahtar çifti üretir:
  - gizli anahtar  -> gizli klasör (varsayılan: Belgeler\\ayna-gizli, AYNA_GIZLI ile ya da --gizli ile değişir)
  - açık anahtar   -> app/src/main/java/com/karakas/ayna/AcikAnahtar.kt (APK'ya girer)
Her lisans gizli klasördeki lisanslar.csv'ye eklenir.

Anahtar biçimi (Ayna'daki Lisans.kt ile aynı olmalı):
  1 bayt sürüm | 10 bayt cihaz kodu | 2 bayt bitiş günü (1970'ten beri, UTC) | ECDSA P-256 imzası (DER)
  hepsi Crockford Base32, 4'erli gruplar.
"""
import argparse
import csv
import datetime as dt
import os
import re
import sys
from pathlib import Path

from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

ALFABE = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"  # I, L, O, U yok: karışmasın
SURUM = 1
GIZLI_DOSYA = "ayna-lisans-gizli-anahtar.pem"
REPO = Path(__file__).resolve().parent.parent
ACIK_ANAHTAR_KT = REPO / "app" / "src" / "main" / "java" / "com" / "karakas" / "ayna" / "AcikAnahtar.kt"
VARSAYILAN_GIZLI = Path(os.environ.get("AYNA_GIZLI") or Path.home() / "Documents" / "ayna-gizli")


def temizle(metin: str) -> str:
    return re.sub(r"[^0-9A-Z]", "", metin.upper()).translate(str.maketrans("OIL", "011"))


def b32_yaz(veri: bytes) -> str:
    bitler = "".join(f"{b:08b}" for b in veri)
    bitler += "0" * (-len(bitler) % 5)
    return "".join(ALFABE[int(bitler[i:i + 5], 2)] for i in range(0, len(bitler), 5))


def b32_coz(metin: str) -> bytes:
    bitler = "".join(f"{ALFABE.index(c):05b}" for c in metin)
    return bytes(int(bitler[i:i + 8], 2) for i in range(0, len(bitler) - 7, 8))


def grupla(metin: str) -> str:
    return "-".join(metin[i:i + 4] for i in range(0, len(metin), 4))


def gun_sayisi(tarih: dt.date) -> int:
    return (tarih - dt.date(1970, 1, 1)).days


def acik_anahtar_hex(anahtar) -> str:
    return anahtar.public_key().public_bytes(
        serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo).hex()


def kt_deki_anahtar() -> str | None:
    if not ACIK_ANAHTAR_KT.exists():
        return None
    m = re.search(r'ACIK_ANAHTAR_HEX = "([0-9a-f]+)"', ACIK_ANAHTAR_KT.read_text(encoding="utf-8"))
    return m.group(1) if m else None


def kt_yaz(hex_: str) -> None:
    ACIK_ANAHTAR_KT.write_text(
        "package com.karakas.ayna\n\n"
        "// tools/lisans_uret.py üretti. Elle değiştirme: lisansları doğrulayan açık anahtar.\n"
        "// Gizli eşi yalnızca lisans üreten bilgisayarda durur; bu değişirse eski lisansların hepsi geçersiz olur.\n"
        f'const val ACIK_ANAHTAR_HEX = "{hex_}"\n', encoding="utf-8")


def gizli_anahtar(klasor: Path, yeni: bool):
    pem = klasor / GIZLI_DOSYA
    if pem.exists():
        anahtar = serialization.load_pem_private_key(pem.read_bytes(), password=None)
        kt = kt_deki_anahtar()
        if kt is not None and kt != acik_anahtar_hex(anahtar):
            sys.exit("HATA: Gizli anahtar, APK'daki açık anahtarla (AcikAnahtar.kt) eşleşmiyor. "
                     "Yanlış klasör ya da yanlış repo olabilir. Bu anahtarla üretilen lisanslar çalışmaz.")
        return anahtar
    if kt_deki_anahtar() is not None and not yeni:
        sys.exit(f"HATA: {pem} bulunamadı, ama APK'da zaten bir açık anahtar var.\n"
                 "Gizli anahtarı yanlış klasörde arıyor olabilirim: --gizli ile doğru klasörü ver.\n"
                 "Gerçekten yeni anahtar istiyorsan --yeni-anahtar ekle (ESKİ LİSANSLARIN HEPSİ GEÇERSİZ OLUR).")
    anahtar = ec.generate_private_key(ec.SECP256R1())
    klasor.mkdir(parents=True, exist_ok=True)
    pem.write_bytes(anahtar.private_bytes(
        serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))
    kt_yaz(acik_anahtar_hex(anahtar))
    print(f"Yeni anahtar çifti üretildi.\n  Gizli: {pem}\n  Açık : {ACIK_ANAHTAR_KT}")
    print("ÖNEMLİ: Gizli anahtarı en az iki yere yedekle (USB bellek + şifreli bulut). "
          "Kaybolursa yeni lisans üretemezsin. APK'yı yeniden derlemeyi unutma.\n")
    return anahtar


def lisans_uret(anahtar, cihaz_kodu: str, bitis: dt.date) -> str:
    yuk = bytes([SURUM]) + b32_coz(cihaz_kodu) + gun_sayisi(bitis).to_bytes(2, "big")
    imza = anahtar.sign(yuk, ec.ECDSA(hashes.SHA256()))
    try:  # kendi ürettiğimizi doğrula: biçim hatası müşteriye gitmesin
        anahtar.public_key().verify(imza, yuk, ec.ECDSA(hashes.SHA256()))
    except InvalidSignature:
        sys.exit("HATA: Üretilen imza doğrulanamadı.")
    return grupla(b32_yaz(yuk + imza))


def bugun_utc() -> dt.date:
    return dt.datetime.now(dt.timezone.utc).date()


def cihaz_kodunu_dogrula(girdi: str) -> str:
    """Temizlenmiş 16 karakterlik kodu döner; geçersizse ValueError."""
    kod = temizle(girdi)
    if len(kod) != 16 or any(c not in ALFABE for c in kod):
        raise ValueError(f"Cihaz kodu geçersiz: {girdi!r}. 16 karakter olmalı (XXXX-XXXX-XXXX-XXXX).")
    if kod == "X" * 16:
        raise ValueError("Örnekteki XXXX-XXXX-XXXX-XXXX yerine müşterinin Ayna'da gördüğü cihaz kodunu yaz.")
    return kod


def bitis_hesapla(bugun: dt.date, gun: int | None, bitis: str | None) -> dt.date:
    """--bitis verildiyse o tarih, yoksa bugün + gun. Geçersizse ValueError."""
    try:
        sonuc = dt.date.fromisoformat(bitis) if bitis else bugun + dt.timedelta(days=gun if gun is not None else 365)
    except ValueError:
        raise ValueError(f"Tarih YYYY-AA-GG biçiminde olmalı: {bitis!r}") from None
    if sonuc < bugun:
        raise ValueError(f"Bitiş tarihi geçmişte: {sonuc}")
    if gun_sayisi(sonuc) > 0xFFFF:
        raise ValueError("Bitiş tarihi çok ileri.")
    return sonuc


def csv_ekle(klasor: Path, bugun: dt.date, kod: str, bitis: dt.date, not_: str) -> Path:
    csv_yolu = klasor / "lisanslar.csv"
    yeni_dosya = not csv_yolu.exists()
    with csv_yolu.open("a", newline="", encoding="utf-8-sig") as f:
        w = csv.writer(f, delimiter=";")  # Türkçe Excel ; bekler
        if yeni_dosya:
            w.writerow(["uretim_tarihi", "cihaz_kodu", "bitis", "gun", "not"])
        w.writerow([bugun.isoformat(), grupla(kod), bitis.isoformat(), (bitis - bugun).days, not_])
    return csv_yolu


def main() -> None:
    p = argparse.ArgumentParser(description="Ayna lisans anahtarı üretir.")
    p.add_argument("cihaz_kodu", nargs="?", help="Müşterinin Ayna'da gördüğü kod: XXXX-XXXX-XXXX-XXXX")
    sure = p.add_mutually_exclusive_group()
    sure.add_argument("--gun", type=int, default=365, help="Bugünden itibaren kaç gün (varsayılan 365)")
    sure.add_argument("--bitis", help="Belirli bitiş tarihi, YYYY-AA-GG (son gün dahil)")
    p.add_argument("--not", dest="not_", default="", help="lisanslar.csv'ye not (ör. müşteri adı)")
    p.add_argument("--gizli", type=Path, default=VARSAYILAN_GIZLI, help=f"Gizli anahtar klasörü (varsayılan {VARSAYILAN_GIZLI})")
    p.add_argument("--yeni-anahtar", action="store_true", help="Yeni anahtar çifti üretmeye izin ver (eski lisanslar geçersiz olur)")
    a = p.parse_args()

    if a.cihaz_kodu is None:
        gizli_anahtar(a.gizli, a.yeni_anahtar)
        print(f"Anahtar çifti hazır: {a.gizli / GIZLI_DOSYA}")
        return

    bugun = bugun_utc()
    try:
        kod = cihaz_kodunu_dogrula(a.cihaz_kodu)
        bitis = bitis_hesapla(bugun, a.gun, a.bitis)
    except ValueError as e:
        sys.exit(f"HATA: {e}")

    anahtar = gizli_anahtar(a.gizli, a.yeni_anahtar)
    lisans = lisans_uret(anahtar, kod, bitis)
    csv_yolu = csv_ekle(a.gizli, bugun, kod, bitis, a.not_)

    print(f"Cihaz kodu : {grupla(kod)}")
    print(f"Bitiş      : {bitis.strftime('%d.%m.%Y')} ({(bitis - bugun).days} gün)")
    print(f"Kayıt      : {csv_yolu}")
    print("\nLisans anahtarı (müşteriye bunu gönder):\n")
    print(lisans)


if __name__ == "__main__":
    main()
