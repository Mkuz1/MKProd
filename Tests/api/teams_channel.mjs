// Microsoft Teams channel posts: admins connect a Workflows webhook, the API never returns its URL,
// posts from /notify reach the webhook once each, and titles only go out when details are on.
// Needs the Worker on :8799 (with TEAMS_TEST_HOST=127.0.0.1) and the SMTP sink writing into MAIL_DIR.
import fs from 'node:fs';
import http from 'node:http';
const BASE = `http://127.0.0.1:${process.env.PORT ?? 8799}`;
const MAIL_DIR = process.argv[2];
const b64 = (u) => Buffer.from(u).toString('base64');
let failures = 0;
const check = (name, ok, extra = '') => { console.log(`${ok ? 'PASS' : 'FAIL'} ${name} ${extra}`); if (!ok) failures++; };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function authKey(email, password) {
  const base = await crypto.subtle.importKey('raw', new TextEncoder().encode(password), 'PBKDF2', false, ['deriveBits']);
  const bits = new Uint8Array(await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt: new TextEncoder().encode('mkprod-v1:' + email), iterations: 1000 }, base, 512));
  return b64(bits.slice(0, 32));
}
async function call(method, path, body, token, headers = {}, raw = false) {
  const res = await fetch(BASE + path, { method, headers: { ...(raw ? {} : { 'Content-Type': 'application/json' }), ...(token ? { Authorization: 'Bearer ' + token } : {}), ...headers }, body: raw ? body : body ? JSON.stringify(body) : undefined });
  if (raw && res.ok && method === 'GET') return { status: res.status, bytes: new Uint8Array(await res.arrayBuffer()), headers: res.headers };
  const text = await res.text();
  let json = {}; try { json = JSON.parse(text); } catch {}
  return { status: res.status, json, headers: res.headers };
}
const pub = () => b64(crypto.getRandomValues(new Uint8Array(65)));
const encKey = () => b64(crypto.getRandomValues(new Uint8Array(60)));

// Read the newest email to `addr` and pull a 6-digit code out of it.
function mailsTo(addr) {
  return fs.readdirSync(MAIL_DIR).sort().map((f) => fs.readFileSync(`${MAIL_DIR}/${f}`, 'utf8')).filter((m) => m.includes(`To: <${addr}>`));
}
function decodeMail(raw) {
  const parts = raw.split(/--mkp-[^\r\n]+/);
  const textPart = parts.find((p) => p.includes('text/plain')) ?? '';
  const b64body = textPart.split(/\r?\n\r?\n/)[1] ?? '';
  return Buffer.from(b64body.replace(/\s/g, ''), 'base64').toString('utf8');
}
function latestCode(addr) {
  const ms = mailsTo(addr);
  const body = decodeMail(ms[ms.length - 1] ?? '');
  return body.match(/code is: (\d{6})/)?.[1];
}

// TOTP (same algorithm as worker/totp.ts) to act as the authenticator app.
const B32 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
function unbase32(s) { const out = []; let bits = 0, v = 0; for (const c of s) { v = (v << 5) | B32.indexOf(c); bits += 5; if (bits >= 8) { out.push((v >>> (bits - 8)) & 255); bits -= 8; } } return new Uint8Array(out); }
async function totp(secret, now = Date.now()) {
  const key = await crypto.subtle.importKey('raw', unbase32(secret), { name: 'HMAC', hash: 'SHA-1' }, false, ['sign']);
  let counter = Math.floor(now / 30000); const msg = new Uint8Array(8);
  for (let i = 7; i >= 0; i--) { msg[i] = counter & 255; counter = Math.floor(counter / 256); }
  const mac = new Uint8Array(await crypto.subtle.sign('HMAC', key, msg)); const o = mac[19] & 15;
  return String((((mac[o] & 127) << 24) | (mac[o + 1] << 16) | (mac[o + 2] << 8) | mac[o + 3]) % 1e6).padStart(6, '0');
}


// Fake Teams Workflows webhook: records every card it receives.
const got = [];
const HOOK_PORT = Number(process.env.PORT ?? 8799) + 2;
const server = http.createServer((req, res) => {
  let data = ''; req.on('data', (c) => (data += c));
  req.on('end', () => { try { got.push(JSON.parse(data)); } catch { got.push(null); } res.writeHead(202); res.end(); });
}).listen(HOOK_PORT, '127.0.0.1');
const HOOK = `http://127.0.0.1:${HOOK_PORT}/workflows/abc/triggers/manual/paths/invoke?sig=secret`;
const texts = (m) => (m?.attachments?.[0]?.content?.body ?? []).map((b) => b.text).join(' | ');

const owner = { email: 'teams-owner@example.test', pw: 'owner-password-123' };
const mate = { email: 'teams-member@example.test', pw: 'mate-password-12345' };

async function newUser(u, name, ipAddr) {
  const r = await call('POST', '/api/auth/signup', { email: u.email, name, authKey: await authKey(u.email, u.pw), publicKey: pub(), encPrivateKey: encKey(), wantToken: true }, null, { 'CF-Connecting-IP': ipAddr });
  u.token = r.json.token; u.id = r.json.user.id;
  await sleep(800);
  await call('POST', '/api/auth/verify', { code: latestCode(u.email) }, u.token);
}
await newUser(owner, 'Sara', '198.51.100.21');
await newUser(mate, 'Omar', '198.51.100.22');
let r = await call('POST', '/api/workspaces', { name: 'Ops' }, owner.token);
const ws = r.json.id;
r = await call('POST', `/api/workspaces/${ws}/invites`, { email: mate.email, role: 'member' }, owner.token);
r = await call('POST', '/api/invites/accept', { code: r.json.code }, mate.token);
check('member joined', r.status === 200);

r = await call('GET', `/api/workspaces/${ws}/teams`, null, owner.token);
check('not connected at first', r.status === 200 && r.json.connected === false);
r = await call('PUT', `/api/workspaces/${ws}/teams`, { webhook: HOOK }, mate.token);
check('member cannot connect', r.status === 403);
r = await call('PUT', `/api/workspaces/${ws}/teams`, { webhook: 'https://evil.example.com/hook' }, owner.token);
check('non-Workflows URL refused', r.status === 400);
r = await call('PUT', `/api/workspaces/${ws}/teams`, { webhook: 'https://outlook.webhook.office.com/webhookb2/x' }, owner.token);
check('retired O365 connector URL refused', r.status === 400);
r = await call('PUT', `/api/workspaces/${ws}/teams`, { webhook: HOOK }, owner.token);
check('owner connects', r.status === 200 && r.json.connected === true && r.json.host === '127.0.0.1');
check('URL is never returned', !JSON.stringify(r.json).includes('sig=secret'));

r = await call('POST', `/api/workspaces/${ws}/teams/test`, {}, owner.token);
await sleep(300);
check('test card delivered', r.status === 200 && got.length === 1 && texts(got[0]).includes('Sara connected this channel'), texts(got[0]));
check('card is an Adaptive Card message', got[0]?.type === 'message' && got[0]?.attachments?.[0]?.contentType === 'application/vnd.microsoft.card.adaptive');

const post = { kind: 'taskCompleted', title: 'Sara completed "Secret launch plan"', lines: ['In Q1'], generic: 'completed a task', dedupe: 'T1:st:done:1' };
r = await call('POST', `/api/workspaces/${ws}/notify`, { notices: [], channel: [post, { kind: 'bogus', title: 'x', lines: [], generic: 'x', dedupe: 'b' }] }, mate.token);
await sleep(500);
check('notify accepted', r.status === 200);
check('one generic post, no title by default', got.length === 2 && texts(got[1]).includes('Omar completed a task') && !texts(got[1]).includes('Secret'), texts(got[1]));
r = await call('POST', `/api/workspaces/${ws}/notify`, { notices: [], channel: [post] }, mate.token);
await sleep(500);
check('same post is not sent twice', got.length === 2);

r = await call('PUT', `/api/workspaces/${ws}/teams`, { details: true }, owner.token);
check('details on', r.json.details === true);
r = await call('POST', `/api/workspaces/${ws}/notify`, { notices: [], channel: [{ ...post, dedupe: 'T1:st:done:2' }] }, mate.token);
await sleep(500);
check('details include the title', got.length === 3 && texts(got[2]).includes('Secret launch plan'), texts(got[2]));

r = await call('PUT', `/api/workspaces/${ws}/teams`, { webhook: null }, owner.token);
check('disconnect', r.json.connected === false);
r = await call('POST', `/api/workspaces/${ws}/notify`, { notices: [], channel: [{ ...post, dedupe: 'T1:st:done:3' }] }, mate.token);
await sleep(500);
check('nothing posted after disconnect', got.length === 3);
r = await call('GET', `/api/workspaces/${ws}/security`, null, owner.token);
const types = (r.json.events ?? []).map((e) => e.type);
check('security log records Teams changes', types.includes('teams_connected') && types.includes('teams_disconnected'), types.join(','));

server.close();
console.log(failures ? `${failures} FAILED` : 'ALL PASSED');
process.exit(failures ? 1 : 0);
