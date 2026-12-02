# Regenerates voice-quality fixtures: one mp3 per script segment via edge-tts neural
# voices (segment list = domain/src/test/resources/voice/<lang>_segments.txt, the single
# source of truth shared with the Kotlin replay test).
#
#   python tools/voice-harness/make_fixtures.py --lang ru   (pip install edge-tts)
#
# Why neural and not local SAPI voices: Windows "Microsoft Irina" (SAPI5 HMM) decoded to
# pure hallucination by the shipped small RU zipformer (both int8 and fp32, official test
# wavs from the model author decode perfectly) — old SAPI output is not a fair proxy for a
# human reader. edge-tts neural speech is the closest fixture to real speech we can
# generate offline of a device.
# shortcut: synthesized speech with an emulated live reader (per-sentence tempo drift here,
# uneven pauses at assembly in run_harness.py) — replace with real recordings
# when the user provides them; the pipeline proof is identical.

import argparse
import asyncio
import os
import random
import sys

sys.stdout.reconfigure(encoding="utf-8")

REPO = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES_DIR = os.path.join(REPO, "domain", "src", "test", "resources", "voice")
VOICES = {
    "ru": "ru-RU-SvetlanaNeural",
    "en": "en-US-AriaNeural",
    "es": "es-ES-AlvaroNeural",
    "fr": "fr-FR-YvetteNeural",
    "de": "de-DE-TanjaNeural",
    "zh": "zh-CN-XiaoxiaoNeural",
}


async def speak_all(lang: str, segments):
    import asyncio
    import edge_tts

    rng = random.Random(f"live-reader-{lang}")  # seeded: regeneration reproduces the take
    out_dir = rf"C:\TEMP\opencode\voice\fixtures\{lang}"
    os.makedirs(out_dir, exist_ok=True)
    for i, seg in enumerate(segments, 1):
        path = os.path.join(out_dir, f"{i:03d}.mp3")
        rate = rng.randint(-12, 8)  # live-reader tempo drift sentence to sentence
        # edge-tts intermittently closes before audio (rate limiting); retry with backoff.
        for attempt in range(5):
            try:
                await edge_tts.Communicate(seg, VOICES[lang], rate=f"{rate:+d}%").save(path)
                break
            except Exception:
                if attempt == 4:
                    raise
                await asyncio.sleep(2 * (attempt + 1))
    return len(segments), out_dir


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--lang", required=True, choices=sorted(VOICES))
    args = ap.parse_args()
    segments = [s.strip() for s in open(os.path.join(RES_DIR, f"{args.lang}_segments.txt"), encoding="utf-8") if s.strip()]
    n, d = asyncio.run(speak_all(args.lang, segments))
    print(f"FIXTURES={n} DIR={d} LANG={args.lang}")


if __name__ == "__main__":
    main()
