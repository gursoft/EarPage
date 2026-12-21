#!/usr/bin/env bash
# Piper katalog adreslerini doğrular ve espeak-ng'nin Türkçe/İngilizce IPA çıktısını yazdırır
# (uygulamadaki kural tabanlı G2P bu çıktıya göre ayarlanır).
set -u
BASE=https://huggingface.co/rhasspy/piper-voices/resolve/main
for v in tr/tr_TR/dfki/medium/tr_TR-dfki-medium tr/tr_TR/fahrettin/medium/tr_TR-fahrettin-medium \
         tr/tr_TR/fettah/medium/tr_TR-fettah-medium en/en_US/lessac/medium/en_US-lessac-medium \
         en/en_US/amy/medium/en_US-amy-medium en/en_US/ryan/medium/en_US-ryan-medium \
         en/en_GB/alba/medium/en_GB-alba-medium; do
  for ext in onnx onnx.json; do
    code=$(curl -s -o /dev/null -w '%{http_code}' -L -r 0-0 "$BASE/$v.$ext")
    len=$(curl -sIL "$BASE/$v.$ext" | grep -i '^content-length' | tail -1 | tr -d '\r' | awk '{print $2}')
    echo "PIPER $v.$ext -> $code len=$len"
  done
done
curl -sL "$BASE/tr/tr_TR/dfki/medium/tr_TR-dfki-medium.onnx.json" -o /tmp/tr.json
curl -sL "$BASE/en/en_US/lessac/medium/en_US-lessac-medium.onnx.json" -o /tmp/en.json
python3 - <<'PY'
import json
for f in ("/tmp/tr.json", "/tmp/en.json"):
    j = json.load(open(f))
    print(f, "espeak:", j.get("espeak"), "audio:", j.get("audio"), "inference:", j.get("inference"))
    print("  keys:", " ".join(sorted(j["phoneme_id_map"].keys())))
PY
TR="Merhaba, bugün hava çok güzel. Kitabın ilk sayfasını okudum ve çok beğendim! Yağmur yağacakmış. Öğretmenimiz ağabeyime değerli bir hediye verdi. Ilık çay, şeker, cümle, jeton, kahve, lale, kol, göl, kağıt, rüzgâr, hikâye, saat, ayakkabı, Türkiye, İstanbul, değil mi? yüz kırk iki."
EN="Hello, this is a test. The quick brown fox jumps over the lazy dog. I read the book yesterday and thought it was wonderful! Where are you going?"
echo "TR_IPA: $(espeak-ng -v tr -q --ipa=1 "$TR")"
echo "EN_IPA: $(espeak-ng -v en-us -q --ipa=1 "$EN")"
for w in merhaba kitap kedi gelmek gül kâr kalem lale göl kol ağaç dağ değil öğle yağmur saat cam çam jeton şeker ılık bugün güzel okudum geliyorum anlamıyorum; do
  printf "W %s => %s\n" "$w" "$(espeak-ng -v tr -q --ipa=1 "$w")"
done
for w in hello world reading wonderful nation butter water thought yesterday; do
  printf "E %s => %s\n" "$w" "$(espeak-ng -v en-us -q --ipa=1 "$w")"
done
