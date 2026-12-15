-- Microsoft Teams channel notifications (Teams "Workflows" webhook, one per workspace).
-- The URL is a capability (anyone holding it can post to that channel), so the API never
-- returns it, only its host. teams_details = 1 lets posts carry task titles in plain text;
-- by default posts only say who did what kind of thing, because workspace data is end-to-end encrypted.
ALTER TABLE workspaces ADD COLUMN teams_webhook TEXT;
ALTER TABLE workspaces ADD COLUMN teams_details INTEGER NOT NULL DEFAULT 0;
