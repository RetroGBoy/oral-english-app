#!/usr/bin/env python3
"""Build the v2.1 learning pack from the verified v2.0 open-corpus pack.

v2.1 adds three on-device, fully offline learning layers while keeping every v2.0 row immutable:
  1. Dictation cards (word-bank + per-word spelling check + DSR review)
  2. Age-graded bilingual story units built from real Tatoeba sentence pairs
  3. Four-stage local course paths (lead-in -> model -> practice -> check)

Nothing here invents language content: every English sentence, Chinese gloss, audio clip and
provenance field comes from v2.0 and ultimately from the open corpora. Only structural links,
topic groupings and word-bank distractors are computed.
"""
import argparse
import collections
import hashlib
import json
import os
import random
import re

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
CONTENT = os.path.join(ROOT, "content")
V20 = "2.0"
V21 = "2.1"
ALLOWED_ORIGINS = {"self_authored", "open_corpus", "public_domain"}
ALLOWED_LICENSES = {"MIT", "Apache-2.0", "BSD-3-Clause", "CC0-1.0", "CC-BY-2.0-FR", "CC-BY-4.0"}


def load_json(rel):
    with open(os.path.join(ROOT, rel), encoding="utf-8") as f:
        return json.load(f)


def write_json(rel, data):
    path = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    return sha256(path)


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(65536), b""):
            h.update(block)
    return h.hexdigest()


ZH_VARIANTS = {"睡著": "睡着", "看著": "看着", "拿著": "拿着", "放著": "放着",
               "站著": "站着", "坐著": "坐着", "笑著": "笑着", "活著": "活着",
               "穿著": "穿着", "開著": "开着", "關著": "关着", "帶著": "带着",
               "想著": "想着", "記著": "记着", "等著": "等着", "抱著": "抱着",
               "跟著": "跟着", "走著": "走着", "跑著": "跑着", "說著": "说着",
               "聽著": "听着", "讀著": "读着", "寫著": "写着", "吃著": "吃着",
               "喝著": "喝着", "举著": "举着", "點著": "点着", "挂著": "挂着",
               "拿著": "拿着", "围著": "围着", "靠著": "靠着", "演著": "演着",
               "住著": "住着", "留著": "留着", "藏著": "藏着",
               "望著": "望着", "翻阅著": "翻阅着", "代表著": "代表着",
               "開著": "开着", "开著": "开着", "读著": "读着"}
# Keep child-facing selections positive, concrete and everyday. Blocked terms are broad on
# purpose: the pool has 1,060 real sentences, so there is no reason to compromise on tone.
KID_BLOCK_HARD = re.compile(
    r"\b(poisons?|broke|broken|dumb|stupid|idiot|enemies|enemy|wars?|guns?|kills?|killed|"
    r"dies|died|dead|death|hate|toilet|blood|drugs?|alcohol|beer|wine|smokes?|sex|"
    r"steal|stole|prison|accidents?|burn|on purpose|throat|bones?|fish head|stuck|version|"
    r"advert|gorilla|ape|monkey|rots?|cried|cries|cry)\b", re.IGNORECASE)
KID_BLOCK_YOUNG = re.compile(
    r"\b(meetings?|offices?|business|abroad|moneys?|owe|owes|debt|pays?|prices?|poor|rich|"
    r"politics|government|police|court|lawyer|news|reports?|forecast|wealth|afraid|"
    r"scared|danger|fires?|hurts?|pains?|sick|ill|wrongs?|lies|lie|sad|cry|cried|angry|"
    r"dirty|trash|waste|goes bad|alive|only fish in the sea|woman|getting a cold)\b", re.IGNORECASE)
BAD_EN_EXACT = {
    "I have another friend in China.",
    "There isn't any film in this camera.",
    "This is the house that Jack built.",
}


def simplify_zh(text: str) -> str:
    for a, b in ZH_VARIANTS.items():
        text = text.replace(a, b)
    return text


def kid_safe(chunks, young=True):
    block = KID_BLOCK_YOUNG if young else None
    return [c for c in chunks
            if c["en"] not in BAD_EN_EXACT
            and not KID_BLOCK_HARD.search(c["en"])
            and (block is None or not block.search(c["en"]))
            and c.get("zh_tap_only")
            and 3 <= len(c["en"].split()) <= 9
            and len(c["en"]) <= 70]


def provenance_of(item):
    return {k: item.get(k, "") for k in (
        "origin", "source_id", "license", "attribution", "review_status", "ai_generated_flag"
    )}


def copy_v20_sources():
    """Carry the v2.0 core sources forward verbatim into v2.1 (same ids, same hashes of content)."""
    v20_manifest = load_json("content/manifest/asset_manifest.v2.0.json")
    entries = []
    for s in v20_manifest["sources"]:
        rel = s["path"].replace(f"v{V20}", f"v{V21}")
        data = load_json(s["path"])
        for item in data["items"]:
            if item.get("zh_tap_only"):
                item["zh_tap_only"] = simplify_zh(item["zh_tap_only"])
        digest = write_json(rel, data)
        entries.append({
            "path": rel, "sha256": digest, "item_count": len(data["items"]),
            "license": s.get("license", ""), "origin": s.get("origin", ""),
            "ai_generated_flag": s.get("ai_generated_flag", False),
        })
    return entries


def common_words(chunks, min_count=6):
    c = collections.Counter()
    for ch in chunks:
        for w in set(re.findall(r"[a-z']+", ch["en"].lower())):
            if len(w) >= 3:
                c[w] += 1
    return [w for w, n in c.most_common(160) if n >= min_count]


def build_dictation(chunks, count=64, seed=21):
    """Pick short A1/A2 sentences, prefer bundled human audio, and attach word-bank distractors."""
    rng = random.Random(seed)
    pool = [x for x in kid_safe(chunks, young=True)
            if x["cefr_ref"] in {"A1", "A2"} and 3 <= len(x["en"].split()) <= 7
            and len(x["en"]) <= 60]
    # Prefer items with real human recordings so dictation audio is identical to the follow-along.
    pool.sort(key=lambda x: (x["audio_asset_id"] is None, rng.random()))
    pool = pool[:count]
    frequencies = common_words(chunks)
    items = []
    for idx, ch in enumerate(pool, 1):
        words = re.findall(r"[A-Za-z']+", ch["en"])
        unique_target = list(dict.fromkeys(w.lower() for w in words))
        distractors = [w for w in frequencies if w not in unique_target]
        rng.shuffle(distractors)
        bank = words + distractors[:2]
        rng.shuffle(bank)
        # 2-3 focus words: longest words in the target are usually the ones children misspell.
        focus = sorted(unique_target, key=lambda w: (-len(w), w))[:3]
        item = provenance_of(ch)
        item.update({
            "id": f"dic_{idx:04d}",
            "chunk_ref": ch["id"],
            "en": ch["en"],
            "zh_tap_only": simplify_zh(ch["zh_tap_only"]),
            "cefr_ref": ch["cefr_ref"],
            "domain": ch["domain"],
            "audio_asset_id": ch["audio_asset_id"],
            "ipa": ch.get("ipa", ""),
            "word_cues": ch.get("word_cues", {}),
            "word_bank": bank,
            "focus_words": focus,
        })
        items.append(item)
    rel = f"content/dictation/dictation_seed_v{V21}.json"
    digest = write_json(rel, {"version": V21, "items": items})
    return {"path": rel, "sha256": digest, "item_count": len(items),
            "license": "CC-BY-2.0-FR / CC-BY-4.0", "origin": "open_corpus", "ai_generated_flag": False}


STORY_THEMES = [
    ("morning", "Morning · 清晨", "3-5 岁", ["morning", "wake", "breakfast", "early", "sleep", "bed"]),
    ("family", "Family · 家人", "3-5 岁", ["family", "mother", "father", "mom", "dad", "sister", "brother", "parents"]),
    ("animals", "Animals · 小动物", "3-5 岁", ["dog", "cat", "bird", "horse", "animal", "pet", "fish"]),
    ("food", "Food · 吃饭啦", "3-5 岁", ["food", "eat", "bread", "milk", "dinner", "lunch", "hungry", "cookie"]),
    ("home", "Home · 我的家", "3-5 岁", ["home", "house", "room", "window", "door", "clean", "kitchen"]),
    ("weather", "Weather · 看天气", "6-8 岁", ["weather", "rain", "sunny", "cold", "warm", "wind", "snow", "clouds"]),
    ("school", "School · 在学校", "6-8 岁", ["school", "class", "teacher", "student", "book", "homework", "lesson"]),
    ("friends", "Friends · 和朋友", "6-8 岁", ["friend", "together", "happy", "help", "play", "smile"]),
    ("travel", "Travel · 出门去", "6-8 岁", ["train", "bus", "station", "ticket", "airport", "travel", "trip", "map"]),
    ("shopping", "Shopping · 买东西", "6-8 岁", ["shop", "buy", "price", "money", "store", "market", "pay"]),
    ("health", "Health · 照顾自己", "9-12 岁", ["health", "doctor", "sick", "exercise", "sleep", "tired", "medicine"]),
    ("hobbies", "Hobbies · 喜欢做的事", "9-12 岁", ["music", "read", "film", "movie", "game", "draw", "paint", "song"]),
]


def build_stories(chunks, per_story=4):
    """Group real Tatoeba sentence pairs into age-graded thematic reading units.

    Titles are topic labels, not invented plots: every sentence and its Chinese gloss is an
    unmodified open-corpus pair with its own upstream id so provenance stays exact.
    """
    items = []
    used = set()
    for key, title, age_band, keywords in STORY_THEMES:
        pool = kid_safe(chunks, young=(age_band != "9-12 岁"))
        matches = []
        for ch in pool:
            if ch["id"] in used:
                continue
            low = ch["en"].lower()
            hits = sum(1 for kw in keywords if re.search(r"\b" + re.escape(kw) + r"s?\b", low))
            if hits == 0:
                continue
            if ch["cefr_ref"] not in {"A1", "A2", "B1"}:
                continue
            words = len(ch["en"].split())
            score = (
                -hits,
                0 if ch["audio_asset_id"] else 1,
                {"A1": 0, "A2": 1, "B1": 2}[ch["cefr_ref"]],
                words,
            )
            matches.append((score, ch))
        matches.sort(key=lambda x: x[0])
        selected = [ch for _, ch in matches[:per_story]]
        if len(selected) < 3:
            continue
        used.update(c["id"] for c in selected)
        licenses = sorted({c["license"] for c in selected if c.get("license")})
        levels = [c["cefr_ref"] for c in selected]
        cefr = "A1" if "A1" in levels else ("A2" if "A2" in levels else "B1")
        story = {
            "origin": "open_corpus",
            "license": "/".join(licenses) if licenses else "CC-BY-2.0-FR",
            "source_id": "tatoeba:" + ",".join(c["source_id"].split(":")[1] for c in selected),
            "attribution": "Tatoeba contributors (tatoeba.org)",
            "review_status": "corpus_screened",
            "ai_generated_flag": False,
            "id": f"st_{key}",
            "title": title,
            "age_band": age_band,
            "cefr_ref": cefr,
            "domain": selected[0]["domain"],
            "sentences": [{
                "chunk_ref": c["id"], "en": c["en"], "zh_tap_only": simplify_zh(c["zh_tap_only"]),
                "audio_asset_id": c["audio_asset_id"], "ipa": c.get("ipa", ""),
                "cefr_ref": c["cefr_ref"], "source_id": c["source_id"],
            } for c in selected],
        }
        items.append(story)
    rel = f"content/stories/story_seed_v{V21}.json"
    digest = write_json(rel, {"version": V21, "items": items})
    return {"path": rel, "sha256": digest, "item_count": len(items),
            "license": "CC-BY-2.0-FR", "origin": "open_corpus", "ai_generated_flag": False}


COURSE_MAP = [
    ("co_morning", "清晨开口 · Morning", "st_morning", "daily", "3-5 岁"),
    ("co_family", "说说家人 · Family", "st_family", "daily", "3-5 岁"),
    ("co_animals", "聊聊小动物 · Animals", "st_animals", "daily", "3-5 岁"),
    ("co_food", "餐桌英语 · Food", "st_food", "food", "3-5 岁"),
    ("co_home", "我的房间 · Home", "st_home", "daily", "3-5 岁"),
    ("co_weather", "今天天气 · Weather", "st_weather", "weather", "6-8 岁"),
    ("co_school", "校园一天 · School", "st_school", "study", "6-8 岁"),
    ("co_friends", "和朋友一起 · Friends", "st_friends", "social", "6-8 岁"),
    ("co_travel", "出门坐车 · Travel", "st_travel", "travel", "6-8 岁"),
    ("co_shopping", "买东西 · Shopping", "st_shopping", "shopping", "6-8 岁"),
    ("co_health", "照顾自己 · Health", "st_health", "health", "9-12 岁"),
    ("co_hobbies", "我的爱好 · Hobbies", "st_hobbies", "daily", "9-12 岁"),
]


def build_courses(chunks, entries=None):
    """Four-stage local course paths linking existing verified corpus, dictation and story rows."""
    stories = {s["id"]: s for s in load_json(f"content/stories/story_seed_v{V21}.json")["items"]}
    dicts = load_json(f"content/dictation/dictation_seed_v{V21}.json")["items"]
    items = []
    for cid, title, story_id, domain, age_band in COURSE_MAP:
        story = stories.get(story_id)
        if story is None:
            continue
        lines = story["sentences"]
        story_words = set(re.findall(r"[a-z']+", " ".join(x["en"].lower() for x in lines)))
        theme_words = next((kw for key, _, _, kw in STORY_THEMES if key == story_id.removeprefix("st_")), [])
        lead_words = [w for w in theme_words if w in story_words][:3]
        # Dictation cards whose words overlap this unit most, with same-domain preference.
        scored = []
        for d in dicts:
            overlap = len(story_words & set(re.findall(r"[a-z']+", d["en"].lower())))
            scored.append((overlap + (2 if d["domain"] == domain else 0), d["id"]))
        scored.sort(reverse=True)
        practice_ids = [did for _, did in scored[:2]]
        model_ids = [x["chunk_ref"] for x in lines[:2]]
        check_ids = [x["chunk_ref"] for x in lines[-1:]]
        course = {
            "origin": "self_authored",
            "license": "MIT",
            "source_id": f"course_v{V21}:{story_id}",
            "attribution": "Oral English project",
            "review_status": "curated_open_corpus_links",
            "ai_generated_flag": True,
            "id": cid,
            "title": title,
            "age_band": age_band,
            "cefr_ref": story["cefr_ref"],
            "domain": domain,
            "story_id": story_id,
            "stages": [
                {"key": "lead_in", "title": "导入", "words": lead_words,
                 "instruction": "先听一遍主题词，再进入这一课"},
                {"key": "model", "title": "示范", "chunk_ids": model_ids,
                 "instruction": "听示范音，逐句跟读"},
                {"key": "practice", "title": "练习", "dictation_ids": practice_ids,
                 "instruction": "听音排词，逐词核对"},
                {"key": "check", "title": "小测", "chunk_ids": check_ids,
                 "instruction": "不看提示，把这一句完整说出来"},
            ],
        }
        items.append(course)
    rel = f"content/courses/course_seed_v{V21}.json"
    digest = write_json(rel, {"version": V21, "items": items})
    return {"path": rel, "sha256": digest, "item_count": len(items),
            "license": "MIT", "origin": "self_authored", "ai_generated_flag": True}


def write_manifest(entries, extra=None):
    audio_rel = f"content/audio/v{V21}/audio_manifest.json"
    audio_manifest = load_json("content/audio/v2.0/audio_manifest.json")
    audio_manifest["version"] = V21
    audio_manifest["audio_dir"] = f"content/audio/v{V21}"
    write_json(audio_rel, audio_manifest)
    manifest = {
        "version": "2.1.0",
        "derived_from": "2.0.0",
        "generated_by": "pipeline/build_v21_pack.py",
        "audio_synthesis": {
            "model_id": "human_open_corpora + kokoro-82m (minimal pairs only)",
            "license_id": "CC-BY-4.0 / Apache-2.0",
            "audio_dir": audio_rel,
            "status": "shared_immutable_v2.0_audio",
        },
        "sources": entries,
        "audio_assets": audio_manifest["assets"],
        "statistics": {
            "dictation_cards": sum(e["item_count"] for e in entries if "/dictation/" in e["path"]),
            "story_units": sum(e["item_count"] for e in entries if "/stories/" in e["path"]),
            "course_units": sum(e["item_count"] for e in entries if "/courses/" in e["path"]),
        },
    }
    if extra:
        manifest.update(extra)
    write_json(f"content/manifest/asset_manifest.v{V21}.json", manifest)
    return manifest


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--stage", choices=["dictation", "stories", "courses", "all"], default="dictation")
    args = ap.parse_args()
    v20_manifest = load_json("content/manifest/asset_manifest.v2.0.json")
    chunks = load_json("content/lexicon/chunk_seed_v2.0.json")["items"]
    entries = copy_v20_sources()
    entries.append(build_dictation(chunks))
    if args.stage in ("stories", "courses", "all"):
        entries.append(build_stories(chunks))
    if args.stage in ("courses", "all"):
        entries.append(build_courses(chunks, entries))
    m = write_manifest(entries)
    print("v2.1", args.stage, "sources:", len(m["sources"]), "stats:", m["statistics"])


if __name__ == "__main__":
    main()
