// Admin card: post this workspace's task and order updates to a Microsoft Teams channel,
// through a Teams Workflows webhook. See web/worker/teams.ts and teams/README.md.
import { useEffect, useState } from 'react';
import { api } from '../sync';
import { useApp } from '../ui';

interface State { connected: boolean; host: string; details: boolean }

export function TeamsChannelCard() {
  const { engine, toast } = useApp();
  const base = `/api/workspaces/${engine.workspace.id}/teams`;
  const [st, setSt] = useState<State | null>(null);
  const [url, setUrl] = useState('');
  const [busy, setBusy] = useState(false);
  useEffect(() => { api<State>(base).then(setSt).catch((e) => toast((e as Error).message)); }, [base]);
  const run = async (f: () => Promise<State | void>, done?: string) => {
    setBusy(true);
    try { const r = await f(); if (r) setSt(r); if (done) toast(done); } catch (e) { toast((e as Error).message); } finally { setBusy(false); }
  };
  if (!st) return <div className="card"><h2>Microsoft Teams channel</h2><p className="muted">Loading…</p></div>;
  return (
    <div className="card col">
      <h2>Microsoft Teams channel</h2>
      <p className="small muted">
        Post new tasks, status changes, assignments, comments and order approvals to a Teams channel.
        In Teams, open the channel › ⋯ › <b>Workflows</b> › “Post to a channel when a webhook request is received”, finish the steps, then paste the URL it gives you here.
      </p>
      {st.connected ? (
        <div className="row wrap">
          <span className="small">✅ Connected ({st.host})</span>
          <button className="btn" disabled={busy} onClick={() => run(() => api(`${base}/test`, { body: {} }), 'Test message sent to Teams')}>Send test message</button>
          <button className="btn ghost" disabled={busy} onClick={() => run(() => api<State>(base, { method: 'PUT', body: { webhook: null } }), 'Teams channel disconnected')}>Disconnect</button>
        </div>
      ) : (
        <div className="row wrap">
          <input className="input grow" placeholder="https://…logic.azure.com/… or …powerplatform.com/…" value={url} onChange={(e) => setUrl(e.target.value)} spellCheck={false} autoComplete="off" />
          <button className="btn primary" disabled={busy || !url.trim()} onClick={() => run(async () => {
            const r = await api<State>(base, { method: 'PUT', body: { webhook: url.trim() } });
            setUrl('');
            await api(`${base}/test`, { body: {} }).catch((e) => toast((e as Error).message));
            return r;
          }, 'Teams channel connected')}>Connect</button>
        </div>
      )}
      <label className="row" style={{ alignItems: 'flex-start', gap: 8 }}>
        <input type="checkbox" checked={st.details} disabled={busy} onChange={(e) => run(() => api<State>(base, { method: 'PUT', body: { details: e.target.checked } }))} style={{ marginTop: 3 }} />
        <span><div>Include task and order titles</div><div className="small muted">When off, Teams only sees who did what kind of thing (“Sara completed a task”). This workspace is end-to-end encrypted; titles posted to Teams are readable by Microsoft and everyone in the channel.</div></span>
      </label>
    </div>
  );
}
