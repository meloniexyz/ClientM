// Developer test, not part of the launcher: installs everything, then starts the game with a placeholder
// session (the same kind the Gradle dev launch uses) so the download and launch path can be checked without
// signing in. Usage: node scripts/dev-launch.js [extra env like CLIENTM_TOUR=bench]; set CLIENTM_GAME_VERSION=1.8.9
// in the environment to test 1.8.9.
const fs = require('fs');
const path = require('path');
const { install } = require('../src/install');
const { launch } = require('../src/launch');
const { manifestFor } = require('../src/versions');
// CLIENTM_GAME_VERSION=1.8.9 picks the version (1.7.10 by default).
const manifest = manifestFor(process.env.CLIENTM_GAME_VERSION || '1.7.10');

(async () => {
  const root = path.join(process.env.APPDATA || path.join(require('os').homedir(), '.config'), 'ClientM', 'minecraft');
  let last = '';
  const inst = await install(root, manifest, path.join(__dirname, '..', 'resources'), (text, f) => {
    const line = text + ' ' + Math.round(f * 100) + '%';
    if (line !== last && (f === 0 || f === 1 || Math.round(f * 100) % 25 === 0)) console.log((last = line));
  });
  console.log('java:', inst.java, '| classpath entries:', inst.classpath.length);
  const env = { CLIENTM_LAUNCHER: '1' };
  for (const a of process.argv.slice(2)) env[a.split('=')[0]] = a.split('=').slice(1).join('=');
  // Like the launcher: when the game leaves its restart note and closes, it is started again.
  const restartNote = path.join(inst.gameDir, 'config', 'clientm-restart.txt');
  const start = () => {
    fs.rmSync(restartNote, { force: true });
    const child = launch(
      inst,
      { name: 'Dev', uuid: '00000000000000000000000000000000', accessToken: '0' },
      { heapGb: manifest.defaultHeapGb, jvmFlags: manifest.jvmFlags, env },
    );
    child.on('exit', (code) => {
      console.log('game exited with code', code);
      if (!code && fs.existsSync(restartNote)) {
        console.log('restart requested: starting again');
        start();
      }
    });
  };
  start();
})().catch((e) => {
  console.error('FAILED:', e.message);
  process.exit(1);
});
