import { createRoot } from 'react-dom/client';
import App from './App';
import { registerPwa } from './pwa';
import { initFold } from './fold';
import { IN_TEAMS, initTeams } from './teams';
import { TeamsConfigPage } from './pages/TeamsConfig';
import './styles.css';

// Inside a Teams / Outlook tab the host manages the page, so no install prompt or offline worker.
if (!IN_TEAMS) registerPwa();
initFold();
initTeams();
const root = createRoot(document.getElementById('root')!);
root.render(location.pathname.replace(/\/+$/, '') === '/teams/config' ? <TeamsConfigPage /> : <App />);
