"""QR-код для номеров гостиницы.
Установка: pip install qrcode[pil]
Пример:   python tools/make_qr.py https://kmv.example.ru/?hotel=grand "Гостиница Гранд"
"""
import sys
import qrcode

url = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8000/"
name = sys.argv[2] if len(sys.argv) > 2 else "kmv-guest"
out = "qr-" + "".join(c if c.isalnum() else "-" for c in name.lower()) + ".png"
qrcode.make(url, box_size=12, border=3).save(out)
print("Готово:", out, "->", url)
