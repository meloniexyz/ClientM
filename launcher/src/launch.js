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
 * @param inst     result of install()
 * @param account  { name, uuid, accessToken }
 * @param opts     { heapGb, jvmFlags, env }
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
    '-Xms' + heap,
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
  return spawn(inst.java, args, {
    cwd: inst.gameDir,
    stdio: ['ignore', log, log],
    // No windowsHide: javaw.exe has no console to hide, and the flag would keep the game's own window hidden.
    env: { ...process.env, ...(opts.env || {}) },
  });
}

module.exports = { launch };
