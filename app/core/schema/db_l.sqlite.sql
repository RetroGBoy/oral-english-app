-- DB-L: on-device encrypted SQLite (single source of truth)
-- All tables stay on device. No audio bytes, transcripts or voiceprints are stored.

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS identity (
    local_user_id   TEXT PRIMARY KEY,
    account_id_hash TEXT,
    pairing_token   TEXT,
    created_at      INTEGER NOT NULL,
    consent_version TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS dsr_state (
    item_id        TEXT PRIMARY KEY,
    difficulty     REAL NOT NULL DEFAULT 0.5,
    stability      REAL NOT NULL DEFAULT 0.0,
    retrievability REAL NOT NULL DEFAULT 0.0,
    due_at         INTEGER NOT NULL,
    reps           INTEGER NOT NULL DEFAULT 0,
    lapses         INTEGER NOT NULL DEFAULT 0,
    updated_at     INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS session_result (
    session_id      TEXT PRIMARY KEY,
    task_id         TEXT NOT NULL,
    started_at      INTEGER NOT NULL,
    completed_at    INTEGER,
    intelligibility INTEGER CHECK (intelligibility BETWEEN 0 AND 4),
    hint_level      INTEGER CHECK (hint_level BETWEEN 0 AND 5),
    repaired        INTEGER CHECK (repaired IN (0, 1)),
    self_rating     INTEGER CHECK (self_rating BETWEEN 1 AND 5),
    degraded_mode   TEXT
);

CREATE TABLE IF NOT EXISTS engagement_event (
    event_id      TEXT PRIMARY KEY,
    event_type    TEXT NOT NULL,  -- active_review | voluntary_extra | return_after_frustration | self_open | interest_self_rating
    occurred_at   INTEGER NOT NULL,
    evidence_ref  TEXT
);

CREATE TABLE IF NOT EXISTS feedback_evidence (
    evidence_id   TEXT PRIMARY KEY,
    session_id    TEXT NOT NULL,
    dimension     TEXT NOT NULL,  -- energy | interest | persistence | safety
    tone_tier     TEXT NOT NULL,  -- T1 | T2 | T3
    intensity     TEXT NOT NULL,  -- E0..E4
    rule_id       TEXT NOT NULL,
    created_at    INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS sync_queue (
    snapshot_seq      INTEGER PRIMARY KEY,
    payload_json      TEXT NOT NULL,  -- MUST validate against db_u_sync.json
    created_at_bucket TEXT NOT NULL,
    acked             INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_dsr_due ON dsr_state(due_at);
CREATE INDEX IF NOT EXISTS idx_engagement_time ON engagement_event(occurred_at);
