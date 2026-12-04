import fs from 'node:fs';
import path from 'node:path';
import { localFile, readBounded } from './safe-files.js';

/** An explicit sidecar opts a folder build into isolated, relocatable storage. */
export function configurePortable({ app, executable = process.execPath, env = process.env }) {
  if (!app.isPackaged) return null;
  const folder = path.dirname(executable);
  const marker = path.join(folder, 'portable.json');
  if (!fs.existsSync(marker)) return null;
  const config = JSON.parse(readBounded(marker, 4096).toString('utf8'));
  if (config.format !== 'mixclient-portable' || config.version !== 1 || config.dataDir !== 'data') {
    throw new Error('Unsupported portable.json. Expected a Mix Client portable marker with dataDir "data".');
  }
  const root = localFile(folder, 'data');
  const userData = localFile(root, 'launcher');
  const sessionData = localFile(root, 'launcher/chromium');
  fs.mkdirSync(sessionData, { recursive: true });
  app.setPath('userData', userData);
  app.setPath('sessionData', sessionData);
  env.MIXCLIENT_DATA_HOME = root;
  return { enabled: true, root, userData };
}
