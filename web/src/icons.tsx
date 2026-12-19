/** Monochrome line icons in the style of the apps' SF Symbols (stroke follows the text colour). */
const P: Record<string, string> = {
  person: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm-7 8a7 7 0 0 1 14 0',
  mail: 'M3 6h18v12H3zM3 7l9 6 9-6',
  key: 'M14 10a4 4 0 1 0-3.5 3.97L10 14v2h-2v2H5v-3l5.03-5.03M15.5 8.5h.01',
  lock: 'M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3',
  hash: 'M5 9h14M5 15h14M10 4 8 20M16 4l-2 16',
  building: 'M4 20V5l8-2v17M12 9h8v11M7 8h2M7 12h2M7 16h2M15 13h2M15 16h2M3 20h18',
  ticket: 'M3 8a2 2 0 0 0 0 4v4h18v-4a2 2 0 0 1 0-4V4H3zM14 4v12',
  search: 'M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14ZM20 20l-4-4',
  home: 'M4 11l8-7 8 7v9h-5v-6H9v6H4z',
  inbox: 'M4 13l2-8h12l2 8v6H4zM4 13h5l1 2h4l1-2h5',
  layers: 'M12 3 3 7.5l9 4.5 9-4.5zM3 12l9 4.5 9-4.5M3 16.5 12 21l9-4.5',
  folder: 'M3 6h6l2 2h10v11H3z',
  list: 'M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01',
  flag: 'M5 21V4h11l-2 4 2 4H5',
  pencil: 'M4 20h4L19 9l-4-4L4 16zM14 6l4 4',
  chat: 'M4 5h16v11H9l-5 4z',
  target: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18Zm0-5a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm0-4h.01',
  briefcase: 'M3 8h18v11H3zM9 8V5h6v3M3 13h18',
  calendar: 'M4 6h16v14H4zM4 10h16M8 3v4M16 3v4',
  timer: 'M12 21a8 8 0 1 0 0-16 8 8 0 0 0 0 16ZM12 9v4l2 2M10 2h4',
  books: 'M5 4h4v16H5zM10 4h4v16h-4zM15.5 5.2l3.4-.9 3.1 15.4-3.4.9z',
  trash: 'M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3',
  chart: 'M5 20V11M11 20V5M17 20v-8M3 20h18',
  box: 'M3 7l9-4 9 4v10l-9 4-9-4zM3 7l9 4 9-4M12 11v10',
  check: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18ZM8 12l3 3 5-6',
  cart: 'M3 4h2l2.5 11h11L21 7H6.5M9 20h.01M18 20h.01',
  doc: 'M6 3h9l4 4v14H6zM14 3v5h5M9 13h7M9 17h5',
  dollar: 'M12 3v18M16 7h-6a2.5 2.5 0 0 0 0 5h4a2.5 2.5 0 0 1 0 5H8',
  report: 'M6 3h12v18H6zM9 8h6M9 12h6M9 16h4',
  scroll: 'M4 6h10M4 12h10M4 18h7M18 4v16',
  gear: 'M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6ZM19 12a7 7 0 0 0-.1-1.2l2-1.6-2-3.4-2.4 1a7 7 0 0 0-2-1.2L14 3h-4l-.5 2.6a7 7 0 0 0-2 1.2l-2.4-1-2 3.4 2 1.6a7 7 0 0 0 0 2.4l-2 1.6 2 3.4 2.4-1a7 7 0 0 0 2 1.2L10 21h4l.5-2.6a7 7 0 0 0 2-1.2l2.4 1 2-3.4-2-1.6c.1-.4.1-.8.1-1.2Z',
  phone: 'M8 2h8v20H8zM11 18h2',
  robot: 'M5 9h14v10H5zM12 5v4M9 14h.01M15 14h.01M12 3.5h.01',
  download: 'M12 4v12M7 11l5 5 5-5M5 20h14',
  warning: 'M12 3 2 20h20zM12 10v4M12 17h.01',
  board: 'M4 5h4v14H4zM10 5h4v9h-4zM16 5h4v11h-4z',
  table: 'M4 5h16v14H4zM4 10h16M4 15h16M10 5v14',
  gantt: 'M4 6h8M7 12h10M11 18h9M4 3v18',
  scale: 'M12 4v16M8 20h8M5 8h14M5 8l-3 6a3 3 0 0 0 6 0zM19 8l-3 6a3 3 0 0 0 6 0z',
  people: 'M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7ZM2.5 20a6.5 6.5 0 0 1 13 0M16 4.3a3.5 3.5 0 0 1 0 6.4M18 14a6.5 6.5 0 0 1 3.5 6',
  clock: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18ZM12 7v5l3 2',
  mindmap: 'M12 14a2 2 0 1 0 0-4 2 2 0 0 0 0 4ZM5 6a2 2 0 1 0 0-.01M19 6a2 2 0 1 0 0-.01M5 18a2 2 0 1 0 0-.01M19 18a2 2 0 1 0 0-.01M7 7l3.5 3.5M17 7l-3.5 3.5M7 17l3.5-3.5M17 17l-3.5-3.5',
  clipboard: 'M8 4h8v3H8zM6 5H5v16h14V5h-1M9 12h6M9 16h4',
  sun: 'M12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM12 2v2M12 20v2M4 12H2M22 12h-2M5 5l1.5 1.5M17.5 17.5 19 19M5 19l1.5-1.5M17.5 6.5 19 5',
};

/** Emoji used as icons in older code → line icon. Unknown emoji are shown as they are. */
const EMOJI: Record<string, string> = {
  '🔍': 'search', '🏠': 'home', '📥': 'inbox', '👤': 'person', '🗂': 'layers', '📁': 'folder', '☰': 'list', '🏁': 'flag',
  '🧩': 'pencil', '💬': 'chat', '🎯': 'target', '📅': 'calendar', '⏱': 'timer', '📚': 'books', '🗑': 'trash',
  '💰': 'chart', '📦': 'box', '✅': 'check', '🛒': 'cart', '📄': 'doc', '💵': 'dollar', '📑': 'report', '📜': 'scroll',
  '⚙️': 'gear', '📲': 'phone', '🤖': 'robot', '⬇': 'download',
  '▦': 'board', '▤': 'table', '▬': 'gantt', '📊': 'chart', '⚖️': 'scale', '⚖': 'scale', '👥': 'people', '🕘': 'clock', '🧠': 'mindmap',
  '📋': 'clipboard', '📝': 'pencil', '📭': 'inbox', '🔎': 'search', '🕊': 'check', '🏢': 'building', '🔒': 'lock', '✓': 'check',
  '⏰': 'timer', '⛔': 'warning',
};

export function LineIcon({ name, size = 18 }: { name: string; size?: number }) {
  const key = P[name] ? name : EMOJI[name];
  if (!key) return <>{name}</>;
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden>
      <path d={P[key]} />
    </svg>
  );
}
