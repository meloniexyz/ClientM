const $ = (id) => document.getElementById(id);
const api = window.launcher;
let st = null;
let busy = false;
let loginUrl = null;

function status(text, isError) {
  const s = $('status');
  s.textContent = text || '';
  s.classList.toggle('err', !!isError);
  // An error shakes once; taking the class off first lets the next error shake again.
  s.classList.remove('shake');
  if (isError) {
    void s.offsetWidth;
    s.classList.add('shake');
    sfx.error();
  }
}

// Runs a change to the page as a short cross-fade (the facts and rows differ between versions).
function smooth(change) {
  if (document.startViewTransition && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
    document.startViewTransition(change);
  } else change();
}

// An empty 8x8 head for accounts without a saved face: the .face background shows through, in either theme.
const NO_FACE =
  'data:image/svg+xml;utf8,' +
  encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="8" height="8"><rect width="8" height="8" fill="#8886"/></svg>');

function el(tag, cls, text) {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text) e.textContent = text;
  return e;
}

function renderAccounts() {
  const list = $('accList');
  list.textContent = '';
  for (const [i, a] of (st.accounts || []).entries()) {
    const row = el('div', 'accrow' + (a.active ? ' on' : ''));
    row.style.setProperty('--i', i);
    const img = el('img', 'face sm');
    img.src = a.face || NO_FACE;
    row.append(img, el('b', '', a.name));
    if (a.active) row.append(el('span', 'tagon', 'IN USE'));
    else {
      const use = el('button', 'use', 'Use');
      use.onclick = async () => {
        st = await api.switchAccount(a.uuid);
        render();
      };
      row.append(use);
    }
    const x = el('button', 'x', '\u00d7');
    x.title = 'Remove from this launcher';
    x.onclick = async () => {
      st = await api.removeAccount(a.uuid);
      render();
    };
    row.append(x);
    list.append(row);
  }
}

function render() {
  $('accName').textContent = st.account ? st.account.name : 'Not signed in';
  $('accFace').src = (st.account && st.account.face) || NO_FACE;
  $('accBtn').textContent = !st.account
    ? 'Sign in with Microsoft'
    : st.accounts.length > 1
      ? 'Switch account (' + st.accounts.length + ')'
      : 'Accounts';
  $('firstImport').hidden = !!st.account;
  renderAccounts();
  $('ver').textContent = 'Launcher ' + st.version;
  $('playBtn').disabled = busy || st.running || !st.account;
  $('playBtn').textContent = st.running ? 'Playing' : 'Play';
  $('testBtn').disabled = busy || st.running;
  document.querySelectorAll('.chip[data-gb]').forEach((c) => c.classList.toggle('on', +c.dataset.gb === st.heapGb));
  document
    .querySelectorAll('.chip[data-renderer]')
    .forEach((c) => c.classList.toggle('on', c.dataset.renderer === st.renderer));
  renderVersion();
  if (!busy && !st.running && !$('status').classList.contains('err')) {
    status(!st.clientIdSet ? 'Import accounts, or add your Azure client ID in Settings to sign in.' : !st.account ? 'Sign in or import accounts to play.' : '');
  }
}

// What each Minecraft version runs on, for the facts panel.
const VERSION_FACTS = {
  '1.7.10': { java: '21, with tuned memory flags', lwjgl: 'LWJGL 3', preset: 'Low (max FPS)' },
  '1.8.9': { java: '8 (Forge 1.8.9 needs it), tuned flags', lwjgl: 'LWJGL 2', preset: 'Low, or your 1.7.10 settings' },
};

function renderVersion() {
  const versions = st.gameVersions || ['1.7.10'];
  const chips = $('versionChips');
  chips.textContent = '';
  for (const v of versions) {
    const c = el('button', 'chip' + (v === st.gameVersion ? ' on' : ''), v);
    c.id = 'ver-' + v;
    c.disabled = busy || st.running;
    c.onclick = async () => {
      try {
        st = await api.settings({ gameVersion: v });
        smooth(render);
      } catch (e) {
        status(message(e), true);
      }
    };
    chips.append(c);
  }
  $('versionRow').hidden = versions.length < 2;
  $('mcTag').textContent = 'Minecraft ' + (st.gameVersion || '1.7.10');
  const legacy = st.gameVersion === '1.7.10';
  const f = VERSION_FACTS[st.gameVersion] || VERSION_FACTS['1.7.10'];
  $('javaFact').textContent = f.java;
  $('lwjglFact').textContent = f.lwjgl;
  $('presetFact').textContent = f.preset;
  // 1.7.10: ClientM's Vulkan renderer or Angelica on OpenGL. 1.8.9: OpenGL, or Vulkan through Mesa's Zink
  // (experimental), and OptiFine.
  document.querySelectorAll('.chip[data-renderer]').forEach((c) => {
    c.hidden = !legacy;
    c.classList.toggle('on', c.dataset.renderer === st.renderer);
  });
  document.querySelectorAll('.chip[data-renderer189]').forEach((c) => {
    c.hidden = legacy || (c.dataset.renderer189 === 'zink' && !st.zinkAvailable);
    c.classList.toggle('on', c.dataset.renderer189 === st.renderer189);
  });
  $('optifineRow').hidden = legacy;
  document
    .querySelectorAll('.chip[data-optifine]')
    .forEach((c) => c.classList.toggle('on', (c.dataset.optifine === 'on') === !!st.optifine));
  const needsFile = st.optifine && !st.optifineReady;
  $('optifineGet').hidden = !needsFile;
  $('optifinePick').hidden = !needsFile;
  $('optifineNote').textContent = needsFile
    ? 'Download 1.8.9 HD U M5:'
    : st.optifine && st.renderer189 === 'zink'
      ? 'Works on Vulkan; OpenGL keeps FPS steadier with OptiFine'
      : '';
  const zink = st.renderer189 === 'zink';
  $('rendererFact').textContent = !legacy
    ? (zink ? 'Vulkan (experimental, Zink)' : 'OpenGL') + (st.optifine ? ' + OptiFine' : '')
    : st.renderer === 'opengl'
      ? 'Angelica on OpenGL'
      : 'ClientM Vulkan (fastest)';
}

async function refresh() {
  st = await api.state();
  render();
}

function message(e) {
  return String(e.message || e).replace(/^Error invoking remote method '[^']+': (Error: )?/, '');
}

$('accBtn').onclick = () => (st.account ? $('accDlg').classList.add('show') : signIn());
$('accClose').onclick = () => $('accDlg').classList.remove('show');
$('accAdd').onclick = () => {
  $('accDlg').classList.remove('show');
  signIn();
};

// ---- account files: export / import, always with a password (see export-accounts in main.js)
let pwMode = null;

function openPassword(mode, fileName) {
  pwMode = mode;
  const exporting = mode === 'export';
  $('pwTitle').textContent = exporting ? 'Export accounts' : 'Import accounts';
  $('pwText').textContent = exporting
    ? "Tick the accounts to export. The file holds their sign-ins: anyone with the file and this password can play on them. Pick a password (6+ characters) and keep the file private."
    : 'Enter the password ' + (fileName ? 'of ' + fileName : 'the file was exported with') + '.';
  $('pw2').style.display = exporting ? '' : 'none';
  // Export: tick the accounts to put in the file (the one in use is ticked to start).
  const list = $('pwAccounts');
  list.textContent = '';
  if (exporting) {
    for (const a of st.accounts || []) {
      const row = el('label');
      const box = el('input');
      box.type = 'checkbox';
      box.value = a.uuid;
      box.checked = !!a.active;
      const img = el('img');
      img.src = a.face || NO_FACE;
      row.append(box, img, el('span', '', a.name));
      list.append(row);
    }
  }
  $('pw1').value = '';
  $('pw2').value = '';
  $('pwErr').textContent = '';
  $('pwOk').textContent = exporting ? 'Export' : 'Import';
  $('accDlg').classList.remove('show');
  $('pwDlg').classList.add('show');
  $('pw1').focus();
}

function closePassword() {
  $('pwDlg').classList.remove('show');
  $('pw1').value = '';
  $('pw2').value = '';
  pwMode = null;
}

$('accExport').onclick = () => {
  if (!(st.accounts || []).length) return status('There are no accounts to export.', true);
  openPassword('export');
};

async function importAccounts() {
  try {
    const r = await api.pickImport();
    if (!r.picked) return;
    cancelSignIn();
    openPassword('import', r.name);
  } catch (e) {
    cancelSignIn();
    status(message(e), true);
  }
}
$('accImport').onclick = importAccounts;
// Also under the sign-in button and in the sign-in dialog, so a file can be imported before any account was signed in.
$('loginImport').onclick = importAccounts;
$('firstImport').onclick = importAccounts;

$('pwCancel').onclick = closePassword;
$('pw2').onkeydown = $('pw1').onkeydown = (ev) => {
  if (ev.key === 'Enter') $('pwOk').onclick();
};

$('pwOk').onclick = async () => {
  const pw = $('pw1').value;
  $('pwErr').textContent = '';
  try {
    if (pwMode === 'export') {
      if (pw.length < 6) return ($('pwErr').textContent = 'Use at least 6 characters.');
      if (pw !== $('pw2').value) return ($('pwErr').textContent = 'The passwords are not the same.');
      const uuids = [...$('pwAccounts').querySelectorAll('input:checked')].map((b) => b.value);
      if (!uuids.length) return ($('pwErr').textContent = 'Tick at least one account to export.');
      const r = await api.exportAccounts(pw, uuids);
      closePassword();
      if (r.saved) status('Exported ' + r.count + (r.count === 1 ? ' account.' : ' accounts.'));
    } else {
      const r = await api.importAccounts(pw);
      closePassword();
      st = r.state;
      render();
      status('Imported ' + r.count + (r.count === 1 ? ' account.' : ' accounts.'));
    }
  } catch (e) {
    $('pwErr').textContent = message(e);
  }
};

// Counts sign-ins, so one that was cancelled (it ends a few seconds later) no longer changes anything.
let signInId = 0;

function cancelSignIn() {
  if (!$('loginDlg').classList.contains('show')) return;
  signInId++;
  api.cancelLogin();
  $('loginDlg').classList.remove('show');
}

async function signIn() {
  if (!st.clientIdSet) return $('settingsBtn').onclick();
  $('loginCode').textContent = '········';
  loginUrl = null;
  const id = ++signInId;
  $('loginDlg').classList.add('show');
  try {
    const now = await api.login();
    if (id !== signInId) return;
    st = now;
    status('');
  } catch (e) {
    if (id !== signInId) return;
    status(message(e), true);
  }
  $('loginDlg').classList.remove('show');
  render();
}
$('loginOpen').onclick = () => loginUrl && api.openUrl(loginUrl);
$('loginCancel').onclick = cancelSignIn;
api.on('login-code', (d) => {
  $('loginCode').textContent = d.code;
  loginUrl = d.url;
});

$('settingsBtn').onclick = () => {
  $('clientId').value = st.azureClientId || '';
  $('settingsDlg').classList.add('show');
};
$('settingsCancel').onclick = () => $('settingsDlg').classList.remove('show');
$('settingsSave').onclick = async () => {
  st = await api.settings({ azureClientId: $('clientId').value });
  $('settingsDlg').classList.remove('show');
  status('');
  render();
};

document.querySelectorAll('.chip[data-gb]').forEach((c) => {
  c.onclick = async () => {
    st = await api.settings({ heapGb: +c.dataset.gb });
    render();
  };
});

async function apply(patch) {
  try {
    st = await api.settings(patch);
    render();
  } catch (e) {
    status(message(e), true);
  }
}
document.querySelectorAll('.chip[data-renderer189]').forEach((c) => {
  c.onclick = () => apply({ renderer189: c.dataset.renderer189 });
});
document.querySelectorAll('.chip[data-optifine]').forEach((c) => {
  c.onclick = () => apply({ optifine: c.dataset.optifine === 'on' });
});
$('optifineGet').onclick = () => api.optifineGet();
$('optifinePick').onclick = async () => {
  try {
    st = await api.optifinePick();
    render();
  } catch (e) {
    status(message(e), true);
  }
};
// Coming back from the browser after downloading OptiFine: look for the file again.
window.addEventListener('focus', () => {
  if (st && st.optifine && !st.optifineReady) apply({ optifine: true });
});

document.querySelectorAll('.chip[data-renderer]').forEach((c) => {
  c.onclick = async () => {
    st = await api.settings({ renderer: c.dataset.renderer });
    render();
  };
});

$('folderBtn').onclick = () => api.openFolder();

async function play(test) {
  busy = true;
  status('');
  render();
  try {
    st = await api.play({ test });
    status('Minecraft is running.');
  } catch (e) {
    status(message(e), true);
    $('bar').style.width = '0';
  }
  busy = false;
  render();
}
$('playBtn').onclick = () => play(false);
$('testBtn').onclick = () => play(true);
api.on('progress', (d) => {
  status(d.text);
  $('bar').style.width = Math.round(d.fraction * 100) + '%';
});
api.on('game-exit', async (d) => {
  $('bar').style.width = '0';
  await refresh();
  // The game asked to be started again (a renderer change in its settings): same account, same kind of start.
  if (d.restart) {
    play(d.test);
    return;
  }
  if (d.zinkFailed) {
    status('Vulkan (experimental) does not run on this PC, so 1.8.9 is back on OpenGL.', true);
    return;
  }
  status(d.error ? 'Could not start Java: ' + d.error : d.code ? 'Minecraft closed with an error (code ' + d.code + '). See launcher-game.log in the game folder.' : '', !!(d.error || d.code));
});

function showUpdate(u) {
  if (!u) return;
  const b = $('updateBtn');
  b.hidden = false;
  b.disabled = u.stage !== 'ready';
  b.textContent = u.stage === 'ready' ? 'Restart to update to ' + u.version : 'Downloading update ' + u.version + '…';
}
api.on('update', showUpdate);
api.updateState().then(showUpdate);
$('updateBtn').onclick = () => {
  if (st.running) return status('Close Minecraft first, then restart to update.', true);
  api.installUpdate();
};

// ---- look: dark (default) or light, kept in localStorage; theme.js applies it before the first paint
const root = document.documentElement;
function setTheme(theme) {
  const swap = () => {
    // No element animates its own colours during the swap; the window cross-fades as a whole instead.
    root.classList.add('theme-switching');
    root.dataset.theme = theme;
    $('themeBtn').setAttribute('aria-checked', String(theme === 'dark'));
    void root.offsetHeight;
    setTimeout(() => root.classList.remove('theme-switching'), 80);
  };
  try {
    localStorage.setItem('clientm_theme', theme);
  } catch (_) {}
  const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (document.startViewTransition && !still) document.startViewTransition(swap);
  else swap();
}
// (A page without the switch, like craft.html, brings its own themes.)
if ($('themeBtn')) {
  $('themeBtn').setAttribute('aria-checked', String(root.dataset.theme !== 'light'));
  $('themeBtn').onclick = () => {
    const next = root.dataset.theme === 'light' ? 'dark' : 'light';
    sfx[next]();
    setTheme(next);
  };
}

// ---- sounds (sound.js): one listener picks the sound for whatever was pressed; dialogs sound as they
// open and close; the speaker button mutes all of it.
$('soundBtn').setAttribute('aria-pressed', String(sfx.muted()));
$('soundBtn').onclick = () => {
  sfx.setMuted(!sfx.muted());
  $('soundBtn').setAttribute('aria-pressed', String(sfx.muted()));
  sfx.unmute();
};
document.addEventListener('click', (ev) => {
  const b = ev.target.closest('button');
  // data-sfx="own": the button plays its own sound.
  if (!b || b.disabled || b.id === 'soundBtn' || b.id === 'themeBtn' || b.dataset.sfx === 'own') return;
  if (b.id === 'playBtn' || b.id === 'testBtn') sfx.play();
  else if (b.classList.contains('chip')) {
    // Its place among the chips showing in its row sets the pitch.
    const row = [...b.parentElement.querySelectorAll('.chip')].filter((c) => !c.hidden);
    sfx.select(row.indexOf(b));
  } else sfx.tap();
});
for (const dlg of document.querySelectorAll('.overlay')) {
  let shown = false;
  new MutationObserver(() => {
    const now = dlg.classList.contains('show');
    if (now !== shown) (shown = now) ? sfx.open() : sfx.close();
  }).observe(dlg, { attributes: true, attributeFilter: ['class'] });
}

// Opening animation: the children of each column rise in one after another, then the class goes so rows
// that appear later (the update button, OptiFine) show at once.
for (const col of document.querySelectorAll('.side, .main')) {
  [...col.children].forEach((c, i) => c.style.setProperty('--i', i));
}
setTimeout(() => document.body.classList.remove('intro'), 1200);

api.on('accounts', (state) => {
  st = state;
  render();
});

refresh();
