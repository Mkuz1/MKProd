// "From OneDrive" for attachments: browse or search the person's OneDrive (work or personal),
// then attach a copy (downloaded here, encrypted, uploaded like any file) or just a link.
import { useEffect, useState } from 'react';
import { DriveItem, oneDriveDownload, oneDriveList, oneDriveSearch, oneDriveSignIn, oneDriveSignOut, oneDriveSignedIn } from '../onedrive';
import { Modal } from '../ui';

export interface PickedFile { item: DriveItem; bytes?: Uint8Array }

const fmt = (n?: number) => (n === undefined ? '' : n < 1024 ? `${n} B` : n < 1048576 ? `${(n / 1024).toFixed(0)} KB` : `${(n / 1048576).toFixed(1)} MB`);

export function OneDrivePicker({ onPick, onClose, maxBytes, allowCopy }: { onPick: (p: PickedFile) => Promise<void>; onClose: () => void; maxBytes: number; allowCopy: boolean }) {
  const [signedIn, setSignedIn] = useState(oneDriveSignedIn());
  const [path, setPath] = useState<DriveItem[]>([]);
  const [items, setItems] = useState<DriveItem[] | null>(null);
  const [q, setQ] = useState('');
  const [busy, setBusy] = useState('');
  const [err, setErr] = useState('');

  const load = async (folder?: DriveItem, query?: string) => {
    setErr(''); setItems(null);
    try { setItems(query ? await oneDriveSearch(query) : await oneDriveList(folder)); } catch (e) { setErr((e as Error).message); if (!oneDriveSignedIn()) setSignedIn(false); }
  };
  useEffect(() => { if (signedIn) void load(path[path.length - 1]); }, [signedIn, path]);

  const signIn = async () => { setErr(''); try { await oneDriveSignIn(); setSignedIn(true); } catch (e) { setErr((e as Error).message); } };
  const pick = async (item: DriveItem, copy: boolean) => {
    setBusy(copy ? `Downloading ${item.name}…` : 'Adding link…');
    try { await onPick({ item, bytes: copy ? await oneDriveDownload(item) : undefined }); onClose(); } catch (e) { setErr((e as Error).message); } finally { setBusy(''); }
  };

  return (
    <Modal title="Attach from OneDrive" onClose={onClose} wide>
      <div className="col" style={{ gap: 10, padding: 16 }}>
        {!signedIn ? (
          <div className="col" style={{ gap: 8 }}>
            <div className="small muted">Sign in with your Microsoft account (work, school or personal). MK Prod only asks to read your files, and the sign-in stays in this browser tab.</div>
            <div><button className="btn primary" onClick={signIn}>Sign in to OneDrive</button></div>
          </div>
        ) : (
          <>
            <div className="row" style={{ gap: 6 }}>
              <input className="input grow" placeholder="Search OneDrive" value={q} onChange={(e) => setQ(e.target.value)} onKeyDown={(e) => { if (e.key === 'Enter') void load(undefined, q.trim() || undefined); }} />
              <button className="btn sm ghost" onClick={() => { oneDriveSignOut(); setSignedIn(false); setPath([]); }}>Sign out</button>
            </div>
            <div className="row wrap small" style={{ gap: 4 }}>
              <a href="#" onClick={(e) => { e.preventDefault(); setQ(''); setPath([]); }}>OneDrive</a>
              {path.map((f, i) => <span key={f.id}> › <a href="#" onClick={(e) => { e.preventDefault(); setPath(path.slice(0, i + 1)); }}>{f.name}</a></span>)}
            </div>
            <div className="col" style={{ maxHeight: 380, overflow: 'auto', gap: 2 }}>
              {items === null && !err && <div className="small muted">Loading…</div>}
              {items?.length === 0 && <div className="small muted">Nothing here.</div>}
              {items?.map((it) => (
                <div key={it.id} className="row" style={{ gap: 8, padding: '4px 0', alignItems: 'center' }}>
                  <span>{it.folder ? '📁' : '📄'}</span>
                  {it.folder
                    ? <a href="#" className="grow ellipsis" onClick={(e) => { e.preventDefault(); setQ(''); setPath([...path, it]); }}>{it.name}</a>
                    : <span className="grow ellipsis">{it.name}</span>}
                  <span className="small muted">{it.folder ? `${it.folder.childCount} items` : fmt(it.size)}</span>
                  {!it.folder && allowCopy && <button className="btn sm primary" disabled={!!busy || (it.size ?? 0) > maxBytes} title={(it.size ?? 0) > maxBytes ? 'Too large to attach a copy' : 'Download, encrypt and attach a copy'} onClick={() => pick(it, true)}>Attach copy</button>}
                  {!it.folder && <button className="btn sm" disabled={!!busy} title="Attach a link to the file in OneDrive" onClick={() => pick(it, false)}>Link</button>}
                </div>
              ))}
            </div>
          </>
        )}
        {busy && <div className="small muted">{busy}</div>}
        {err && <div className="red small">{err}</div>}
      </div>
    </Modal>
  );
}
