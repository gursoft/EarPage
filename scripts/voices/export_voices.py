#!/usr/bin/env python3
"""EMA Lightning ve Antalia Mini'yi ONNX'e çevirir, PyTorch ile karşılaştırır ve test vektörleri yazar.

Çıktı klasörü (varsayılan dist/voices):
  ema_text.onnx ema_sound.onnx ema_decoder.onnx ema.json
  ant_encoder.onnx ant_prep.onnx ant_gen.onnx ant_vocoder.onnx antalia.json
  cmudict.txt                       (İngilizce Piper sesleri için telaffuz sözlüğü)
  LICENSE-ema.txt NOTICE-antalia.txt LICENSE-antalia.txt
  testvec/...                       (Kotlin birim testi için: giriş, gürültü, beklenen ses)

Uygulamadaki Kotlin hattı (VoiceEngines.kt) buradaki `ema_glue` ve `ant_glue` işlevlerinin birebir karşılığıdır.
"""
import json
import math
import os
import shutil
import struct
import sys
from pathlib import Path

import numpy as np
import onnxruntime as ort
import torch
import torch.nn as nn
import torch.nn.functional as F

OUT = Path(sys.argv[1] if len(sys.argv) > 1 else "dist/voices")
OUT.mkdir(parents=True, exist_ok=True)
TV = OUT / "testvec"
TV.mkdir(exist_ok=True)
OPSET = 17
torch.manual_seed(0)
problems = []


def check(label, a, b, tol):
    a, b = np.asarray(a, dtype=np.float64), np.asarray(b, dtype=np.float64)
    if a.shape != b.shape:
        problems.append(f"{label}: şekil {a.shape} != {b.shape}")
        print(f"✗ {label}: şekil {a.shape} != {b.shape}")
        return
    d = float(np.abs(a - b).max()) if a.size else 0.0
    ok = d <= tol
    print(f"{'✓' if ok else '✗'} {label}: en büyük fark {d:.2e} (sınır {tol:.0e})")
    if not ok:
        problems.append(f"{label}: {d}")


def save_f32(path, arr):
    np.asarray(arr, dtype="<f4").tofile(path)


def export(module, args, path, inputs, outputs, axes):
    module.eval()
    with torch.no_grad():
        torch.onnx.export(module, args, str(path), input_names=inputs, output_names=outputs,
                          dynamic_axes=axes, opset_version=OPSET, do_constant_folding=True, dynamo=False)
    print(f"  {path.name}: {path.stat().st_size / 1e6:.1f} MB")
    so = ort.SessionOptions()
    so.intra_op_num_threads = 2
    return ort.InferenceSession(str(path), so, providers=["CPUExecutionProvider"])


# =============================================================================================== EMA
def ema():
    print("\n=== EMA Lightning ===")
    from huggingface_hub import hf_hub_download
    import ema_lightning.decoder as dec
    from ema_lightning import EMA
    from ema_lightning.model import load_acoustic, masked_group_norm
    from ema_lightning.decoder import load_decoder
    from ema_lightning.frontend import Frontend
    from ema_lightning.chunker import chunk
    from ema_lightning.engine import Engine

    # Upsample CPU'da ONNX'e çevrilemeyen bir çekirdek çağırıyor: düz ConvTranspose1d'ye döndür (aynı sonuç)
    dec.Upsample.forward = lambda self, x, output_size=None: nn.ConvTranspose1d.forward(self, x, output_size)

    model = load_acoustic(hf_hub_download("canberkkkkkk/ema-lightning", "ema.pt"), "cpu")
    decoder = load_decoder(hf_hub_download("canberkkkkkk/ema-lightning", "decoder.pt"), "cpu")
    engine = Engine(model, decoder, "cpu")
    frontend = Frontend(model.vocab)
    K, LAT = len(model.times), model.latent_dim

    class Text(nn.Module):
        def __init__(self, m):
            super().__init__()
            self.m = m

        def forward(self, ids):
            mask = torch.ones_like(ids, dtype=torch.bool)
            h = self.m.text(ids, mask)
            d = self.m.chardur
            mm = mask[:, None].float()
            x = masked_group_norm(F.silu(d.net[0](h.transpose(1, 2) * mm)), d.net[2], mm) * mm
            x = masked_group_norm(F.silu(d.net[4](x)), d.net[6], mm)
            log_d = d.out(x.transpose(1, 2)).squeeze(-1)
            dur = (torch.exp(log_d.clamp(max=6.0)) - 1.0).clamp(min=1e-3)
            return h, dur

    class Sound(nn.Module):
        def __init__(self, m):
            super().__init__()
            self.m = m

        def forward(self, h, dur, cw, wstart, fw, fp, noise):
            mask = torch.ones(cw.shape, dtype=torch.bool)
            fmask = torch.ones(fw.shape, dtype=torch.bool)
            return self.m.sound_stage(h, dur, mask, cw, wstart, fw, fp, fmask, noise)

    class Dec(nn.Module):
        def __init__(self, d):
            super().__init__()
            self.d = d

        def forward(self, z):
            return self.d(z, None)

    L, T = 23, 61
    ids = torch.randint(2, len(model.vocab), (1, L))
    s_text = export(Text(model), (ids,), OUT / "ema_text.onnx", ["ids"], ["h", "dur"],
                    {"ids": {1: "L"}, "h": {1: "L"}, "dur": {1: "L"}})
    with torch.no_grad():
        h_ref, dur_ref = model.text_stage(ids, ids != 0)
    h_o, dur_o = s_text.run(None, {"ids": ids.numpy()})
    check("ema text h", h_o, h_ref, 1e-3)
    check("ema text dur", dur_o, dur_ref, 1e-2)

    # gerçek bir parça ile sound/decoder girişleri
    text = "Bugün hava çok güzel, yarın da yağmur yağacakmış."
    spoken = frontend(text)
    pieces = chunk(spoken, 1.0)
    piece = engine.piece(pieces[0][0], pieces[0][1], 7)
    engine.plan([piece], 1.0)
    noise = engine.noise(piece)[None]
    args = (piece.h[None], piece.dur[None], piece.cw[None], piece.wstart[None], piece.fw[None], piece.fp[None], noise)
    s_sound = export(Sound(model), args, OUT / "ema_sound.onnx",
                     ["h", "dur", "cw", "wstart", "fw", "fp", "noise"], ["latents"],
                     {"h": {1: "L"}, "dur": {1: "L"}, "cw": {1: "L"}, "wstart": {1: "L"}, "fw": {1: "T"},
                      "fp": {1: "T"}, "noise": {2: "T"}, "latents": {1: "T"}})
    with torch.no_grad():
        lat_ref = model.sound_stage(piece.h[None], piece.dur[None], torch.ones(1, piece.letters, dtype=torch.bool),
                                    piece.cw[None], piece.wstart[None], piece.fw[None], piece.fp[None],
                                    torch.ones(1, piece.frames, dtype=torch.bool), noise)
    lat_o = s_sound.run(None, {k: v.numpy() for k, v in zip(["h", "dur", "cw", "wstart", "fw", "fp", "noise"], args)})[0]
    check("ema sound latents", lat_o, lat_ref, 2e-3)

    z = lat_ref.transpose(1, 2).contiguous()
    s_dec = export(Dec(decoder), (z,), OUT / "ema_decoder.onnx", ["z"], ["audio"], {"z": {2: "T"}, "audio": {1: "S"}})
    with torch.no_grad():
        wav_ref = decoder(z, None)
    wav_o = s_dec.run(None, {"z": z.numpy()})[0]
    check("ema decoder audio", wav_o, wav_ref, 2e-3)

    cfg = {"engine": "ema", "version": 1, "vocab": list(model.vocab), "times": model.times, "latentDim": LAT,
           "hop": decoder.hop, "sampleRate": 48000, "maxWordFrames": 250, "maxFrames": 3000,
           "maxLetters": 250, "lettersPerSecond": 18.0, "maxSeconds": 10.0,
           "sentencePause": 0.25, "clausePause": 0.12}
    (OUT / "ema.json").write_text(json.dumps(cfg, ensure_ascii=False))

    # ---- test vektörü: normalize edilmiş metin + gürültü -> beklenen ses (Kotlin hattı aynı sonucu vermeli)
    tv_text = spoken
    glue_wav, noises = ema_glue(cfg, s_text, s_sound, s_dec, tv_text, 1.0, engine=engine)
    # aynı gürültüyle PyTorch'un kendi yolu (parça başına plan/think + tam çözme)
    ref = []
    for i, (p_text, pause) in enumerate(chunk(tv_text, 1.0)):
        pc = engine.piece(p_text, pause, 0)
        engine.plan([pc], 1.0)
        nz = torch.from_numpy(noises[i])[None]
        with torch.no_grad():
            lat = model.sound_stage(pc.h[None], pc.dur[None], torch.ones(1, pc.letters, dtype=torch.bool), pc.cw[None],
                                    pc.wstart[None], pc.fw[None], pc.fp[None], torch.ones(1, pc.frames, dtype=torch.bool), nz)
            ref.append(decoder(lat.transpose(1, 2), None)[0].numpy())
        ref.append(np.zeros(int(round(pause * 48000)), dtype=np.float32))
    check("ema tüm hat (ONNX yapıştırma = PyTorch)", glue_wav, np.concatenate(ref), 5e-3)
    d = TV / "ema"
    d.mkdir(exist_ok=True)
    (d / "text.txt").write_text(tv_text, encoding="utf-8")
    save_f32(d / "noise.bin", np.concatenate([n.ravel() for n in noises]))
    save_f32(d / "expected.bin", glue_wav)
    print("  EMA test metni:", tv_text)

    # lisans
    lic = Path(__import__("ema_lightning").__file__).parent.parent
    for p in lic.glob("ema_lightning-*.dist-info/licenses/*"):
        shutil.copy(p, OUT / f"{p.name}-ema.txt")


def ema_chunk(cfg, text, speed):
    """chunker.chunk ile aynı."""
    import re
    limit = int(min(cfg["maxLetters"], cfg["lettersPerSecond"] * cfg["maxSeconds"] * speed))
    cuts = ((re.compile(r"[.!?]+[\"')]*(?= )"), cfg["sentencePause"]), (re.compile(r"[,;:](?= )"), cfg["clausePause"]),
            (re.compile(r"\S(?= )"), cfg["clausePause"]))
    letter = re.compile(r"[^\W\d_]")
    pieces, rest = [], text.strip()
    while rest:
        cut, pause = len(rest), 0.0
        if len(rest) > limit:
            cut = limit
            for pattern, gap in cuts:
                ends = [m.end() for m in pattern.finditer(rest, 0, limit + 1)]
                if ends:
                    cut, pause = ends[-1], gap
                    break
        piece, rest = rest[:cut].strip(), rest[cut:].strip()
        if letter.search(piece):
            if piece.rstrip("\"')")[-1:] not in (".", "!", "?"):
                piece = piece.rstrip(",;:- ") + "."
            pieces.append((piece, pause))
    if pieces:
        pieces[-1] = (pieces[-1][0], 0.0)
    return pieces


def ema_glue(cfg, s_text, s_sound, s_dec, text, speed, engine=None, noises=None):
    """Kotlin EmaEngine'in Python eşi. noises verilmezse rastgele üretir ve döndürür."""
    stoi = {c: i for i, c in enumerate(cfg["vocab"])}
    K, LAT = len(cfg["times"]), cfg["latentDim"]
    out, made = [], []
    rng = np.random.default_rng(1)
    for pi, (piece, pause) in enumerate(ema_chunk(cfg, text, speed)):
        ids = np.array([[stoi.get(c, 1) for c in piece]], dtype=np.int64)
        starts = [i for i, ch in enumerate(piece) if ch != " " and (i == 0 or piece[i - 1] == " ")] or [0]
        bounds = [0] + starts[1:] + [len(piece)]
        cw, wstart = [], []
        for w in range(len(bounds) - 1):
            cw += [w] * (bounds[w + 1] - bounds[w])
            wstart += [bounds[w]] * (bounds[w + 1] - bounds[w])
        h, dur = s_text.run(None, {"ids": ids})
        dur = dur[0] / speed
        nw = cw[-1] + 1
        counts = np.zeros(nw, dtype=np.float64)
        for i, wi in enumerate(cw):
            counts[wi] += dur[i]
        counts = np.clip(np.round(counts.astype(np.float32)), 1, cfg["maxWordFrames"]).astype(np.int64)
        frames = min(int(counts.sum()), cfg["maxFrames"])
        fw = np.repeat(np.arange(nw), counts)[:frames]
        starts = np.cumsum(counts) - counts
        fp = ((np.arange(frames) - starts[fw]) / counts[fw]).astype(np.float32)
        if noises is not None:
            nz = noises[pi]
        else:
            nz = rng.standard_normal((K, frames, LAT)).astype(np.float32)
        made.append(nz)
        lat = s_sound.run(None, {"h": h, "dur": dur[None].astype(np.float32), "cw": np.array([cw], dtype=np.int64),
                                 "wstart": np.array([wstart], dtype=np.int64), "fw": fw[None].astype(np.int64),
                                 "fp": fp[None], "noise": nz[None]})[0]
        wav = s_dec.run(None, {"z": np.ascontiguousarray(lat.transpose(0, 2, 1))})[0][0]
        out.append(wav.astype(np.float32))
        out.append(np.zeros(int(round(pause * cfg["sampleRate"])), dtype=np.float32))
    return np.concatenate(out) if out else np.zeros(0, np.float32), made


# =========================================================================================== Antalia
def antalia():
    print("\n=== Antalia Mini ===")
    from antalia_mini import Antalia
    from antalia_mini.text import encode, SYMBOLS
    from antalia_mini.api import split_model_text, model_text

    tts = Antalia(device="cpu", warmup=False, eq=False)
    am, voc = tts.acoustic, tts.vocoder
    c = am.c

    class Enc(nn.Module):
        def __init__(self, m):
            super().__init__()
            self.m = m

        def forward(self, ids):
            mask = torch.ones_like(ids, dtype=torch.bool)
            h = self.m.encoder(ids, mask)
            return h, self.m.duration(h, mask)

    class Prep(nn.Module):
        def __init__(self, g):
            super().__init__()
            self.g = g

        def forward(self, cond):
            fm = torch.ones(cond.shape[:2], dtype=torch.bool)
            return self.g.prep_cond(cond, fm), self.g.prep_cond(self.g.null_cond.expand_as(cond), fm)

    class Gen(nn.Module):
        def __init__(self, g):
            super().__init__()
            self.g = g

        def forward(self, x, t, d, ctok):
            return self.g(x, t, d, ctok, torch.ones(x.shape[:2], dtype=torch.bool))

    class VocHead(nn.Module):
        def __init__(self, v):
            super().__init__()
            self.v = v

        def forward(self, mel):
            v = self.v
            x = v.inp(mel)
            x = v.norm0(x.transpose(1, 2)).transpose(1, 2)
            for b in v.blocks:
                x = b(x)
            x = v.head(v.norm1(x.transpose(1, 2))).transpose(1, 2)
            mag, ph = x.chunk(2, 1)
            return torch.exp(mag).clamp(max=1e2), ph

    L = 31
    ids = torch.randint(3, len(SYMBOLS), (1, L))
    s_enc = export(Enc(am), (ids,), OUT / "ant_encoder.onnx", ["ids"], ["h", "logd"],
                   {"ids": {1: "L"}, "h": {1: "L"}, "logd": {1: "L"}})
    with torch.no_grad():
        m = torch.ones_like(ids, dtype=torch.bool)
        h_ref = am.encoder(ids, m)
        ld_ref = am.duration(h_ref, m)
    h_o, ld_o = s_enc.run(None, {"ids": ids.numpy()})
    check("antalia encoder h", h_o, h_ref, 1e-3)
    check("antalia encoder logd", ld_o, ld_ref, 1e-3)

    T = 80
    cond = torch.randn(1, T, c.d_text)
    s_prep = export(Prep(am.generator), (cond,), OUT / "ant_prep.onnx", ["cond"], ["ctok", "cnull"],
                    {"cond": {1: "T"}, "ctok": {1: "N"}, "cnull": {1: "N"}})
    with torch.no_grad():
        fm = torch.ones(1, T, dtype=torch.bool)
        ct_ref = am.generator.prep_cond(cond, fm)
        cn_ref = am.generator.prep_cond(am.generator.null_cond.expand_as(cond), fm)
    ct_o, cn_o = s_prep.run(None, {"cond": cond.numpy()})
    check("antalia prep ctok", ct_o, ct_ref, 1e-3)
    check("antalia prep cnull", cn_o, cn_ref, 1e-3)

    N = T // c.stack
    x = torch.randn(2, N, c.n_mels * c.stack)
    t = torch.tensor([0.25, 0.25])
    d = torch.tensor([0.125, 0.125])
    ctok = torch.cat([ct_ref, cn_ref])
    s_gen = export(Gen(am.generator), (x, t, d, ctok), OUT / "ant_gen.onnx", ["x", "t", "d", "ctok"], ["v"],
                   {"x": {0: "B", 1: "N"}, "t": {0: "B"}, "d": {0: "B"}, "ctok": {0: "B", 1: "N"}, "v": {0: "B", 1: "N"}})
    with torch.no_grad():
        v_ref = am.generator(x, t, d, ctok, torch.ones(2, N, dtype=torch.bool))
    v_o = s_gen.run(None, {"x": x.numpy(), "t": t.numpy(), "d": d.numpy(), "ctok": ctok.numpy()})[0]
    check("antalia generator v", v_o, v_ref, 2e-3)

    mel = torch.randn(1, c.n_mels, 57) * 2 - 6
    s_voc = export(VocHead(voc), (mel,), OUT / "ant_vocoder.onnx", ["mel"], ["mag", "phase"],
                   {"mel": {2: "T"}, "mag": {2: "T"}, "phase": {2: "T"}})
    mag_o, ph_o = s_voc.run(None, {"mel": mel.numpy()})
    with torch.no_grad():
        wav_ref = voc(mel)[0].numpy()
    wav_o = istft(mag_o[0], ph_o[0], voc.c.n_fft, voc.c.hop)
    check("antalia vocoder (ONNX + elle iSTFT)", wav_o, wav_ref, 2e-3)

    o = tts.options
    cfg = {"engine": "antalia", "version": 1, "symbols": list(SYMBOLS), "nMels": c.n_mels, "stack": c.stack,
           "maxDurFrames": c.max_dur_frames, "melMean": c.mel_mean, "melStd": c.mel_std,
           "nFft": voc.c.n_fft, "hop": voc.c.hop, "sampleRate": int(tts.native_rate),
           "steps": int(tts.defaults["steps"]), "cfg": float(tts.defaults["cfg"]),
           "speed": float(tts.defaults.get("speed", 1.0)),
           "temperature": float(o["temperature"] if o["temperature"] is not None else tts.defaults.get("temperature", 1.0)),
           "prefix": o["prefix"], "suffix": o["suffix"], "prefixInitials": o["prefix_initials"],
           "prefixMarginMs": o["prefix_margin_ms"], "suffixMarginMs": o["suffix_margin_ms"],
           "firstStretch": o["first_stretch"], "spaceStretch": o["space_stretch"], "gemStretch": o["gem_stretch"],
           "melSharpen": o["mel_sharpen"], "fadeMs": o["fade_ms"], "gainDb": o["gain_db"],
           "leadMs": o["lead_ms"], "tailMs": o["tail_ms"],
           "curve": o["curve"], "makeupDb": o["makeup_db"] or 0.0}
    (OUT / "antalia.json").write_text(json.dumps(cfg, ensure_ascii=False))
    print("  ayarlar:", json.dumps({k: cfg[k] for k in cfg if k not in ("symbols",)}, ensure_ascii=False))

    # ---- tüm hat: aynı gürültüyle resmi _synth ile karşılaştır
    raw = "Bugün hava çok güzel, yarın da yağmur yağacakmış. Ödevini bitirdin mi?"
    chunks = split_model_text(model_text(raw))
    gen = torch.Generator().manual_seed(5)
    ref = tts._synth(chunks, [gen] * len(chunks), None, None, None) if len(chunks) == 1 else None
    # tek tek (stream gibi): her parça aynı üreteçten sırayla
    gen = torch.Generator().manual_seed(5)
    ref = [tts._synth([ch], [gen], None, None, None)[0] for ch in chunks]
    gen = torch.Generator().manual_seed(5)
    width = c.n_mels * c.stack
    glue, noises = [], []
    for ch in chunks:
        w, nz = ant_glue(cfg, s_enc, s_prep, s_gen, s_voc, ch, cfg["speed"],
                         noise_fn=lambda n: (torch.randn(n, width, generator=gen) * cfg["temperature"]).numpy())
        glue.append(w)
        noises.append(nz)
    for i, (a, b) in enumerate(zip(glue, ref)):
        check(f"antalia tüm hat parça {i} (ONNX yapıştırma = PyTorch)", a, b, 1e-2)
    d = TV / "antalia"
    d.mkdir(exist_ok=True)
    (d / "text.txt").write_text("\n".join(chunks), encoding="utf-8")
    save_f32(d / "noise.bin", np.concatenate([n.ravel() for n in noises]))
    save_f32(d / "expected.bin", np.concatenate(glue))
    (d / "lengths.json").write_text(json.dumps([len(g) for g in glue]))
    print("  Antalia test parçaları:", chunks)

    lic = Path(__import__("antalia_mini").__file__).parent.parent
    for p in lic.glob("antalia_mini-*.dist-info/licenses/*"):
        shutil.copy(p, OUT / f"{p.name}-antalia.txt")


def istft(mag, ph, n_fft, hop):
    """torch.istft(center=True, hann) + sona hop kadar sıfır: Kotlin Istft ile aynı."""
    spec = mag.astype(np.float64) * np.exp(1j * ph.astype(np.float64))  # (F, T)
    T = spec.shape[1]
    win = 0.5 - 0.5 * np.cos(2 * np.pi * np.arange(n_fft) / n_fft)
    total = n_fft + hop * (T - 1)
    y = np.zeros(total)
    wsum = np.zeros(total)
    for t in range(T):
        frame = np.fft.irfft(spec[:, t], n_fft) * win
        y[t * hop:t * hop + n_fft] += frame
        wsum[t * hop:t * hop + n_fft] += win * win
    pad = n_fft // 2
    y, wsum = y[pad:total - pad], wsum[pad:total - pad]
    y = np.where(wsum > 1e-11, y / np.maximum(wsum, 1e-11), 0.0)
    return np.concatenate([y, np.zeros(hop)]).astype(np.float32)


def ant_glue(cfg, s_enc, s_prep, s_gen, s_voc, text, speed, noise_fn):
    """Kotlin AntaliaEngine'in Python eşi; bir parça (normalize edilmiş metin) -> 48 kHz ses."""
    sym = {s: i for i, s in enumerate(cfg["symbols"])}

    def enc(s):
        return [1] + [sym[ch] for ch in s if ch in sym] + [2]

    stack, nm = cfg["stack"], cfg["nMels"]
    pre, suf = cfg["prefix"], cfg["suffix"]
    pi = cfg["prefixInitials"]
    p = pre if pre and (pi is None or text[:1] in pi) else ""
    npre = len(enc(p)) - 2 if p else 0
    nsuf = len(enc(suf)) - 2 if suf else 0
    ids = enc(f"{p}{text}{suf}")
    h, logd = s_enc.run(None, {"ids": np.array([ids], dtype=np.int64)})
    logd = logd[0].astype(np.float32)
    space = sym[" "]
    if cfg["firstStretch"] != 1.0:
        j = 1 + npre
        while j < len(ids) - 1 and ids[j] != space:
            j += 1
        logd[1 + npre:j] += np.float32(math.log(cfg["firstStretch"]))
    if cfg["spaceStretch"] != 1.0:
        logd += (np.array(ids) == space).astype(np.float32) * np.float32(math.log(cfg["spaceStretch"]))
    if cfg["gemStretch"] != 1.0:
        g = np.float32(math.log(cfg["gemStretch"]))
        for j in range(2, len(ids) - 1):
            if ids[j] == ids[j - 1] and ids[j] != space:
                logd[j] += g
            elif ids[j - 1] == space and ids[j] == ids[j - 2]:
                logd[j - 1] += g
    dur = np.clip(np.round(np.exp(logd) / np.float32(speed)), 1, cfg["maxDurFrames"]).astype(np.int64)
    mel_len = (int(dur.sum()) + stack - 1) // stack * stack
    idx = np.minimum(np.repeat(np.arange(len(ids)), dur), len(ids) - 1)
    # torch expand: toplamın ötesindeki (stack dolgusu) kareler son sembolün vektörünü alır
    idx = np.concatenate([idx, np.full(max(0, mel_len - len(idx)), len(ids) - 1)])[:mel_len]
    cond = h[0][idx].astype(np.float32)
    ctok, cnull = s_prep.run(None, {"cond": cond[None]})
    N = mel_len // stack
    x = noise_fn(N).astype(np.float32)[None]
    used = x[0].copy()
    steps, cf = cfg["steps"], cfg["cfg"]
    dt = 1.0 / steps
    for i in range(steps):
        t = np.float32(i * dt)
        dd = np.float32(dt if steps > 1 else 1.0)
        if cf != 1.0:
            v = s_gen.run(None, {"x": np.concatenate([x, x]), "t": np.array([t, t], np.float32),
                                 "d": np.array([dd, dd], np.float32), "ctok": np.concatenate([ctok, cnull])})[0]
            vc, vu = v[:1], v[1:]
            v = vc + np.float32(cf - 1.0) * (vc - vu)
        else:
            v = s_gen.run(None, {"x": x, "t": np.array([t], np.float32), "d": np.array([dd], np.float32), "ctok": ctok})[0]
        x = x + v * np.float32(dt)
    y = x[0].reshape(N * stack, nm)
    if cfg["melSharpen"] != 1.0:
        mu = y.mean(0, keepdims=True)
        y = mu + np.float32(cfg["melSharpen"]) * (y - mu)
    mel = (y * np.float32(cfg["melStd"]) + np.float32(cfg["melMean"])).T[None]
    mag, ph = s_voc.run(None, {"mel": np.ascontiguousarray(mel)})
    hop, sr = cfg["hop"], cfg["sampleRate"]
    wav = istft(mag[0], ph[0], cfg["nFft"], hop)[: mel_len * hop]
    fade = int(cfg["fadeMs"] * sr / 1000)
    if pre or suf:
        cum = np.cumsum(dur)
        a, b, has_pre = int(cum[npre]), int(cum[len(ids) - 2 - nsuf]), bool(p)
        s0 = max(0, a * hop - int(cfg["prefixMarginMs"] * sr / 1000)) if has_pre else 0
        s1 = min(len(wav), b * hop + int(cfg["suffixMarginMs"] * sr / 1000)) if suf else len(wav)
        wav = wav[s0:s1].copy()
        if has_pre and fade and len(wav) > 2 * fade:
            wav[:fade] *= np.linspace(0.0, 1.0, fade, dtype=np.float32)
        if suf and fade and len(wav) > 2 * fade:
            wav[-fade:] *= np.linspace(1.0, 0.0, fade, dtype=np.float32)
    if cfg["gainDb"]:
        wav = wav * np.float32(10 ** (cfg["gainDb"] / 20))
    return wav.astype(np.float32), used



# ========================================================================================== cmudict
def cmudict():
    import cmudict as cd
    words = cd.dict()
    lines = []
    for w in sorted(words):
        if not w.replace("'", "").isalpha():
            continue
        lines.append(w + " " + " ".join(words[w][0]))
    (OUT / "cmudict.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"\ncmudict: {len(lines)} kelime, {(OUT / 'cmudict.txt').stat().st_size / 1e6:.1f} MB")
    lic = Path(cd.__file__).parent
    for p in list(lic.glob("data/LICENSE*")) + list(lic.glob("LICENSE*")):
        shutil.copy(p, OUT / "LICENSE-cmudict.txt")


if __name__ == "__main__":
    ema()
    antalia()
    cmudict()
    print("\n=== Özet ===")
    for p in sorted(OUT.rglob("*")):
        if p.is_file():
            print(f"  {p.relative_to(OUT)}  {p.stat().st_size / 1e6:.2f} MB")
    if problems:
        print("SORUNLAR:", *problems, sep="\n  ")
        sys.exit(1)
