// People doing things at the same moment, against the real Worker: two teammates change one task, two admins
// start an encryption key together. The first part speaks to the API directly (new and older apps); the second
// runs the web app's own sync engine (web/src/sync.ts) for two people. Run through Tests/api/run.sh.
import { AsyncLocalStorage } from 'node:async_hooks';
import fs from 'node:fs';
import { createRequire } from 'node:module';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
const MAIL_DIR = process.argv[2];
const BASE = `http://127.0.0.1:${process.env.PORT ?? 8799}`;
const web = fileURLToPath(new URL('../../web/', import.meta.url));
const b64 = (u) => Buffer.from(u).toString('base64');
const random = (n) => b64(crypto.getRandomValues(new Uint8Array(n)));
const uuid = () => crypto.randomUUID().toUpperCase();
let failures = 0;
const check = (name, ok, extra = '') => { console.log(`${ok ? 'PASS' : 'FAIL'} ${name} ${ok ? '' : extra}`); if (!ok) failures++; };

// The web app's sync engine and encryption, bundled for Node.
const out = path.join(fs.mkdtempSync(path.join(os.tmpdir(), 'mkprod-sync-')), 'sync.mjs');
await createRequire(path.join(web, 'package.json'))('esbuild').build({
  stdin: { contents: "export * from './src/sync'; export { newKeyPair } from './src/crypto';", resolveDir: web },
  bundle: true, format: 'esm', platform: 'node', outfile: out, logLevel: 'error',
});
globalThis.window = globalThis.self = globalThis.top = globalThis;
const { SyncEngine, newKeyPair } = await import(pathToFileURL(out));
fs.rmSync(path.dirname(out), { recursive: true });

// Each engine runs as one person; their requests get that person's token. `beforePush` runs once, after a pull
// and before the push that follows it: exactly where a teammate's change used to get lost.
const person = new AsyncLocalStorage();
let beforePush = null;
const realFetch = globalThis.fetch;
globalThis.fetch = async (url, init = {}) => {
  const who = person.getStore();
  if (!who || !String(url).startsWith('/')) return realFetch(url, init);
  if (beforePush?.who === who && String(url).endsWith('/sync') && JSON.parse(init.body).push.length) {
    const f = beforePush.run;
    beforePush = null;
    await f();
  }
  return realFetch(BASE + url, { ...init, headers: { ...init.headers, Authorization: `Bearer ${who.token}` } });
};

async function call(method, p, body, token, headers = {}) {
  const res = await realFetch(BASE + p, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...headers }, body: body ? JSON.stringify(body) : undefined });
  return { status: res.status, json: await res.json().catch(() => ({})) };
}
async function signup(name) {
  const email = `${name}-${Date.now()}@example.test`;
  const kek = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']);
  const { pair, publicKey, encPrivateKey } = await newKeyPair(kek);
  let r = await call('POST', '/api/auth/signup', { email, name, authKey: random(32), publicKey, encPrivateKey, wantToken: true }, null, { 'CF-Connecting-IP': '198.51.100.20' });
  if (r.status !== 200) throw new Error(`signup ${name}: ${r.status} ${JSON.stringify(r.json)}`);
  const { token, user } = r.json;
  await new Promise((ok) => setTimeout(ok, 800));
  const mail = fs.readdirSync(MAIL_DIR).sort().map((f) => fs.readFileSync(`${MAIL_DIR}/${f}`, 'utf8')).filter((m) => m.includes(`To: <${email}>`)).pop() ?? '';
  const part = mail.split(/--mkp-[^\r\n]+/).find((p) => p.includes('text/plain')) ?? '';
  const code = Buffer.from((part.split(/\r?\n\r?\n/)[1] ?? '').replace(/\s/g, ''), 'base64').toString('utf8').match(/code is: (\d{6})/)?.[1];
  r = await call('POST', '/api/auth/verify', { code }, token);
  if (r.status !== 200) throw new Error(`verify ${name}: ${r.status}`);
  return { name, email, token, id: user.id, session: { user: { ...user, publicKey }, privateKey: pair.privateKey } };
}
const alice = await signup('alice'), bob = await signup('bob');
async function workspace() {
  const ws = (await call('POST', '/api/workspaces', { name: 'Shared' }, alice.token)).json.id;
  const { code } = (await call('POST', `/api/workspaces/${ws}/invites`, { email: bob.email, role: 'admin' }, alice.token)).json;
  const r = await call('POST', '/api/invites/accept', { code }, bob.token);
  if (r.status !== 200) throw new Error(`invite: ${r.status}`);
  return ws;
}

// ---- the API
{
  const ws = await workspace(), id = uuid(), other = uuid();
  const sync = (who, body) => call('POST', `/api/workspaces/${ws}/sync`, body, who.token);
  const row = (data, i = id) => ({ kind: 'tasks', id: i, data });
  const first = await sync(alice, { cursor: 0, strict: true, push: [row({ n: 1 })] });
  check('strict: a new row is stored', first.status === 200 && first.json.conflicts.length === 0 && first.json.records.length === 1);
  const seen = first.json.cursor;
  await sync(bob, { cursor: seen, strict: true, push: [row({ n: 'bob' })] });
  let r = await sync(alice, { cursor: seen, strict: true, push: [row({ n: 'alice' }), row({ n: 'new' }, other)] });
  check('strict: a row changed by a teammate is refused, the rest of the push is stored', r.json.conflicts.length === 1 && r.json.conflicts[0].id === id && r.json.records.some((x) => x.id === other), JSON.stringify(r.json));
  check('strict: the refused push brings the teammate\'s version', r.json.records.find((x) => x.id === id)?.data.n === 'bob');
  r = await sync(alice, { cursor: r.json.cursor, strict: true, push: [row({ n: 'merged' })] });
  check('strict: accepted after the merge', r.json.conflicts.length === 0 && r.json.records[0].data.n === 'merged');
  r = await sync(bob, { cursor: seen, strict: true, push: [{ kind: 'tasks', id, deleted: true }] });
  check('strict: a delete is refused too', r.json.conflicts.length === 1);
  r = await sync(bob, { cursor: seen, push: [row({ n: 'old app' })] });
  check('older apps without strict work as before', r.status === 200 && r.json.records.find((x) => x.id === id).data.n === 'old app');
}
{
  let one = 0;
  for (let i = 0; i < 8; i++) {
    const ws = await workspace();
    const start = (who, tag) => call('POST', `/api/workspaces/${ws}/keys`, { version: 1, wraps: [alice, bob].map((u) => ({ userId: u.id, wrapped: tag + random(80) })) }, who.token);
    const rs = await Promise.all([start(alice, 'AAAA'), start(bob, 'BBBB')]);
    const winner = rs[0].status === 200 ? 'AAAA' : 'BBBB';
    const mine = await Promise.all([alice, bob].map((u) => call('POST', `/api/workspaces/${ws}/sync`, { cursor: 0 }, u.token)));
    if (rs.map((r) => r.status).sort().join() === '200,409' && mine.every((m) => m.json.myKeys.length === 1 && m.json.myKeys[0].wrapped.startsWith(winner))) one++;
  }
  check('two admins starting a key together: one wins, the other is told', one === 8, `${one}/8`);
}

// ---- the web app's sync engine, encrypted
{
  const ws = await workspace();
  const engine = (who, role) => {
    const e = new SyncEngine(who.session, { id: ws, name: 'Shared', role }, () => {});
    const run = (f) => person.run(who, f);
    return { who, e, sync: () => run(() => e.sync()), edit: (id, fn) => run(() => { e.update('tasks', id, fn); clearTimeout(e.debounce); }) };
  };
  const a = engine(alice, 'owner'), b = engine(bob, 'admin');
  const settle = async () => { for (let i = 0; i < 3; i++) { await a.sync(); await b.sync(); await new Promise((r) => setTimeout(r, 250)); } };
  const id = uuid();
  await a.sync();
  person.run(alice, () => { a.e.put('tasks', { id, title: 'Pump', details: '', assigneeIds: [], watcherIds: [], comments: [], updated: '' }); clearTimeout(a.e.debounce); });
  await settle();
  check('engine: both have the task, encrypted', a.e.encrypted && b.e.get('tasks', id)?.title === 'Pump', JSON.stringify([a.e.status, b.e.status]));

  a.edit(id, (t) => { t.dueDate = '2027-01-05'; t.comments.push({ id: 'c-a', authorId: alice.id, text: 'from alice' }); });
  beforePush = { who: alice, run: async () => { b.edit(id, (t) => { t.title = 'Pump 2'; t.comments.push({ id: 'c-b', authorId: bob.id, text: 'from bob' }); }); await b.sync(); } };
  await a.sync();
  check('engine: the teammate really came in between', beforePush === null);
  await settle();
  for (const { who, e } of [a, b]) {
    const t = e.get('tasks', id);
    check(`engine: ${who.name} has both changes and both comments`, t.dueDate === '2027-01-05' && t.title === 'Pump 2' && t.comments.length === 2, JSON.stringify(t));
  }

  // A new key re-encrypts everything, also when a teammate's change lands in the middle.
  beforePush = { who: alice, run: async () => { await b.sync(); b.edit(id, (t) => { t.details = 'during rotation'; }); await b.sync(); } };
  await person.run(alice, () => a.e.rotateKey());
  await settle();
  const raw = (await call('POST', `/api/workspaces/${ws}/sync`, { cursor: 0 }, alice.token)).json;
  check('engine: after a new key every row uses it and nothing is lost', raw.records.every((r) => r.data.v === 2) && a.e.get('tasks', id).details === 'during rotation' && b.e.get('tasks', id).details === 'during rotation', JSON.stringify([a.e.status, b.e.status, raw.records.map((r) => r.data.v)]));
  check('engine: nothing is left to send', a.e.resend.size === 0 && b.e.resend.size === 0);
}

console.log(failures ? `\n${failures} FAILED` : '\nALL PASSED');
process.exit(failures ? 1 : 0);
