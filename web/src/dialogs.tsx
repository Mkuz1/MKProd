// Question boxes that also work inside Office add-in panes and Teams tabs. Office.js replaces
// window.prompt / confirm / alert with functions that throw, and Teams frames may block them, so
// there the app shows its own small dialog instead. Everywhere else the browser's own boxes are
// kept, exactly as before.
import { useEffect, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { EMBEDDED } from './sync';
import { OFFICE_HOST } from './office';

const NATIVE = { prompt: window.prompt.bind(window), confirm: window.confirm.bind(window) };
const OWN = EMBEDDED || !!OFFICE_HOST;

interface Req { kind: 'text' | 'confirm'; message: string; initial: string; done: (v: string | null) => void }
let show: ((r: Req | null) => void) | null = null;
const queue: Req[] = [];

function open(r: Req) {
  if (!show) {
    const el = document.createElement('div');
    document.body.append(el);
    createRoot(el).render(<Host />);
  }
  queue.push(r);
  if (queue.length === 1) show?.(r);
}

function finish(v: string | null) {
  const r = queue.shift();
  r?.done(v);
  show?.(queue[0] ?? null);
}

function Host() {
  const [req, setReq] = useState<Req | null>(null);
  const [value, setValue] = useState('');
  const input = useRef<HTMLInputElement>(null);
  useEffect(() => {
    show = (r) => { setReq(r); setValue(r?.initial ?? ''); };
    if (queue[0]) show(queue[0]);
    return () => { show = null; };
  }, []);
  useEffect(() => { if (req) setTimeout(() => input.current?.select(), 0); }, [req]);
  if (!req) return null;
  const ok = () => finish(req.kind === 'text' ? value : 'ok');
  return (
    <>
      <div className="scrim top" onClick={() => finish(null)} />
      <div className="modal" role="dialog" aria-modal="true" style={{ zIndex: 41, width: 'min(420px, calc(100% - 24px))' }}
        onKeyDown={(e) => { if (e.key === 'Escape') finish(null); if (e.key === 'Enter' && req.kind === 'confirm') ok(); }}>
        <div className="body">
          <div style={{ whiteSpace: 'pre-wrap' }}>{req.message}</div>
          {req.kind === 'text' && (
            <input ref={input} className="input" value={value} onChange={(e) => setValue(e.target.value)}
              onKeyDown={(e) => { if (e.key === 'Enter') ok(); }} />
          )}
        </div>
        <div className="foot">
          <button className="btn" onClick={() => finish(null)}>Cancel</button>
          <button className="btn primary" autoFocus={req.kind === 'confirm'} onClick={ok}>OK</button>
        </div>
      </div>
    </>
  );
}

/** Asks for a line of text. Resolves null when cancelled. */
export function askText(message: string, initial = ''): Promise<string | null> {
  if (!OWN) return Promise.resolve(NATIVE.prompt(message, initial));
  return new Promise((done) => open({ kind: 'text', message, initial, done }));
}

/** Asks OK / Cancel. */
export function askConfirm(message: string): Promise<boolean> {
  if (!OWN) return Promise.resolve(NATIVE.confirm(message));
  return new Promise((done) => open({ kind: 'confirm', message, initial: '', done: (v) => done(v !== null) }));
}
