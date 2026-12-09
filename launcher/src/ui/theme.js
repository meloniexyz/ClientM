// Runs in <head> so the saved theme is on <html> before the first paint (no flash of the other theme).
// Dark is the default; app.js owns the switch.
(function () {
  let saved = null;
  try {
    saved = localStorage.getItem('clientm_theme');
  } catch (_) {}
  document.documentElement.dataset.theme = saved === 'light' ? 'light' : 'dark';
})();
