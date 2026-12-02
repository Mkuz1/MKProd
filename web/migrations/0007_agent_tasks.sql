-- Task log for the MK Apps AI staff (MKStaff office and the agents' Claude Code skills).
-- Plain text on purpose: these are work items written by agents, not workspace records,
-- and they are read by MKStaff with a server token. Keep personal data out of them.
CREATE TABLE IF NOT EXISTS agent_tasks (
  id TEXT PRIMARY KEY,
  agent TEXT NOT NULL,
  title TEXT NOT NULL,
  details TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'todo' CHECK (status IN ('todo', 'doing', 'blocked', 'done')),
  source TEXT NOT NULL DEFAULT '',
  private INTEGER NOT NULL DEFAULT 0,
  note TEXT NOT NULL DEFAULT '',
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS agent_tasks_agent ON agent_tasks (agent, updated_at);
CREATE INDEX IF NOT EXISTS agent_tasks_updated ON agent_tasks (updated_at);
