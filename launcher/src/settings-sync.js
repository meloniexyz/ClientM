// Keeps the player's settings the same in every Minecraft version's game folder (game for 1.7.10, game-1.8.9 for
// 1.8.9): keybinds and video options, which ClientM mods are on, where the HUD mods sit and their options, the lyrics
// settings and the server list. Before a version starts, any of these files that was changed more recently in another
// version's folder is brought over.
//
// Merged rather than copied where a version has things the other lacks:
// - options.txt line by line, so options only one version has are kept (some stay per version, see
//   OPTIONS_KEPT; resource packs because 1.7 and 1.8 packs are not the same format);
// - clientm.json mod by mod, so mods only one version has (the Vulkan and Angelica options on 1.7.10) are kept.
const fs = require('fs');
const fsp = fs.promises;
const path = require('path');

/**
 * Options that stay with each version. Zoom's keys do because OptiFine, on 1.8.9 only, has a zoom key of its own:
 * clearing ClientM's there must not clear it on 1.7.10.
 */
const OPTIONS_KEPT = new Set([
  'resourcePacks',
  'incompatibleResourcePacks',
  'key_Zoom (ClientM)',
  'key_Toggle Zoom (ClientM)',
]);

const FILES = [
  { file: 'options.txt', merge: mergeOptions },
  { file: path.join('config', 'clientm.json'), merge: mergeJsonByKey },
  { file: path.join('config', 'kangetsulyrics.json') },
  { file: path.join('config', 'kangetsulyrics-spotify.json') },
  { file: 'servers.dat' },
];

function parseOptions(text) {
  const map = new Map();
  for (const line of text.split(/\r?\n/)) {
    const i = line.indexOf(':');
    if (i > 0) map.set(line.slice(0, i), line.slice(i + 1));
  }
  return map;
}

/** The target's options, with every option the source also has taken from the source. */
function mergeOptions(sourceText, targetText) {
  const target = parseOptions(targetText);
  for (const [key, value] of parseOptions(sourceText)) if (!OPTIONS_KEPT.has(key)) target.set(key, value);
  return [...target].map(([k, v]) => k + ':' + v).join('\n') + '\n';
}

/** The target's top-level entries, with every entry the source also has taken from the source. */
function mergeJsonByKey(sourceText, targetText) {
  let target = {};
  try {
    target = JSON.parse(targetText);
  } catch (e) {
    // unreadable target: the source wins whole
  }
  return JSON.stringify({ ...target, ...JSON.parse(sourceText) }, null, 2);
}

async function mtime(file) {
  try {
    return (await fsp.stat(file)).mtimeMs;
  } catch (e) {
    return -1;
  }
}

/**
 * Brings settings changed in another version's folder into targetDir. Each file is taken from whichever folder holds
 * the most recently changed copy; nothing happens when the target's own copy is the newest.
 * @returns the files brought over (for the log)
 */
async function syncSettings(targetDir, otherDirs) {
  const done = [];
  for (const { file, merge } of FILES) {
    const target = path.join(targetDir, file);
    const targetTime = await mtime(target);
    let newest = null;
    let newestTime = targetTime;
    for (const dir of otherDirs) {
      const candidate = path.join(dir, file);
      const t = await mtime(candidate);
      if (t > newestTime) {
        newest = candidate;
        newestTime = t;
      }
    }
    if (!newest) continue;
    try {
      const sourceText = await fsp.readFile(newest, merge ? 'utf8' : null);
      let out = sourceText;
      if (merge && targetTime >= 0) out = merge(sourceText, await fsp.readFile(target, 'utf8'));
      await fsp.mkdir(path.dirname(target), { recursive: true });
      await fsp.writeFile(target, out);
      done.push(file);
    } catch (e) {
      // a damaged file stays as it was; the game falls back to its own defaults if it cannot read it either
    }
  }
  return done;
}

module.exports = { syncSettings, mergeOptions, mergeJsonByKey };
