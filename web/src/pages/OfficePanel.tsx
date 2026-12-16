// The extra bar MK Prod shows inside Office add-in panes (see src/office.ts):
// - Outlook: turn the open email into a task or a purchase order (encrypted here, like any edit).
// - Excel: put tasks, orders or budget figures in a worksheet as a table.
import { useEffect, useState } from 'react';
import { ID, PALETTE, newList, newOrderDraft, newSpace, newTask } from '../model';
import { askText } from '../dialogs';
import { orderAmount } from '../finance';
import { member, useApp } from '../ui';
import { EmailDraft, OFFICE_HOST, currentEmail, officeProblem, onEmailChange, writeSheet } from '../office';
import { OrderEditor } from './Finance';
import type { Order } from '../model';

export function OfficePanel() {
  const [hidden, setHidden] = useState(false);
  if (!OFFICE_HOST) return null;
  if (hidden) return <button className="btn sm office-show" onClick={() => setHidden(false)}>{OFFICE_HOST === 'outlook' ? '📧' : '📊'} MK Prod</button>;
  return (
    <div className="office-dock">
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
  const load = () => currentEmail().then(setMail).catch(() => setMail(null));
  useEffect(() => {
    load();
    onEmailChange(load);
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
  const details = [`From: ${from}`, mail.received ? `Received: ${new Date(mail.received).toLocaleString()}` : '', '', mail.body.slice(0, 4000)].filter((l, i) => l || i === 2).join('\n');

  const makeTask = () => {
    const st = engine.get('spaces', list?.spaceId)?.statuses[0];
    if (!list || !st) { toast('Create a list first'); return; }
    const t = newTask(list.id, mail.subject.slice(0, 200), st.id, member(engine, engine.me));
    t.details = details;
    engine.put('tasks', t);
    openTask(t.id);
    toast('Task created from the email');
  };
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
  const makeOrder = () => {
    const entities = engine.list('entities');
    if (!entities.length) { toast('Add an entity in Finance settings first'); return; }
    const o = newOrderDraft(entities[0].id, engine.me);
    setOrder({ ...o, title: mail.subject.slice(0, 200), supplier: mail.fromName || mail.fromEmail, supplierEmail: mail.fromEmail, notes: `From ${from}\n\n${mail.body.slice(0, 1500)}` });
  };
  return (
    <div className="office-bar col">
      <div className="small muted">📧 This email</div>
      <div className="ellipsis" style={{ fontWeight: 600 }}>{mail.subject}</div>
      <div className="small muted ellipsis">{from}</div>
      {engine.canWrite ? (
        <div className="row wrap" style={{ gap: 6 }}>
          {lists.length ? (
            <select className="input" value={list?.id ?? ''} onChange={(e) => setListId(e.target.value)} style={{ maxWidth: 160 }}>
              {lists.map((l) => <option key={l.id} value={l.id}>{l.name}</option>)}
            </select>
          ) : <button className="btn sm" onClick={addList}>＋ New list</button>}
          <button className="btn primary sm" disabled={!list} onClick={makeTask}>＋ Task</button>
          <button className="btn sm" onClick={makeOrder} disabled={!fin}>＋ Purchase order</button>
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
      t.assigneeIds.map((a) => member(engine, a)?.name ?? '').filter(Boolean).join(', '), t.dueDate?.slice(0, 10) ?? '', t.priority, t.created.slice(0, 10),
    ]));
  const orders = () => writeSheet('MK Orders', ['Number', 'Type', 'Title', 'Entity', 'Supplier', 'Amount', 'Currency', 'Status', 'Requested by', 'Requested', 'PO'],
    engine.list('orders').map((o) => [
      o.number, o.type, o.title, fin.entity(o.entityId)?.name ?? '', o.supplier, orderAmount(o), o.currency, o.status,
      member(engine, o.requestedBy)?.name ?? '', o.requestedDate.slice(0, 10), o.poNumber,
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
