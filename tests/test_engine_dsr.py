import sys, os
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "app", "core"))
from engine.dsr import DSRState, retrievability, is_due, next_state, schedule_queue, MIN_TARGET, MAX_TARGET

NOW = 1_760_000_000


def test_retrievability_decays_monotonically():
    values = [retrievability(d, 10.0) for d in (0, 1, 5, 10, 50)]
    assert values == sorted(values, reverse=True)
    assert values[0] == 1.0 and values[-1] < 0.01
    assert retrievability(5.0, 0.0) == 0.0


def test_success_grows_stability_and_failure_adds_lapse():
    s0 = DSRState()
    s1 = next_state(s0, True, hint_level=0, now=NOW)
    assert s1.stability > s0.stability and s1.reps == 1 and s1.lapses == 0
    assert MIN_TARGET <= s1.retrievability <= MAX_TARGET
    assert s1.due_at > NOW
    s2 = next_state(s1, False, hint_level=4, now=s1.due_at + 86400)
    assert s2.lapses == 1 and s2.stability < s1.stability
    assert s2.difficulty > s1.difficulty


def test_hint_level_and_target_guards():
    for bad in (-1, 6):
        try:
            next_state(DSRState(), True, hint_level=bad, now=NOW)
            assert False, "expected assertion"
        except AssertionError:
            pass
    for bad in (0.5, 0.99):
        try:
            next_state(DSRState(), True, target=bad, now=NOW)
            assert False, "expected assertion"
        except AssertionError:
            pass


def test_schedule_prioritizes_due_over_new_and_orders_overdue():
    states = {
        "a": DSRState(stability=2.0, due_at=NOW - 200000, reps=2),
        "b": DSRState(stability=2.0, due_at=NOW - 100000, reps=2),
        "c": DSRState(stability=2.0, due_at=NOW + 500000, reps=2),
    }
    q = schedule_queue(states, ["new_1", "new_2", "new_3"], now=NOW, due_limit=2, new_limit=1)
    assert q == ["a", "b", "new_1"]
    assert not is_due(states["c"], NOW)
