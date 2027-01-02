const { app, BrowserWindow, ipcMain, shell, safeStorage, nativeImage, session, dialog } = require('electron');
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');
const auth = require('./auth');
const { install } = require('./install');
const { launch } = require('./launch');
const manifest = require('../manifest.json');
const { manifestFor, availableVersions, DEFAULT_VERSION } = require('./versions');
const { autoUpdater } = require('electron-updater');

// Developer aid: CLIENTM_USERDATA points the launcher at a separate data folder for tests.
if (process.env.CLIENTM_USERDATA) app.setPath('userData', process.env.CLIENTM_USERDATA);
const userData = app.getPath('userData'); // %APPDATA%\ClientM, ~/.config/ClientM on Linux
const root = path.join(userData, 'minecraft');
const settingsFile = path.join(userData, 'settings.json');
const accountFile = path.join(userData, 'account.bin'); // one account, before 0.2.7
const accountsFile = path.join(userData, 'accounts.bin');
const facesDir = path.join(userData, 'faces');
const resourcesDir = app.isPackaged ? process.resourcesPath : path.join(__dirname, '..', 'resources');

const LINUX = process.platform === 'linux';

let win;

// Linux: the launcher is hidden while the game runs (see play). Opening it again shows that one, not a second one.
if (LINUX && !app.requestSingleInstanceLock()) app.exit(0);
app.on('second-instance', () => win && !win.isDestroyed() && win.show());

let game = null;
let loginCancelled = false;

// ---------------------------------------------------------------- stored state

// Memory for the game, by the PC's RAM: 3 GB normally, 2 GB on PCs with 8 GB or less (3 GB there, on top of Windows
// and a browser, pushes memory to the page file and the game stutters). A value the player picks in Settings wins.
const GB = 1024 * 1024 * 1024;
function defaultHeapGb() {
  return require('os').totalmem() <= 8.5 * GB ? 2 : manifest.defaultHeapGb;
}

/**
 * Linux with 8 GB of RAM or less: the game starts small and takes more memory only as it needs it. Otherwise it fills
 * its whole share before cleaning up once, and a small laptop starts swapping.
 */
function startHeapMb() {
  return LINUX && require('os').totalmem() <= 8.5 * GB ? 512 : undefined;
}

// AlwaysPreTouch makes Java claim all of the game's memory up front (fewer hitches later). On PCs with little RAM that
// costs more than it saves, so it is left out below 12 GB.
function jvmFlags(m) {
  const low = require('os').totalmem() < 12 * GB;
  return m.jvmFlags.filter((f) => !(low && f === '-XX:+AlwaysPreTouch'));
}

/** Where the 1.7.10 game reads its renderer from ("vulkan" or "opengl"); its Renderer setting writes it too. */
function rendererFile() {
  return path.join(root, 'game', 'config', 'clientm-renderer.txt');
}

/** True when Angelica's own setting asks for its SDL renderer (the game's "Vulkan (Angelica)" choice). */
function angelicaSdlChosen(gameDir) {
  try {
    const cfg = fs.readFileSync(path.join(gameDir, 'config', 'angelica-modules.cfg'), 'utf8');
    return /^\s*S:renderBackend=SDL_GPU\s*$/m.test(cfg);
  } catch (e) {
    return false;
  }
}

/** The looks the launcher offers; the mod knows the same names. */
const THEMES = ['clientm', 'oak', 'deepslate', 'nether', 'end', 'ocean', 'cherry', 'birch', 'taiga'];

// ClientM's own Azure application (client) ID, for Microsoft sign-in. Builds get it from scripts/client-id.js; it is
// not in the repository and is never shown, logged or written to a file. Started from the source there may be none.
let builtInId = '';
try {
  builtInId = require('./client-id.json').id;
} catch (e) {
  // the player's own ID from Settings is needed then
}

/** In saved accounts and account files: this sign-in was made with ClientM's own ID. */
const OWN_ID = 'clientm';

/** What new sign-ins use, as saved with the account: the player's ID if one is set in Settings, else OWN_ID. */
const currentId = () => readSettings().azureClientId || OWN_ID;

/** The ID to send to Microsoft for what an account was saved with. */
function realId(saved) {
  const id = saved === OWN_ID ? builtInId : saved;
  if (!id) throw new Error('This copy of ClientM was built without sign-in. Add a client ID in Settings.');
  return id;
}

/** ClientM's own ID entered by hand counts as none set, and is not kept where it can be seen. */
const ownOnly = (id) => (builtInId && id.toLowerCase() === builtInId.toLowerCase() ? '' : id);

function readSettings() {
  let s = {};
  try {
    s = JSON.parse(fs.readFileSync(settingsFile, 'utf8'));
  } catch (e) {
    // defaults
  }
  s = {
    heapGb: defaultHeapGb(),
    azureClientId: '', // the player's own, if any (see currentId)
    // 1.7.10: 'vulkan' (ClientM's own) or 'opengl'. ClientM's needs Vulkan 1.3, which the Linux drivers of older
    // laptops lack (Intel before 2015's Skylake, for one), so on Linux it is the player's choice, not the default.
    renderer: LINUX ? 'opengl' : 'vulkan',
    renderer189: 'opengl', // 1.8.9: 'opengl' or 'zink' (Vulkan, experimental)
    optifine: false, // 1.8.9 only
    gameVersion: DEFAULT_VERSION,
    theme: 'clientm', // the launcher's look, which the game's own screens follow (see THEMES)
    ...s,
  };
  // The game's own Renderer setting writes this file too, so it is the one place the 1.7.10 choice lives.
  try {
    const inGame = fs.readFileSync(rendererFile(), 'utf8').trim().toLowerCase();
    if (inGame === 'vulkan' || inGame === 'opengl') s.renderer = inGame;
  } catch (e) {
    // not written yet: the saved setting stands
  }
  s.azureClientId = ownOnly(String(s.azureClientId || ''));
  if (!zinkAvailable()) s.renderer189 = 'opengl';
  // A version this launcher build cannot start (its mod jar is missing) falls back to the default.
  if (!availableVersions(resourcesDir).includes(s.gameVersion)) s.gameVersion = DEFAULT_VERSION;
  return s;
}

// ---------------------------------------------------------------- 1.8.9: Vulkan (experimental) and OptiFine

/** Windows: this build ships Mesa's Zink (resources/mesa, see scripts/fetch-mesa.js). Linux: the system's Mesa has it. */
const zinkAvailable = () => LINUX || fs.existsSync(path.join(resourcesDir, 'mesa', 'opengl32.dll'));

// OptiFine may not be passed on, so the launcher cannot ship or download it: the player downloads it from
// optifine.net and the launcher keeps the file here, putting it in the mods folder only while OptiFine is on.
const OPTIFINE_PAGE = 'https://optifine.net/downloads';
const optifineDir = path.join(root, 'optifine');

/** True for an OptiFine jar made for 1.8.9 (by its name, and its class transformer inside). */
function isOptifine189(file) {
  if (!/optifine.*1\.8\.9.*\.jar$/i.test(path.basename(file))) return false;
  try {
    return !!new (require('adm-zip'))(file).getEntry('optifine/OptiFineClassTransformer.class');
  } catch (e) {
    return false;
  }
}

/** The kept OptiFine jar, or null. */
function optifineJar() {
  try {
    const f = fs.readdirSync(optifineDir).find((n) => isOptifine189(path.join(optifineDir, n)));
    return f ? path.join(optifineDir, f) : null;
  } catch (e) {
    return null;
  }
}

function keepOptifine(file) {
  if (!isOptifine189(file)) throw new Error('That is not OptiFine for Minecraft 1.8.9.');
  fs.rmSync(optifineDir, { recursive: true, force: true });
  fs.mkdirSync(optifineDir, { recursive: true });
  fs.copyFileSync(file, path.join(optifineDir, path.basename(file)));
}

/** Picks up an OptiFine 1.8.9 jar the player downloaded, so no file has to be chosen by hand. */
function findDownloadedOptifine() {
  if (optifineJar()) return;
  try {
    const downloads = app.getPath('downloads');
    const found = fs
      .readdirSync(downloads)
      .map((n) => path.join(downloads, n))
      .filter((f) => isOptifine189(f))
      .sort((a, b) => fs.statSync(b).mtimeMs - fs.statSync(a).mtimeMs)[0];
    if (found) keepOptifine(found);
  } catch (e) {
    // nothing there
  }
}

function writeSettings(s) {
  fs.mkdirSync(userData, { recursive: true });
  fs.writeFileSync(settingsFile, JSON.stringify(s, null, 2));
}

/**
 * The saved accounts: { active: uuid, list: [{ name, uuid, refreshToken }] }. The file is encrypted with the Windows
 * user's key. A single account saved by an older launcher is taken over the first time.
 */
function readAccounts() {
  try {
    const d = JSON.parse(safeStorage.decryptString(fs.readFileSync(accountsFile)));
    if (d && Array.isArray(d.list)) return d;
  } catch (e) {
    // none yet
  }
  try {
    const old = JSON.parse(safeStorage.decryptString(fs.readFileSync(accountFile)));
    if (old && old.uuid) {
      const d = { active: old.uuid, list: [old] };
      // The old file stays, so an older launcher on this PC still finds its account.
      writeAccounts(d);
      return d;
    }
  } catch (e) {
    // no old account either
  }
  return { active: null, list: [] };
}

/**
 * Linux without a keyring (GNOME Keyring, KWallet): Electron then refuses to encrypt unless told that its built-in key
 * is fine. The files are readable by this user only either way.
 */
function allowKeyringless() {
  if (LINUX && !safeStorage.isEncryptionAvailable()) safeStorage.setUsePlainTextEncryption(true);
}

/** Writes a file with sign-ins in it: only this user may read it (Linux; Windows keeps the folder private itself). */
function writePrivate(file, data) {
  fs.writeFileSync(file, data, { mode: 0o600 });
}

function writeAccounts(d) {
  fs.mkdirSync(userData, { recursive: true });
  if (!d.list.find((a) => a.uuid === d.active)) d.active = d.list.length ? d.list[0].uuid : null;
  // Saved with a keyring that is not there this time: kept aside, not overwritten.
  if (LINUX && fs.existsSync(accountsFile)) {
    try {
      safeStorage.decryptString(fs.readFileSync(accountsFile));
    } catch (e) {
      fs.renameSync(accountsFile, accountsFile + '.unreadable');
    }
  }
  writePrivate(accountsFile, safeStorage.encryptString(JSON.stringify(d)));
}

/** Adds or updates one account. With makeActive, it also becomes the account Play uses. */
function saveAccount(a, makeActive) {
  const d = readAccounts();
  const i = d.list.findIndex((x) => x.uuid === a.uuid);
  if (i >= 0) d.list[i] = { ...d.list[i], ...a };
  else d.list.push(a);
  if (makeActive) d.active = a.uuid;
  writeAccounts(d);
}

const facePath = (uuid) => path.join(facesDir, uuid + '.png');

/**
 * Saves the account's face as an 8x8 picture: the face square of the skin with the hat layer on top, as Minecraft
 * draws a head. Failures only mean the face stays the old one or the default.
 */
async function saveFace(uuid, skinUrl) {
  if (!skinUrl) return;
  try {
    const res = await fetch(skinUrl);
    if (!res.ok) return;
    const skin = nativeImage.createFromBuffer(Buffer.from(await res.arrayBuffer()));
    const { width } = skin.getSize();
    if (width < 64) return;
    const scale = width / 64;
    const square = (x, y) =>
      skin
        .crop({ x: x * scale, y: y * scale, width: 8 * scale, height: 8 * scale })
        .resize({ width: 8, height: 8, quality: 'good' })
        .toBitmap();
    const face = square(8, 8);
    const hat = square(40, 8);
    // Like Minecraft: a hat layer with no see-through pixel at all is an old skin's filler and is left off.
    let seeThrough = false;
    for (let i = 3; i < hat.length; i += 4) if (hat[i] < 128) seeThrough = true;
    if (!seeThrough) hat.fill(0);
    for (let i = 0; i < face.length; i += 4) {
      const a = hat[i + 3] / 255; // BGRA
      for (let c = 0; c < 3; c++) face[i + c] = Math.round(hat[i + c] * a + face[i + c] * (1 - a));
      face[i + 3] = 255;
    }
    fs.mkdirSync(facesDir, { recursive: true });
    fs.writeFileSync(facePath(uuid), nativeImage.createFromBitmap(face, { width: 8, height: 8 }).toPNG());
  } catch (e) {
    // keep whatever face there was
  }
}

/**
 * Fetches every saved account's current skin from Mojang's public profile service (no sign-in needed) and refreshes
 * its face, so faces show and stay up to date without pressing Play.
 */
async function refreshFaces() {
  for (const a of readAccounts().list) {
    try {
      const res = await fetch('https://sessionserver.mojang.com/session/minecraft/profile/' + a.uuid);
      if (!res.ok) continue;
      const prop = ((await res.json()).properties || []).find((p) => p.name === 'textures');
      if (!prop) continue;
      const tex = JSON.parse(Buffer.from(prop.value, 'base64').toString('utf8'));
      if (tex.textures && tex.textures.SKIN) await saveFace(a.uuid, tex.textures.SKIN.url);
    } catch (e) {
      // the old face stays
    }
  }
  send('accounts', state());
}

function faceData(uuid) {
  try {
    return 'data:image/png;base64,' + fs.readFileSync(facePath(uuid)).toString('base64');
  } catch (e) {
    return null;
  }
}

function state() {
  const s = readSettings();
  const d = readAccounts();
  const active = d.list.find((a) => a.uuid === d.active);
  return {
    account: active ? { name: active.name, uuid: active.uuid, face: faceData(active.uuid) } : null,
    accounts: d.list.map((a) => ({ name: a.name, uuid: a.uuid, face: faceData(a.uuid), active: a.uuid === d.active })),
    azureClientId: s.azureClientId,
    heapGb: s.heapGb,
    renderer: s.renderer,
    renderer189: s.renderer189,
    zinkAvailable: zinkAvailable(),
    optifine: s.optifine,
    optifineReady: !!optifineJar(),
    gameVersion: s.gameVersion,
    theme: s.theme,
    gameVersions: availableVersions(resourcesDir),
    running: !!game,
    version: app.getVersion(),
  };
}

const send = (channel, data) => win && !win.isDestroyed() && win.webContents.send(channel, data);

// ---------------------------------------------------------------- actions

ipcMain.handle('state', () => state());

ipcMain.handle('settings', (e, patch) => {
  const s = readSettings();
  if (typeof patch.heapGb === 'number') s.heapGb = Math.max(2, Math.min(8, Math.round(patch.heapGb)));
  if (typeof patch.azureClientId === 'string') s.azureClientId = ownOnly(patch.azureClientId.trim());
  if (typeof patch.gameVersion === 'string' && availableVersions(resourcesDir).includes(patch.gameVersion)) {
    if (game) throw new Error('Close Minecraft before switching versions.');
    s.gameVersion = patch.gameVersion;
  }
  if (patch.renderer === 'vulkan' || patch.renderer === 'opengl') {
    s.renderer = patch.renderer;
    // Written right away (not only at Play), so the launcher and the game's Renderer setting always agree.
    fs.mkdirSync(path.dirname(rendererFile()), { recursive: true });
    fs.writeFileSync(rendererFile(), s.renderer + '\n');
  }
  if (patch.renderer189 === 'opengl' || (patch.renderer189 === 'zink' && zinkAvailable())) s.renderer189 = patch.renderer189;
  if (THEMES.includes(patch.theme)) s.theme = patch.theme;
  if (typeof patch.optifine === 'boolean') {
    s.optifine = patch.optifine;
    if (s.optifine) findDownloadedOptifine();
  }
  writeSettings(s);
  return state();
});

ipcMain.handle('optifine-get', () => shell.openExternal(OPTIFINE_PAGE));

ipcMain.handle('optifine-pick', async () => {
  const { canceled, filePaths } = await dialog.showOpenDialog(win, {
    title: 'Choose OptiFine for Minecraft 1.8.9',
    defaultPath: app.getPath('downloads'),
    properties: ['openFile'],
    filters: [{ name: 'OptiFine', extensions: ['jar'] }],
  });
  if (!canceled && filePaths && filePaths[0]) keepOptifine(filePaths[0]);
  return state();
});

ipcMain.handle('login', async () => {
  const savedId = currentId();
  const azureClientId = realId(savedId);
  loginCancelled = false;
  const code = await auth.startDeviceCode(azureClientId);
  loginCode = code.user_code;
  send('login-code', { code: code.user_code, url: code.verification_uri });
  let ms;
  try {
    ms = await auth.waitForDeviceCode(azureClientId, code, () => loginCancelled);
  } finally {
    closeSignInWindow(); // signed in, cancelled or failed: the Microsoft page is done either way
  }
  const session = await auth.minecraftSession(ms.access_token);
  saveAccount({ name: session.name, uuid: session.uuid, refreshToken: ms.refresh_token, clientId: savedId }, true);
  await saveFace(session.uuid, session.skinUrl);
  return state();
});

ipcMain.handle('login-cancel', () => {
  loginCancelled = true;
  closeSignInWindow();
});

// ---------------------------------------------------------------- account files (export / import)

// An exported account file holds each account's name and Microsoft sign-in (refresh) token, which is enough to play
// on that account. So it is always encrypted with a password the user picks: AES-256-GCM with a key made from the
// password by scrypt. Without the password the file is useless; with a wrong one the import fails cleanly.
const ACCOUNT_FILE_FORMAT = 'clientm-accounts';
const ACCOUNT_FILE_EXT = 'cmacc';
const SCRYPT = { N: 1 << 15, r: 8, p: 1, maxmem: 64 * 1024 * 1024 };

function passwordKey(password, salt) {
  return crypto.scryptSync(String(password).normalize('NFC'), salt, 32, SCRYPT);
}

ipcMain.handle('export-accounts', async (e, password, uuids) => {
  if (typeof password !== 'string' || password.length < 6) throw new Error('Use a password of at least 6 characters.');
  // Only the accounts ticked in the export dialog go into the file.
  const wanted = new Set(Array.isArray(uuids) ? uuids.map(String) : []);
  const chosen = readAccounts().list.filter((a) => wanted.has(a.uuid));
  if (!chosen.length) throw new Error('Tick at least one account to export.');
  const { canceled, filePath } = await dialog.showSaveDialog(win, {
    title: 'Export accounts',
    defaultPath: path.join(app.getPath('documents'), 'clientm-accounts.' + ACCOUNT_FILE_EXT),
    filters: [{ name: 'ClientM accounts', extensions: [ACCOUNT_FILE_EXT] }],
  });
  if (canceled || !filePath) return { saved: false };
  const salt = crypto.randomBytes(16);
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', passwordKey(password, salt), iv);
  // The sign-ins only work with the client ID they were made with, so it goes along (the one for all is for older launchers).
  const plain = JSON.stringify({
    azureClientId: chosen[0].clientId || currentId(),
    list: chosen.map((a) => ({
      name: a.name,
      uuid: a.uuid,
      refreshToken: a.refreshToken,
      clientId: a.clientId || currentId(),
    })),
  });
  const data = Buffer.concat([cipher.update(plain, 'utf8'), cipher.final()]);
  fs.writeFileSync(
    filePath,
    JSON.stringify({
      format: ACCOUNT_FILE_FORMAT,
      version: 1,
      kdf: 'scrypt',
      salt: salt.toString('base64'),
      iv: iv.toString('base64'),
      tag: cipher.getAuthTag().toString('base64'),
      data: data.toString('base64'),
    }),
  );
  return { saved: true, count: chosen.length };
});

let pendingImport = null;

/** Picks an account file to import; the password is asked next (import-accounts). */
ipcMain.handle('import-accounts-pick', async () => {
  pendingImport = null;
  const { canceled, filePaths } = await dialog.showOpenDialog(win, {
    title: 'Import accounts',
    properties: ['openFile'],
    filters: [{ name: 'ClientM accounts', extensions: [ACCOUNT_FILE_EXT] }],
  });
  if (canceled || !filePaths || !filePaths[0]) return { picked: false };
  let f;
  try {
    f = JSON.parse(fs.readFileSync(filePaths[0], 'utf8'));
  } catch (err) {
    throw new Error('That is not a ClientM account file.');
  }
  if (!f || f.format !== ACCOUNT_FILE_FORMAT || f.version !== 1) throw new Error('That is not a ClientM account file.');
  pendingImport = f;
  return { picked: true, name: path.basename(filePaths[0]) };
});

ipcMain.handle('import-accounts', (e, password) => {
  const f = pendingImport;
  if (!f) throw new Error('Pick an account file first.');
  let list, fileId;
  try {
    const decipher = crypto.createDecipheriv(
      'aes-256-gcm',
      passwordKey(password, Buffer.from(f.salt, 'base64')),
      Buffer.from(f.iv, 'base64'),
    );
    decipher.setAuthTag(Buffer.from(f.tag, 'base64'));
    const plain = Buffer.concat([decipher.update(Buffer.from(f.data, 'base64')), decipher.final()]).toString('utf8');
    ({ list, azureClientId: fileId } = JSON.parse(plain));
  } catch (err) {
    throw new Error('Wrong password, or the file is damaged.');
  }
  const valid = (Array.isArray(list) ? list : []).filter(
    (a) =>
      a &&
      typeof a.name === 'string' &&
      /^[0-9a-f]{32}$/i.test(String(a.uuid)) &&
      typeof a.refreshToken === 'string' &&
      a.refreshToken.length > 0,
  );
  if (!valid.length) throw new Error('The file has no accounts in it.');
  // Each sign-in keeps the client ID it was made with; files from older launchers have one for all.
  const madeWith = (a) => {
    const id = [a.clientId, fileId].find((x) => x === OWN_ID || /^[0-9a-f-]{36}$/i.test(String(x)));
    return id ? ownOnly(id) || OWN_ID : currentId();
  };
  const hadActive = !!readAccounts().active;
  valid.forEach((a, i) =>
    saveAccount(
      { name: a.name, uuid: a.uuid.toLowerCase(), refreshToken: a.refreshToken, clientId: madeWith(a) },
      !hadActive && i === 0,
    ),
  );
  pendingImport = null;
  return { count: valid.length, state: state() };
});

ipcMain.handle('switch-account', (e, uuid) => {
  const d = readAccounts();
  if (d.list.find((a) => a.uuid === uuid)) {
    d.active = uuid;
    writeAccounts(d);
  }
  return state();
});

/** Removes the account from this launcher only; the Microsoft account itself is not touched. */
ipcMain.handle('remove-account', (e, uuid) => {
  const d = readAccounts();
  d.list = d.list.filter((a) => a.uuid !== uuid);
  writeAccounts(d);
  fs.rmSync(facePath(uuid), { force: true });
  return state();
});

// Test session: no account, so only singleplayer and servers that do not check accounts will work.
const TEST_SESSION = { name: 'Player', uuid: '00000000000000000000000000000000', accessToken: '0' };

ipcMain.handle('play', async (e, opts) => {
  if (game) throw new Error('The game is already running.');
  const s = readSettings();
  if (LINUX && s.gameVersion === '1.8.9') needXrandr();
  let session = TEST_SESSION;
  let env = {};
  if (!(opts && opts.test)) {
    const d = readAccounts();
    if (!d.list.find((a) => a.uuid === d.active)) throw new Error('Sign in first.');
    send('progress', { text: 'Signing in', fraction: 0 });
    // Every saved account is signed in now, so the game can switch between them on its main menu. Only the
    // active one has to work; the others are left out of the game's list if they fail.
    const sessions = await Promise.all(
      d.list.map(async (saved) => {
        try {
          const id = saved.clientId || currentId();
          const ms = await auth.refreshMicrosoft(realId(id), saved.refreshToken);
          const got = await auth.minecraftSession(ms.access_token);
          const refreshToken = ms.refresh_token || saved.refreshToken;
          saveAccount({ name: got.name, uuid: got.uuid, refreshToken, clientId: id }, false);
          await saveFace(got.uuid, got.skinUrl);
          return got;
        } catch (err) {
          if (saved.uuid === d.active) throw err;
          return null;
        }
      }),
    );
    session = sessions.find((x) => x && x.uuid === d.active);
    env = { CLIENTM_ACCOUNTS: writeGameAccounts(sessions.filter(Boolean), session.uuid) };
  }

  const m = manifestFor(s.gameVersion);
  const options = {};
  if (m.id === '1.8.9') {
    if (s.optifine) {
      findDownloadedOptifine();
      const jar = optifineJar();
      if (!jar) throw new Error('OptiFine is on, but its file is missing: use Get OptiFine, then try again (or Choose file).');
      options.extraMods = [jar];
    }
    if (s.renderer189 === 'zink' && zinkAvailable()) {
      options.zink = true;
      // Mesa's driver runs OpenGL on Vulkan; CLIENTM_ZINK lets the game check that it really did (see ZinkCheck).
      env.GALLIUM_DRIVER = 'zink';
      env.CLIENTM_ZINK = '1';
      if (LINUX) {
        env.MESA_LOADER_DRIVER_OVERRIDE = 'zink';
        env.__GLX_VENDOR_LIBRARY_NAME = 'mesa'; // NVIDIA's driver would answer first
      }
    }
  }
  const inst = await install(root, m, resourcesDir, (text, fraction) => send('progress', { text, fraction }), options);
  const zinkFailedNote = path.join(inst.gameDir, 'config', 'clientm-zink-failed.txt');
  fs.rmSync(zinkFailedNote, { force: true });
  if (m.id === '1.7.10') {
    // The game reads its renderer from this file at start-up (Vulkan when it is missing). 1.7.10 only.
    fs.mkdirSync(path.join(inst.gameDir, 'config'), { recursive: true });
    fs.writeFileSync(path.join(inst.gameDir, 'config', 'clientm-renderer.txt'), s.renderer + '\n');
  }
  const flags = jvmFlags(m);
  // OpenGL chosen: without this, Angelica can still start its SDL renderer (Vulkan) in front of OpenGL. The game's
  // "Vulkan (Angelica)" choice is OpenGL here plus Angelica's own SDL_GPU setting, and only that keeps SDL.
  if (m.id === '1.7.10' && s.renderer === 'opengl' && !angelicaSdlChosen(inst.gameDir)) {
    flags.push('-Dangelica.sdlgpu.enable=false');
  }
  // The game may ask to be started again (its Renderer setting: "Restart game"). It leaves this note and closes.
  const restartNote = path.join(inst.gameDir, 'config', 'clientm-restart.txt');
  fs.rmSync(restartNote, { force: true });
  env.CLIENTM_LAUNCHER = '1';
  // The game's loading screen, title screen and ClientM menu take the launcher's theme (Theme.java).
  env.CLIENTM_THEME = THEMES.includes(s.theme) ? s.theme : 'clientm';
  send('progress', { text: 'Starting Minecraft ' + m.id, fraction: 1 });
  game = launch(inst, session, { heapGb: s.heapGb, startHeapMb: startHeapMb(), jvmFlags: flags, env });
  const thisGame = game;
  // Linux: the launcher is out of the way while the game runs. Its animations would go on behind the game and take
  // graphics time from it, which small laptops feel.
  if (LINUX) setTimeout(() => game === thisGame && win && !win.isDestroyed() && win.hide(), 12000);
  game.on('exit', (code, signal) => {
    // Linux: a game that was killed (a graphics driver crash, no memory left) has a signal and no code.
    if (code === null) code = signal || 1;
    game = null;
    if (LINUX && win && !win.isDestroyed()) win.show();
    if (env.CLIENTM_ACCOUNTS) fs.rmSync(env.CLIENTM_ACCOUNTS, { force: true });
    // Vulkan (experimental) could not start on this PC (the game left a note): back to OpenGL for next time.
    let zinkFailed = false;
    // Linux: a driver without Zink can also stop the game before it gets to leave the note.
    if (fs.existsSync(zinkFailedNote) || (LINUX && options.zink && code && !zinkRan(inst.gameDir))) {
      zinkFailed = true;
      fs.rmSync(zinkFailedNote, { force: true });
      const now = readSettings();
      now.renderer189 = 'opengl';
      writeSettings(now);
    }
    const restart = !code && fs.existsSync(restartNote);
    fs.rmSync(restartNote, { force: true });
    send('game-exit', { code, zinkFailed, restart, test: !!(opts && opts.test) });
  });
  game.on('error', (err) => {
    game = null;
    send('game-exit', { code: -1, error: err.message });
  });
  return state();
});

/** Minecraft 1.8.9's LWJGL 2 asks the xrandr program for the screen sizes, and crashes without an answer. */
function needXrandr() {
  const found = (process.env.PATH || '').split(':').some((dir) => dir && fs.existsSync(path.join(dir, 'xrandr')));
  if (!found) {
    throw new Error('Minecraft 1.8.9 needs the xrandr program. Install it (Ubuntu, Debian, Mint: x11-xserver-utils; Fedora: xrandr; Arch: xorg-xrandr) and press Play again.');
  }
}

/** True when the game's log says that Vulkan (experimental) was running (see ZinkCheck in the 1.8.9 mod). */
function zinkRan(gameDir) {
  try {
    return fs.readFileSync(path.join(gameDir, 'launcher-game.log'), 'utf8').includes('Vulkan (experimental) is running');
  } catch (e) {
    return false;
  }
}

/**
 * Hands the signed-in accounts to the game for its account switcher: names, ids, Minecraft session tokens (valid for
 * about a day) and face pictures. Microsoft refresh tokens never leave the launcher. The game reads this file once
 * at start and deletes it; the launcher deletes it too when the game exits.
 */
function writeGameAccounts(sessions, activeUuid) {
  const file = path.join(userData, 'game-accounts-' + process.pid + '-' + Date.now() + '.json');
  const list = sessions.map((x) => ({
    name: x.name,
    uuid: x.uuid,
    token: x.accessToken,
    face: fs.existsSync(facePath(x.uuid)) ? facePath(x.uuid) : null,
  }));
  writePrivate(file, JSON.stringify({ active: activeUuid, list }));
  return file;
}

ipcMain.handle('open-folder', () => {
  const dir = path.join(root, manifestFor(readSettings().gameVersion).gameDir || 'game');
  fs.mkdirSync(dir, { recursive: true });
  return shell.openPath(dir);
});

// ---------------------------------------------------------------- the Microsoft sign-in window

// Microsoft's sign-in page opens in a window of the launcher with a new, empty session each time, so it never
// continues with an account a browser is already signed in to (which made adding a second account impossible). It
// can only show Microsoft's own pages, has no access to the launcher, and closes by itself once the sign-in is done.
let signInWin = null;
let loginCode = '';
const MICROSOFT_HOST = /(^|\.)(microsoft\.com|microsoftonline\.com|live\.com|live\.net|xboxlive\.com|msauth\.net|msftauth\.net)$/;

function microsoftUrl(url) {
  try {
    const u = new URL(url);
    return u.protocol === 'https:' && MICROSOFT_HOST.test(u.hostname);
  } catch (e) {
    return false;
  }
}

function openSignInWindow(url) {
  closeSignInWindow();
  const signInSession = session.fromPartition('clientm-signin-' + Date.now()); // not "persist:": kept in memory only
  const title = 'Sign in with Microsoft - code ' + loginCode;
  signInWin = new BrowserWindow({
    width: 500,
    height: 700,
    parent: win,
    title,
    autoHideMenuBar: true,
    backgroundColor: '#ffffff',
    webPreferences: { session: signInSession, contextIsolation: true, nodeIntegration: false, sandbox: true },
  });
  signInWin.on('page-title-updated', (e) => e.preventDefault()); // keep the code in the title
  signInWin.webContents.setWindowOpenHandler(({ url: next }) => {
    if (microsoftUrl(next) && signInWin) signInWin.loadURL(next);
    return { action: 'deny' };
  });
  signInWin.webContents.on('will-navigate', (e, next) => {
    if (!microsoftUrl(next)) e.preventDefault();
  });
  signInWin.on('closed', () => {
    signInWin = null;
    signInSession.clearStorageData().catch(() => {});
  });
  signInWin.loadURL(url);
}

function closeSignInWindow() {
  // destroy, not close: Microsoft's page can hold a normal close open with a "leave page?" handler
  if (signInWin && !signInWin.isDestroyed()) signInWin.destroy();
  signInWin = null;
}

// "Open Microsoft page" in the sign-in dialog: only Microsoft's own sign-in pages.
ipcMain.handle('open-url', (e, url) => {
  if (microsoftUrl(url)) openSignInWindow(url);
});

// ---------------------------------------------------------------- updates

// New versions come from the GitHub releases of meloniexyz/ClientM. The installer is downloaded in the
// background; the window then offers a restart, and it is also applied the next time the launcher closes.
let updateReady = null;

function startUpdater() {
  if (!app.isPackaged) return;
  const logFile = path.join(userData, 'updater.log');
  const write = (level) => (msg) => {
    try {
      fs.appendFileSync(logFile, `${new Date().toISOString()} ${level} ${msg && msg.stack ? msg.stack : msg}
`);
    } catch (e) {
      // logging must never break the launcher
    }
  };
  autoUpdater.logger = { info: write('info'), warn: write('warn'), error: write('error'), debug: () => {} };
  autoUpdater.autoDownload = true;
  // The .deb asks for the administrator password to update, so that waits for the player's click.
  autoUpdater.autoInstallOnAppQuit = !LINUX || !!process.env.APPIMAGE;
  autoUpdater.on('update-available', (info) => send('update', { stage: 'downloading', version: info.version }));
  autoUpdater.on('update-downloaded', (info) => {
    updateReady = info.version;
    send('update', { stage: 'ready', version: info.version });
  });
  autoUpdater.on('error', () => {}); // already written to updater.log; never bother the user with it
  autoUpdater.checkForUpdates().catch(() => {});
}

ipcMain.handle('window-minimize', () => win && win.minimize());
ipcMain.handle('window-close', () => win && win.close());

ipcMain.handle('update-state', () => (updateReady ? { stage: 'ready', version: updateReady } : null));

/**
 * The .deb: when the player closes the password window, electron-updater takes it for a failed install and asks again
 * to repair it. This leaves out that second question. Returns a function that says whether the window was closed.
 */
function askPasswordOnce() {
  let closed = false;
  const run = Object.getPrototypeOf(autoUpdater).runCommandWithSudoIfNeeded;
  if (!run) return () => false; // the AppImage needs no password
  autoUpdater.runCommandWithSudoIfNeeded = (command) => {
    if (closed) throw new Error('The password window was closed');
    try {
      return run.call(autoUpdater, command);
    } catch (e) {
      // pkexec: 126 is closed, 127 is not allowed (a wrong password)
      closed = /code 12[67]\b/.test(e.message);
      throw e;
    }
  };
  return () => closed;
}

/** Returns what to tell the player when the update was not installed. */
ipcMain.handle('update-install', () => {
  if (!updateReady || game) return null;
  if (!LINUX) {
    autoUpdater.quitAndInstall(true, true);
    return null;
  }
  const passwordClosed = askPasswordOnce();
  let failed = false;
  const onError = () => (failed = true);
  autoUpdater.on('error', onError);
  app.releaseSingleInstanceLock(); // the new version can start before this one is gone
  autoUpdater.quitAndInstall(true, true); // on Linux it has installed when this returns
  autoUpdater.off('error', onError);
  if (!failed) return null;
  app.requestSingleInstanceLock();
  return passwordClosed()
    ? 'Not updated, because the password was not given. You can try again any time.'
    : 'The update could not be installed. See updater.log in ' + userData + '.';
});

// ---------------------------------------------------------------- window

app.whenReady().then(() => {
  allowKeyringless();
  // The themed, frameless page is the launcher. Developer aid: CLIENTM_UI=<page>.html opens another page from ui/
// (index.html is the older plain page).
  const page = /^[\w-]+\.html$/.test(process.env.CLIENTM_UI || '') ? process.env.CLIENTM_UI : 'craft.html';
  win = new BrowserWindow({
    width: 880,
    height: 540,
    resizable: false,
    // craft.html draws its own minimise and close buttons, so it has no title bar.
    frame: page !== 'craft.html',
    backgroundColor: '#000000',
    autoHideMenuBar: true,
    title: 'ClientM',
    ...(LINUX ? { icon: path.join(__dirname, '..', 'build', 'icon.png') } : {}),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false },
  });
  win.removeMenu();
  win.loadFile(path.join(__dirname, 'ui', page));
  win.webContents.once('did-finish-load', startUpdater);
  win.webContents.once('did-finish-load', refreshFaces);

  // Developer aid: CLIENTM_LAUNCHER_SHOT=<file.png> saves a picture of the window and quits.
  const shot = process.env.CLIENTM_LAUNCHER_SHOT;
  if (shot) {
    win.webContents.once('did-finish-load', () => {
      setTimeout(async () => {
        // CLIENTM_LAUNCHER_CLICK=<element id> clicks one button first, to picture a dialog.
        if (process.env.CLIENTM_LAUNCHER_CLICK) {
          const r = await win.webContents.executeJavaScript(
            'document.getElementById(' + JSON.stringify(process.env.CLIENTM_LAUNCHER_CLICK) + ').click(); document.querySelector(".overlay.show") ? "open" : "closed"',
          );
          console.log('click result', r);
          await new Promise((done) => setTimeout(done, 300));
        }
        fs.writeFileSync(shot, (await win.webContents.capturePage()).toPNG());
        app.quit();
      }, 1200);
    });
  }
});

app.on('window-all-closed', () => app.quit());
