// Office add-in panes (/office/outlook, /office/excel) must load Office.js from Microsoft's CDN
// before the app runs: Outlook for Mac and Windows only hand the pane its host details at first
// load, so a copy added later by the app may never become ready. Elsewhere this does nothing.
if (/^\/office\/(outlook|excel)\/?$/.test(location.pathname)) {
  document.write('<script src="https://appsforoffice.microsoft.com/lib/1/hosted/office.js"><\/script>');
}
