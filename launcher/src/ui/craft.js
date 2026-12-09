// craft.html: the theme picker. Loaded after app.js.
(function () {
  const THEMES = [
    { id: 'clientm', name: 'ClientM', desc: 'Black, red accent and a purple glow', swatch: ['#0B0B0F', '#A99DFF', '#FF4D5E'] },
    { id: 'oak', name: 'Oak', desc: 'Warm wood and grass green', swatch: ['#1A1008', '#785828', '#5DB82A'] },
    { id: 'deepslate', name: 'Deepslate', desc: 'Cool deepslate with diamond accents', swatch: ['#12151A', '#626E7E', '#4FD1D9'] },
    { id: 'nether', name: 'Nether', desc: 'Netherrack and lava glow', swatch: ['#1A0706', '#9C3428', '#F0A030'] },
    { id: 'end', name: 'The End', desc: 'The void, end stone and eyes of ender', swatch: ['#0B0D0C', '#96986A', '#3FC08F'] },
    { id: 'ocean', name: 'Ocean', desc: 'Deep sea and prismarine', swatch: ['#061822', '#347082', '#4CC9B0'] },
    { id: 'cherry', name: 'Cherry Grove', desc: 'Cherry wood and blossom pink', swatch: ['#1D0F14', '#925664', '#F29BB8'] },
    { id: 'birch', name: 'Birch', desc: 'Light and bright birch wood', swatch: ['#F7F1E3', '#D8BC88', '#4BA21C'] },
    { id: 'taiga', name: 'Snowy Taiga', desc: 'Light, with snow and spruce green', swatch: ['#F2F6F9', '#C4D2DE', '#2E8B57'] },
  ];
  const root = document.documentElement;
  const grid = document.getElementById('themeGrid');
  const dlg = document.getElementById('themeDlg');

  function mark() {
    for (const card of grid.children) card.classList.toggle('on', card.dataset.id === root.dataset.theme);
  }

  function setTheme(id) {
    try {
      localStorage.setItem('clientm_craft_theme', id);
    } catch (_) {}
    // Saved with the launcher's settings too: the game's own screens start in the same theme.
    window.launcher.settings({ theme: id }).catch(() => {});
    if (root.dataset.theme === id) return;
    const swap = () => {
      // The window cross-fades as a whole; nothing animates its own colours underneath.
      root.classList.add('theme-switching');
      root.dataset.theme = id;
      mark();
      void root.offsetHeight;
      setTimeout(() => root.classList.remove('theme-switching'), 80);
    };
    if (document.startViewTransition && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
      document.startViewTransition(swap);
    } else swap();
  }

  THEMES.forEach((t, i) => {
    const card = document.createElement('button');
    card.className = 'theme-card';
    card.dataset.id = t.id;
    card.dataset.sfx = 'own';
    card.style.setProperty('--i', i);
    const swatch = document.createElement('span');
    swatch.className = 'theme-swatch';
    for (const colour of t.swatch) {
      const s = document.createElement('span');
      s.style.background = colour;
      swatch.append(s);
    }
    const name = document.createElement('b');
    name.textContent = t.name;
    const desc = document.createElement('small');
    desc.textContent = t.desc;
    const check = document.createElement('i');
    check.textContent = '✓';
    card.append(swatch, name, desc, check);
    if (i === 0) {
      const tag = document.createElement('em');
      tag.textContent = 'Default';
      card.append(tag);
    }
    card.onclick = () => {
      // Every card its own note, starting low so the last one is not shrill.
      window.sfx.select(i, 294);
      setTheme(t.id);
    };
    grid.append(card);
  });
  mark();

  // The settings file is the lasting copy (localStorage only spares a flash of the wrong theme at startup).
  window.launcher.state().then((s) => {
    if (s.theme && s.theme !== root.dataset.theme && THEMES.some((t) => t.id === s.theme)) {
      root.dataset.theme = s.theme;
      mark();
    }
  });
  document.getElementById('minBtn').onclick = () => window.launcher.minimize();
  document.getElementById('closeBtn').onclick = () => window.launcher.close();

  document.getElementById('themesBtn').onclick = () => dlg.classList.add('show');
  document.getElementById('themeClose').onclick = () => dlg.classList.remove('show');
})();
