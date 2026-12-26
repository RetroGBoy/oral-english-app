"""Age gate and minor-mode isolation (section 10 / 20.5 / state_machine.json)."""
from __future__ import annotations


class AgeGate:
    def __init__(self) -> None:
        self.state = "UNKNOWN"

    def set_age(self, age: int) -> str:
        if age < 0 or age > 120:
            raise ValueError("invalid age")
        if age >= 18:
            self.state = "ADULT"
        elif age >= 14:
            self.state = "MINOR"
        else:
            self.state = "CHILD_SENSITIVE"
        return self.state

    @property
    def can_share_audio(self) -> bool:
        return self.state == "ADULT"

    @property
    def can_use_stranger_social(self) -> bool:
        return self.state == "ADULT"

    @property
    def max_tone(self) -> str:
        return "T3" if self.state == "ADULT" else "T1"

    @property
    def sensitive_personal_info_required(self) -> bool:
        return self.state == "CHILD_SENSITIVE"
