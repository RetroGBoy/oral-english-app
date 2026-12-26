import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "app", "core"))
from engine.feedback import FeedbackRequest, resolve, conflict_resolution, load_rules

rules = load_rules()


def req(**kw):
    base = dict(
        evidence_id="ev_001", dimension="energy", intensity="E3", tone="T3",
        text="没要提示，把意思自己接上了。下一句试试连着说两点。",
        week_t3_used=0, age_band="adult",
    )
    base.update(kw)
    return FeedbackRequest(**base)


def test_evidence_and_forbidden_guards():
    assert not resolve(req(evidence_id=""), rules).allowed
    assert not resolve(req(text=""), rules).allowed
    assert not resolve(req(dimension="personality"), rules).allowed
    d = resolve(req(text="这一句接近母语者了"), rules)
    assert not d.allowed and "forbidden_claim" in d.reason


def test_age_and_anxiety_caps():
    assert resolve(req(age_band="minor"), rules).final_tone == "T1"
    assert resolve(req(age_band="child"), rules).final_tone == "T1"
    assert resolve(req(high_anxiety=True), rules).final_tone == "T2"
    assert resolve(req(low_achievement=True), rules).final_tone == "T2"


def test_weekly_t3_budget_and_celebration_opt_out():
    assert resolve(req(week_t3_used=1), rules).final_tone == "T3"
    d = resolve(req(week_t3_used=2), rules)
    assert d.final_tone == "T2" and "weekly_T3_budget" in d.reason
    d2 = resolve(req(celebration_enabled=False), rules)
    assert d2.final_intensity == "E0" and not d2.by_product_visible


def test_next_step_required_and_by_product_cut_first():
    assert resolve(req(), rules).next_step_required is True
    assert conflict_resolution("share_card", "healthy") == "share_card"
    assert conflict_resolution("share_card", "elevated_anxiety") == "reduce_by_product"
