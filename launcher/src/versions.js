// The Minecraft versions the launcher can start. Each has its own manifest, game folder (worlds, options, mods and
// configs stay apart) and natives folder; libraries and assets are shared.
const fs = require('fs');
const path = require('path');

const GAME_VERSIONS = {
  '1.7.10': require('../manifest.json'),
  '1.8.9': require('../manifest-1.8.9.json'),
};
const DEFAULT_VERSION = '1.7.10';

function manifestFor(id) {
  return GAME_VERSIONS[id] || GAME_VERSIONS[DEFAULT_VERSION];
}

/** Versions whose ClientM mod jar is in this launcher build (a build can leave one out). */
function availableVersions(resourcesDir) {
  return Object.keys(GAME_VERSIONS).filter((id) =>
    fs.existsSync(path.join(resourcesDir, 'mods', GAME_VERSIONS[id].modJar)),
  );
}

module.exports = { GAME_VERSIONS, DEFAULT_VERSION, manifestFor, availableVersions };
