// Settings page Teams shows when someone adds MK Prod as a tab to a channel, group chat or
// meeting (configurationUrl in /teams/manifest.json). It saves which workspace the tab opens.
// Each person still signs in to their own MK Prod account inside the tab: workspace data is
// end-to-end encrypted, so nothing about it is shared with Teams.
import { useEffect, useState } from 'react';
import { api, WorkspaceInfo } from '../sync';
import { teams } from '../teams';

export function TeamsConfigPage() {
  const [list, setList] = useState<WorkspaceInfo[] | null | 'signed-out'>(null);
  const [pick, setPick] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    api<{ workspaces: WorkspaceInfo[] }>('/api/me')
      .then((r) => { setList(r.workspaces); if (r.workspaces.length === 1) setPick(r.workspaces[0].id); })
      .catch(() => setList('signed-out'));
  }, []);

  // Teams asks the page to save when the person presses Save; the tab URL carries the choice.
  useEffect(() => {
    let live = true;
    teams().then((sdk) => {
      if (!sdk || !live) { if (live && !sdk) setError('Open this page from Microsoft Teams to add the tab.'); return; }
      const ws = Array.isArray(list) ? list.find((w) => w.id === pick) : undefined;
      sdk.pages.config.registerOnSaveHandler((evt) => {
        const base = location.origin;
        sdk.pages.config.setConfig({
          entityId: ws ? `mkprod-ws-${ws.id}` : 'mkprod-home',
          contentUrl: `${base}/?host=teams${ws ? `&ws=${ws.id}` : ''}`,
          websiteUrl: `${base}/`,
          suggestedDisplayName: ws ? `MK Prod · ${ws.name}`.slice(0, 40) : 'MK Prod',
        }).then(() => evt.notifySuccess(), (e: Error) => evt.notifyFailure(e.message));
      });
      sdk.pages.config.setValidityState(true);
    });
    return () => { live = false; };
  }, [list, pick]);

  return (
    <div className="auth">
      <div className="card col" style={{ maxWidth: 520 }}>
        <div className="row"><div className="logo">MK</div><div><h2>Add MK Prod to Teams</h2><div className="small muted">🔒 End-to-end encrypted workspace</div></div></div>
        {list === null && <p className="muted">Loading…</p>}
        {list === 'signed-out' && (
          <p className="small">The tab will open MK Prod. Everyone signs in with their own MK Prod account inside the tab and sees the workspaces they belong to. Press <b>Save</b> to add it.</p>
        )}
        {Array.isArray(list) && (
          <>
            <p className="small">Which workspace should this tab open? People who aren't members see their own workspaces instead.</p>
            <label className="row" style={{ gap: 8 }}><input type="radio" name="ws" checked={pick === ''} onChange={() => setPick('')} />Let each person choose</label>
            {list.map((w) => (
              <label key={w.id} className="row" style={{ gap: 8 }}><input type="radio" name="ws" checked={pick === w.id} onChange={() => setPick(w.id)} />{w.name}<span className="small muted">{w.role}</span></label>
            ))}
          </>
        )}
        {error && <div className="small orange">{error}</div>}
        <p className="small muted">Teams only stores the tab's address. Tasks, budgets, orders and files stay encrypted; Microsoft never sees them.</p>
      </div>
    </div>
  );
}
