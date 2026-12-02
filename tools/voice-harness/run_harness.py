# Offline voice-quality harness (chunk 6): real shipped ASR packs + fixture speech ->
# streaming hypotheses -> committed fixture files replayed by :domain VoiceTrackingHarnessTest.
#
# Mirrors SherpaAsr.kt exactly: 16 kHz mono, 100 ms frames, RMS voiced flag (>0.01),
# decode-while-ready, endpoint rules from the vendored Kotlin bindings (2.4/1.4/20),
# bpe.model when the manifest says needsBpe. Models are the production packs downloaded
# from the asr-models-v1 release and sha256-checked against AsrPackManifest.kt — the same
# bytes a device installs.
#
# Usage (Python 3.13/3.14, `pip install sherpa-onnx==2.0.3 numpy soundfile edge-tts` —
# sherpa version equals the vendored .so):
#   1. python tools/voice-harness/make_fixtures.py --lang ru   (then --lang en)
#   2. python tools/voice-harness/run_harness.py --lang ru
# Writes domain/src/test/resources/voice/<lang>_events.tsv (tab: ms, isFinal, voiced, text).
#
# shortcut: fixture speech is neural TTS (edge-tts) with an emulated live reader — per-
# sentence tempo drift (make_fixtures.py) and uneven pauses here; upgrade to real
# recordings when the user provides them (pipeline proof is identical).
# Do NOT add a room-noise floor: gaussian RMS 0.0015 (10x under the voiced gate) broke
# endpointing in 5 of 6 shipped models — whole paragraphs merged into one hypothesis (02.12).

import argparse
import math
import os
import random
import re
import sys
import zipfile

import numpy as np
import sherpa_onnx
import soundfile as sf

sys.stdout.reconfigure(encoding="utf-8")

SR = 16_000
FRAME = 1_600  # 100 ms, as SherpaAsr.FrameSamples
VOICE_RMS = 0.01
# Base sentence pause. 1.3 s passed only with edge-tts's fixed soft tails padding the
# 1.4 s endpoint rule; with live-reader tempo drift that padding varies and boundaries
# merge, so the base sits above the rule (1.7 s was already enough for all 6 models).
GAP_S = 1.7
GAP_JITTER = 0.5
TAIL_S = 4.0  # > SilencePauseMs (3 s) so the trailing auto-pause condition is in the data

REPO = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES_DIR = os.path.join(REPO, "domain", "src", "test", "resources", "voice")
PACKS_DIR = r"C:\TEMP\opencode\voice\packs"
FIXTURES_ROOT = r"C:\TEMP\opencode\voice\fixtures"
RELEASE_URL = (
    "https://github.com/wtfsoftware/teleprompter-pro/releases/download/"
    "asr-models-v1/teleprompter-asr-{lang}.zip"
)


def manifest_entry(lang: str):
    """Read size/sha256/needsBpe for one lang from AsrPackManifest.kt (single source)."""
    src = open(
        os.path.join(
            REPO, "app", "src", "main", "java", "com", "teleprompterpro", "data", "asr",
            "AsrPackManifest.kt",
        ),
        encoding="utf-8",
    ).read()
    m = re.search(
        r'AsrPack\("%s",\s*"[^"]+",\s*([\d_]+)L,\s*"([0-9a-f]{64})",\s*(true|false)\)' % lang,
        src,
    )
    if not m:
        raise SystemExit(f"no manifest entry for {lang}")
    return int(m.group(1).replace("_", "")), m.group(2), m.group(3) == "true"


def ensure_pack(lang: str) -> str:
    size, sha, _ = manifest_entry(lang)
    d = os.path.join(PACKS_DIR, lang)
    if not os.path.isfile(os.path.join(d, "tokens.txt")):
        import hashlib
        import urllib.request

        zip_path = os.path.join(PACKS_DIR, f"{lang}.zip")
        os.makedirs(PACKS_DIR, exist_ok=True)
        print(f"downloading {RELEASE_URL.format(lang=lang)}")
        urllib.request.urlretrieve(RELEASE_URL.format(lang=lang), zip_path)
        digest = hashlib.sha256(open(zip_path, "rb").read()).hexdigest()
        if digest != sha or os.path.getsize(zip_path) != size:
            os.remove(zip_path)
            raise SystemExit(f"sha256/size mismatch for {lang} pack")
        with zipfile.ZipFile(zip_path) as z:
            z.extractall(d)
        print(f"pack {lang} verified sha256={sha[:12]}…")
    return d


def normalize(text: str) -> str:
    """Mirror of domain normalizeForMatch: lower, ё->е, letters/digits, single spaces."""
    out, pending = [], False
    for ch in text.lower().replace("ё", "е"):
        if ch.isalnum():
            if pending and out:
                out.append(" ")
            out.append(ch)
            pending = False
        else:
            pending = True
    return "".join(out)


def similarity(a: str, b: str) -> float:
    if not a and not b:
        return 1.0
    prev = list(range(len(b) + 1))
    for i in range(1, len(a) + 1):
        curr = [i]
        for j in range(1, len(b) + 1):
            curr.append(min(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + (a[i - 1] != b[j - 1])))
        prev = curr
    return 1.0 - prev[len(b)] / max(len(a), len(b))


def trim_edges(data: np.ndarray, pad_s: float = 0.05) -> np.ndarray:
    """Cut leading/trailing silence at the tracker's own voiced gate (SherpaAsr RMS 0.01):
    edge-tts pads each clip and its sub-gate soft tails would count as silence in the
    fixture, inflating inter-sentence gaps past SilencePauseMs (3 s) that a reader never makes."""
    gate = VOICE_RMS
    rms = lambda x: math.sqrt(float(np.dot(x, x)) / len(x))
    step = int(0.01 * SR)  # 10 ms blocks
    start = 0
    while start + step < len(data) and rms(data[start : start + step]) <= gate:
        start += step
    end = len(data)
    while end - step > start and rms(data[end - step : end]) <= gate:
        end -= step
    pad = int(pad_s * SR)
    return data[max(0, start - pad) : min(len(data), end + pad)]


def assemble_stream(lang: str):
    rng = random.Random(f"live-reader-{lang}")
    d = os.path.join(FIXTURES_ROOT, lang)
    parts = []
    for f in sorted(os.listdir(d)):
        if not f.endswith(".mp3"):
            continue
        data, rate = sf.read(os.path.join(d, f), dtype="float32", always_2d=True)
        data = data.mean(axis=1)
        if rate != SR:  # edge-tts 24 kHz -> 16 kHz (voice band <8 kHz)
            x = np.linspace(0, len(data) - 1, int(round(len(data) * SR / rate)))
            data = np.interp(x, np.arange(len(data)), data).astype(np.float32)
        parts.append(trim_edges(data))
        # Uneven pauses of a live reader: base gap + 0..GAP_JITTER, jitter only upward so the
        # endpoint rule (1.4 s trailing silence) keeps firing per sentence; max 2.2 s < 3 s.
        parts.append(np.zeros(int((GAP_S + rng.uniform(0.0, GAP_JITTER)) * SR), np.float32))
    parts.append(np.zeros(int(TAIL_S * SR), np.float32))
    return np.concatenate(parts)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--lang", choices=["ru", "en", "es", "fr", "de", "zh"], required=True)
    args = ap.parse_args()

    _, _, needs_bpe = manifest_entry(args.lang)
    d = ensure_pack(args.lang)
    rec = sherpa_onnx.OnlineRecognizer.from_transducer(
        tokens=os.path.join(d, "tokens.txt"),
        encoder=os.path.join(d, "encoder.onnx"),
        decoder=os.path.join(d, "decoder.onnx"),
        joiner=os.path.join(d, "joiner.onnx"),
        bpe_vocab=os.path.join(d, "bpe.model") if needs_bpe else "",
        # C++ selects the BPE tokenizer from bpe_vocab itself (probe: RU output identical
        # with modeling_unit ''/'bpe'); "bpe" here states the intent explicitly.
        modeling_unit="bpe" if needs_bpe else "cjkchar",
        num_threads=2,
        sample_rate=SR,
        feature_dim=80,
        enable_endpoint_detection=True,
        rule1_min_trailing_silence=2.4,
        rule2_min_trailing_silence=1.4,  # Kotlin bindings default, not Python's 1.2
        rule3_min_utterance_length=20.0,
    )
    stream = rec.create_stream()
    audio = assemble_stream(args.lang)

    events = []  # (ms, isFinal, voiced, text), deduped on (text, voiced) flips + finals
    prev_text, prev_voiced = None, None
    finals = []
    for i in range(0, len(audio) - FRAME + 1, FRAME):
        frame = audio[i : i + FRAME]
        voiced = math.sqrt(float(np.dot(frame, frame)) / len(frame)) > VOICE_RMS
        stream.accept_waveform(SR, frame)
        while rec.is_ready(stream):
            rec.decode_stream(stream)
        text = str(rec.get_result(stream)).strip()
        is_final = rec.is_endpoint(stream)
        if is_final:
            finals.append(text)
            rec.reset(stream)
        if is_final or text != prev_text or voiced != prev_voiced:
            events.append((i // FRAME * 100 + 100, is_final, voiced, text))
            prev_text, prev_voiced = text, voiced

    out = os.path.join(RES_DIR, f"{args.lang}_events.tsv")
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        for ms, is_final, voiced, text in events:
            f.write(f"{ms}\t{1 if is_final else 0}\t{1 if voiced else 0}\t{text}\n")

    segments = [
        s.strip()
        for s in open(os.path.join(RES_DIR, f"{args.lang}_segments.txt"), encoding="utf-8")
        if s.strip()
    ]
    print(f"events={len(events)} finals={len(finals)} out={out}")
    ok = 0
    for seg, fin in zip(segments, finals):
        s = similarity(normalize(seg), normalize(fin))
        ok += s >= 0.55
        print(f"  sim={s:.2f} | {seg}\n       -> {fin}")
    print(f"SEGMENTS={len(segments)} MATCHED_AT_55={ok}")


if __name__ == "__main__":
    main()
