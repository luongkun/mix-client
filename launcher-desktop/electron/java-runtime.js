import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

const cache = new Map();

export function bundledJavaHome(resourcesPath, platform = process.platform, existsSync = fs.existsSync) {
  if (!resourcesPath) return null;
  const home = path.join(resourcesPath, 'jre');
  const executable = platform === 'win32' ? 'javaw.exe' : 'java';
  return existsSync(path.join(home, 'bin', executable)) ? home : null;
}

export function resolveJavaExecutable({ configured, resourcesPath, javaHome = process.env.JAVA_HOME,
  platform = process.platform, existsSync = fs.existsSync } = {}) {
  const custom = typeof configured === 'string' && configured.trim() !== '' && configured !== 'java'
    ? configured
    : null;
  if (custom) return custom;

  const executable = platform === 'win32' ? 'javaw.exe' : 'java';
  const bundled = bundledJavaHome(resourcesPath, platform, existsSync);
  if (bundled) return path.join(bundled, 'bin', executable);

  const fromHome = javaHome ? path.join(javaHome, 'bin', executable) : null;
  if (fromHome && existsSync(fromHome)) return fromHome;
  return 'java';
}

export async function inspectJava(executable, { signal, timeoutMs = 10000 } = {}) {
  signal?.throwIfAborted();
  const consoleJava = /javaw\.exe$/i.test(executable) ? executable.replace(/javaw\.exe$/i, 'java.exe') : executable;
  let key = consoleJava;
  try {
    const stat = await fs.promises.stat(consoleJava);
    key += `:${stat.size}:${stat.mtimeMs}`;
  } catch { /* bare java command resolves via PATH */ }
  if (cache.has(key)) return cache.get(key);
  const result = await new Promise((resolve, reject) => {
    const env = { ...process.env };
    for (const name of ['JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS']) delete env[name];
    let child;
    try { child = spawn(consoleJava, ['-XshowSettings:properties', '-version'], { env, windowsHide: true, signal }); }
    catch (error) { reject(error); return; }
    let output = '';
    let settled = false;
    const timer = setTimeout(() => {
      child.kill();
      done(new Error('Java runtime check timed out. Select a working Java 8 x64 executable.'));
    }, timeoutMs);
    const done = (error, value) => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      error ? reject(error) : resolve(value);
    };
    const collect = chunk => {
      if (output.length < 64000) output += chunk.toString('utf8');
    };
    child.stdout.on('data', collect);
    child.stderr.on('data', collect);
    child.once('error', () => done(new Error(`Java executable not found or unavailable: ${path.basename(consoleJava)}`)));
    child.once('close', code => {
      if (signal?.aborted) { done(signal.reason); return; }
      const version = /^\s*java\.version\s*=\s*(\S+)/m.exec(output)?.[1]
        ?? /(?:java|openjdk) version "([^"]+)"/.exec(output)?.[1];
      const arch = /^\s*os\.arch\s*=\s*(\S+)/m.exec(output)?.[1] ?? '';
      if (code !== 0 || !version || !/^(?:1\.8\.|8(?:\.|$))/.test(version) || !/^(amd64|x86_64|x64)$/i.test(arch)) {
        done(new Error(`Mix Client needs Java 8 x64; selected runtime reports ${version ?? 'unknown version'} / ${arch || 'unknown architecture'}.`));
        return;
      }
      done(null, { executable, version, arch, checkedAt: Date.now() });
    });
  });
  cache.set(key, result);
  return result;
}
