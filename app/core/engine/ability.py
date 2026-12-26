"""Explainable on-device ability model: BKT + 1PL IRT + level band with uncertainty.

Formative self-developed estimate only; never an official exam equivalent or prediction.
"""
from __future__ import annotations

import math

DIMENSIONS = ("D1", "D2", "D3", "D4", "D5")
MIN_SESSIONS_FOR_LEVEL = 10
NON_OFFICIAL_NOTICE = "个人学习记录 · 自研形成性估计 · 非官方成绩"


def bkt_update(p_known: float, correct: bool, learn: float = 0.30, guess: float = 0.20, slip: float = 0.10) -> float:
    if correct:
        posterior = p_known * (1.0 - slip) / max(1e-9, p_known * (1.0 - slip) + (1.0 - p_known) * guess)
    else:
        posterior = p_known * slip / max(1e-9, p_known * slip + (1.0 - p_known) * (1.0 - guess))
    return min(1.0, max(0.0, posterior + (1.0 - posterior) * learn))


def irt_theta(responses: list[tuple[float, bool]], guess: float = 0.25, iterations: int = 30) -> float:
    """Newton-Raphson MAP estimate with mild prior theta~N(0,1)."""
    theta = 0.0
    for _ in range(iterations):
        grad = -theta
        hess = -1.0
        for difficulty, correct in responses:
            z = theta - difficulty
            s = 1.0 / (1.0 + math.exp(-z))
            p = guess + (1.0 - guess) * s
            q = 1.0 - p
            dp = (1.0 - guess) * s * (1.0 - s)
            grad += (1.0 if correct else 0.0) * dp / max(1e-9, p) - (0.0 if correct else 1.0) * dp / max(1e-9, q)
            hess -= dp * dp / max(1e-9, p * q)
        # Newton ascent on log-likelihood - theta^2/2 (hess < 0)
        step = grad / max(1e-6, -hess)
        theta += max(-1.0, min(1.0, step))
        if abs(step) < 1e-6:
            break
    return round(max(-3.0, min(3.0, theta)), 4)


def theta_to_band(theta: float) -> str:
    if theta < -1.0:
        return "A1"
    if theta < 0.0:
        return "A2"
    if theta < 1.0:
        return "B1"
    if theta < 2.0:
        return "B2"
    return "C1"


def ability_report(responses: list[tuple[float, bool]], bkt_mastery: dict[str, float]) -> dict:
    n = len(responses)
    if n < MIN_SESSIONS_FOR_LEVEL:
        return {
            "level_band": "data_accumulating",
            "level_uncertainty": 1.0,
            "dimension_vector": [0.0] * 5,
            "notice": NON_OFFICIAL_NOTICE,
            "sample_size": n,
        }
    theta = irt_theta(responses)
    uncertainty = round(min(1.0, 0.6 / math.sqrt(n)), 4)
    dim_vector = [round(bkt_mastery.get(d, 0.0), 4) for d in DIMENSIONS]
    return {
        "level_band": theta_to_band(theta),
        "theta": theta,
        "level_uncertainty": uncertainty,
        "dimension_vector": dim_vector,
        "notice": NON_OFFICIAL_NOTICE,
        "sample_size": n,
    }
