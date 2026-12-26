"""Evidence-bound positive feedback rules (section 17.0 / 17.4 / 17.5 / 17.8).

Emotional value is a motivation mechanism that raises learning engagement.
Praise, celebration, results page and sharing are by-product layers only.
"""
from __future__ import annotations

import json
import os
from dataclasses import dataclass

RULES_PATH = os.path.abspath(
    os.path.join(os.path.dirname(__file__), "..", "spec", "feedback_rules.json")
)
TONE_ORDER = {"T1": 1, "T2": 2, "T3": 3}
VALID_DIMENSIONS = {"energy", "interest", "persistence", "emotional_safety"}
VALID_INTENSITY = {"E0", "E1", "E2", "E3", "E4"}


def load_rules(path: str = RULES_PATH) -> dict:
    with open(path, encoding="utf-8") as f:
        return json.load(f)


@dataclass
class FeedbackRequest:
    evidence_id: str
    dimension: str
    intensity: str
    tone: str
    text: str
    week_t3_used: int
    age_band: str = "adult"  # adult | minor | child
    high_anxiety: bool = False
    low_achievement: bool = False
    celebration_enabled: bool = True
    next_step_provided: bool = True


@dataclass
class FeedbackDecision:
    allowed: bool
    final_tone: str
    final_intensity: str
    reason: str
    next_step_required: bool = True
    by_product_visible: bool = True


def resolve(req: FeedbackRequest, rules: dict | None = None) -> FeedbackDecision:
    rules = rules or load_rules()
    if not req.evidence_id or not req.text.strip():
        return FeedbackDecision(False, "T1", "E0", "missing_evidence_or_text")
    if req.dimension not in VALID_DIMENSIONS:
        return FeedbackDecision(False, "T1", "E0", "unknown_engagement_dimension")
    if req.intensity not in VALID_INTENSITY or req.tone not in TONE_ORDER:
        return FeedbackDecision(False, "T1", "E0", "unknown_tier")

    for term in rules["forbidden_terms"]:
        if term in req.text:
            return FeedbackDecision(False, "T1", "E0", f"forbidden_claim:{term.strip()}")

    tone = req.tone
    intensity = req.intensity
    reasons = []

    age_cap = "T1" if req.age_band in ("minor", "child") else "T3"
    if TONE_ORDER[tone] > TONE_ORDER[age_cap]:
        tone = age_cap
        reasons.append("age_gate_cap")

    if (req.high_anxiety or req.low_achievement) and TONE_ORDER[tone] > TONE_ORDER["T2"]:
        tone = "T2"
        reasons.append("anxiety_or_low_achievement_cap")

    if tone == "T3":
        budget = int(rules["budget"]["T3_per_week_max"])
        if req.week_t3_used >= budget:
            tone = "T2"
            reasons.append("weekly_T3_budget")

    if not req.celebration_enabled:
        intensity = "E0" if TONE_ORDER[tone] >= 2 else intensity
        reasons.append("celebration_disabled")

    decision = FeedbackDecision(
        allowed=True,
        final_tone=tone,
        final_intensity=intensity,
        reason="|".join(reasons) if reasons else "ok",
        next_step_required=bool(rules["constitution"] and "next_step_after_celebration" in rules["constitution"]),
        by_product_visible=req.celebration_enabled,
    )
    return decision


def conflict_resolution(by_product: str, primary_engagement: str) -> str:
    """When by-product layer conflicts with engagement main chain, cut by-product first."""
    return by_product if primary_engagement == "healthy" else "reduce_by_product"
