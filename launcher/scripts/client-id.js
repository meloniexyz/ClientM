// Puts ClientM's Azure application (client) ID into a build. It is kept out of the repository: give it in the
// environment variable CLIENTM_CLIENT_ID, or in launcher/client-id.txt (ignored by git). electron-builder runs this
// before packing (build.beforePack in package.json) and a build without the ID stops here.
const fs = require('fs');
const path = require('path');

const ID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

module.exports = async () => {
  const launcher = path.join(__dirname, '..');
  const file = path.join(launcher, 'client-id.txt');
  const id = (process.env.CLIENTM_CLIENT_ID || (fs.existsSync(file) ? fs.readFileSync(file, 'utf8') : '')).trim();
  if (!ID.test(id)) {
    throw new Error(
      "ClientM's client ID is missing or not valid, so nobody could sign in with this build. Set CLIENTM_CLIENT_ID " +
        'or put the ID in launcher/client-id.txt.',
    );
  }
  fs.writeFileSync(path.join(launcher, 'src', 'client-id.json'), JSON.stringify({ id }));
};
