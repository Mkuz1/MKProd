// Teams message extension endpoint (/api/teams/bot): only Bot Framework tokens for this bot are
// accepted; shared tasks become an Adaptive Card made only from the submitted fields; a message
// action opens the dialog with the message in the URL fragment; nothing else is answered.
// Needs the Worker on :8799 started with TEAMS_BOT_TEST_JWKS from teams_bot_key.mjs (key file in argv[2]).
import crypto from 'node:crypto';
import fs from 'node:fs';
const BASE = `http://127.0.0.1:${process.env.PORT ?? 8799}`;
const KEY = crypto.createPrivateKey(fs.readFileSync(process.argv[2]));
const BOT = '4933eda9-ea17-422d-aebd-ce1fbe0c2569';
const SERVICE = 'https://smba.trafficmanager.net/emea/';
let failures = 0;
const check = (name, ok, extra = '') => { console.log(`${ok ? 'PASS' : 'FAIL'} ${name} ${extra}`); if (!ok) failures++; };
const b64u = (b) => Buffer.from(b).toString('base64url');

function jwt(claims, { kid = 'test-key', key = KEY } = {}) {
  const now = Math.floor(Date.now() / 1000);
  const head = b64u(JSON.stringify({ alg: 'RS256', kid, typ: 'JWT' }));
  const body = b64u(JSON.stringify({ iss: 'https://api.botframework.com', aud: BOT, nbf: now - 10, exp: now + 3600, serviceurl: SERVICE, ...claims }));
  const sig = crypto.sign('RSA-SHA256', Buffer.from(`${head}.${body}`), key);
  return `${head}.${body}.${b64u(sig)}`;
}
async function post(activity, token) {
  const res = await fetch(BASE + '/api/teams/bot', { method: 'POST', headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: JSON.stringify(activity) });
  const text = await res.text();
  let json = null; try { json = JSON.parse(text); } catch {}
  return { status: res.status, json };
}

const share = { type: 'invoke', name: 'composeExtension/submitAction', serviceUrl: SERVICE,
  value: { commandId: 'shareTask', data: { kind: 'task', title: 'Order 20 chairs', list: 'Office', status: 'In progress', due: '2026-12-20', priority: 'High', link: BASE + '/?ws=X#/home?task=1', secret: 'must not leak' } } };

// --- authentication
check('no token is refused', (await post(share)).status === 401);
check('garbage token is refused', (await post(share, 'abc.def.ghi')).status === 401);
check('token for another bot is refused', (await post(share, jwt({ aud: '00000000-0000-0000-0000-000000000000' }))).status === 401);
check('token from another issuer is refused', (await post(share, jwt({ iss: 'https://evil.example' }))).status === 401);
check('expired token is refused', (await post(share, jwt({ exp: Math.floor(Date.now() / 1000) - 3600 }))).status === 401);
check('unknown key id is refused', (await post(share, jwt({}, { kid: 'other' }))).status === 401);
const { privateKey: otherKey } = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 });
check('token signed by another key is refused', (await post(share, jwt({}, { key: otherKey }))).status === 401);
check('token for another service URL is refused', (await post(share, jwt({ serviceurl: 'https://evil.example/' }))).status === 401);

// --- share a task
const r = await post(share, jwt({}));
const att = r.json?.composeExtension?.attachments?.[0];
check('share returns a result card', r.status === 200 && r.json?.composeExtension?.type === 'result' && att?.contentType === 'application/vnd.microsoft.card.adaptive');
const cardText = JSON.stringify(att?.content ?? {});
check('card shows title and facts', cardText.includes('Order 20 chairs') && cardText.includes('In progress') && cardText.includes('2026-12-20'));
check('card leaves out fields that were not part of the task', !cardText.includes('must not leak'));
check('card links to MK Prod', att?.content?.actions?.[0]?.url === BASE + '/?ws=X#/home?task=1');
const evil = await post({ ...share, value: { data: { kind: 'task', title: 'x', link: 'https://evil.example/' } } }, jwt({}));
check('foreign links are replaced by the MK Prod address', evil.json?.composeExtension?.attachments?.[0]?.content?.actions?.[0]?.url === BASE + '/');

// --- create a task from a message
const f = await post({ type: 'invoke', name: 'composeExtension/fetchTask', serviceUrl: SERVICE,
  value: { commandId: 'taskFromMessage', messagePayload: { body: { content: '<p>Please book the <b>meeting room</b> &amp; projector</p>' }, from: { user: { displayName: 'Sara' } }, linkToMessage: 'https://teams.microsoft.com/l/message/1' } } }, jwt({}));
const url = f.json?.task?.value?.url ?? '';
check('message action opens the dialog', f.status === 200 && f.json?.task?.type === 'continue' && url.startsWith(BASE + '/teams/dialog?host=teams&do=create#m='));
const msg = JSON.parse(Buffer.from(url.split('#m=')[1] ?? '', 'base64url').toString());
check('message text travels in the fragment, without HTML', msg.text === 'Please book the meeting room & projector' && msg.from === 'Sara');
const done = await post({ ...share, value: { data: { kind: 'created', title: 'Book room' } } }, jwt({}));
check('created task is confirmed', done.json?.composeExtension?.type === 'message' && done.json.composeExtension.text.includes('Book room'));

// --- everything else
const other = await post({ type: 'message', text: 'hi', serviceUrl: SERVICE }, jwt({}));
check('other activities get an empty 200', other.status === 200 && other.json === null);

console.log(failures ? `${failures} FAILED` : 'all passed');
process.exit(failures ? 1 : 0);
