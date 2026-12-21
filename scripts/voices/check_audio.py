#!/usr/bin/env python3
"""Kotlin hattının ürettiği sesleri Whisper ile yazıya döker ve beklenen metinle karşılaştırır;
Türkçe/İngilizce G2P çıktısını espeak-ng ile yan yana yazar."""
import difflib
import re
import subprocess
import sys
from pathlib import Path

out = Path(sys.argv[1])
from faster_whisper import WhisperModel

model = WhisperModel("small", device="cpu", compute_type="int8")


def norm(s):
    s = s.replace("İ", "i").replace("I", "ı").lower()
    return re.sub(r"[^\wçğıöşü ]", " ", s).split()


def score(a, b):
    return difflib.SequenceMatcher(None, norm(a), norm(b)).ratio()


texts = {"tr": (out / "texts_tr.txt").read_text().splitlines(), "en": (out / "texts_en.txt").read_text().splitlines()}
rows = []
for wav in sorted(out.glob("*.wav")):
    lang = "en" if "_en_" in wav.name else "tr"
    i = int(wav.stem.split("_")[-1])
    segs, _ = model.transcribe(str(wav), language=lang, beam_size=5)
    heard = " ".join(s.text.strip() for s in segs)
    want = texts[lang][i]
    sc = score(heard, want)
    rows.append((wav.stem, sc))
    print(f"{'✓' if sc >= 0.6 else '✗'} {wav.stem}: benzerlik {sc:.2f}\n    beklenen: {want}\n    duyulan : {heard}")

print("\n=== G2P ve espeak-ng ===")
for lang, voice in (("tr", "tr"), ("en", "en-us")):
    mine = (out / f"g2p_{lang}.txt").read_text().splitlines()
    for t, m in zip(texts[lang], mine):
        es = subprocess.run(["espeak-ng", "-v", voice, "-q", "--ipa=3", t], capture_output=True, text=True).stdout
        es = " ".join(es.replace("_", "").split())
        print(f"  metin : {t}\n  bizim : {m}\n  espeak: {es}\n  benzerlik: {difflib.SequenceMatcher(None, m, es).ratio():.2f}\n")

avg = {k: sum(s for n, s in rows if n.startswith(k)) / max(1, sum(1 for n, _ in rows if n.startswith(k))) for k in ("ema", "antalia", "piper_tr", "piper_en")}
print("ORTALAMA:", {k: round(v, 2) for k, v in avg.items()})
