/**
 * Messaging endpoint of the "MK Prod" Teams bot (Teams Developer Portal, Teams-managed bot).
 * It only backs the message extension in teams/manifest.json, and answers every call in the
 * HTTP reply itself, so it needs no bot password and never calls Microsoft:
 *
 * - "Share an MK Prod task" (compose box): Teams opens /teams/dialog?do=share. The person picks
 *   a task there; the dialog decrypts it in their browser and submits only the fields they chose
 *   to share. This endpoint turns those fields into an Adaptive Card for their message.
 * - "Create MK Prod task" (on a message): Teams sends the message here (composeExtension/fetchTask);
 *   the reply opens /teams/dialog?do=create with the message text in the URL fragment, which never
 *   reaches a server. The task is created and encrypted in the dialog, like any other edit.
 *
 * Workspace data never reaches this endpoint, and it stores nothing.
 * Every request must carry a Bot Framework token signed by Microsoft for this bot id.
 */

export interface BotEnv {
  /** Bot id (Microsoft app id) of the MK Prod Teams bot. */
  TEAMS_BOT_ID?: string;
  /** Local API tests only: a JWKS (JSON) to accept instead of Microsoft's Bot Framework keys. */
  TEAMS_BOT_TEST_JWKS?: string;
}

export const DEFAULT_BOT_ID = '4933eda9-ea17-422d-aebd-ce1fbe0c2569';
const OPENID = 'https://login.botframework.com/v1/.well-known/openidconfiguration';
const ISSUER = 'https://api.botframework.com';
const SKEW = 5 * 60;

interface Jwk { kid: string; kty: string; n: string; e: string; endorsements?: string[] }
let keyCache: { at: number; keys: Jwk[] } | null = null;

async function botKeys(env: BotEnv): Promise<Jwk[]> {
  if (env.TEAMS_BOT_TEST_JWKS) return (JSON.parse(env.TEAMS_BOT_TEST_JWKS) as { keys: Jwk[] }).keys;
  if (keyCache && Date.now() - keyCache.at < 6 * 3600_000) return keyCache.keys;
  const conf = await (await fetch(OPENID)).json() as { jwks_uri: string };
  const jwks = await (await fetch(conf.jwks_uri)).json() as { keys: Jwk[] };
  keyCache = { at: Date.now(), keys: jwks.keys };
  return jwks.keys;
}

function b64urlBytes(s: string): Uint8Array {
  const bin = atob(s.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat((4 - (s.length % 4)) % 4));
  return Uint8Array.from(bin, (ch) => ch.charCodeAt(0));
}
const b64urlJson = (s: string) => JSON.parse(new TextDecoder().decode(b64urlBytes(s)));

/** Checks the Bot Framework JWT: RS256 by a current Microsoft key endorsed for Teams, issuer, audience, time and service URL. */
export async function verifyBotToken(env: BotEnv, auth: string | null, serviceUrl: string | undefined): Promise<boolean> {
  const m = /^Bearer\s+([\w-]+)\.([\w-]+)\.([\w-]+)$/.exec(auth ?? '');
  if (!m) return false;
  try {
    const head = b64urlJson(m[1]); const claims = b64urlJson(m[2]);
    if (head.alg !== 'RS256') return false;
    const jwk = (await botKeys(env)).find((k) => k.kid === head.kid);
    if (!jwk || (jwk.endorsements && !jwk.endorsements.includes('msteams'))) return false;
    const key = await crypto.subtle.importKey('jwk', { kty: 'RSA', n: jwk.n, e: jwk.e, alg: 'RS256', ext: true }, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['verify']);
    const ok = await crypto.subtle.verify('RSASSA-PKCS1-v1_5', key, b64urlBytes(m[3]), new TextEncoder().encode(`${m[1]}.${m[2]}`));
    if (!ok) return false;
    const now = Date.now() / 1000;
    if (claims.iss !== ISSUER || claims.aud !== (env.TEAMS_BOT_ID || DEFAULT_BOT_ID)) return false;
    if (typeof claims.exp !== 'number' || claims.exp + SKEW < now || (typeof claims.nbf === 'number' && claims.nbf - SKEW > now)) return false;
    if (claims.serviceurl && serviceUrl && claims.serviceurl !== serviceUrl) return false;
    return true;
  } catch {
    return false;
  }
}

const clip = (v: unknown, n: number) => String(v ?? '').replace(/\s+/g, ' ').trim().slice(0, n);
const httpsOnly = (v: unknown, origin: string) => {
  const s = String(v ?? '');
  return s.startsWith(origin + '/') ? s.slice(0, 500) : origin + '/';
};

/** Adaptive Card for a task the person chose to share. Only the submitted fields, trimmed. */
export function taskCard(d: Record<string, unknown>, origin: string) {
  const facts = [
    ['List', clip(d.list, 80)], ['Status', clip(d.status, 40)], ['Due', clip(d.due, 20)],
    ['Assignees', clip(d.assignees, 120)], ['Priority', clip(d.priority, 20)],
  ].filter(([, v]) => v).map(([title, value]) => ({ title, value }));
  return {
    contentType: 'application/vnd.microsoft.card.adaptive',
    content: {
      type: 'AdaptiveCard', $schema: 'http://adaptivecards.io/schemas/adaptive-card.json', version: '1.5',
      body: [
        { type: 'TextBlock', text: 'MK Prod task', size: 'Small', isSubtle: true },
        { type: 'TextBlock', text: clip(d.title, 200) || 'Task', weight: 'Bolder', size: 'Medium', wrap: true },
        ...(facts.length ? [{ type: 'FactSet', facts }] : []),
      ],
      actions: [{ type: 'Action.OpenUrl', title: 'Open in MK Prod', url: httpsOnly(d.link, origin) }],
    },
    preview: { contentType: 'application/vnd.microsoft.card.thumbnail', content: { title: clip(d.title, 200) || 'Task', subtitle: [clip(d.list, 80), clip(d.status, 40)].filter(Boolean).join(' · ') } },
  };
}

function stripHtml(html: string): string {
  return html.replace(/<br\s*\/?>|<\/p>|<\/div>/gi, '\n').replace(/<[^>]*>/g, '')
    .replace(/&nbsp;/g, ' ').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&amp;/g, '&')
    .replace(/\n{3,}/g, '\n\n').trim();
}

const b64url = (s: string) => btoa(String.fromCharCode(...new TextEncoder().encode(s))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export async function teamsBot(req: Request, env: BotEnv, origin: string): Promise<Response> {
  const reply = (body: unknown, status = 200) => new Response(body === null ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' } });
  const text = await req.text();
  if (text.length > 256 * 1024) return reply({ error: 'Too large' }, 413);
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  let act: any;
  try { act = JSON.parse(text); } catch { return reply({ error: 'Bad JSON' }, 400); }
  if (!(await verifyBotToken(env, req.headers.get('Authorization'), act?.serviceUrl))) return reply({ error: 'Unauthorized' }, 401);
  if (act?.type !== 'invoke') return reply(null, 200);

  const value = act.value ?? {};
  if (act.name === 'composeExtension/fetchTask' && value.commandId === 'taskFromMessage') {
    const msg = value.messagePayload ?? {};
    const body = stripHtml(String(msg.body?.content ?? '')).slice(0, 1500);
    const from = clip(msg.from?.user?.displayName, 80);
    const frag = b64url(JSON.stringify({ text: body, from, link: clip(msg.linkToMessage, 400) }));
    return reply({ task: { type: 'continue', value: { title: 'Create an MK Prod task', width: 'large', height: 'large', url: `${origin}/teams/dialog?host=teams&do=create#m=${frag}` } } });
  }
  if (act.name === 'composeExtension/submitAction') {
    const d = value.data ?? {};
    if (d.kind === 'task') return reply({ composeExtension: { type: 'result', attachmentLayout: 'list', attachments: [taskCard(d, origin)] } });
    // An action command can't answer with composeExtension type "message" (Teams shows "Unsupported"):
    // the dialog already told the person the task was created, so an empty reply just closes it.
    if (d.kind === 'created') return reply(null, 200);
    return reply(null, 200);
  }
  return reply({});
}
