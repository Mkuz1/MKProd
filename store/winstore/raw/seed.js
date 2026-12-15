(() => {
  const uid = () => crypto.randomUUID().toUpperCase();
  const now = new Date(); const iso = (d) => d.toISOString();
  const day = (n) => { const d = new Date(now); d.setDate(d.getDate() + n); d.setHours(12, 0, 0, 0); return iso(d); };
  const st = { todo: uid(), prog: uid(), rev: uid(), done: uid() };
  const space = { id: uid(), name: 'Green Valley', colorHex: '#1F8A70', icon: 'square.grid.2x2', isPrivate: false, fields: [], idPrefix: 'GV',
    statuses: [{ id: st.todo, name: 'To Do', colorHex: '#87909E', kind: 'open' }, { id: st.prog, name: 'In Progress', colorHex: '#5B8DEF', kind: 'active' }, { id: st.rev, name: 'Review', colorHex: '#F0A33A', kind: 'active' }, { id: st.done, name: 'Complete', colorHex: '#3DBE7A', kind: 'done' }] };
  const space2 = { id: uid(), name: 'Marketing', colorHex: '#E0598B', icon: 'square.grid.2x2', isPrivate: false, fields: [], statuses: space.statuses.map(s => ({ ...s, id: uid() })) };
  const L1 = { id: uid(), spaceId: space.id, name: 'Site works', archived: false };
  const L2 = { id: uid(), spaceId: space.id, name: 'Procurement', archived: false };
  const L3 = { id: uid(), spaceId: space2.id, name: 'Launch campaign', archived: false };
  let n = 0;
  const task = (list, title, status, pri, due, tags = [], extra = {}) => ({ id: uid(), listId: list.id, title, details: '', statusId: status, priority: pri, assigneeIds: [], watcherIds: [], tags,
    recurrence: 'none', checklists: [], comments: [], attachments: [], blockedBy: [], linkedTaskIds: [], customValues: [], activity: [{ id: uid(), date: day(-10), text: 'Sara Al Mansoori created this task' }],
    created: day(-10), updated: day(-1), order: ++n, archived: false, isMilestone: false, number: n, startDate: day(due - 6), dueDate: day(due), ...extra });
  const s2 = Object.fromEntries(['todo','prog','rev','done'].map((k, i) => [k, space2.statuses[i].id]));
  const tasks = [
    task(L1, 'Site survey and soil tests', st.done, 2, -12, ['survey']),
    task(L1, 'Building permit application', st.done, 3, -6, ['permits']),
    task(L1, 'Install solar panel mounts (row A–D)', st.prog, 3, 4, ['solar'], { checklists: [{ id: uid(), name: 'Rows', items: [{ id: uid(), text: 'Row A', done: true }, { id: uid(), text: 'Row B', done: true }, { id: uid(), text: 'Row C', done: false }, { id: uid(), text: 'Row D', done: false }] }] }),
    task(L1, 'Battery room ventilation', st.prog, 2, 7, ['storage']),
    task(L1, 'Water recycling unit foundations', st.todo, 2, 12, ['water']),
    task(L1, 'Safety inspection', st.rev, 4, 2, ['safety']),
    task(L1, 'Irrigation sensor layout', st.todo, 1, 16, ['irrigation']),
    task(L2, 'Compare battery storage quotes', st.done, 3, -4, ['quotes']),
    task(L2, 'Order 420 solar panels', st.rev, 4, 1, ['order']),
    task(L2, 'Negotiate maintenance contract', st.prog, 2, 9, ['contract']),
    task(L2, 'Sensor supplier shortlist', st.todo, 1, 14, ['quotes']),
    task(L3, 'Press release draft', s2.prog, 2, 5, ['pr']),
    task(L3, 'Opening day photos', s2.todo, 1, 20, ['media']),
    task(L3, 'Community open day plan', s2.rev, 3, 8, ['event']),
  ];
  const ent = { id: uid(), name: 'Green Valley Farms', code: 'GVF', approvalLevels: [], roles: [] };
  const y = now.getFullYear();
  const lines = [['Solar equipment', 950000], ['Battery storage', 560000], ['Water recycling', 400000], ['Sensors and IT', 200000], ['Installation', 290000]].map(([name, allocated]) => ({ id: uid(), name, allocated, notes: '' }));
  const budget = { id: uid(), entityId: ent.id, year: y, category: 'Operations', notes: 'Green Valley project budget', lineItems: lines, created: day(-40) };
  const order = (num, title, supplier, line, items, status, d) => ({ id: uid(), number: num, type: 'order', title, entityId: ent.id, budgetId: budget.id, lineItemId: line.id, supplier, supplierEmail: '',
    items: items.map(([name, qty, unitPrice]) => ({ id: uid(), name, qty, unitPrice })), currency: 'AED', poNumber: 'PO-' + (2400 + num), lpo: '', itemCategory: 'Other', status, isUnbudgeted: false,
    requestedBy: '', requestedDate: day(d), trackingNumber: '', deliveryNotes: '', notes: '', history: [], updated: day(d + 1) });
  const orders = [
    order(1, 'Solar panels 550 W', 'SunCore', lines[0], [['Solar panel 550 W', 420, 2100]], 'Ordered', -9),
    order(2, 'Lithium battery packs', 'VoltWay', lines[1], [['Battery pack 100 kWh', 6, 90000]], 'Approved', -6),
    order(3, 'Mounting rails and clamps', 'SunCore', lines[0], [['Rail 4 m', 300, 85], ['Clamp set', 600, 12]], 'Delivered', -20),
    order(4, 'Water recycling unit', 'AquaLoop', lines[2], [['Recycling unit', 3, 130000]], 'Pending Approval', -2),
    order(5, 'Soil moisture sensors', 'FieldIQ', lines[3], [['Sensor', 250, 750]], 'Pending Approval', -1),
    order(6, 'Safety equipment', 'SafeWork', lines[4], [['Harness kit', 12, 950], ['Helmet', 20, 120]], 'Completed', -25),
  ];
  const contracts = [
    { id: uid(), entityId: ent.id, title: 'Solar maintenance', supplier: 'SunCore', type: 'Maintenance', value: 48000, startDate: day(-30), endDate: day(335), autoRenew: true, terminated: false, contact: '', email: '', phone: '', notes: '' },
    { id: uid(), entityId: ent.id, title: 'Site security', supplier: 'GuardPro', type: 'Service', value: 36000, startDate: day(-200), endDate: day(25), autoRenew: false, terminated: false, contact: '', email: '', phone: '', notes: '' },
    { id: uid(), entityId: ent.id, title: 'Equipment lease', supplier: 'LiftHire', type: 'Lease', value: 22000, startDate: day(-60), endDate: day(120), autoRenew: false, terminated: false, contact: '', email: '', phone: '', notes: '' },
  ];
  const extra = [['spaces', space], ['spaces', space2], ['lists', L1], ['lists', L2], ['lists', L3], ...tasks.map(t => ['tasks', t]), ['entities', ent], ['budgets', budget], ...orders.map(o => ['orders', o]), ...contracts.map(c => ['contracts', c])];
  window.__mkSeedExtra = extra;
  const orig = Storage.prototype.setItem;
  Storage.prototype.setItem = function (k, v) {
    if (this === window.sessionStorage && k.startsWith('mkprod.seed:')) {
      const arr = JSON.parse(v).filter(([kind]) => kind !== 'spaces' && kind !== 'lists');
      v = JSON.stringify([...arr, ...extra]);
    }
    return orig.call(this, k, v);
  };
})();
