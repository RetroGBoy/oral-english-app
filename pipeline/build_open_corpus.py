#!/usr/bin/env python3
"""Build the v2.0 open-corpus content pack from real, redistributable English corpora.

Inputs (see content/OPEN_SOURCES.md for URLs, licenses and checksums):
  - Tatoeba CC0 English sentences, English/Chinese sentence exports, translation links,
    tags, and per-clip audio license ledger
  - LibriSpeech dev-clean (OpenSLR 12, CC BY 4.0) transcripts + FLAC recordings
  - CMU Pronouncing Dictionary (BSD-3-Clause)
  - wordfreq (Apache-2.0) only as a frequency-based difficulty estimator

Everything emitted under content/ has explicit provenance (origin/source_id/license/
attribution/review_status/ai_generated_flag) and is verified by SHA-256 in the app.
No raw corpus dump is committed: only the curated, screened, packaged assets.
"""
from __future__ import annotations

import argparse
import bz2
import collections
import concurrent.futures
import csv
import hashlib
import json
import math
import os
import random
import re
import shutil
import subprocess
import sys

import numpy as np
import soundfile as sf
from wordfreq import zipf_frequency

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
VERSION = "2.0"
AUDIO_DIR = os.path.join(ROOT, "content", "audio", f"v{VERSION}")
TATOEBA_AUDIO_URL = "https://tatoeba.org/audio/download/{}"

# Safe, permissive licenses only. NC/ND/SA and "Tatoeba-only" audio are excluded.
ALLOWED_AUDIO_LICENSES = {"CC BY 4.0", "CC0 1.0", "Public domain"}
TATOEBA_TEXT_LICENSE = "CC-BY-2.0-FR"  # Chinese translations on Tatoeba require attribution

CLEAN_TEXT = re.compile(r"^[A-Za-z0-9 ,.'?!;:()\"\-/]+$")
CJK = re.compile(r"[\u4e00-\u9fff]")
WORD = re.compile(r"[A-Za-z]+(?:'[A-Za-z]+)?")

FUNCTION_WORDS = {
    "a", "an", "the", "i", "you", "he", "she", "it", "we", "they", "me", "him", "her", "us", "them",
    "my", "your", "his", "its", "our", "their", "this", "that", "these", "those", "is", "am", "are",
    "was", "were", "be", "been", "being", "do", "does", "did", "have", "has", "had", "will", "would",
    "can", "could", "should", "may", "might", "must", "to", "of", "in", "on", "at", "for", "with",
    "by", "from", "up", "down", "out", "off", "over", "under", "and", "but", "or", "so", "if", "as",
    "than", "then", "there", "here", "not", "no", "yes", "too", "very", "just", "about", "into",
}
FORBIDDEN_WORDS = {
    "fuck", "shit", "bitch", "asshole", "bastard", "damn", "porn", "sex", "nude", "naked",
    "kill", "murder", "suicide", "bomb", "terrorist", "racist", "nazi", "slur", "drug",
}
EXCLUDED_TAGS = {"voanews.com", "by VOAnews", "VOA", "quote", "proverb", "song lyrics"}

DOMAIN_KEYWORDS = {
    "travel": {"travel", "trip", "flight", "airport", "train", "station", "bus", "ticket", "hotel",
               "map", "direction", "passport", "luggage", "vacation", "holiday", "journey", "abroad",
               "platform", "destination", "suitcase", "tour", "sightseeing", "customs"},
    "daily": {"morning", "evening", "breakfast", "dinner", "lunch", "routine", "sleep", "wake",
              "clean", "wash", "home", "house", "room", "clock", "today", "tomorrow", "yesterday",
              "weekend", "everyday", "chores", "laundry", "shopping", "market", "grocery"},
    "work": {"work", "job", "office", "meeting", "boss", "colleague", "project", "deadline", "email",
             "report", "client", "interview", "salary", "career", "company", "business", "team",
             "presentation", "task", "manager", "schedule"},
    "study": {"study", "learn", "school", "class", "teacher", "student", "book", "read", "write",
              "exam", "test", "homework", "lesson", "language", "english", "word", "question",
              "university", "college", "course", "library", "research"},
    "social": {"friend", "family", "mother", "father", "sister", "brother", "party", "invite",
               "birthday", "wedding", "neighbor", "conversation", "talk", "speak", "call", "visit",
               "dinner", "together", "happy", "sorry", "thank", "welcome", "please"},
    "health": {"health", "doctor", "hospital", "medicine", "sick", "cold", "fever", "pain", "exercise",
               "gym", "run", "walk", "sleep", "rest", "diet", "food", "eat", "drink", "water",
               "allergy", "appointment", "clinic", "breathe", "tired"},
    "food": {"restaurant", "menu", "coffee", "tea", "bread", "rice", "chicken", "fish", "vegetable",
             "cook", "recipe", "bake", "order", "bill", "taste", "delicious", "breakfast", "cafe"},
    "shopping": {"buy", "price", "cost", "pay", "cash", "card", "store", "shop", "sale", "discount",
                 "size", "fit", "return", "refund", "receipt", "cheap", "expensive", "try on"},
    "weather": {"weather", "rain", "snow", "sun", "sunny", "cloud", "wind", "cold", "warm", "hot",
                "umbrella", "forecast", "temperature", "storm", "sky", "season"},
    "tech": {"phone", "computer", "internet", "website", "app", "email", "message", "screen",
             "password", "wifi", "charge", "battery", "camera", "photo", "software", "data", "online"},
}
DOMAINS = list(DOMAIN_KEYWORDS) + ["general"]
UI_DOMAINS = ["全部"] + DOMAINS

# ARPABET phonemes that commonly need targeted articulation cues for Chinese learners.
ARTICULATION_CUES = {
    "TH": "咬舌清音 /θ/：舌尖轻放在上下齿之间送气，不要读成 /s/。",
    "DH": "咬舌浊音 /ð/：舌尖轻触上齿并振动声带，不要读成 /z/。",
    "V": "唇齿音 /v/：上齿轻咬下唇并振动声带，不要读成 /w/。",
    "R": "卷舌近音 /r/：舌尖向后卷起但不碰上颚，不要读成 /l/。",
    "L": "舌边音 /l/：舌尖抵住上齿龈，尾音不要含糊吞掉。",
    "NG": "后鼻音 /ŋ/：舌根抬起、气流从鼻腔出，不要多加 /g/。",
    "SH": "卷舌擦音 /ʃ/：双唇略收圆、舌面贴近硬腭，不要读成 /s/。",
    "ZH": "浊卷舌擦音 /ʒ/：与 /ʃ/ 口型相同但声带振动。",
    "AE": "前低元音 /æ/：口张大、舌位靠前，和 /e/ 区分开。",
    "EH": "前中元音 /e/：开口小于 /æ/，下巴放松。",
    "IH": "短元音 /ɪ/：短促放松，不要拖成长音 /iː/。",
    "IY": "长元音 /iː/：舌位高前、肌肉略紧张，保持长度。",
    "UW": "长元音 /uː/：双唇收圆前突，保持长度。",
    "UH": "短元音 /ʊ/：短促收圆，不要拖成长音 /uː/。",
    "AO": "后圆唇元音 /ɔː/：口圆而张开，舌位靠后。",
    "ER": "儿化元音 /ɜːr/：舌位居中并卷舌，不要漏掉卷舌。",
}
ARPA_TO_IPA = {
    "AA": "ɑ", "AE": "æ", "AH": "ə", "AO": "ɔ", "AW": "aʊ", "AY": "aɪ", "B": "b", "CH": "tʃ",
    "D": "d", "DH": "ð", "EH": "e", "ER": "ɜr", "EY": "eɪ", "F": "f", "G": "g", "HH": "h",
    "IH": "ɪ", "IY": "i", "JH": "dʒ", "K": "k", "L": "l", "M": "m", "N": "n", "NG": "ŋ",
    "OW": "oʊ", "OY": "ɔɪ", "P": "p", "R": "r", "S": "s", "SH": "ʃ", "T": "t", "TH": "θ",
    "UH": "ʊ", "UW": "u", "V": "v", "W": "w", "Y": "j", "Z": "z", "ZH": "ʒ",
}


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def read_tsv(path: str):
    with bz2.open(path, "rt", encoding="utf-8") as f:
        return list(csv.reader(f, delimiter="\t"))


def normalized(text: str) -> str:
    return " ".join(WORD.findall(text.lower()))


def load_cmudict(path: str) -> dict[str, list[str]]:
    out = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith(";;;"):
                continue
            parts = line.split()
            if len(parts) >= 2:
                out.setdefault(parts[0].lower(), []).append(parts[1:])
    return out


def arpa_to_ipa(phones: list[str]) -> str:
    return "".join(ARPA_TO_IPA.get(re.sub(r"[012]", "", p), "") for p in phones)


def word_cues(text: str, cmudict: dict[str, list[str]]) -> tuple[str, dict[str, str]]:
    """Return a compact IPA transcription and per-word articulation cues for hard phonemes."""
    words = WORD.findall(text.lower())
    ipa_tokens = []
    cues: dict[str, str] = {}
    for w in words:
        prons = cmudict.get(w)
        if prons:
            phones = prons[0]
            ipa_tokens.append(arpa_to_ipa(phones))
            for p in phones:
                base = re.sub(r"[012]", "", p)
                if base in ARTICULATION_CUES and w not in cues and w not in FUNCTION_WORDS:
                    cues[w] = ARTICULATION_CUES[base]
                    break
        else:
            ipa_tokens.append(w)
    if len([w for w in words if w in cmudict]) < max(1, int(0.8 * len(words))):
        return "", {}
    return " ".join(ipa_tokens), cues


def screen_sentence(text: str, cmudict: dict[str, list[str]], tags: set[str] | None = None) -> bool:
    if not text or not CLEAN_TEXT.match(text):
        return False
    if tags and (tags & EXCLUDED_TAGS):
        return False
    if "http" in text.lower() or "www." in text.lower() or "@" in text:
        return False
    words = WORD.findall(text)
    if not (3 <= len(words) <= 14):
        return False
    if not (14 <= len(text) <= 90):
        return False
    if sum(len(w) for w in words) / len(words) > 8.5:
        return False
    low = text.lower()
    if any(w in low for w in FORBIDDEN_WORDS):
        return False
    if text.isupper() or text.startswith('"') and text.endswith('"'):
        return False
    known = sum(1 for w in words if w.lower() in cmudict)
    if known / len(words) < 0.75:
        return False
    return True


def grade(text: str) -> str:
    words = [w.lower() for w in WORD.findall(text)]
    content = [w for w in words if w not in FUNCTION_WORDS and len(w) > 2]
    if not content:
        return "A1"
    z = [zipf_frequency(w, "en") for w in content]
    avg = sum(z) / len(z)
    low = min(z)
    if len(words) <= 6 and avg >= 5.0 and low >= 4.2:
        return "A1"
    if len(words) <= 9 and avg >= 4.3 and low >= 3.4:
        return "A2"
    if len(words) <= 12 and avg >= 3.6 and low >= 2.7:
        return "B1"
    return "B2"


def domain_of(text: str) -> str:
    words = set(w.lower() for w in WORD.findall(text))
    scores = {d: len(words & kw) for d, kw in DOMAIN_KEYWORDS.items()}
    best = max(scores, key=lambda k: scores[k])
    return best if scores[best] > 0 else "general"


def to_pcm16_wav(src: str, dst: str, max_duration: float = 10.0) -> float | None:
    """Decode audio to 16 kHz mono PCM16 WAV; trim leading/trailing silence."""
    try:
        data, sr = sf.read(src, dtype="float32", always_2d=True)
    except Exception:
        return None
    mono = data.mean(axis=1)
    if sr != 16000:
        # Use ffmpeg for arbitrary input sample rates / codecs (e.g. mp3 from Tatoeba).
        tmp = dst + ".tmp.wav"
        try:
            subprocess.run(
                ["ffmpeg", "-y", "-loglevel", "error", "-i", src, "-ac", "1", "-ar", "16000",
                 "-c:a", "pcm_s16le", tmp],
                check=True, timeout=30,
            )
            data, sr = sf.read(tmp, dtype="float32")
            os.replace(tmp, dst)
            mono = np.asarray(data, dtype="float32").reshape(-1)
        except Exception:
            if os.path.exists(tmp):
                os.remove(tmp)
            return None
    if mono.size == 0 or sr != 16000:
        return None
    peak = float(np.max(np.abs(mono)))
    if peak < 0.005:
        return None
    mono = mono / peak * 0.9
    # Silence trim only when sample rate conversion already happened via soundfile path.
    if os.path.abspath(src) != os.path.abspath(dst):
        active = np.flatnonzero(np.abs(mono) > 0.012)
        if active.size > 0:
            pad = 800  # 50 ms
            start = max(0, int(active[0]) - pad)
            end = min(len(mono), int(active[-1]) + pad)
            mono = mono[start:end]
        if len(mono) < 16000 * 0.7 or len(mono) > 16000 * max_duration:
            return None
        sf.write(dst, np.clip(mono * 32767.0, -32767, 32767).astype("<i2"), 16000, subtype="PCM_16")
    duration = len(mono) / 16000.0
    return round(duration, 3)


def audio_entry(asset_id: str, text: str, wav_path: str, license_id: str,
                model_id: str, attribution: str, source_id: str, label: str) -> dict:
    return {
        "asset_id": asset_id,
        "text": text,
        "model_id": model_id,
        "license_id": license_id,
        "ai_generated_flag": False,
        "explicit_label": label,
        "source_id": source_id,
        "attribution": attribution,
        "sample_rate": 16000,
        "channels": 1,
        "duration_sec": round(os.path.getsize(wav_path) / 2.0 / 16000.0, 3),
        "sha256": sha256_file(wav_path),
    }


def provenance(source_id: str, license_id: str, attribution: str, status: str = "corpus_screened") -> dict:
    return {
        "origin": "open_corpus",
        "license": license_id,
        "source_id": source_id,
        "attribution": attribution,
        "review_status": status,
        "ai_generated_flag": False,
    }


def write_json(path: str, data: dict) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--raw-dir", default="/tmp/ores")
    ap.add_argument("--tatoeba-audio", type=int, default=140)
    ap.add_argument("--librispeech", type=int, default=220)
    ap.add_argument("--text-only", type=int, default=760)
    ap.add_argument("--seed", type=int, default=20261227)
    args = ap.parse_args()
    raw = args.raw_dir
    rng = random.Random(args.seed)
    try:
        from opencc import OpenCC  # Apache-2.0, build-time only
        simplify = OpenCC("t2s").convert
    except Exception:
        simplify = lambda s: s
    if os.path.isdir(AUDIO_DIR):
        shutil.rmtree(AUDIO_DIR)
    os.makedirs(AUDIO_DIR, exist_ok=True)

    cmudict = load_cmudict(os.path.join(raw, "cmudict.dict"))
    eng = {r[0]: r[2] for r in read_tsv(os.path.join(raw, "eng_sentences.tsv.bz2")) if len(r) >= 3}
    cmn = {r[0]: r[2] for r in read_tsv(os.path.join(raw, "cmn_sentences.tsv.bz2")) if len(r) >= 3}
    cc0 = {r[0] for r in read_tsv(os.path.join(raw, "eng_sentences_CC0.tsv.bz2")) if len(r) >= 2}
    links = read_tsv(os.path.join(raw, "eng-cmn_links.tsv.bz2"))
    tags = collections.defaultdict(set)
    for r in read_tsv(os.path.join(raw, "eng_tags.tsv.bz2")):
        if len(r) >= 2:
            tags[r[0]].add(r[1])
    audio_ledger = read_tsv(os.path.join(raw, "eng_sentences_with_audio.tsv.bz2"))

    # eng_id -> first credible Chinese translation
    zh_by_eng: dict[str, tuple[str, str]] = {}
    for r in links:
        if len(r) < 2 or r[0] not in eng or r[1] not in cmn:
            continue
        zh = cmn[r[1]].strip()
        if 3 <= len(zh) <= 70 and CJK.search(zh) and r[0] not in zh_by_eng:
            zh_by_eng[r[0]] = (zh, r[1])

    # Pool A: Tatoeba sentences with CC BY 4.0 human audio + Chinese translation
    eligible_audio = collections.defaultdict(list)
    for r in audio_ledger:
        if len(r) < 5 or r[3] not in ALLOWED_AUDIO_LICENSES:
            continue
        sid, aid, user, lic, url = r[:5]
        if sid in eng and sid in zh_by_eng:
            eligible_audio[sid].append((aid, user, lic, url))

    audio_assets: list[dict] = []
    chunks: list[dict] = []
    seen = set()
    by_level = collections.Counter()
    by_domain = collections.Counter()
    quota = {"A1": 40, "A2": 45, "B1": 40, "B2": 25}

    audio_candidates = []
    for sid, clips in eligible_audio.items():
        text = eng[sid].strip()
        if screen_sentence(text, cmudict, tags.get(sid)) and normalized(text) not in seen:
            level, dom = grade(text), domain_of(text)
            audio_candidates.append((sid, text, clips[0], level, dom))
    rng.shuffle(audio_candidates)
    audio_candidates.sort(key=lambda x: (by_level[x[3]] < quota[x[3]], rng.random()))
    shortlist = audio_candidates[:args.tatoeba_audio * 2]

    def prefetch(candidate):
        aid = candidate[2][0]
        mp3 = os.path.join(raw, f"tat_{aid}.mp3")
        if os.path.isfile(mp3) and os.path.getsize(mp3) > 1024:
            return aid
        try:
            subprocess.run(["curl", "-fsSL", "--max-time", "30", "-o", mp3,
                            TATOEBA_AUDIO_URL.format(aid)], check=True, timeout=35)
            return aid
        except Exception:
            if os.path.exists(mp3):
                os.remove(mp3)
            return None

    # Tatoeba throttles aggressive audio downloads (HTTP 429): keep concurrency low and
    # back off on 429 so the run is polite and reproducible.
    def prefetch_gentle(candidate):
        aid = candidate[2][0]
        mp3 = os.path.join(raw, f"tat_{aid}.mp3")
        if os.path.isfile(mp3) and os.path.getsize(mp3) > 1024:
            return aid
        for attempt in range(4):
            try:
                r = subprocess.run(
                    ["curl", "-fsSL", "-w", "%{http_code}", "--max-time", "25", "-o", mp3,
                     TATOEBA_AUDIO_URL.format(aid)],
                    check=True, timeout=30, capture_output=True, text=True,
                )
                if r.stdout.strip() == "200":
                    return aid
            except Exception:
                pass
            if os.path.exists(mp3):
                os.remove(mp3)
            __import__("time").sleep(1.5 * (attempt + 1))
        return None

    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        list(pool.map(prefetch_gentle, shortlist))

    idx = 0
    for sid, text, (aid, user, lic, url), level, dom in shortlist:
        if idx >= args.tatoeba_audio:
            break
        asset_id = f"aud_tat_{idx + 1:04d}"
        mp3 = os.path.join(raw, f"tat_{aid}.mp3")
        wav = os.path.join(AUDIO_DIR, f"{asset_id.replace('aud_', '')}.wav")
        if not os.path.isfile(mp3):
            continue
        dur = to_pcm16_wav(mp3, wav, max_duration=9.0)
        if dur is None:
            continue
        idx += 1
        zh, cmn_id = zh_by_eng[sid]
        ipa, cues = word_cues(text, cmudict)
        attribution = f"Tatoeba / {user} ({url})"
        audio_assets.append(audio_entry(
            asset_id, text, wav, "CC-BY-4.0" if lic == "CC BY 4.0" else "CC0-1.0",
            "tatoeba_human_audio", attribution,
            f"tatoeba-audio:{aid}", "真人开源录音",
        ))
        item = {
            **provenance(f"tatoeba:{sid}:{cmn_id}", TATOEBA_TEXT_LICENSE, "Tatoeba contributors (tatoeba.org)"),
            "id": f"tt_{idx:04d}", "en": text, "pos": "sentence",
            "zh_tap_only": simplify(zh), "domain": dom, "cefr_ref": level,
            "audio_asset_id": asset_id, "ipa": ipa, "word_cues": cues,
            "corpus": "tatoeba", "audio_license": lic,
        }
        chunks.append(item)
        seen.add(normalized(text))
        by_level[level] += 1
        by_domain[dom] += 1

    # Pool B: LibriSpeech dev-clean short studio recordings (CC BY 4.0)
    lib_dir = os.path.join(raw, "LibriSpeech", "dev-clean")
    lib_rows = []
    for trans in sorted(__import__("glob").glob(os.path.join(lib_dir, "*", "*", "*.trans.txt"))):
        for line in open(trans, encoding="utf-8"):
            parts = line.strip().split(" ", 1)
            if len(parts) != 2:
                continue
            utt, raw_text = parts[0], parts[1].strip()
            # LibriSpeech transcripts are stored in all caps by convention; restore sentence case.
            text = raw_text[0].upper() + raw_text[1:].lower() if raw_text else ""
            if screen_sentence(text, cmudict) and normalized(text) not in seen:
                flac = os.path.join(os.path.dirname(trans), utt + ".flac")
                if os.path.isfile(flac):
                    lib_rows.append((utt, text, flac))
    rng.shuffle(lib_rows)
    lib_idx = 0
    for utt, text, flac in lib_rows:
        if lib_idx >= args.librispeech:
            break
        asset_id = f"aud_lib_{lib_idx + 1:04d}"
        wav = os.path.join(AUDIO_DIR, f"{asset_id.replace('aud_', '')}.wav")
        dur = to_pcm16_wav(flac, wav, max_duration=9.0)
        if dur is None:
            continue
        lib_idx += 1
        level, dom = grade(text), domain_of(text)
        ipa, cues = word_cues(text, cmudict)
        sid = utt.split("-")
        attribution = "LibriSpeech / LibriVox readers (openslr.org/12, CC BY 4.0)"
        audio_assets.append(audio_entry(
            asset_id, text, wav, "CC-BY-4.0", "librispeech_human_audio", attribution,
            f"librispeech:dev-clean:{'/'.join(sid[:2])}:{utt}", "真人开源录音",
        ))
        chunks.append({
            **provenance(f"librispeech:dev-clean:{'/'.join(sid[:2])}:{utt}",
                         "CC-BY-4.0", attribution),
            "id": f"ls_{lib_idx:04d}", "en": text, "pos": "sentence",
            "zh_tap_only": "", "domain": dom, "cefr_ref": level,
            "audio_asset_id": asset_id, "ipa": ipa, "word_cues": cues,
            "corpus": "librispeech", "audio_license": "CC-BY-4.0",
        })
        seen.add(normalized(text))
        by_level[level] += 1
        by_domain[dom] += 1

    # Pool C: Tatoeba CC0/CC-BY English-Chinese sentence pairs without bundled audio.
    # The app generates a local TTS reference for these on demand.
    text_candidates = []
    for sid, text in eng.items():
        if sid not in zh_by_eng or normalized(text) in seen:
            continue
        if screen_sentence(text, cmudict, tags.get(sid)):
            text_candidates.append((sid, text))
    rng.shuffle(text_candidates)
    text_quota = {"A1": 240, "A2": 240, "B1": 180, "B2": 100}
    text_level = collections.Counter()
    # Round-robin by domain so generic everyday sentences cannot crowd out topical practice.
    by_dom_candidates: dict[str, list[tuple[str, str]]] = collections.defaultdict(list)
    for sid, text in text_candidates:
        by_dom_candidates[domain_of(text)].append((sid, text))
    dom_order = [d for d in DOMAINS if d != "general"] + ["general"]
    ordered_candidates = []
    while any(by_dom_candidates.values()):
        for d in dom_order:
            if by_dom_candidates[d]:
                ordered_candidates.append(by_dom_candidates[d].pop())
    extra_idx = 0
    for sid, text in ordered_candidates:
        if extra_idx >= args.text_only:
            break
        level, dom = grade(text), domain_of(text)
        if text_level[level] >= text_quota[level]:
            continue
        zh, cmn_id = zh_by_eng[sid]
        ipa, cues = word_cues(text, cmudict)
        extra_idx += 1
        chunks.append({
            **provenance(f"tatoeba:{sid}:{cmn_id}", TATOEBA_TEXT_LICENSE,
                         "Tatoeba contributors (tatoeba.org)"),
            "id": f"tx_{extra_idx:04d}", "en": text, "pos": "sentence",
            "zh_tap_only": simplify(zh), "domain": dom, "cefr_ref": level,
            "audio_asset_id": None, "ipa": ipa, "word_cues": cues,
            "corpus": "tatoeba", "audio_license": None,
        })
        seen.add(normalized(text))
        by_level[level] += 1
        by_domain[dom] += 1

    # Scenes: authentic Tatoeba questions grouped by domain, with corpus text as the speaking cue.
    questions = [c for c in chunks if c["corpus"] == "tatoeba" and "?" in c["en"] and c["zh_tap_only"]]
    rng.shuffle(questions)
    scenes = []
    for d in DOMAINS:
        for level in ("A1", "A2", "B1"):
            c = next((q for q in questions if q["domain"] == d and q["cefr_ref"] == level), None)
            if c is None:
                continue
            scenes.append({
                **provenance(c["source_id"], c["license"], c["attribution"]),
                "id": f"sc2_{len(scenes) + 1:03d}",
                "title": f"{d.title()} · {level}",
                "en_prompt": c["en"],
                "domain": d, "cefr_ref": level,
                "chunk_ref": c["id"],
            })

    # Prompt cards: four task types, each anchored to real corpus questions.
    question_pool = [c for c in chunks if "?" in c["en"]]
    prompt_types = [
        ("monologue", "Choose one question and answer it in 2–3 clear sentences."),
        ("followup", "Answer the question, then add one detail about your own experience."),
        ("picture_prompt", "Describe the scene in the sentence using your own words."),
        ("minimal_pair", "Listen to the pair and repeat the word you hear."),
    ]
    prompts = []
    for i, (task, instruction) in enumerate(prompt_types):
        picks = [c for c in question_pool if c["cefr_ref"] in ("A1", "A2", "B1", "B2")][:4]
        c = picks[i % len(picks)] if picks else chunks[0]
        prompts.append({
            **provenance(c["source_id"], c["license"], c["attribution"]),
            "id": f"pr2_{i:03d}", "task_type": task,
            "en_instruction": f"{instruction} Example from the corpus: {c['en']}",
            "prep_seconds": 8 + i * 2, "target_turns": 1 + (i % 2),
            "cefr_ref": "A2", "domain": c["domain"], "scene_ref": "",
        })
    for c in scenes[:24]:
        prompts.append({
            **provenance(c["source_id"], c["license"], c["attribution"]),
            "id": f"pr2_s{len(prompts):03d}", "task_type": "monologue",
            "en_instruction": c["en_prompt"],
            "prep_seconds": 8, "target_turns": 1,
            "cefr_ref": c["cefr_ref"], "domain": c["domain"], "scene_ref": c["id"],
        })

    # Minimal pairs: reuse v1.0 Kokoro-authored word clips (Apache-2.0) and add
    # CMUdict-derived corpus pairs whose word audio is spoken on-device when tapped.
    pairs = []
    v1_pairs = json.load(open(os.path.join(ROOT, "content", "minimal_pairs", "minimal_pairs_v1.0.json"),
                              encoding="utf-8"))["items"]
    v1_audio = json.load(open(os.path.join(ROOT, "content", "audio", "v1.0", "audio_manifest.json"),
                              encoding="utf-8"))["assets"]
    v1_by_id = {a["asset_id"]: a for a in v1_audio}
    for p in v1_pairs:
        for side in ("audio_a", "audio_b"):
            aid = p.get(side)
            if aid and aid in v1_by_id:
                a = v1_by_id[aid]
                src = os.path.join(ROOT, "content", "audio", "v1.0", f"{aid.replace('aud_', '')}.wav")
                dst_name = f"{aid.replace('aud_', 'mp_')}.wav"
                dst = os.path.join(AUDIO_DIR, dst_name)
                shutil.copy2(src, dst)
                new_id = "aud_" + dst_name[:-4]
                a2 = dict(a)
                a2.update({"asset_id": new_id, "ai_generated_flag": True,
                           "source_id": "self_oral_pairs_v1.0"})
                audio_assets.append(a2)
                p[side] = new_id
        p["origin"] = "self_authored"
        p["source_id"] = "self_oral_pairs_v1.0"
        p["license"] = "MIT"
        p["attribution"] = "Oral English project"
        p["review_status"] = "author_draft_v1.0"
        p["ai_generated_flag"] = True
        pairs.append(p)
    # Extra corpus-derived minimal pairs from CMUdict, based on high-value contrast sets.
    contrast_sets = [
        ("/ɪ/ vs /iː/", ["ship", "sheep", "sit", "seat", "live", "leave", "fill", "feel"]),
        ("/æ/ vs /e/", ["bad", "bed", "man", "men", "sad", "said", "pan", "pen"]),
        ("/θ/ vs /s/", ["think", "sink", "mouth", "mouse", "math", "mass"]),
        ("/v/ vs /w/", ["very", "wary", "vest", "west", "vine", "wine"]),
        ("/l/ vs /r/", ["light", "right", "lead", "read", "glass", "grass"]),
        ("/ʃ/ vs /s/", ["she", "see", "ship", "sip", "share", "sare"]),
        ("/n/ vs /ŋ/", ["sin", "sing", "thin", "thing", "win", "wing"]),
    ]
    corpus_words = set(w.lower() for c in chunks for w in WORD.findall(c["en"]))
    extra_pairs = []
    for focus, words in contrast_sets:
        ws = [w for w in words if w in cmudict and w in corpus_words]
        for i in range(0, len(ws) - 1, 2):
            extra_pairs.append({
                **provenance(f"cmudict:minimal_pairs:{ws[i]}:{ws[i + 1]}", "BSD-3-Clause",
                             "CMU Pronouncing Dictionary (cmusphinx/cmudict)"),
                "id": f"mp2_{len(extra_pairs) + 1:03d}", "a": ws[i], "b": ws[i + 1],
                "focus": focus, "cefr_ref": "A2", "audio_a": None, "audio_b": None,
            })
    pairs.extend(extra_pairs[:24])

    write_json(os.path.join(ROOT, "content", "lexicon", "chunk_seed_v2.0.json"),
               {"version": "2.0.0", "generated_by": "pipeline/build_open_corpus.py", "items": chunks})
    write_json(os.path.join(ROOT, "content", "scenes", "scene_seed_v2.0.json"),
               {"version": "2.0.0", "generated_by": "pipeline/build_open_corpus.py", "items": scenes})
    write_json(os.path.join(ROOT, "content", "prompts", "prompt_seed_v2.0.json"),
               {"version": "2.0.0", "generated_by": "pipeline/build_open_corpus.py", "items": prompts})
    write_json(os.path.join(ROOT, "content", "minimal_pairs", "minimal_pairs_v2.0.json"),
               {"version": "2.0.0", "generated_by": "pipeline/build_open_corpus.py", "items": pairs})
    write_json(os.path.join(AUDIO_DIR, "audio_manifest.json"),
               {"version": "2.0.0", "count": len(audio_assets), "assets": audio_assets})

    sources = [
        ("content/lexicon/chunk_seed_v2.0.json", "CC-BY-2.0-FR / CC-BY-4.0"),
        ("content/scenes/scene_seed_v2.0.json", "CC-BY-2.0-FR / CC-BY-4.0"),
        ("content/prompts/prompt_seed_v2.0.json", "CC-BY-2.0-FR / CC-BY-4.0"),
        ("content/minimal_pairs/minimal_pairs_v2.0.json", "MIT / BSD-3-Clause"),
    ]
    manifest = {
        "version": "2.0.0",
        "generated_by": "pipeline/build_open_corpus.py",
        "audio_synthesis": {
            "model_id": "human_open_corpora + kokoro-82m (minimal pairs only)",
            "license_id": "CC-BY-4.0 / Apache-2.0",
            "audio_dir": "content/audio/v2.0",
            "status": "open_corpus_packaged",
        },
        "sources": [
            {"path": rel, "sha256": sha256_file(os.path.join(ROOT, rel)),
             "item_count": len(json.load(open(os.path.join(ROOT, rel), encoding="utf-8"))["items"]),
             "license": lic, "origin": "open_corpus", "ai_generated_flag": False}
            for rel, lic in sources
        ],
        "audio_assets": audio_assets,
        "statistics": {
            "chunks": len(chunks), "human_recordings": idx + lib_idx,
            "tatoeba_human": idx, "librispeech_human": lib_idx,
            "text_only_with_local_tts": extra_idx,
            "scenes": len(scenes), "prompts": len(prompts), "minimal_pairs": len(pairs),
            "by_level": dict(by_level), "by_domain": dict(by_domain),
        },
    }
    write_json(os.path.join(ROOT, "content", "manifest", "asset_manifest.v2.0.json"), manifest)
    print(json.dumps(manifest["statistics"], ensure_ascii=False, indent=2))
    print(f"OK: {len(audio_assets)} audio clips, {len(chunks)} chunks -> v{VERSION}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
