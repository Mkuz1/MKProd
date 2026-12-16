// Office add-in hosts for MK Prod (manifests in public/office/): the same web app runs in the
// Outlook task pane (/office/outlook) and the Excel task pane (/office/excel). Office.js is loaded
// from Microsoft's CDN only on those pages (add-ins must use the CDN copy); everything else about
// the app is unchanged, and workspace data is still encrypted and decrypted in this pane.

export type OfficeHost = 'outlook' | 'excel';
export const OFFICE_HOST: OfficeHost | null = (() => {
  const m = location.pathname.match(/^\/office\/(outlook|excel)\/?$/);
  return m ? (m[1] as OfficeHost) : null;
})();

// Minimal typings for the parts of Office.js we use.
interface OfficeAsync<T> { status: string; value: T; error?: { message: string } }
interface MailItem {
  subject: string; from?: { displayName: string; emailAddress: string }; dateTimeCreated?: Date; itemType?: string;
  body: { getAsync(type: string, cb: (r: OfficeAsync<string>) => void): void };
}
// eslint-disable-next-line @typescript-eslint/no-explicit-any
type AnyOffice = any;
declare global { interface Window { Office?: AnyOffice; Excel?: AnyOffice; OSF?: AnyOffice; __mkOffice?: { search: string; csp: string[]} } }

let ready: Promise<boolean> | null = null;
/** Why the Office host is not available, shown in the pane (empty when it is). */
export let officeProblem = '';

/** Waits for the Office host. Office.js is normally already loaded by /office-boot.js in the page
 *  head; it is added here only if that did not happen. Resolves false outside Office or after 30 s. */
export function office(): Promise<boolean> {
  if (!OFFICE_HOST) return Promise.resolve(false);
  ready ??= new Promise<boolean>((resolve) => {
    const done = (ok: boolean, why = '') => { officeProblem = why; resolve(ok); };
    const wait = () => {
      const timer = setTimeout(() => done(false, `Outlook did not answer (Office.js timed out; ${diagnose()})`), 30000);
      try {
        window.Office!.onReady((info: { host: string | null }) => {
          clearTimeout(timer);
          if (info?.host) done(true); else done(false, `Office.js loaded outside an Office host; ${diagnose()}`);
        });
      } catch (e) { clearTimeout(timer); done(false, `Office.js failed: ${(e as Error).message}`); }
    };
    if (window.Office?.onReady) { wait(); return; }
    const s = document.createElement('script');
    s.src = 'https://appsforoffice.microsoft.com/lib/1/hosted/office.js';
    // Office.js finishes starting on DOMContentLoaded, which has already passed when it is added
    // this late: replay it so onReady can still fire.
    s.onload = () => { document.dispatchEvent(new Event('DOMContentLoaded', { bubbles: true })); wait(); };
    s.onerror = () => done(false, 'Could not load Office.js from Microsoft');
    document.head.append(s);
  });
  return ready;
}

/** One line on how Office.js started, shown in the pane when it does not answer. */
function diagnose(): string {
  const b = window.__mkOffice;
  let host = '?';
  try { const h = window.OSF?._OfficeAppFactory?.getHostInfo?.(); host = h ? `${h.hostType || '-'}/${h.hostPlatform || '-'}/${h.hostSpecificFileVersion || '-'}${h.isO15 ? '/o15' : ''}` : 'none'; } catch { /* not started */ }
  return [
    `head:${b ? 'yes' : 'no'}`,
    `office:${window.Office ? (window.Office.context ? 'ready' : 'loaded') : 'missing'}`,
    `hostInfo:${b?.search.includes('_host_Info') ? 'url' : 'none'}`,
    `host:${host}`,
    `csp:${b?.csp.length ? b.csp.slice(0, 3).join(', ') : 'none'}`,
  ].join(' ');
}

export interface EmailDraft { subject: string; fromName: string; fromEmail: string; received?: string; body: string }

/** The email open in Outlook's reading pane, or null. */
export async function currentEmail(): Promise<EmailDraft | null> {
  if (OFFICE_HOST !== 'outlook' || !(await office())) return null;
  const item = window.Office!.context.mailbox?.item as MailItem | null;
  if (!item) { officeProblem = 'No email is selected'; return null; }
  officeProblem = '';
  // Some Outlook builds never call back for large bodies: give up on the text after 8 s.
  const body = await new Promise<string>((ok) => {
    const t = setTimeout(() => ok(''), 8000);
    try { item.body.getAsync('text', (r) => { clearTimeout(t); ok(r.status === 'succeeded' ? r.value : ''); }); } catch { clearTimeout(t); ok(''); }
  });
  return {
    subject: item.subject || '(no subject)',
    fromName: item.from?.displayName ?? '',
    fromEmail: item.from?.emailAddress ?? '',
    received: item.dateTimeCreated ? new Date(item.dateTimeCreated).toISOString() : undefined,
    body: body.replace(/\r\n/g, '\n').replace(/\n{3,}/g, '\n\n').trim(),
  };
}

/** Calls back when the person selects another email while the pane stays pinned. */
export function onEmailChange(cb: () => void) {
  if (OFFICE_HOST !== 'outlook') return;
  void office().then((ok) => { if (ok) window.Office!.context.mailbox.addHandlerAsync(window.Office!.EventType.ItemChanged, cb); });
}

/** Writes rows to a worksheet (created or replaced), as a formatted Excel table. */
export async function writeSheet(name: string, header: string[], rows: (string | number)[][]): Promise<void> {
  if (OFFICE_HOST !== 'excel' || !(await office())) throw new Error('Open this in Excel');
  await window.Excel!.run(async (ctx: AnyOffice) => {
    const sheets = ctx.workbook.worksheets;
    const old = sheets.getItemOrNullObject(name);
    await ctx.sync();
    if (!old.isNullObject) old.delete();
    const ws = sheets.add(name);
    const values = [header, ...rows];
    const range = ws.getRangeByIndexes(0, 0, values.length, header.length);
    range.values = values;
    const table = ws.tables.add(range, true);
    table.name = name.replace(/[^A-Za-z0-9]/g, '') + 'Table';
    range.format.autofitColumns();
    ws.activate();
    await ctx.sync();
  });
}
