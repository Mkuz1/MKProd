// Office add-in panes (/office/outlook, /office/excel) must load Office.js from Microsoft's CDN
// before the app runs: Office.js finishes starting on the page's DOMContentLoaded and reads the
// host details Outlook/Excel put in the first URL. Elsewhere this does nothing.
if (/^\/office\/(outlook|excel)\/?$/.test(location.pathname)) {
  window.__mkOffice = { search: location.search, csp: [] };
  document.addEventListener('securitypolicyviolation', function (e) {
    window.__mkOffice.csp.push((e.violatedDirective || '') + ' ' + (e.blockedURI || ''));
  });
  document.write('<script src="https://appsforoffice.microsoft.com/lib/1/hosted/office.js"><\/script>');
}
