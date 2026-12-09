// craft.html: puts the saved theme on <html> before the first paint. ClientM's own look is the default.
(function () {
  const IDS = ['clientm', 'oak', 'deepslate', 'nether', 'end', 'ocean', 'cherry', 'birch', 'taiga'];
  let saved = null;
  try {
    saved = localStorage.getItem('clientm_craft_theme');
  } catch (_) {}
  document.documentElement.dataset.theme = IDS.includes(saved) ? saved : 'clientm';
})();
