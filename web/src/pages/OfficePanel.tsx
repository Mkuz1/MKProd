// The extra bar MK Prod shows inside Office add-in panes (see src/office.ts):
// - Outlook: turn the open email into a task or a purchase order (encrypted here, like any edit).
// - Excel: put tasks, orders or budget figures in a worksheet as a table.
import { useEffect, useState } from 'react';
import { ID, PALETTE, fromInputDate, toInputDate, newList, newOrderDraft, newSpace, newTask, uid } from '../model';
import { cleanSubject, emailToTask, newestMessage } from '../emailTask';
import { draftTasks, draftNotes } from './Tasks';
import { askText } from '../dialogs';
import { orderAmount } from '../finance';
import { member, useApp } from '../ui';
import { EmailDraft, OFFICE_HOST, currentEmail, officeProblem, onEmailChange, writeSheet } from '../office';
import { OrderEditor } from './Finance';
import type { Order } from '../model';

export function OfficePanel() {
  const [hidden, setHidden] = useState(false);
  const [taskOpen, setTaskOpen] = useState(() => location.hash.includes('task='));
  useEffect(() => {
    const f = () => setTaskOpen(location.hash.includes('task='));
    window.addEventListener('hashchange', f);
    return () => window.removeEventListener('hashchange', f);
  }, []);
  if (!OFFICE_HOST) return null;
  // Keep the bar mounted (it remembers the email) but out of the way while the task form is open.
  const style = taskOpen ? { display: 'none' } : undefined;
  if (hidden) return <button className="btn sm office-show" style={style} onClick={() => setHidden(false)}>{OFFICE_HOST === 'outlook' ? '📧' : '📊'} MK Prod</button>;
  return (
    <div className="office-dock" style={style}>
      <button className="btn ghost sm office-hide" title="Hide" onClick={() => setHidden(true)}>✕</button>
      {OFFICE_HOST === 'outlook' ? <OutlookBar /> : <ExcelBar />}
    </div>
  );
}

function OutlookBar() {
  const { engine, fin, openTask, toast } = useApp();
  const [mail, setMail] = useState<EmailDraft | null | undefined>(undefined);
  const lists = engine.list('lists').filter((l) => !l.archived);
  const [listId, setListId] = useState<ID>('');
  const [order, setOrder] = useState<Order | null>(null);
  const [made, setMade] = useState<{ id: ID; title: string } | null>(null);
  const load = () => currentEmail().then((m) => { setMail(m); setMade(null); }).catch(() => setMail(null));
  useEffect(() => {
    load();
    onEmailChange(load);
    const created = (e: Event) => setMade((e as CustomEvent<{ id: ID; title: string }>).detail);
    window.addEventListener('mkprod:task-created', created);
    return () => window.removeEventListener('mkprod:task-created', created);
  }, []);
  const list = engine.get('lists', listId) ?? lists[0];
  if (mail === undefined) return <div className="office-bar small muted">Reading the email…</div>;
  if (!mail) return (
    <div className="office-bar small muted col">
      <div>Open an email in Outlook to turn it into a task or an order.</div>
      {officeProblem && <div>({officeProblem})</div>}
      <button className="btn sm" onClick={() => { setMail(undefined); void load(); }}>Try again</button>
    </div>
  );
  const from = [mail.fromName, mail.fromEmail && `<${mail.fromEmail}>`].filter(Boolean).join(' ');

  // A new workspace has no lists yet: make one here (in a space called "Email") instead of sending people to the sidebar.
  const addList = async () => {
    const name = (await askText('Name of the new list', 'From email'))?.trim();
    if (!name) return;
    let space = engine.list('spaces').find((x) => x.name === 'Email');
    if (!space) { space = newSpace('Email', PALETTE[engine.list('spaces').length % PALETTE.length]); engine.put('spaces', space); }
    const l = newList(space.id, name);
    engine.put('lists', l);
    setListId(l.id);
  };
  // ＋ Task opens the full task form (the task drawer), already filled in from the email, with
  // "Create task" / "Discard" at the top. Until "Create task" the task is a hidden draft.
  const startTask = () => {
    const st = engine.get('spaces', list?.spaceId)?.statuses[0];
    if (!list || !st) { toast('Create a list first'); return; }
    const d = emailToTask(mail);
    const t = newTask(list.id, d.title, st.id, member(engine, engine.me));
    const head = [`From: ${from}`, mail.received ? `Received: ${new Date(mail.received).toLocaleString()}` : ''].filter(Boolean).join('\n');
    t.details = `${head}\n\n${d.body.slice(0, 4000)}`;
    t.priority = d.priority;
    t.assigneeIds = [engine.me];
    const due = fromInputDate(d.due);
    if (due) t.dueDate = due;
    if (d.todos.length) t.checklists = [{ id: uid(), name: 'From the email', items: d.todos.map((text) => ({ id: uid(), text, done: false })) }];
    t.archived = true;
    draftTasks.add(t.id);
    if (d.dueWhy) draftNotes.set(t.id, `due date from “${d.dueWhy}”`);
    engine.put('tasks', t);
    setMade(null);
    openTask(t.id);
  };
  const makeOrder = () => {
    const entities = engine.list('entities');
    if (!entities.length) { toast('Add an entity in Finance settings first'); return; }
    const o = newOrderDraft(entities[0].id, engine.me);
    setOrder({ ...o, title: cleanSubject(mail.subject).slice(0, 200), supplier: mail.fromName || mail.fromEmail, supplierEmail: mail.fromEmail, notes: `From ${from}\n\n${newestMessage(mail.body).slice(0, 1500)}` });
  };
  const listPicker = lists.length ? (
    <select className="input" value={list?.id ?? ''} onChange={(e) => setListId(e.target.value)} title="List for the new task">
      {lists.map((l) => <option key={l.id} value={l.id}>{l.name}</option>)}
    </select>
  ) : <button className="btn" onClick={addList}>＋ New list</button>;

  return (
    <div className="office-bar col">
      <div className="office-mail">
        <span className="ic">📧</span>
        <span className="txt">
          <strong className="ellipsis">{cleanSubject(mail.subject)}</strong>
          <span className="small muted ellipsis">{mail.fromName || mail.fromEmail}</span>
        </span>
      </div>
      {made && (
        <div className="office-done small">
          <span className="grow ellipsis">✅ Created: {made.title}</span>
          <button className="btn sm" onClick={() => openTask(made.id)}>Open</button>
        </div>
      )}
      {engine.canWrite ? (
        <div className="office-actions">
          {listPicker}
          <button className="btn primary" disabled={!list} onClick={startTask}>＋ Task</button>
          <button className="btn wide" onClick={makeOrder} disabled={!fin}>＋ Purchase order</button>
        </div>
      ) : <div className="small muted">Viewers can't add tasks in this workspace.</div>}
      {order && <OrderEditor draft={order} onClose={() => setOrder(null)} />}
    </div>
  );
}

function ExcelBar() {
  const { engine, fin, toast } = useApp();
  const [busy, setBusy] = useState('');
  const run = async (what: string, f: () => Promise<void>) => {
    setBusy(what);
    try { await f(); toast(`${what} written to the sheet`); } catch (e) { toast((e as Error).message); } finally { setBusy(''); }
  };
  const statusName = (listId: ID, statusId: ID) => engine.get('spaces', engine.get('lists', listId)?.spaceId)?.statuses.find((s) => s.id === statusId)?.name ?? '';
  const tasks = () => writeSheet('MK Tasks', ['Title', 'List', 'Status', 'Assignees', 'Due', 'Priority', 'Created'],
    engine.list('tasks').filter((t) => !t.trashedAt && !t.archived).map((t) => [
      t.title, engine.get('lists', t.listId)?.name ?? '', statusName(t.listId, t.statusId),
      t.assigneeIds.map((a) => member(engine, a)?.name ?? '').filter(Boolean).join(', '), toInputDate(t.dueDate), t.priority, t.created.slice(0, 10),
    ]));
  const orders = () => writeSheet('MK Orders', ['Number', 'Type', 'Title', 'Entity', 'Supplier', 'Amount', 'Currency', 'Status', 'Requested by', 'Requested', 'PO'],
    engine.list('orders').map((o) => [
      o.number, o.type, o.title, fin.entity(o.entityId)?.name ?? '', o.supplier, orderAmount(o), o.currency, o.status,
      member(engine, o.requestedBy)?.name ?? '', toInputDate(o.requestedDate), o.poNumber,
    ]));
  const budgets = () => writeSheet('MK Budgets', ['Entity', 'Year', 'Category', 'Line', 'Allocated', 'Spent', 'Committed', 'Pending', 'Remaining'],
    engine.list('budgets').flatMap((b) => b.lineItems.map((l) => {
      const f = fin.figures(b.id, l.id);
      return [fin.entity(b.entityId)?.name ?? '', b.year, b.category, l.name, f.allocated, f.spent, f.committed, f.pending, f.allocated - f.spent - f.committed];
    })));
  return (
    <div className="office-bar col">
      <div className="small muted">📊 Put MK Prod data in this workbook (a new sheet each, replaced when you run it again)</div>
      <div className="row wrap" style={{ gap: 6 }}>
        <button className="btn sm" disabled={!!busy} onClick={() => run('Tasks', tasks)}>Tasks</button>
        <button className="btn sm" disabled={!!busy} onClick={() => run('Orders', orders)}>Orders</button>
        <button className="btn sm" disabled={!!busy} onClick={() => run('Budgets', budgets)}>Budgets</button>
        {busy && <span className="small muted">Writing {busy.toLowerCase()}…</span>}
      </div>
      <div className="small muted">Values are decrypted in this pane and written into your workbook as plain cells.</div>
    </div>
  );
}
