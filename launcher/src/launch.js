// Builds the Java command line from the version file and starts the game.
const fs = require('fs');
const path = require('path');
const { spawn } = require('child_process');
const { allowed, VERSION_ID } = require('./install');

function flatten(args) {
  const out = [];
  for (const a of args) {
    if (typeof a === 'string') out.push(a);
    else if (allowed(a.rules)) out.push(...[].concat(a.value));
  }
  return out;
}

/**
 * The launcher's environment for the game. Started from an AppImage, it points at the AppImage's own libraries, which
 * Java and the graphics driver must not load: those entries are left out.
 */
function gameEnv() {
  const env = { ...process.env };
  const appDir = env.APPDIR;
  if (process.platform !== 'linux' || !appDir) return env;
  for (const key of ['LD_LIBRARY_PATH', 'PATH', 'XDG_DATA_DIRS', 'GSETTINGS_SCHEMA_DIR']) {
    if (env[key] === undefined) continue;
    const kept = env[key].split(':').filter((p) => p && !p.startsWith(appDir));
    if (kept.length) env[key] = kept.join(':');
    else delete env[key];
  }
  return env;
}

/**
 * Linux: with Feral's GameMode installed the game runs through it, so the processor stays at full speed while playing
 * (laptops otherwise save power between frames). CLIENTM_GAMEMODE=0 turns that off.
 */
function withGameMode(java, args) {
  if (process.platform === 'linux' && process.env.CLIENTM_GAMEMODE !== '0') {
    for (const dir of (process.env.PATH || '').split(':')) {
      const gamemoderun = path.join(dir, 'gamemoderun');
      if (dir && fs.existsSync(gamemoderun)) return [gamemoderun, [java, ...args]];
    }
  }
  return [java, args];
}

/**
 * @param inst     result of install()
 * @param account  { name, uuid, accessToken }
 * @param opts     { heapGb, startHeapMb (optional, the whole heap when missing), jvmFlags, env }
 * @returns the child process
 */
function launch(inst, account, opts) {
  const vars = {
    natives_directory: inst.nativesDir,
    classpath: inst.classpath.join(path.delimiter),
    launcher_name: 'ClientM',
    launcher_version: require('../package.json').version,
    library_directory: path.dirname(inst.nativesDir) + path.sep + 'libraries',
    classpath_separator: path.delimiter,
    auth_player_name: account.name,
    // The plain Minecraft version ("1.7.10", "1.8.9"), as the vanilla launcher passes it, so other programs that
    // look at the game's command line see which version is running.
    version_name: inst.gameVersion || inst.versionId || VERSION_ID,
    game_directory: inst.gameDir,
    assets_root: inst.assetsDir,
    assets_index_name: inst.version.assetIndex.id,
    auth_uuid: account.uuid,
    auth_access_token: account.accessToken,
    user_properties: '{}',
    user_type: 'msa',
    version_type: 'release',
  };
  const fill = (s) => s.replace(/\$\{(\w+)\}/g, (m, k) => (k in vars ? vars[k] : m));

  const heap = opts.heapGb + 'G';
  const args = [
    '-Xms' + (opts.startHeapMb ? opts.startHeapMb + 'M' : heap),
    '-Xmx' + heap,
    ...opts.jvmFlags,
    ...flatten(inst.version.arguments.jvm).map(fill),
  ];
  if (inst.logConfig && inst.logArgument) args.push(inst.logArgument.replace('${path}', inst.logConfig));
  args.push(inst.version.mainClass, ...flatten(inst.version.arguments.game).map(fill));

  fs.mkdirSync(inst.gameDir, { recursive: true });
  const log = fs.openSync(path.join(inst.gameDir, 'launcher-game.log'), 'w');
  // javaw.exe, like the vanilla launcher: other programs look for the game under that name. Its output still goes
  // to the log file, because the file is handed over as its standard output.
  const [program, programArgs] = withGameMode(inst.java, args);
  return spawn(program, programArgs, {
    cwd: inst.gameDir,
    stdio: ['ignore', log, log],
    // No windowsHide: javaw.exe has no console to hide, and the flag would keep the game's own window hidden.
    env: { ...gameEnv(), ...(inst.newFolder ? { CLIENTM_NEW_FOLDER: '1' } : {}), ...(opts.env || {}) },
  });
}

module.exports = { launch };
