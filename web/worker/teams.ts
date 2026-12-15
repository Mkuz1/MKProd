// Microsoft Teams channel notifications through a Teams "Workflows" webhook
// (Teams > channel > ... > Workflows > "Post to a channel when a webhook request is received").
// The old Office 365 connectors (*.webhook.office.com) are retired by Microsoft, so only
// Power Automate / Workflows URLs are accepted. Posts are Adaptive Cards.
//
// Workspace data is end-to-end encrypted: the browser that made a change writes the post text
// (like the email notices) and the server only forwards it. By default only the generic line
// ("Mohamad completed a task") goes to Teams; titles go only when an admin turned on details.

export interface ChannelPost { kind: string; title: string; lines: string[]; generic: string; dedupe: string }

const KINDS = ['taskCreated', 'taskCompleted', 'taskStatus', 'taskAssigned', 'taskComment', 'orderStatus', 'test'] as const;
const ICON: Record<string, string> = { taskCreated: '🆕', taskCompleted: '✅', taskStatus: '🔀', taskAssigned: '👤', taskComment: '💬', orderStatus: '🧾', test: '🔔' };

/** Workflows webhook hosts (Power Automate). `extraHost` lets the local API tests use a fake server. */
export function webhookOk(raw: string, extraHost?: string): URL | null {
  let u: URL;
  try { u = new URL(raw); } catch { return null; }
  if (extraHost && u.hostname === extraHost && (u.protocol === 'http:' || u.protocol === 'https:')) return u;
  if (u.protocol !== 'https:' || u.username || u.password) return null;
  const h = u.hostname.toLowerCase();
  return h.endsWith('.logic.azure.com') || h.endsWith('.api.powerplatform.com') || h.endsWith('.powerautomate.com') ? u : null;
}

export function cleanPosts(raw: unknown): ChannelPost[] {
  if (!Array.isArray(raw)) return [];
  const s = (v: unknown, max: number) => String(v ?? '').slice(0, max);
  return raw.slice(0, 20).flatMap((p) => {
    const kind = String((p as ChannelPost)?.kind ?? '');
    if (!KINDS.includes(kind as (typeof KINDS)[number]) || kind === 'test') return [];
    const q = p as ChannelPost;
    return [{ kind, title: s(q.title, 200), lines: (Array.isArray(q.lines) ? q.lines : []).slice(0, 6).map((l) => s(l, 400)), generic: s(q.generic, 200), dedupe: s(q.dedupe, 200) }];
  });
}

/** The Adaptive Card message a Workflows webhook expects. */
export function card(p: ChannelPost, details: boolean, wsName: string, appUrl: string) {
  const head = details ? p.title : p.generic;
  const body: unknown[] = [
    { type: 'TextBlock', text: `${ICON[p.kind] ?? '•'} ${head}`, weight: 'Bolder', wrap: true },
    ...(details ? p.lines.map((l) => ({ type: 'TextBlock', text: l, wrap: true, spacing: 'Small' })) : []),
    { type: 'TextBlock', text: `MK Prod · ${wsName}`, isSubtle: true, size: 'Small', wrap: true, spacing: 'Medium' },
  ];
  return {
    type: 'message',
    attachments: [{
      contentType: 'application/vnd.microsoft.card.adaptive',
      content: {
        $schema: 'http://adaptivecards.io/schemas/adaptive-card.json', type: 'AdaptiveCard', version: '1.4', body,
        actions: [{ type: 'Action.OpenUrl', title: 'Open MK Prod', url: appUrl }],
      },
    }],
  };
}

/** Posts one card. Returns an error text, or '' when the webhook accepted it. */
export async function postCard(url: string, payload: unknown): Promise<string> {
  try {
    const r = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) });
    if (r.ok) return '';
    return `Teams answered ${r.status}: ${(await r.text().catch(() => '')).slice(0, 200)}`;
  } catch (e) { return `Could not reach Teams: ${(e as Error).message}`; }
}
