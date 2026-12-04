// Puts Mesa's OpenGL-on-Vulkan driver (Zink) into resources/mesa, so the installer ships it for 1.8.9's
// "Vulkan (experimental)" renderer. Only the two files Zink needs are taken from the Windows build of Mesa
// (pal1000/mesa-dist-win): opengl32.dll and libgallium_wgl.dll. Mesa is MIT licensed.
//
// The archive is a .7z; it is unpacked with 7-Zip (7z on PATH, or MSYS2's mingw-w64-x86_64-7zip). Files already in
// place for this Mesa version are kept.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { execFileSync } = require('child_process');

const MESA = '26.3.1';
const ARCHIVE = `mesa3d-${MESA}-release-msvc.7z`;
const URL = `https://github.com/pal1000/mesa-dist-win/releases/download/${MESA}/${ARCHIVE}`;
// SHA-256 of the archive (the same as GitHub's own digest for it), checked on 2026-12-04.
const SHA256 = '64e84cf13d67dd354640bf443ed0445e6a83afd06a5729f0750b3744d633b3f1';
const FILES = ['opengl32.dll', 'libgallium_wgl.dll'];

const out = path.join(__dirname, '..', 'resources', 'mesa');
const stamp = path.join(out, 'VERSION');

function sevenZip() {
  const candidates = ['7z', 'C:\\msys64\\mingw64\\bin\\7z.exe', 'C:\\Program Files\\7-Zip\\7z.exe'];
  for (const c of candidates) {
    try {
      execFileSync(c, ['i'], { stdio: 'ignore' });
      return c;
    } catch (e) {
      // next
    }
  }
  throw new Error('7-Zip not found: install it (or MSYS2: pacman -S mingw-w64-x86_64-7zip)');
}

(async () => {
  if (fs.existsSync(stamp) && fs.readFileSync(stamp, 'utf8').trim() === MESA && FILES.every((f) => fs.existsSync(path.join(out, f)))) {
    console.log('Mesa', MESA, 'already in', out);
    return;
  }
  const work = path.join(require('os').tmpdir(), 'clientm-mesa-' + MESA);
  fs.mkdirSync(work, { recursive: true });
  const archive = path.join(work, ARCHIVE);
  if (!fs.existsSync(archive)) {
    console.log('Downloading', URL);
    const res = await fetch(URL);
    if (!res.ok) throw new Error('HTTP ' + res.status);
    fs.writeFileSync(archive, Buffer.from(await res.arrayBuffer()));
  }
  const hash = crypto.createHash('sha256').update(fs.readFileSync(archive)).digest('hex');
  if (hash !== SHA256) {
    fs.rmSync(archive, { force: true });
    throw new Error('Mesa archive has the wrong SHA-256: ' + hash);
  }
  execFileSync(sevenZip(), ['x', '-y', '-o' + work, archive, ...FILES.map((f) => 'x64/' + f)], { stdio: 'ignore' });
  fs.mkdirSync(out, { recursive: true });
  for (const f of FILES) fs.copyFileSync(path.join(work, 'x64', f), path.join(out, f));
  fs.writeFileSync(
    path.join(out, 'LICENSE.txt'),
    'opengl32.dll and libgallium_wgl.dll are from Mesa ' + MESA + ' (https://mesa3d.org), built for Windows by\n' +
      'pal1000/mesa-dist-win. Mesa is released under the MIT license: https://docs.mesa3d.org/license.html\n',
  );
  fs.writeFileSync(stamp, MESA + '\n');
  console.log('Mesa', MESA, 'unpacked into', out);
})().catch((e) => {
  console.error('FAILED:', e.message);
  process.exit(1);
});
