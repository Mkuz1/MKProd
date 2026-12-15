import { createRoot } from 'react-dom/client';
import App from './App';
import { registerPwa } from './pwa';
import { initFold } from './fold';
import { IN_TEAMS, initTeams } from './teams';
import { OFFICE_HOST, office } from './office';
import { TeamsConfigPage } from './pages/TeamsConfig';
import './styles.css';

// Inside a Teams tab or an Office add-in pane the host manages the page, so no install prompt or offline worker.
if (!IN_TEAMS && !OFFICE_HOST) registerPwa();
if (OFFICE_HOST) { document.documentElement.classList.add('in-office'); void office(); }
initFold();
initTeams();
const root = createRoot(document.getElementById('root')!);
root.render(location.pathname.replace(/\/+$/, '') === '/teams/config' ? <TeamsConfigPage /> : <App />);
