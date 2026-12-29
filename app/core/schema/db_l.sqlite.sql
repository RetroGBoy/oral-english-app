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
    accuracy        INTEGER CHECK (accuracy BETWEEN 0 AND 100),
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

-- Local-only experiment events (AB-01..AB-07). A row carries a variant and a coarse event type
-- plus at most one number (a band or a duration in seconds), never an utterance or an item trace
CREATE TABLE IF NOT EXISTS experiment_event (
    event_id       TEXT PRIMARY KEY,
    experiment_id  TEXT NOT NULL,
    variant        TEXT NOT NULL,  -- A | B
    event_type     TEXT NOT NULL,
    occurred_at    INTEGER NOT NULL,
    value          REAL
);

-- Local crash records (docs/20): exception type name, stack hash and environment only.
-- No message text, no stack text, no file paths, no identifiers.
CREATE TABLE IF NOT EXISTS local_crash_record (
    record_id      TEXT PRIMARY KEY,
    occurred_at    INTEGER NOT NULL,
    app_version    TEXT NOT NULL,
    os_sdk         INTEGER NOT NULL,
    exception_type TEXT NOT NULL,
    stack_hash     TEXT NOT NULL
);

-- User-imported practice sentences, kept on device only. Never contains audio or transcripts.
CREATE TABLE IF NOT EXISTS imported_item (
    item_id        TEXT PRIMARY KEY,
    text           TEXT NOT NULL,
    source_name    TEXT,
    created_at     INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_experiment_time ON experiment_event(occurred_at);
CREATE INDEX IF NOT EXISTS idx_crash_time ON local_crash_record(occurred_at);

-- Local four-stage course progress (course_id -> lead_in / model / practice / check).
-- Stores stage completion only; no utterances, word traces or audio bytes.
CREATE TABLE IF NOT EXISTS course_progress (
    course_id     TEXT NOT NULL,
    stage_key     TEXT NOT NULL,
    completed_at  INTEGER NOT NULL,
    PRIMARY KEY (course_id, stage_key)
);
