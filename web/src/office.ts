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
declare global { interface Window { Office?: AnyOffice; Excel?: AnyOffice } }

let ready: Promise<boolean> | null = null;

/** Loads Office.js and waits for the host. Resolves false outside Office or if it never answers. */
export function office(): Promise<boolean> {
  if (!OFFICE_HOST) return Promise.resolve(false);
  ready ??= new Promise<boolean>((resolve) => {
    const s = document.createElement('script');
    s.src = 'https://appsforoffice.microsoft.com/lib/1/hosted/office.js';
    s.onload = () => {
      const timer = setTimeout(() => resolve(false), 10000);
      window.Office!.onReady((info: { host: string | null }) => { clearTimeout(timer); resolve(!!info?.host); });
    };
    s.onerror = () => resolve(false);
    document.head.append(s);
  });
  return ready;
}

export interface EmailDraft { subject: string; fromName: string; fromEmail: string; received?: string; body: string }

/** The email open in Outlook's reading pane, or null. */
export async function currentEmail(): Promise<EmailDraft | null> {
  if (OFFICE_HOST !== 'outlook' || !(await office())) return null;
  const item = window.Office!.context.mailbox.item as MailItem | null;
  if (!item) return null;
  const body = await new Promise<string>((ok) => item.body.getAsync('text', (r) => ok(r.status === 'succeeded' ? r.value : '')));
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
