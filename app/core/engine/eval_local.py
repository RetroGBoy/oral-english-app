"""On-device evaluation loop: memory-only audio handle, 0..5 prompt ladder, honest degradation."""
from __future__ import annotations

from dataclasses import dataclass


class AudioHandle:
    """In-memory only. Deliberately non-serializable; released on every terminal path."""

    def __init__(self, pcm16: bytes) -> None:
        self._buffer = bytearray(pcm16)
        self._released = False

    @property
    def released(self) -> bool:
        return self._released

    def sample_count(self) -> int:
        if self._released:
            return 0
        return len(self._buffer) // 2

    def release(self) -> None:
        for i in range(len(self._buffer)):
            self._buffer[i] = 0
        self._released = True

    def __reduce__(self):
        raise TypeError("AudioHandle must never be serialized")

    def to_dict(self):
        raise TypeError("AudioHandle must never be serialized")


@dataclass
class EvalResult:
    outcome: str  # EVAL_OK | DEGRADED_SELF_COMPARE
    intelligibility: int | None  # 0..4, never exposed as ASR raw score
    hint_level: int  # 0..5
    repaired: bool
    degraded: bool
    evidence_id: str
    original_audio_playback: bool


def local_evaluate(
    handle: AudioHandle,
    task_id: str,
    hint_level: int = 0,
    repaired: bool = False,
    degraded: bool = False,
    energy_ratio: float = 0.5,
) -> EvalResult:
    assert 0 <= hint_level <= 5
    try:
        samples = handle.sample_count()
        if degraded or samples < 1600:
            return EvalResult(
                outcome="DEGRADED_SELF_COMPARE",
                intelligibility=None,
                hint_level=hint_level,
                repaired=repaired,
                degraded=True,
                evidence_id=f"ev_{task_id}_degraded",
                original_audio_playback=True,
            )
        # Reference mapping only; calibrated on-device model replaces this in W3/M-1.
        score = max(0, min(4, round(energy_ratio * 4 + (0.5 if repaired else 0.0) - 0.1 * hint_level)))
        return EvalResult(
            outcome="EVAL_OK",
            intelligibility=score,
            hint_level=hint_level,
            repaired=repaired,
            degraded=False,
            evidence_id=f"ev_{task_id}_ok",
            original_audio_playback=False,
        )
    finally:
        handle.release()
