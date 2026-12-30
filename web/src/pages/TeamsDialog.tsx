// The MK Prod message extension's dialog in Teams (manifest composeExtensions, worker/teamsbot.ts):
// - share: pick a task; only its title, list, status, due date, assignees, priority and a link go
//   back to Teams, to become a card in the person's message. Nothing is sent until they click Share.
// - create: the message the person right-clicked arrives in the URL fragment (never sent to a
//   server); the task is created and encrypted here like any other edit.
import { useMemo, useState } from 'react';
import { ID, newTask, priorityOf, toInputDate } from '../model';
import { member, useApp } from '../ui';
import { TEAMS_DIALOG, teams } from '../teams';

const TEAMS_APP_ID = '467f5292-20ad-4e05-838a-7d5829115091';

async function submit(result: object) {
  const sdk = await teams();
  if (!sdk) throw new Error('Teams did not answer. Close this window and try again.');
  sdk.dialog.url.submit(result, TEAMS_APP_ID);
}

export function TeamsDialogPanel() {
  if (!TEAMS_DIALOG) return null;
  return <div className="office-dock teams-dialog-dock">{TEAMS_DIALOG === 'share' ? <ShareBar /> : <CreateBar />}</div>;
}

function ShareBar() {
  const { engine, toast } = useApp();
  const [q, setQ] = useState('');
  const [busy, setBusy] = useState(false);
  const statusName = (listId: ID, statusId: ID) => engine.get('spaces', engine.get('lists', listId)?.spaceId)?.statuses.find((s) => s.id === statusId)?.name ?? '';
  const tasks = useMemo(() => {
    const needle = q.trim().toLowerCase();
    return engine.list('tasks').filter((t) => !t.trashedAt && !t.archived && (!needle || t.title.toLowerCase().includes(needle)))
      .sort((a, b) => (b.updated ?? b.created).localeCompare(a.updated ?? a.created)).slice(0, 30);
  }, [engine, engine.version, q]);
  const share = async (id: ID) => {
    const t = engine.get('tasks', id);
    if (!t) return;
    setBusy(true);
    try {
      await submit({
        kind: 'task',
        title: t.title,
        list: engine.get('lists', t.listId)?.name ?? '',
        status: statusName(t.listId, t.statusId),
        due: toInputDate(t.dueDate),
        assignees: t.assigneeIds.map((a) => member(engine, a)?.name ?? '').filter(Boolean).join(', '),
        priority: t.priority ? priorityOf(t.priority).label : '',
        link: `${location.origin}/?ws=${engine.workspace.id}#/home?task=${t.id}`,
      });
    } catch (e) { toast((e as Error).message); setBusy(false); }
  };
  return (
    <div className="office-bar col">
      <div className="small muted">💬 Share a task in this conversation. Everyone in it will see the title and the details below it.</div>
      <input className="input" placeholder="Search tasks" value={q} onChange={(e) => setQ(e.target.value)} autoFocus />
      <div className="col" style={{ maxHeight: 220, overflow: 'auto', gap: 4 }}>
        {tasks.map((t) => (
          <div key={t.id} className="row" style={{ gap: 6, alignItems: 'center' }}>
            <div className="ellipsis" style={{ flex: 1 }}>
              {t.title}
              <span className="small muted"> · {engine.get('lists', t.listId)?.name} · {statusName(t.listId, t.statusId)}</span>
            </div>
            <button className="btn primary sm" disabled={busy} onClick={() => share(t.id)}>Share</button>
          </div>
        ))}
        {!tasks.length && <div className="small muted">No tasks match.</div>}
      </div>
    </div>
  );
}

interface Incoming { text: string; from: string; link: string }

function readFragment(): Incoming | null {
  let m: string | null = null;
  try { m = sessionStorage.getItem('mkprod.teams.msg'); } catch { /* storage blocked */ }
  if (!m) return null;
  try {
    const bytes = Uint8Array.from(atob(m.replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0));
    const v = JSON.parse(new TextDecoder().decode(bytes));
    return { text: String(v.text ?? ''), from: String(v.from ?? ''), link: String(v.link ?? '') };
  } catch { return null; }
}

function CreateBar() {
  const { engine, toast } = useApp();
  const [msg] = useState(readFragment);
  const lists = engine.list('lists').filter((l) => !l.archived);
  const [listId, setListId] = useState<ID>('');
  const firstLine = msg?.text.split('\n').find((l) => l.trim())?.trim() ?? '';
  const [title, setTitle] = useState(firstLine.slice(0, 200));
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState('');
  const list = engine.get('lists', listId) ?? lists[0];
  if (done) return <div className="office-bar">✅ Task created in MK Prod: <b>{done}</b></div>;
  if (!msg) return <div className="office-bar small muted">No message came with this window. Close it and try again from the message's ⋯ menu.</div>;

  const create = async () => {
    const st = engine.get('spaces', list?.spaceId)?.statuses[0];
    if (!list || !st) { toast('Create a list first'); return; }
    setBusy(true);
    try {
      const t = newTask(list.id, title.trim().slice(0, 200) || 'Task from Teams', st.id, member(engine, engine.me));
      t.details = [msg.from && `From ${msg.from} in Microsoft Teams`, msg.link && msg.link.startsWith('https://teams.microsoft.com/') ? msg.link : '', '', msg.text].filter((l, i) => l || i === 2).join('\n');
      engine.put('tasks', t);
      await engine.sync();
      sessionStorage.removeItem('mkprod.teams.msg');
      setDone(t.title);
      await new Promise((r) => setTimeout(r, 1200));
      await submit({ kind: 'created', title: t.title });
    } catch (e) { toast((e as Error).message); setBusy(false); }
  };
  return (
    <div className="office-bar col">
      <div className="small muted">💬 New task from {msg.from || 'a Teams message'}</div>
      <input className="input" value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Task title" />
      <div className="small muted ellipsis">{msg.text.slice(0, 160)}</div>
      {engine.canWrite ? (
        <div className="row wrap" style={{ gap: 6 }}>
          <select className="input" value={list?.id ?? ''} onChange={(e) => setListId(e.target.value)} style={{ maxWidth: 180 }}>
            {lists.map((l) => <option key={l.id} value={l.id}>{l.name}</option>)}
          </select>
          <button className="btn primary sm" disabled={!list || busy} onClick={create}>{busy ? 'Saving…' : 'Create task'}</button>
        </div>
      ) : <div className="small muted">Viewers can't add tasks in this workspace.</div>}
    </div>
  );
}
