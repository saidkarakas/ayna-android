"""Ayna lisans paneli: telefondan lisans üretmek için tek sayfa.

Giriş şifresi Caddy'de (basic_auth); bu uygulama yalnızca Caddy'nin arkasında, dışarı kapalı çalışır.
Gizli anahtar ve lisanslar.csv /gizli klasöründe (sunucuda /opt/ayna-lisans/gizli).
Anahtar ÜRETMEZ: gizli anahtar yoksa ya da APK'daki açık anahtarla eşleşmiyorsa hiç açılmaz.
"""
import csv
import datetime as dt
import html
import os
import sys
from pathlib import Path
from urllib.parse import quote, urlparse

from cryptography.hazmat.primitives import serialization
from flask import Flask, Response, abort, request

import lisans_uret as lu

GIZLI = Path(os.environ.get("AYNA_GIZLI", "/gizli"))
BEKLENEN_ACIK_ANAHTAR = os.environ["ACIK_ANAHTAR_HEX"]

ANAHTAR = serialization.load_pem_private_key((GIZLI / lu.GIZLI_DOSYA).read_bytes(), password=None)
if lu.acik_anahtar_hex(ANAHTAR) != BEKLENEN_ACIK_ANAHTAR:
    sys.exit("Gizli anahtar, APK'daki açık anahtarla eşleşmiyor: panel açılmadı.")

app = Flask(__name__)
SURESIZ = dt.date(2099, 12, 31)  # Lisans.kt SURESIZ_GUN ile aynı gün

SAYFA = """<!doctype html>
<html lang="tr"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex, nofollow">
<title>Ayna lisans</title>
<style>
:root {{ --mor:#4F46E5; --koyu:#1E1B6B; --turkuaz:#14B8A6; --zemin:#F5F5FB; --kart:#fff; --yazi:#1b1b2f; --soluk:#666a80; --hata:#C62828; }}
@media (prefers-color-scheme: dark) {{ :root {{ --zemin:#11112a; --kart:#1c1c3a; --yazi:#ececf6; --soluk:#a3a6c2; --hata:#ff8a80; }} }}
* {{ box-sizing:border-box; }}
body {{ margin:0; font:16px/1.45 system-ui,sans-serif; background:var(--zemin); color:var(--yazi); }}
header {{ background:var(--koyu); color:#fff; padding:14px 16px; font-weight:600; font-size:18px; }}
main {{ max-width:560px; margin:0 auto; padding:16px; }}
.kart {{ background:var(--kart); border-radius:14px; padding:16px; margin-bottom:16px; box-shadow:0 1px 3px #0002; }}
label {{ display:block; font-size:14px; color:var(--soluk); margin:12px 0 4px; }}
input {{ width:100%; font:inherit; padding:12px; border:1px solid #8884; border-radius:10px; background:transparent; color:inherit; }}
.mono {{ font-family:ui-monospace,Consolas,monospace; letter-spacing:.5px; }}
.satir {{ display:flex; gap:8px; flex-wrap:wrap; }}
.satir button {{ flex:1; }}
button, a.dugme {{ display:inline-block; text-align:center; font:inherit; font-weight:600; padding:12px 14px; border:0; border-radius:10px;
  background:var(--mor); color:#fff; text-decoration:none; cursor:pointer; }}
button.ikincil {{ background:transparent; color:var(--mor); border:1px solid var(--mor); }}
a.whatsapp {{ background:#1FAF5A; }}
.tam {{ width:100%; margin-top:16px; }}
.hata {{ color:var(--hata); font-weight:600; }}
textarea {{ width:100%; font:14px ui-monospace,Consolas,monospace; padding:10px; border-radius:10px; border:1px solid #8884;
  background:transparent; color:inherit; resize:none; word-break:break-all; }}
table {{ width:100%; border-collapse:collapse; font-size:14px; }}
td, th {{ text-align:left; padding:6px 4px; border-bottom:1px solid #8883; vertical-align:top; }}
th {{ color:var(--soluk); font-weight:500; }}
small {{ color:var(--soluk); }}
</style></head>
<body><header>Ayna · Lisans</header><main>
{icerik}
</main></body></html>"""

FORM = """<form method="post" class="kart">
<label for="kod">Cihaz kodu</label>
<input id="kod" name="kod" class="mono" placeholder="XXXX-XXXX-XXXX-XXXX" autocomplete="off" autocapitalize="characters" required value="{kod}">
<label>Süre</label>
<div class="satir">
  <button type="button" class="ikincil" onclick="gun.value=30">30 gün</button>
  <button type="button" class="ikincil" onclick="gun.value=90">90 gün</button>
  <button type="button" class="ikincil" onclick="gun.value=365">1 yıl</button>
  <button type="button" class="ikincil" onclick="bitis.value='2099-12-31'">Süresiz</button>
</div>
<label for="gun">Gün sayısı</label>
<input id="gun" name="gun" type="number" min="0" max="3650" value="{gun}">
<label for="bitis">…ya da belirli bitiş tarihi (doluysa gün sayısı yok sayılır)</label>
<input id="bitis" name="bitis" type="date" value="{bitis}">
<label for="not">Not (müşteri adı vb.)</label>
<input id="not" name="not" maxlength="80" value="{not_}">
{hata}
<button class="tam">Lisans üret</button>
</form>"""

SONUC = """<div class="kart">
<b>Lisans hazır</b><br><small>{kod} · {sure}</small>
<textarea id="anahtar" rows="6" readonly>{anahtar}</textarea>
<div class="satir" style="margin-top:12px">
  <button type="button" onclick="navigator.clipboard.writeText(anahtar.value).then(()=>this.textContent='Kopyalandı ✓')">Kopyala</button>
  <a class="dugme whatsapp" href="https://wa.me/?text={wp}">WhatsApp'ta gönder</a>
</div></div>"""


def son_lisanslar(adet: int = 15) -> str:
    yol = GIZLI / "lisanslar.csv"
    if not yol.exists():
        return ""
    with yol.open(encoding="utf-8-sig", newline="") as f:
        satirlar = list(csv.reader(f, delimiter=";"))[1:][-adet:]
    govde = "".join(
        f"<tr><td class='mono'>{html.escape(s[1])}</td><td>{html.escape(s[2])}</td><td>{html.escape(s[4] if len(s) > 4 else '')}</td></tr>"
        for s in reversed(satirlar))
    return (f"<div class='kart'><b>Son lisanslar</b> · <a href='lisanslar.csv'>tümünü indir (CSV)</a>"
            f"<table><tr><th>Cihaz kodu</th><th>Bitiş</th><th>Not</th></tr>{govde}</table></div>")


def sayfa(form_degerleri: dict, hata: str = "", sonuc: str = "") -> Response:
    d = {k: html.escape(str(v)) for k, v in form_degerleri.items()}
    form = FORM.format(hata=f"<p class='hata'>{html.escape(hata)}</p>" if hata else "", **d)
    yanit = Response(SAYFA.format(icerik=sonuc + form + son_lisanslar()), mimetype="text/html")
    yanit.headers["Cache-Control"] = "no-store"
    return yanit


@app.get("/")
def ana():
    return sayfa({"kod": "", "gun": 365, "bitis": "", "not_": ""})


@app.post("/")
def uret():
    # Başka sitelerden gönderilen formları reddet (tarayıcıdaki kayıtlı şifreyle istek atılamasın)
    kaynak = request.headers.get("Origin")
    if kaynak and urlparse(kaynak).netloc != request.host:
        abort(403)
    f = request.form
    degerler = {"kod": f.get("kod", ""), "gun": f.get("gun", "365"), "bitis": f.get("bitis", ""), "not_": f.get("not", "")[:80]}
    bugun = lu.bugun_utc()
    try:
        kod = lu.cihaz_kodunu_dogrula(degerler["kod"])
        gun = int(degerler["gun"] or 0)
        bitis = lu.bitis_hesapla(bugun, gun, degerler["bitis"] or None)
    except ValueError as e:
        return sayfa(degerler, hata=str(e))
    anahtar = lu.lisans_uret(ANAHTAR, kod, bitis)
    lu.csv_ekle(GIZLI, bugun, kod, bitis, degerler["not_"])
    # 31.12.2099 ve sonrası uygulamada "Süresiz lisans" görünür
    suresiz = bitis >= SURESIZ
    tarih = bitis.strftime("%d.%m.%Y")
    sure = "süresiz" if suresiz else f"bitiş {tarih} ({(bitis - bugun).days} gün)"
    mesaj = (f"Ayna lisans anahtarınız ({'süresiz' if suresiz else tarih + ' tarihine kadar geçerli'}):"
             f"\n\n{anahtar}")
    sonuc = SONUC.format(kod=lu.grupla(kod), sure=sure, anahtar=anahtar, wp=quote(mesaj))
    return sayfa({"kod": "", "gun": 365, "bitis": "", "not_": ""}, sonuc=sonuc)


@app.get("/lisanslar.csv")
def csv_indir():
    yol = GIZLI / "lisanslar.csv"
    if not yol.exists():
        abort(404)
    return Response(yol.read_bytes(), mimetype="text/csv",
                    headers={"Content-Disposition": "attachment; filename=lisanslar.csv", "Cache-Control": "no-store"})
