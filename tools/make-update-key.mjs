/* Creates the key pair that signs update manifests. Run once per project.

   node tools/make-update-key.mjs [--out <private.pem>]

   The private key is written outside the repository (default
   %APPDATA%\.mixclient\signing\mixclient-update-ed25519.pem, override with
   --out or MIXCLIENT_UPDATE_KEY). Back it up: a launcher only accepts manifests
   signed with the public key it ships with, and that key is printed here once.

   After generating, put the printed public key and key id into
   UPDATE_PUBLIC_KEY_HEX / UPDATE_KEY_ID in launcher-desktop/electron/update.js. */

import { DEFAULT_KEY_FILE, generateKey, keyId, keyPath } from './lib/update-signing.mjs';

const flagIndex = process.argv.indexOf('--out');
const out = flagIndex >= 0 && process.argv[flagIndex + 1] ? process.argv[flagIndex + 1] : keyPath('');

try {
  const { publicKey } = generateKey(out);
  console.log(`private key: ${out}`);
  console.log(`public key (hex): ${publicKey.export({ type: 'spki', format: 'der' }).toString('hex')}`);
  console.log(`key id: ${keyId(publicKey)}`);
} catch (error) {
  console.error(error.message);
  if (String(error.message).includes('existing key')) {
    console.error(`Sign with it instead: pass --sign-key "${out}" or set MIXCLIENT_UPDATE_KEY.`);
  }
  process.exit(1);
}
