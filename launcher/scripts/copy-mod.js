// Copies the newest built ClientM mod jars (not the -dev or -sources ones) into resources/mods, so the installer
// ships them: the 1.7.10 one as ClientM.jar (required; run `gradlew build` in the parent folder first) and the 1.8.9
// one as ClientM-1.8.9.jar (optional; `gradlew build` in versions/1.8.9). Without the 1.8.9 jar the launcher only
// offers 1.7.10.
const fs = require('fs');
const path = require('path');

const out = path.join(__dirname, '..', 'resources', 'mods');
fs.mkdirSync(out, { recursive: true });

function newest(libs, pattern) {
  if (!fs.existsSync(libs)) return null;
  const jars = fs
    .readdirSync(libs)
    .filter((f) => pattern.test(f) && !/-(dev|sources)\.jar$/.test(f))
    .map((f) => ({ f, t: fs.statSync(path.join(libs, f)).mtimeMs }))
    .sort((a, b) => b.t - a.t);
  return jars.length ? path.join(libs, jars[0].f) : null;
}

const libs = path.join(__dirname, '..', '..', 'build', 'libs');
const main = newest(libs, /^clientm-.*\.jar$/);
if (!main) throw new Error('No ClientM jar in ' + libs + ' - run gradlew build first');
fs.copyFileSync(main, path.join(out, 'ClientM.jar'));
console.log('Bundled', path.basename(main));

const libs189 = path.join(__dirname, '..', '..', 'versions', '1.8.9', 'build', 'libs');
const jar189 = newest(libs189, /^ClientM-1\.8\.9-.*\.jar$/);
if (jar189) {
  fs.copyFileSync(jar189, path.join(out, 'ClientM-1.8.9.jar'));
  console.log('Bundled', path.basename(jar189));
} else {
  fs.rmSync(path.join(out, 'ClientM-1.8.9.jar'), { force: true });
  console.log('No 1.8.9 jar in ' + libs189 + ': this build offers 1.7.10 only');
}
