/* Update manifest signing (Ed25519).

   A signed manifest is an envelope:
     {
       "payload":   "<the manifest itself, as a JSON string>",
       "signature": "<Ed25519 signature over the UTF-8 bytes of payload, hex>",
       "keyId":     "<first 16 hex chars of SHA-256 over the public key's DER>"
     }

   The launcher verifies the signature over the payload string exactly as it is
   written, so neither side has to re-serialise JSON to agree on the bytes. The
   public key is compiled into launcher-desktop/electron/update.js; the private
   key lives outside the repository, by default in
   %APPDATA%\.mixclient\signing\mixclient-update-ed25519.pem on Windows and in
   $XDG_DATA_HOME/mixclient/signing/ on Linux. */

import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

function defaultKeyDir() {
  if (process.env.MIXCLIENT_DATA_HOME) {
    return path.join(process.env.MIXCLIENT_DATA_HOME, '.mixclient', 'signing');
  }
  if (process.platform === 'linux') {
    return path.join(process.env.XDG_DATA_HOME || path.join(os.homedir(), '.local', 'share'),
      'mixclient', 'signing');
  }
  return path.join(process.env.APPDATA || path.join(os.homedir(), 'AppData', 'Roaming'),
    '.mixclient', 'signing');
}

export const DEFAULT_KEY_FILE = path.join(defaultKeyDir(), 'mixclient-update-ed25519.pem');

/* --sign-key wins, then MIXCLIENT_UPDATE_KEY, then the default file. Returns
   '' when nothing is configured. */
export function keyPath(explicit) {
  const fromFlag = String(explicit ?? '').trim();
  if (fromFlag) {
    return fromFlag;
  }
  const fromEnv = String(process.env.MIXCLIENT_UPDATE_KEY ?? '').trim();
  return fromEnv || DEFAULT_KEY_FILE;
}

export function keyId(publicKey) {
  const der = publicKey.export({ type: 'spki', format: 'der' });
  return crypto.createHash('sha256').update(der).digest('hex').slice(0, 16);
}

/* Creates the release key pair once. An existing file is never overwritten:
   losing the private key means every installed launcher can no longer update. */
export function generateKey(file) {
  if (fs.existsSync(file)) {
    throw new Error(`Refusing to overwrite the existing key ${file}`);
  }
  const { privateKey, publicKey } = crypto.generateKeyPairSync('ed25519');
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, privateKey.export({ type: 'pkcs8', format: 'pem' }), { mode: 0o600 });
  return { privateKey, publicKey };
}

export function loadPrivateKey(file) {
  if (!fs.existsSync(file)) {
    return null;
  }
  return crypto.createPrivateKey({ key: fs.readFileSync(file, 'utf8'), format: 'pem' });
}

export function signManifest(manifest, privateKey) {
  const payload = JSON.stringify(manifest);
  return {
    payload,
    signature: crypto.sign(null, Buffer.from(payload, 'utf8'), privateKey).toString('hex'),
    keyId: keyId(crypto.createPublicKey(privateKey))
  };
}
