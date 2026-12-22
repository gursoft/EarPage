#!/usr/bin/env bash
# Kitap biçimi testleri için örnek dosyalar üretir (pandoc + calibre) ve Gutenberg'den gerçek kitaplar indirir.
set -u
OUT="${1:-dist/books}"
mkdir -p "$OUT" && cd "$OUT"
cat > src.md <<'MD'
---
title: Rüzgârın Getirdikleri
author: Deniz Ak
lang: tr-TR
---

# Birinci Bölüm

Sabah erkenden kalktı. Yağmur yağacakmış, şemsiyeni almayı unutma dedi annesi.
Çay demlenirken ağabeyi öğretmenine ödevini götürdü; İstanbul'un ılık rüzgârı pencereden giriyordu.

# İkinci Bölüm

Akşam olunca kıyıya indiler. Deniz sakindi ve martılar çığlık çığlığaydı.

# 第三章

吾輩は猫である。名前はまだ無い。どこで生れたかとんと見当がつかぬ。
MD
EXP=$'Sabah erkenden kalktı.\nşemsiyeni almayı unutma\nİstanbul\'un ılık rüzgârı\nmartılar çığlık\n吾輩は猫である。'
pandoc src.md -o ornek.epub
pandoc src.md -o ornek.docx
pandoc src.md -o ornek.odt
pandoc src.md -s -o ornek.html
pandoc src.md -o ornek.rtf -s
pandoc src.md -t plain -o ornek.txt
cp src.md ornek.md
ebook-convert ornek.epub ornek.mobi >/dev/null 2>&1 || echo "mobi üretilemedi"
ebook-convert ornek.epub ornek.azw3 >/dev/null 2>&1 || echo "azw3 üretilemedi"
ebook-convert ornek.epub ornek.fb2 >/dev/null 2>&1 || echo "fb2 üretilemedi"
ebook-convert ornek.epub ornek_calibre.rtf >/dev/null 2>&1 || echo "rtf üretilemedi"
# Türkçe Windows-1254 kodlamalı düz metin
iconv -f utf-8 -t cp1254//TRANSLIT <(head -n 14 src.md | tail -n 7) > ornek_cp1254.txt
printf 'Sabah erkenden kalktı.\nşemsiyeni almayı unutma\n' > ornek_cp1254.txt.expect
for f in ornek.epub ornek.docx ornek.odt ornek.html ornek.rtf ornek.txt ornek.md ornek.mobi ornek.azw3 ornek.fb2 ornek_calibre.rtf; do
  [ -f "$f" ] && printf '%s\n' "$EXP" > "$f.expect"
done
# uzantısız dosya: içerikten biçim algılama
cp ornek.epub uzantisiz && printf '%s\n' "$EXP" > uzantisiz.expect
rm -f src.md
# Gerçek kitaplar (Project Gutenberg, kamu malı)
G=https://www.gutenberg.org/ebooks/1342
curl -sSL -o gutenberg.epub "$G.epub3.images" && printf 'It is a truth universally acknowledged\nPride and Prejudice\n' > gutenberg.epub.expect
curl -sSL -o gutenberg.mobi "$G.kindle.images" && printf 'It is a truth universally acknowledged\n' > gutenberg.mobi.expect
curl -sSL -o gutenberg.azw3 "$G.kf8.images" && printf 'It is a truth universally acknowledged\n' > gutenberg.azw3.expect
curl -sSL -o gutenberg.txt "https://www.gutenberg.org/cache/epub/1342/pg1342.txt" && printf 'It is a truth universally acknowledged\n' > gutenberg.txt.expect
ls -la
