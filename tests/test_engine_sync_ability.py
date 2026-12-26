import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "app", "core"))
from engine.sync import build_snapshot, coarse_bucket, resolve_conflict, cascade_delete
from engine.ability import bkt_update, irt_theta, ability_report, MIN_SESSIONS_FOR_LEVEL, NON_OFFICIAL_NOTICE

EPOCH = 1_760_000_000


def valid_raw():
    return {
        "snapshot_seq": 1,
        "account_id_hash": "a" * 64,
        "level_band": "data_accumulating",
        "level_uncertainty": 1.0,
        "dimension_vector": [0.0] * 5,
        "mastery_progress": {"reviewed_count": 0, "stable_count": 0},
        "engagement_summary": {"active_sessions_bucket": 0, "voluntary_extra_bucket": 0, "return_after_frustration": 0},
        "created_at_bucket": "2026-12-26T10:00:00Z",
    }


def test_snapshot_whitelist_and_coarse_timestamp():
    assert coarse_bucket(EPOCH).endswith(":00:00Z")
    snap = build_snapshot(valid_raw())
    assert len(snap) == 8
    for bad in ("audio_path", "asr_transcript", "voiceprint", "item_level_sequence", "extra"):
        raw = valid_raw(); raw[bad] = "leak"
        try:
            build_snapshot(raw)
            assert False, bad
        except ValueError:
            pass
    raw = valid_raw(); del raw["level_band"]
    try:
        build_snapshot(raw); assert False
    except ValueError:
        pass


def test_conflict_never_silently_overwrites_local():
    assert resolve_conflict(5, 3, 1, 1) == "keep_local"
    assert resolve_conflict(5, 5, 2, 1) == "keep_local"
    assert resolve_conflict(3, 5, 1, 1) == "hold_and_ask_user"
    assert resolve_conflict(3, 5, 1, 1, user_choice="accept_remote") == "accept_remote_after_confirmation"


def test_cascade_delete_calls_both_sides():
    calls = []
    cascade_delete("h" * 64, lambda h: calls.append(("cloud", h)), lambda h: calls.append(("local", h)))
    assert len(calls) == 2 and {c[0] for c in calls} == {"cloud", "local"}


def test_bkt_and_irt_behavior():
    p = bkt_update(0.2, True)
    assert 0.2 < p <= 1.0
    assert bkt_update(0.8, False) < 0.8
    easy = [(0.0, True)] * 20
    hard = [(2.0, False)] * 20
    assert irt_theta(easy) > irt_theta(hard)


def test_ability_report_min_sample_and_notice():
    r_small = ability_report([(0.0, True)] * 9, {})
    assert r_small["level_band"] == "data_accumulating" and r_small["sample_size"] == 9
    r_ok = ability_report([(0.0, True)] * 12, {"D1": 0.6})
    assert r_ok["level_band"] in ("A1", "A2", "B1", "B2", "C1")
    assert len(r_ok["dimension_vector"]) == 5 and 0 < r_ok["level_uncertainty"] <= 1.0
    assert r_ok["notice"] == NON_OFFICIAL_NOTICE
