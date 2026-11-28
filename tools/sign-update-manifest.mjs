/* Signs an existing update manifest, or verifies one against the key the
   launcher ships with.

   node tools/sign-update-manifest.mjs <update.json> [--key <private.pem>]
   node tools/sign-update-manifest.mjs --verify <update.json>

   Signing replaces the file with the envelope the launcher reads (see
   lib/update-signing.mjs). An envelope that is already signed is re-signed.
   make-update-manifest.mjs signs on its own; this is for a manifest produced
   elsewhere or for re-signing after a key change. */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { keyPath, loadPrivateKey, signManifest } from './lib/update-signing.mjs';

const args = process.argv.slice(2);
const verify = args.includes('--verify');
const flagIndex = args.indexOf('--key');
const explicitKey = flagIndex >= 0 ? args[flagIndex + 1] : '';
const files = args.filter((arg, index) => !arg.startsWith('--') && args[index - 1] !== '--key');
const target = files[0];

if (!target) {
  console.error('Usage: sign-update-manifest.mjs <update.json> [--key <private.pem>] | --verify <update.json>');
  process.exit(1);
}
if (!fs.existsSync(target)) {
  console.error(`No manifest at ${target}`);
  process.exit(1);
}

if (verify) {
  const updater = await import(pathToFileURL(path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', 'launcher-desktop/electron/update.js')).href);
  try {
    updater.verifyManifest(JSON.parse(fs.readFileSync(target, 'utf8')));
    console.log(`signature ok (${target})`);
  } catch (error) {
    console.error(`REJECTED: ${error.message}`);
    process.exit(1);
  }
} else {
  const keyFile = keyPath(explicitKey);
  const privateKey = loadPrivateKey(keyFile);
  if (!privateKey) {
    console.error(`No private key at ${keyFile}. Create one with tools/make-update-key.mjs or pass --key.`);
    process.exit(1);
  }
  const current = JSON.parse(fs.readFileSync(target, 'utf8'));
  const envelope = signManifest(typeof current.payload === 'string' ? JSON.parse(current.payload) : current, privateKey);
  fs.writeFileSync(target, JSON.stringify(envelope, null, 2), 'utf8');
  console.log(`signed ${target} with key ${envelope.keyId}`);
}
