// The MK Apps AI staff's task log, written by the agents from MKStaff (the private 3D office).
// Shown only to accounts listed in the AGENT_VIEWERS Worker secret; everyone else gets 404.
import { useEffect, useMemo, useState } from 'react';
import { api } from '../sync';

interface AgentTask { id: string; agent: string; title: string; details: string; status: 'todo' | 'doing' | 'blocked' | 'done'; source: string; private: boolean; note: string; created_at: string; updated_at: string }

const AGENTS: Record<string, string> = {
  'mk-lead': 'Lead', 'mk-scout': 'Scout', 'mk-builder': 'Builder', 'mk-checker': 'Checker',
  'mk-social-manager': 'Social Manager', 'mk-creator': 'Creator', 'mk-community': 'Community', 'mk-analyst': 'Analyst', 'mk-hr': 'HR',
  'mk-qa': 'QA', 'mk-translator': 'Translation', 'mk-keys': 'Keys audit', 'mk-aso': 'ASO',
  'mk-religious': 'Religious content', 'mk-partnerships': 'Partnerships', 'mk-video': 'Video',
};
const STATUS = ['todo', 'doing', 'blocked', 'done'] as const;
const LABEL: Record<string, string> = { todo: 'To do', doing: 'In progress', blocked: 'Blocked', done: 'Done' };
const COLOR: Record<string, string> = { todo: '#8b8fa3', doing: '#5B8DEF', blocked: '#E5484D', done: '#3DBE7A' };

export function AgentTasksPage() {
  const [tasks, setTasks] = useState<AgentTask[] | null>(null);
  const [agent, setAgent] = useState('all');
  const [showDone, setShowDone] = useState(false);
  const [error, setError] = useState('');
  const load = () => api<{ tasks: AgentTask[] }>('/api/agent-tasks?limit=500').then((d) => { setTasks(d.tasks); setError(''); }).catch((e) => setError((e as Error).message));
  useEffect(() => { load(); const t = setInterval(load, 60_000); return () => clearInterval(t); }, []);

  const shown = useMemo(() => (tasks ?? []).filter((t) => (agent === 'all' || t.agent === agent) && (showDone || t.status !== 'done')), [tasks, agent, showDone]);
  const counts = useMemo(() => (tasks ?? []).reduce<Record<string, number>>((m, t) => { if (t.status !== 'done') m[t.agent] = (m[t.agent] ?? 0) + 1; return m; }, {}), [tasks]);

  const setStatus = async (t: AgentTask, status: AgentTask['status']) => {
    setTasks((ts) => ts?.map((x) => (x.id === t.id ? { ...x, status } : x)) ?? null);
    try { await api(`/api/agent-tasks/${t.id}`, { method: 'PATCH', body: { status } }); } catch (e) { setError((e as Error).message); load(); }
  };

  return (
    <div className="col" style={{ gap: 14, maxWidth: 1000 }}>
      <div><h1>Agents</h1><div className="muted">Tasks logged by the MK Apps staff in the MKStaff office. Change a status here or there; both show the same list.</div></div>
      {error && <div className="red small">{error}</div>}
      <div className="row wrap" style={{ gap: 6 }}>
        {['all', ...Object.keys(AGENTS)].map((id) => (
          <button key={id} className={`btn sm ${agent === id ? 'primary' : ''}`} onClick={() => setAgent(id)}>
            {id === 'all' ? 'All' : AGENTS[id]}{counts[id] ? ` · ${counts[id]}` : ''}
          </button>
        ))}
        <label className="small muted row" style={{ marginLeft: 'auto', gap: 6 }}><input type="checkbox" checked={showDone} onChange={(e) => setShowDone(e.target.checked)} />Show done</label>
      </div>
      {!tasks && !error && <div className="muted">Loading…</div>}
      {tasks && !shown.length && <div className="card muted">No open tasks{agent !== 'all' ? ` for ${AGENTS[agent] ?? agent}` : ''}.</div>}
      <div className="col" style={{ gap: 8 }}>
        {shown.map((t) => (
          <div key={t.id} className="card row" style={{ alignItems: 'flex-start', gap: 12, opacity: t.status === 'done' ? 0.6 : 1 }}>
            <div className="grow col" style={{ gap: 4, minWidth: 0 }}>
              <strong>{t.title}</strong>
              {t.details && <div className="small muted" style={{ whiteSpace: 'pre-wrap' }}>{t.details}</div>}
              {t.note && <div className="small">Note: {t.note}</div>}
              <div className="small faint">{AGENTS[t.agent] ?? t.agent} · updated {new Date(t.updated_at).toLocaleString()}{t.private ? ' · 🔒 private' : ''}</div>
            </div>
            <select value={t.status} onChange={(e) => setStatus(t, e.target.value as AgentTask['status'])} style={{ color: COLOR[t.status] }}>
              {STATUS.map((s) => <option key={s} value={s}>{LABEL[s]}</option>)}
            </select>
          </div>
        ))}
      </div>
    </div>
  );
}
