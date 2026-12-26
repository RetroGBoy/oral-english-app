"""End-to-end offline closed loop: no cloud dependency at any step."""
import json, os, sys
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "app", "core"))
from engine.age_gate import AgeGate
from engine.eval_local import AudioHandle, local_evaluate
from engine.feedback import FeedbackRequest, resolve, load_rules
from engine.dsr import DSRState, next_state, schedule_queue
from engine.sync import build_snapshot
from engine.manifest import verify_manifest
from engine.ability import ability_report

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
NOW = 1_760_000_000


def test_full_offline_loop():
    # 1. Age gate
    gate = AgeGate()
    assert gate.set_age(16) == "MINOR" and not gate.can_share_audio and gate.max_tone == "T1"
    assert gate.set_age(22) == "ADULT" and gate.can_share_audio

    # 2. Content manifest verification (file hosting integrity)
    manifest = verify_manifest(os.path.join(ROOT, "content/manifest/asset_manifest.v0.1.json"), ROOT)
    assert manifest["total_authored_items"] == 38

    # 3. On-device capture -> memory handle -> evaluation -> release
    handle = AudioHandle(bytes([1, 2]) * 4000)
    result = local_evaluate(handle, "ck_001", hint_level=0, energy_ratio=0.75)
    assert result.outcome == "EVAL_OK" and 0 <= result.intelligibility <= 4
    assert handle.released and handle.sample_count() == 0
    for fn in (lambda: handle.to_dict(), lambda: __import__("pickle").dumps(handle)):
        try:
            fn(); assert False, "AudioHandle serialized"
        except (TypeError, AttributeError):
            pass

    # 4. Evidence-bound feedback
    decision = resolve(FeedbackRequest(
        evidence_id=result.evidence_id, dimension="energy", intensity="E3", tone="T3",
        text="这一句没要提示，自己把意思接上了；下一句试着连着说两点。",
        week_t3_used=0, age_band="adult",
    ), load_rules())
    assert decision.allowed and decision.final_tone == "T3" and decision.next_step_required

    # 5. DSR scheduling
    st = next_state(DSRState(), True, hint_level=result.hint_level, now=NOW)
    queue = schedule_queue({"ck_001": st}, ["ck_002", "ck_003"], now=NOW)
    assert "ck_002" in queue and "ck_001" not in queue  # not due yet

    # 6. Ability report + DB-U whitelist snapshot
    report = ability_report([(0.0, True)] * 10, {"D1": 0.5})
    snap = build_snapshot({
        "snapshot_seq": 1, "account_id_hash": "b" * 64,
        "level_band": report["level_band"], "level_uncertainty": report["level_uncertainty"],
        "dimension_vector": report["dimension_vector"],
        "mastery_progress": {"reviewed_count": 10, "stable_count": 8},
        "engagement_summary": {"active_sessions_bucket": 3, "voluntary_extra_bucket": 1, "return_after_frustration": 0},
        "created_at_bucket": "2026-12-26T10:00:00Z",
    })
    assert len(snap) == 8 and "audio_path" not in snap and "asr_transcript" not in snap


def test_degraded_path_never_uses_cloud():
    handle = AudioHandle(b"")
    result = local_evaluate(handle, "ck_009", degraded=True)
    assert result.outcome == "DEGRADED_SELF_COMPARE"
    assert result.intelligibility is None
    assert result.original_audio_playback is True
    assert handle.released
