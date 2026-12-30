CREATE TABLE alert_channels (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    channel_type VARCHAR(20) NOT NULL, -- 'DISCORD' හෝ 'WEBHOOK'
    target_url VARCHAR(2048) NOT NULL,
    secret VARCHAR(255),               -- Custom WEBHOOK වල HMAC signing සඳහා (Discord වලට NULL)
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_alert_channels_workspace_enabled
    ON alert_channels(workspace_id, enabled);
