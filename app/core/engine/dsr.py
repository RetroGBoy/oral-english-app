"""Platform-neutral DSR (Difficulty / Stability / Retrievability) scheduler.

Reference implementation of section 7 + 12 of the master plan.
Review items always take priority over new items; target retention 85-90%.
"""
from __future__ import annotations

import math
import time
from dataclasses import dataclass

TARGET_RETENTION = 0.90
MIN_TARGET = 0.85
MAX_TARGET = 0.90


@dataclass
class DSRState:
    difficulty: float = 0.5
    stability: float = 0.0
    retrievability: float = 0.0
    due_at: int = 0
    reps: int = 0
    lapses: int = 0


def retrievability(elapsed_days: float, stability: float) -> float:
    if stability <= 0:
        return 0.0
    return math.exp(-max(0.0, elapsed_days) / stability)


def is_due(state: DSRState, now: int | None = None) -> bool:
    now = now if now is not None else int(time.time())
    return state.reps > 0 and state.due_at <= now


def next_state(
    state: DSRState,
    recall_ok: bool,
    hint_level: int = 0,
    now: int | None = None,
    target: float = TARGET_RETENTION,
) -> DSRState:
    assert 0 <= hint_level <= 5, "hint_level must follow the 0..5 prompt ladder"
    assert MIN_TARGET <= target <= MAX_TARGET
    now = now if now is not None else int(time.time())
    elapsed_days = max(0.0, (now - state.due_at) / 86400.0) if state.due_at else 0.0
    r = retrievability(elapsed_days, state.stability) if state.reps > 0 else 1.0

    delta_d = -0.05 if recall_ok else 0.10
    difficulty = min(1.0, max(0.0, state.difficulty + delta_d + 0.02 * (hint_level - 2)))

    if state.reps == 0:
        stability = 1.0 if recall_ok else 0.4
    elif recall_ok:
        stability = max(0.4, state.stability * (1.8 + 0.6 * (1.0 - difficulty)) * (1.0 + 0.2 * r))
    else:
        stability = max(0.3, state.stability * 0.5)

    interval_days = max(0.01, -stability * math.log(target))
    due_at = now + int(round(interval_days * 86400))
    return DSRState(
        difficulty=round(difficulty, 6),
        stability=round(stability, 6),
        retrievability=round(target, 6),
        due_at=due_at,
        reps=state.reps + 1,
        lapses=state.lapses + (0 if recall_ok else 1),
    )


def schedule_queue(
    states: dict[str, DSRState],
    new_item_ids: list[str],
    now: int | None = None,
    due_limit: int = 20,
    new_limit: int = 5,
) -> list[str]:
    """Due reviews first, ordered by most overdue; then bounded new items."""
    now = now if now is not None else int(time.time())
    due = [i for i, st in states.items() if is_due(st, now)]
    due.sort(key=lambda i: states[i].due_at)
    already = set(due[:due_limit]) | set(states.keys())
    fresh = [i for i in new_item_ids if i not in already][:new_limit]
    return due[:due_limit] + fresh
