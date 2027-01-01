// Downloads and lays out everything the game needs for one Minecraft version (see versions.js): the game from Mojang,
// the libraries in the version file (lwjgl3ify's for 1.7.10, the bundled Forge one for 1.8.9), a Java runtime, and
// the mods. Safe to run on every launch: files that are already there with the right size are skipped.
const fs = require('fs');
const fsp = fs.promises;
const path = require('path');
const crypto = require('crypto');
const { execFile } = require('child_process');
const { promisify } = require('util');
const { pipeline } = require('stream/promises');
const { Readable } = require('stream');
const AdmZip = require('adm-zip');
const { syncSettings } = require('./settings-sync');

const VERSION_ID = 'clientm';
const LINUX = process.platform === 'linux';
/** This system's name in Mojang's version files. */
const OS_NAME = LINUX ? 'linux' : 'windows';

async function hashFile(file, algo) {
  const h = crypto.createHash(algo);
  await pipeline(fs.createReadStream(file), h);
  return h.digest('hex');
}

/** Downloads url to dest unless dest already exists with the expected size. Verifies size and hash. */
async function fetchTo(url, dest, check = {}) {
  try {
    const st = await fsp.stat(dest);
    if (check.size == null || st.size === check.size) return false;
  } catch (e) {
    // not there yet
  }
  await fsp.mkdir(path.dirname(dest), { recursive: true });
  const tmp = dest + '.part';
  let lastError;
  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      const res = await fetch(url);
      if (!res.ok) throw new Error('HTTP ' + res.status);
      await pipeline(Readable.fromWeb(res.body), fs.createWriteStream(tmp));
      const st = await fsp.stat(tmp);
      if (check.size != null && st.size !== check.size) throw new Error('wrong size');
      if (check.sha1 && (await hashFile(tmp, 'sha1')) !== check.sha1) throw new Error('wrong SHA-1');
      if (check.sha256 && (await hashFile(tmp, 'sha256')) !== check.sha256) throw new Error('wrong SHA-256');
      await fsp.rename(tmp, dest);
      return true;
    } catch (e) {
      lastError = e;
      await fsp.rm(tmp, { force: true });
    }
  }
  throw new Error('Could not download ' + path.basename(dest) + ': ' + lastError.message);
}

async function pool(items, limit, worker) {
  let next = 0;
  const run = async () => {
    while (next < items.length) await worker(items[next++]);
  };
  await Promise.all(Array.from({ length: Math.min(limit, items.length) }, run));
}

/** Mojang-style rules, evaluated for this system (64-bit Windows or Linux). */
function allowed(rules) {
  if (!rules) return true;
  let allow = false;
  for (const r of rules) {
    if (r.features) continue;
    const os = r.os;
    const match = !os || ((!os.name || os.name === OS_NAME) && (!os.arch || os.arch === 'x64' || os.arch === 'x86_64'));
    if (match) allow = r.action === 'allow';
  }
  return allow;
}

function mavenPath(name) {
  const [group, artifact, version, classifier] = name.split(':');
  const file = artifact + '-' + version + (classifier ? '-' + classifier : '') + '.jar';
  return [...group.split('.'), artifact, version, file].join('/');
}

async function installJava(root, major, progress) {
  const dir = path.join(root, 'runtime', 'java' + major);
  const marker = path.join(dir, '.installed');
  const program = LINUX ? 'java' : 'javaw.exe';
  const javaw = async () => {
    for (const d of await fsp.readdir(dir)) {
      const exe = path.join(dir, d, 'bin', program);
      if (fs.existsSync(exe)) return exe;
    }
    return null;
  };
  if (fs.existsSync(marker)) {
    const exe = await javaw();
    if (exe) return exe;
  }
  progress('Downloading Java ' + major, 0);
  const api = `https://api.adoptium.net/v3/assets/latest/${major}/hotspot?architecture=x64&image_type=jre&os=${OS_NAME}&vendor=eclipse`;
  const res = await fetch(api);
  if (!res.ok) throw new Error('Could not look up Java ' + major + ' (HTTP ' + res.status + ')');
  const pkg = (await res.json())[0].binary.package;
  const zip = path.join(root, 'runtime', pkg.name);
  await fsp.rm(dir, { recursive: true, force: true });
  await fetchTo(pkg.link, zip, { size: pkg.size, sha256: pkg.checksum });
  progress('Unpacking Java ' + major, 0);
  if (LINUX) {
    // A .tar.gz, unpacked by the system's tar: it keeps the files' permissions and links, which Java needs.
    await fsp.mkdir(dir, { recursive: true });
    await promisify(execFile)('tar', ['-xzf', zip, '-C', dir]);
  } else new AdmZip(zip).extractAllTo(dir, true);
  await fsp.rm(zip, { force: true });
  await fsp.writeFile(marker, pkg.name);
  const exe = await javaw();
  if (!exe) throw new Error('Java was unpacked but ' + program + ' was not found');
  return exe;
}

async function installMods(gameDir, manifest, resourcesDir, progress, extraJars = []) {
  const mods = path.join(gameDir, 'mods');
  await fsp.mkdir(mods, { recursive: true });
  // Remove mod files an older launcher version put there (or an option that was switched off, like OptiFine);
  // anything the user added is left alone.
  const listFile = path.join(mods, '.clientm-managed.json');
  const wanted = [...manifest.mods.map((m) => m.file), 'ClientM.jar', ...extraJars.map((j) => path.basename(j))];
  let previous = [];
  try {
    previous = JSON.parse(await fsp.readFile(listFile, 'utf8'));
  } catch (e) {
    // first run
  }
  for (const old of previous) if (!wanted.includes(old)) await fsp.rm(path.join(mods, old), { force: true });

  let done = 0;
  for (const m of manifest.mods) {
    progress('Downloading mods', done++ / manifest.mods.length);
    await fetchTo(m.url, path.join(mods, m.file), { size: m.size, sha256: m.sha256 });
  }
  const jar = path.join(resourcesDir, 'mods', manifest.modJar || 'ClientM.jar');
  if (!fs.existsSync(jar)) throw new Error('This launcher build has no ClientM mod for Minecraft ' + manifest.id + '.');
  await fsp.copyFile(jar, path.join(mods, 'ClientM.jar'));
  for (const extra of extraJars) await fsp.copyFile(extra, path.join(mods, path.basename(extra)));
  await fsp.writeFile(listFile, JSON.stringify(wanted));
}

/**
 * Hodgepodge options ClientM needs set a certain way. Hodgepodge decides at startup whether these features exist at
 * all, so they are written to its config before the game starts:
 * - "direct tile entity array serialization" changes the format of one network packet. It only works when the server
 *   runs Hodgepodge too; on any other server the client misreads the packet and is disconnected.
 * - "transparent chat" and "compact chat" are done by ClientM's Chat module instead (its "Chat background" and "Stack
 *   repeated messages" options), so they can be switched in game.
 */
const HODGEPODGE_FORCED = [
  ['speedups', 'B:directTileEntityArraySerialization=', 'false'],
  ['tweaks', 'B:transparentChat=', 'false'],
  ['tweaks', 'B:compactChat=', 'false'],
];

function hodgepodgeConfig() {
  const sections = {};
  for (const [section, key, value] of HODGEPODGE_FORCED) (sections[section] = sections[section] || []).push(key + value);
  const lines = ['# Configuration file', ''];
  for (const [section, keys] of Object.entries(sections)) lines.push(section + ' {', ...keys.map((k) => '    ' + k), '}', '');
  return lines.join('\n');
}

async function fixServerCompatibility(gameDir) {
  const file = path.join(gameDir, 'config', 'hodgepodge.cfg');
  let text = null;
  try {
    text = await fsp.readFile(file, 'utf8');
  } catch (e) {
    // first launch: Hodgepodge fills in every other setting with its default when it loads this file
  }
  if (text === null) {
    await fsp.mkdir(path.dirname(file), { recursive: true });
    await fsp.writeFile(file, hodgepodgeConfig());
    return;
  }
  let changed = text;
  for (const [, key, value] of HODGEPODGE_FORCED) {
    const other = key + (value === 'false' ? 'true' : 'false');
    if (changed.includes(other)) changed = changed.replace(other, key + value);
  }
  if (changed !== text) await fsp.writeFile(file, changed);
}

/**
 * Custom skies from resource packs (the mcpatcher/sky folder of PvP packs) need Angelica's "better skies" module,
 * which ships switched off; Angelica then leaves the sky code out entirely, so it must be on before the game starts.
 * It is switched on once per install. A marker file remembers that, so switching it off again later is respected.
 */
async function enableCustomSkies(gameDir) {
  const marker = path.join(gameDir, 'config', '.clientm-skies-on');
  if (fs.existsSync(marker)) return;
  const file = path.join(gameDir, 'config', 'mcpatcherforge.cfg');
  await fsp.mkdir(path.dirname(file), { recursive: true });
  let text = null;
  try {
    text = await fsp.readFile(file, 'utf8');
  } catch (e) {
    // first launch: Angelica fills in every other setting with its default
  }
  if (text === null || !/better_skies\s*\{/.test(text)) {
    const block = ['better_skies {', '    B:enabled=true', '    B:skybox=true', '}', ''].join('\n');
    text = text === null ? '# Configuration file\n\n' + block : text + '\n' + block;
  } else {
    text = text.replace(/(better_skies\s*\{[^}]*)/, (section) =>
      section.replace(/B:enabled=false/, 'B:enabled=true').replace(/B:skybox=false/, 'B:skybox=true'),
    );
  }
  await fsp.writeFile(file, text);
  await fsp.writeFile(marker, 'ClientM switched on custom skies here once.\n');
}

/** Writes the version file: downloaded (1.7.10, lwjgl3ify's) or bundled with the launcher (1.8.9). */
async function installVersionFile(manifest, versionFile) {
  const v = manifest.versionJson;
  if (v.url) return fetchTo(v.url, versionFile, v);
  const text = await fsp.readFile(path.join(__dirname, '..', v.file), 'utf8');
  await fsp.mkdir(path.dirname(versionFile), { recursive: true });
  await fsp.writeFile(versionFile, text);
}

const hasMod = (manifest, prefix) => manifest.mods.some((m) => m.file.startsWith(prefix));

/**
 * Java for the "Vulkan (experimental)" renderer on 1.8.9: the same runtime, with Mesa's OpenGL-on-Vulkan driver
 * (Zink, from resources/mesa) next to javaw.exe, where Windows looks for opengl32.dll first. It is a separate folder
 * of hard links to the normal runtime's files, so it takes no extra space and the normal runtime keeps the graphics
 * card's own OpenGL.
 */
async function installZinkRuntime(root, javaw, resourcesDir, progress) {
  const mesa = path.join(resourcesDir, 'mesa');
  if (!fs.existsSync(path.join(mesa, 'opengl32.dll'))) throw new Error('This launcher build has no Vulkan (experimental) renderer.');
  const jre = path.dirname(path.dirname(javaw));
  const dest = path.join(root, 'runtime', 'java' + path.basename(path.dirname(jre)).replace(/^java/, '') + '-zink', path.basename(jre));
  const marker = path.join(dest, '.clientm-zink');
  const want = jre + '|' + (await fsp.readFile(path.join(mesa, 'VERSION'), 'utf8')).trim();
  const exe = path.join(dest, 'bin', path.basename(javaw));
  try {
    if ((await fsp.readFile(marker, 'utf8')) === want && fs.existsSync(exe)) return exe;
  } catch (e) {
    // not made yet
  }
  progress('Setting up Vulkan', 0);
  await fsp.rm(path.dirname(dest), { recursive: true, force: true });
  const linkTree = async (from, to) => {
    await fsp.mkdir(to, { recursive: true });
    for (const entry of await fsp.readdir(from, { withFileTypes: true })) {
      const a = path.join(from, entry.name);
      const b = path.join(to, entry.name);
      if (entry.isDirectory()) await linkTree(a, b);
      else await fsp.link(a, b).catch(() => fsp.copyFile(a, b)); // another drive: copy instead
    }
  };
  await linkTree(jre, dest);
  for (const f of ['opengl32.dll', 'libgallium_wgl.dll']) await fsp.copyFile(path.join(mesa, f), path.join(dest, 'bin', f));
  await fsp.writeFile(marker, want);
  return exe;
}

/**
 * @param root          data folder (…\AppData\Roaming\ClientM\minecraft, ~/.config/ClientM/minecraft on Linux)
 * @param manifest      one of versions.js's manifests (manifest.json is 1.7.10)
 * @param resourcesDir  folder holding mods/<manifest.modJar>
 * @param progress      (text, fraction 0..1) => void
 * @param options      { zink: use Vulkan (experimental), extraMods: [jar paths to put in mods, like OptiFine] }
 */
async function install(root, manifest, resourcesDir, progress, options = {}) {
  const versionId = manifest.versionId || VERSION_ID;
  const gameDir = path.join(root, manifest.gameDir || 'game');
  const versionDir = path.join(root, 'versions', versionId);
  const versionFile = path.join(versionDir, 'version.json');
  progress('Checking game files', 0);
  await installVersionFile(manifest, versionFile);
  const version = JSON.parse(await fsp.readFile(versionFile, 'utf8'));

  // Settings changed while playing another version come along (see settings-sync.js).
  const { GAME_VERSIONS } = require('./versions');
  const otherDirs = Object.values(GAME_VERSIONS)
    .map((m) => path.join(root, m.gameDir || 'game'))
    .filter((dir) => dir !== gameDir);
  // Never played: neither a game log nor Angelica's options yet. (Not clientm.json: a first start that failed while
  // downloading has already brought that over.)
  const newFolder = !['launcher-game.log', path.join('config', 'angelica-options.json')].some((f) =>
    fs.existsSync(path.join(gameDir, f)),
  );
  await syncSettings(gameDir, otherDirs);

  const clientJar = path.join(versionDir, 'client.jar');
  const c = version.downloads.client;
  await fetchTo(c.url, clientJar, { size: c.size, sha1: c.sha1 });

  // Libraries (and the two old-style native bundles, which are unpacked)
  const nativesDir = path.join(root, manifest.nativesDir || 'natives');
  const classpath = [];
  const jobs = [];
  for (const lib of version.libraries) {
    if (!allowed(lib.rules)) continue;
    const d = lib.downloads || {};
    if (d.artifact) {
      const dest = path.join(root, 'libraries', d.artifact.path || mavenPath(lib.name));
      classpath.push(dest);
      jobs.push({ url: d.artifact.url, dest, check: d.artifact });
    }
    const key = lib.natives && lib.natives[OS_NAME] && lib.natives[OS_NAME].replace('${arch}', '64');
    if (key && d.classifiers && d.classifiers[key]) {
      const n = d.classifiers[key];
      jobs.push({ url: n.url, dest: path.join(root, 'libraries', n.path), check: n, unpack: true });
    }
  }
  // Libraries ClientM needs on top of lwjgl3ify's list (LWJGL's Vulkan bindings for the Vulkan renderer).
  for (const extra of manifest.extraLibraries || []) {
    const dest = path.join(root, 'libraries', extra.path);
    classpath.push(dest);
    jobs.push({ url: extra.url, dest, check: { size: extra.size, sha256: extra.sha256 } });
  }
  let done = 0;
  await pool(jobs, 8, async (j) => {
    const fresh = await fetchTo(j.url, j.dest, { size: j.check.size, sha1: j.check.sha1, sha256: j.check.sha256 });
    if (j.unpack && (fresh || !fs.existsSync(nativesDir))) {
      const zip = new AdmZip(j.dest);
      for (const e of zip.getEntries()) {
        if (!e.isDirectory && !e.entryName.startsWith('META-INF')) zip.extractEntryTo(e, nativesDir, false, true);
      }
    }
    progress('Downloading libraries', ++done / jobs.length);
  });
  await fsp.mkdir(nativesDir, { recursive: true });
  classpath.push(clientJar);

  // Assets (sounds, language files)
  const assetsDir = path.join(root, 'assets');
  const ai = version.assetIndex;
  const indexFile = path.join(assetsDir, 'indexes', ai.id + '.json');
  await fetchTo(ai.url, indexFile, { size: ai.size, sha1: ai.sha1 });
  const objects = Object.values(JSON.parse(await fsp.readFile(indexFile, 'utf8')).objects);
  done = 0;
  await pool(objects, 12, async (o) => {
    const sub = o.hash.slice(0, 2) + '/' + o.hash;
    await fetchTo('https://resources.download.minecraft.net/' + sub, path.join(assetsDir, 'objects', sub), { size: o.size });
    if (++done % 20 === 0 || done === objects.length) progress('Downloading sounds and assets', done / objects.length);
  });

  let logConfig = null;
  const lf = version.logging && version.logging.client;
  if (lf) {
    logConfig = path.join(assetsDir, 'log_configs', lf.file.id);
    await fetchTo(lf.file.url, logConfig, { size: lf.file.size, sha1: lf.file.sha1 });
  }

  let java = await installJava(root, manifest.javaMajor, progress);
  // On Linux the system's own Mesa brings Zink; the launcher only asks for it (see main.js).
  if (options.zink && !LINUX) java = await installZinkRuntime(root, java, resourcesDir, progress);
  await installMods(gameDir, manifest, resourcesDir, progress, options.extraMods || []);
  if (hasMod(manifest, 'hodgepodge')) await fixServerCompatibility(gameDir);
  if (hasMod(manifest, 'angelica')) await enableCustomSkies(gameDir);
  progress('Ready', 1);

  return { version, versionId, gameVersion: manifest.id, classpath, nativesDir, assetsDir, java, logConfig, logArgument: lf && lf.argument, gameDir, newFolder };
}

module.exports = { install, allowed, VERSION_ID, hodgepodgeConfig };
