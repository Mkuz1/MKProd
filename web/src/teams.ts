// Microsoft Teams (and Outlook / Microsoft 365 app) host support for the MK Prod tab.
// The Teams app package in /teams points its tabs at `/?host=teams`; this file tells the host
// that the page loaded (TeamsJS `app.initialize`, required or Teams shows an error) and opens the
// workspace a channel tab was set up for. Nothing here talks to Microsoft's servers: TeamsJS
// only exchanges postMessage calls with the Teams window around the frame.
import { EMBEDDED } from './sync';

const FLAG = 'mkprod.teams';
const params = new URLSearchParams(location.search);

/** True when this page was opened as a Teams / Outlook / Microsoft 365 tab. */
export const IN_TEAMS = (() => {
  try {
    if (params.get('host') === 'teams') sessionStorage.setItem(FLAG, '1');
    return EMBEDDED && sessionStorage.getItem(FLAG) === '1';
  } catch { return EMBEDDED && params.get('host') === 'teams'; }
})();

let ready: Promise<typeof import('@microsoft/teams-js') | null> | null = null;

/** Loads TeamsJS and initializes it once. Resolves to null outside Teams or if the host never answers. */
export function teams(): Promise<typeof import('@microsoft/teams-js') | null> {
  if (!IN_TEAMS) return Promise.resolve(null);
  ready ??= import('@microsoft/teams-js').then(async (sdk) => {
    const timeout = new Promise<never>((_, reject) => setTimeout(() => reject(new Error('Teams did not answer')), 8000));
    await Promise.race([sdk.app.initialize(), timeout]);
    return sdk;
  }).catch((e) => { console.warn('TeamsJS:', (e as Error).message); return null; });
  return ready;
}

/** Called once at start-up: initializes TeamsJS and pre-selects the tab's workspace. */
export function initTeams() {
  if (!IN_TEAMS) return;
  document.documentElement.classList.add('in-teams');
  // A channel or chat tab remembers which workspace it shows (?ws=<id>); the picker opens it
  // when the signed-in person is a member, otherwise it simply shows their own list.
  const ws = params.get('ws');
  if (ws && /^[0-9A-Fa-f-]{36}$/.test(ws)) { try { localStorage.setItem('mkprod.workspace', ws.toUpperCase()); } catch { /* storage blocked */ } }
  void teams();
}
