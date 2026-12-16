// Microsoft sends the OneDrive sign-in result here (?code=...&state=... or ?error=...).
// Hand it to the MK Prod page that opened this window, then close. Same origin only.
(function () {
  try { new BroadcastChannel('mk-onedrive').postMessage({ search: location.search }); } catch (e) { /* old browser */ }
  history.replaceState(null, '', location.pathname);
  setTimeout(function () { window.close(); }, 300);
})();
