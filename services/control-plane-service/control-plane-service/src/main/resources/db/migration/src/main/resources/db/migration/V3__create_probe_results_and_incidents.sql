CREATE TABLE probe_results (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    monitor_id UUID NOT NULL REFERENCES monitors(id) ON DELETE CASCADE,
    workspace_id UUID NOT NULL,
    target_url VARCHAR(2048) NOT NULL,
    success BOOLEAN NOT NULL,
    status_code INT,
    latency_ms BIGINT NOT NULL,
    error_type VARCHAR(50),
    error_message TEXT,
    checked_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_probe_results_monitor_checked
    ON probe_results(monitor_id, checked_at DESC);

CREATE TABLE incidents (
    id UUID PRIMARY KEY,
    monitor_id UUID NOT NULL REFERENCES monitors(id) ON DELETE CASCADE,
    workspace_id UUID NOT NULL,
    state VARCHAR(20) NOT NULL,
    root_cause TEXT,
    started_at TIMESTAMPTZ NOT NULL,
    acknowledged_at TIMESTAMPTZ,
    resolved_at TIMESTAMPTZ
);

CREATE INDEX idx_incidents_workspace_state
    ON incidents(workspace_id, state);

-- එක monitor එකකට එකම වෙලාවේ OPEN හෝ ACKNOWLEDGED incidents දෙකක් හැදීම DB level එකෙන්ම වළක්වනවා
CREATE UNIQUE INDEX uq_one_active_incident_per_monitor
    ON incidents(monitor_id)
    WHERE state IN ('OPEN', 'ACKNOWLEDGED');
