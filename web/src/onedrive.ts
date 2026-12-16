// OneDrive (personal and work accounts) through Microsoft Graph, signed in with a popup
// (OAuth 2.0 authorization code + PKCE, Entra app "MK Apps OneDrive picker", no secret).
// The token stays in this tab's memory and sessionStorage; nothing about OneDrive reaches the
// MK Prod server. Files picked here are encrypted before upload, like any attachment.

export const ONEDRIVE_CLIENT_ID = '83d0d1f2-fb22-4109-ab2e-495f90dc3a03';
const AUTH = 'https://login.microsoftonline.com/common/oauth2/v2.0';
const GRAPH = 'https://graph.microsoft.com/v1.0';
const SCOPE = 'Files.Read offline_access openid profile';
const KEY = 'mkprod.onedrive';

export interface DriveItem {
  id: string; name: string; size?: number; webUrl: string; lastModifiedDateTime?: string;
  folder?: { childCount: number }; file?: { mimeType?: string };
  parentReference?: { driveId?: string };
}

let token: { value: string; exp: number } | null = (() => {
  try { const t = JSON.parse(sessionStorage.getItem(KEY) ?? 'null'); return t && t.exp > Date.now() + 60_000 ? t : null; } catch { return null; }
})();

const b64url = (b: Uint8Array) => btoa(String.fromCharCode(...b)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const redirectUri = () => `${location.origin}/onedrive.html`;

export const oneDriveSignedIn = () => !!token && token.exp > Date.now() + 60_000;

export function oneDriveSignOut() { token = null; try { sessionStorage.removeItem(KEY); } catch { /* ignore */ } }

/** Opens Microsoft's sign-in window and resolves once OneDrive can be read. Call it from a click. */
export async function oneDriveSignIn(): Promise<void> {
  if (oneDriveSignedIn()) return;
  const verifier = b64url(crypto.getRandomValues(new Uint8Array(32)));
  const challenge = b64url(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))));
  const state = b64url(crypto.getRandomValues(new Uint8Array(16)));
  const url = `${AUTH}/authorize?` + new URLSearchParams({
    client_id: ONEDRIVE_CLIENT_ID, response_type: 'code', redirect_uri: redirectUri(), scope: SCOPE,
    code_challenge: challenge, code_challenge_method: 'S256', state, prompt: 'select_account',
  });
  const win = window.open(url, 'mk-onedrive', 'width=480,height=640');
  if (!win) throw new Error('Allow pop-ups for MK Prod to sign in to OneDrive');
  const search = await new Promise<string>((resolve, reject) => {
    const ch = new BroadcastChannel('mk-onedrive');
    const timer = setTimeout(() => { ch.close(); reject(new Error('OneDrive sign-in timed out')); }, 5 * 60_000);
    ch.onmessage = (e) => { clearTimeout(timer); ch.close(); resolve(String(e.data?.search ?? '')); };
  });
  const p = new URLSearchParams(search);
  if (p.get('state') !== state) throw new Error('OneDrive sign-in was interrupted. Try again.');
  if (p.get('error')) throw new Error(p.get('error_description')?.split('\n')[0] || 'OneDrive sign-in was cancelled');
  const res = await fetch(`${AUTH}/token`, {
    method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ client_id: ONEDRIVE_CLIENT_ID, grant_type: 'authorization_code', code: p.get('code') ?? '', redirect_uri: redirectUri(), code_verifier: verifier, scope: SCOPE }),
  });
  const j = await res.json() as { access_token?: string; expires_in?: number; error_description?: string };
  if (!res.ok || !j.access_token) throw new Error(j.error_description?.split('\n')[0] || 'OneDrive sign-in failed');
  token = { value: j.access_token, exp: Date.now() + (j.expires_in ?? 3600) * 1000 };
  try { sessionStorage.setItem(KEY, JSON.stringify(token)); } catch { /* ignore */ }
}

async function graph<T>(path: string): Promise<T> {
  if (!oneDriveSignedIn()) throw new Error('Sign in to OneDrive first');
  const res = await fetch(GRAPH + path, { headers: { Authorization: `Bearer ${token!.value}` } });
  if (res.status === 401) { oneDriveSignOut(); throw new Error('OneDrive sign-in expired. Sign in again.'); }
  if (!res.ok) throw new Error(`OneDrive answered ${res.status}`);
  return res.json() as Promise<T>;
}

const SELECT = 'id,name,size,webUrl,lastModifiedDateTime,folder,file,parentReference';

/** Items in a folder (root when no id), folders first. */
export async function oneDriveList(folder?: DriveItem): Promise<DriveItem[]> {
  const base = folder ? `/drives/${folder.parentReference?.driveId}/items/${folder.id}` : '/me/drive/root';
  const r = await graph<{ value: DriveItem[] }>(`${base}/children?$top=200&$select=${SELECT}`);
  return r.value.sort((a, b) => Number(!!b.folder) - Number(!!a.folder) || a.name.localeCompare(b.name));
}

/** Searches the whole drive. */
export async function oneDriveSearch(q: string): Promise<DriveItem[]> {
  const r = await graph<{ value: DriveItem[] }>(`/me/drive/root/search(q='${encodeURIComponent(q.replace(/'/g, "''"))}')?$top=50&$select=${SELECT}`);
  return r.value;
}

/** Downloads a file's bytes (Graph hands out a short-lived download link). */
export async function oneDriveDownload(item: DriveItem): Promise<Uint8Array> {
  const meta = await graph<{ '@microsoft.graph.downloadUrl'?: string }>(`/drives/${item.parentReference?.driveId}/items/${item.id}?$select=id,@microsoft.graph.downloadUrl`);
  const url = meta['@microsoft.graph.downloadUrl'];
  if (!url) throw new Error('OneDrive did not give a download link for this file');
  const res = await fetch(url);
  if (!res.ok) throw new Error(`Download failed (${res.status})`);
  return new Uint8Array(await res.arrayBuffer());
}
