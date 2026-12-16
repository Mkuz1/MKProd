// Reads an email (in the Outlook pane, on this device only: nothing is sent anywhere) and
// suggests a task: a clean title, a due date and priority from the wording, the to-dos it lists,
// and the newest message without the quoted thread below it. Plain rules, no AI service, so the
// end-to-end encryption promise holds.
import type { EmailDraft } from './office';

export interface EmailTask {
  title: string;
  due: string; // yyyy-mm-dd for <input type="date">, or ''
  dueWhy: string; // the words the date came from
  priority: number; // PRIORITIES value
  todos: string[];
  body: string; // newest message only
}

const MONTHS = ['jan', 'feb', 'mar', 'apr', 'may', 'jun', 'jul', 'aug', 'sep', 'oct', 'nov', 'dec'];
const DAYS = ['sunday', 'monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday'];

const ymd = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
const plus = (d: Date, n: number) => { const x = new Date(d); x.setDate(x.getDate() + n); return x; };

/** Drops "RE:", "FW:", "TR:", "AW:" prefixes and ticket noise around the subject. */
export function cleanSubject(s: string): string {
  return s.replace(/^\s*((re|fw|fwd|tr|aw|wg|rv)\s*(\[\d+\])?\s*:\s*)+/i, '').replace(/\s+/g, ' ').trim() || '(no subject)';
}

/** The newest message only: stops at the quoted thread, the "Sent from" footer or a signature line. */
export function newestMessage(body: string): string {
  const lines = body.split('\n');
  const out: string[] = [];
  for (const line of lines) {
    const l = line.trim();
    if (/^(from|de|von|من)\s*:\s/i.test(l) && out.length) break;
    if (/^-{2,}\s*(original message|message d'origine|forwarded message)/i.test(l)) break;
    if (/^on .{4,200} wrote:$/i.test(l) || /^le .{4,200} a écrit\s*:$/i.test(l)) break;
    if (/^_{8,}$/.test(l)) break;
    if (/^sent from (my |outlook)/i.test(l)) break;
    if (/^>/.test(l)) continue;
    out.push(line);
  }
  return out.join('\n').replace(/\n{3,}/g, '\n\n').trim();
}

function monthIndex(word: string): number {
  return MONTHS.indexOf(word.slice(0, 3).toLowerCase());
}

/** A date in the future made from day + month (+ year): this year, or next year if it has passed. */
function dayMonth(day: number, month: number, year: number | undefined, now: Date): Date | null {
  if (month < 0 || month > 11 || day < 1 || day > 31) return null;
  let y = year ?? now.getFullYear();
  if (y < 100) y += 2000;
  let d = new Date(y, month, day);
  if (d.getMonth() !== month) return null;
  if (year === undefined && d < plus(now, -1)) d = new Date(y + 1, month, day);
  return d;
}

/** Finds a deadline in the text. Explicit dates count only after "by / before / due / deadline / until / no later than". */
export function findDue(text: string, now = new Date()): { date: Date; why: string } | null {
  const t = text.replace(/\s+/g, ' ');
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const lead = '(?:by|before|due(?: date)?(?: is| on)?|deadline(?: is)?|until|till|no later than|not later than|latest(?: by)?|on or before)\\s*:?\\s*';
  const tries: [RegExp, (m: RegExpMatchArray) => Date | null][] = [
    [new RegExp(`${lead}(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? ([a-z]{3,9})\\.?,?(?: (\\d{2,4}))?`, 'i'), (m) => dayMonth(+m[1], monthIndex(m[2]), m[3] ? +m[3] : undefined, today)],
    [new RegExp(`${lead}([a-z]{3,9})\\.? (\\d{1,2})(?:st|nd|rd|th)?,?(?: (\\d{4}))?`, 'i'), (m) => dayMonth(+m[2], monthIndex(m[1]), m[3] ? +m[3] : undefined, today)],
    [new RegExp(`${lead}(\\d{4})-(\\d{1,2})-(\\d{1,2})`, 'i'), (m) => dayMonth(+m[3], +m[2] - 1, +m[1], today)],
    // Day first (UAE, Europe): 20/12/2026, 20.12.26, 20-12
    [new RegExp(`${lead}(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{2,4}))?`, 'i'), (m) => dayMonth(+m[1], +m[2] - 1, m[3] ? +m[3] : undefined, today)],
    [/\b(today|eod|end of (?:the )?day|cob|close of business|asap|as soon as possible|immediately)\b/i, (m) => (/asap|soon|immediately/i.test(m[1]) ? plus(today, 1) : today)],
    [/\btomorrow\b/i, () => plus(today, 1)],
    [/\b(?:end of (?:the |this )?week|eow|this week)\b/i, () => { let d = today; while (d.getDay() !== 4) d = plus(d, 1); return d; }], // Thursday: last working day in the UAE week
    [/\bnext week\b/i, () => { let d = plus(today, 1); while (d.getDay() !== 1) d = plus(d, 1); return d; }],
    [/\b(?:end of (?:the |this )?month|eom|month[- ]end)\b/i, () => new Date(today.getFullYear(), today.getMonth() + 1, 0)],
    [new RegExp(`\\b(?:by|before|on|until|this|next) (${DAYS.join('|')})\\b`, 'i'), (m) => {
      const want = DAYS.indexOf(m[1].toLowerCase());
      let d = plus(today, 1);
      while (d.getDay() !== want) d = plus(d, 1);
      if (/^next/i.test(m[0]) && (d.getTime() - today.getTime()) / 86400000 < 7) d = plus(d, 7);
      return d;
    }],
  ];
  let best: { date: Date; why: string; at: number } | null = null;
  for (const [re, make] of tries) {
    const m = t.match(re);
    if (!m) continue;
    const date = make(m);
    if (!date) continue;
    const at = m.index ?? 0;
    if (!best || at < best.at) best = { date, why: m[0].trim(), at };
  }
  return best && { date: best.date, why: best.why };
}

export function findPriority(text: string): number {
  if (/\b(urgent|asap|as soon as possible|immediately|critical|emergency|top priority)\b/i.test(text) || /عاجل|ضروري|فورا/.test(text)) return 4;
  if (/\b(important|high priority|priority|time[- ]sensitive|reminder|gentle reminder|follow[- ]?up|overdue|escalat)/i.test(text)) return 3;
  return 2;
}

/** Bulleted or numbered lines, and "please …" requests, as to-dos. */
export function findTodos(body: string): string[] {
  const out: string[] = [];
  for (const raw of body.split('\n')) {
    const l = raw.trim();
    let m = l.match(/^(?:[-•*▪●◦–]|\d{1,2}[.)]|[a-z][.)])\s+(.{3,200})$/i);
    if (!m) m = l.match(/^((?:kindly|please|pls|can you|could you|would you)\b.{6,200})$/i);
    if (!m) continue;
    const item = m[1].replace(/\s+/g, ' ').trim();
    if (/^(please|kindly) (find|see|note|let me know|do not hesitate|feel free|advise if you have)/i.test(item)) continue;
    if (/^(please|kindly)\s*[,.]?$/i.test(item)) continue;
    if (!out.includes(item)) out.push(item);
    if (out.length >= 15) break;
  }
  return out;
}

export function emailToTask(mail: EmailDraft, now = new Date()): EmailTask {
  const body = newestMessage(mail.body);
  const text = `${mail.subject}\n${body}`;
  const due = findDue(text, now);
  return {
    title: cleanSubject(mail.subject).slice(0, 200),
    due: due ? ymd(due.date) : '',
    dueWhy: due?.why ?? '',
    priority: findPriority(text),
    todos: findTodos(body),
    body,
  };
}
