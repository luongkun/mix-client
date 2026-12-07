/* Ornithe/Fabric 1.8.9 runtime using Argentum's OpenGL renderer.
   - Runtime: dedicated Eclipse Temurin Java 25 JRE under .mixclient/fabric-vulkan/runtime/java25
   - Loader: Fabric Loader 0.20.1 (KnotClient) + Ornithe Calamus Intermediary Gen2 + Sponge Mixin 0.17.5
   - Renderer stack: Argentum 1.1.0 + Pylon (SDL3) + Fabric Language Kotlin + OSL + SoundFix
   - User Fabric mods live in <gameDir>/mods-fabric; managed runtime mods load via -Dfabric.addMods.
   The module and data paths keep their fabric-vulkan names for existing installs. */

import { execFile } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { promisify } from 'node:util';
import zlib from 'node:zlib';
import { downloadFile, fetchBytes, fetchJson, fileMatches } from './downloads.js';
import { assetsDir, dataDir, librariesDir, MC_VERSION, versionDir } from './minecraft.js';
import { localFile } from './safe-files.js';

const execFileAsync = promisify(execFile);

export const FABRIC_LOADER_VERSION = '0.20.1';
export const ARGENTUM_RENDERER_VERSION = '1.1.0+mc1.8.9';
export const MAIN_CLASS = 'net.fabricmc.loader.impl.launch.knot.KnotClient';

export const JAVA25_PINNED = Object.freeze({
  version: '25.0.5.1+2-LTS',
  implementor: 'Eclipse Adoptium',
  url: 'https://github.com/adoptium/temurin25-binaries/releases/download/jdk-25.0.5.1%2B2/OpenJDK25U-jre_x64_windows_hotspot_25.0.5.1_2.zip',
  sha256: '3260a1b9899f30ac80d737daafc053042c525249f52d066101fbf81d78d73f25',
  size: 58599439,
  file: 'OpenJDK25U-jre_x64_windows_hotspot_25.0.5.1_2.zip'
});

const ADOPTIUM_LATEST_25 = 'https://api.adoptium.net/v3/assets/latest/25/hotspot?architecture=x64&image_type=jre&os=windows&vendor=eclipse';

const MAVEN_REPOS = Object.freeze([
  'https://libraries.minecraft.net/',
  'https://maven.fabricmc.net/',
  'https://maven.ornithemc.net/releases/',
  'https://maven.legacyfabric.net/releases/',
  'https://maven.legacyfabric.net/',
  'https://repo1.maven.org/maven2/'
]);

/* Exact 1.8.9 Ornithe + Fabric Loader 0.20.1 classpath (matching luka-launcher/res/classpath.txt),
   excluding the final minecraft client jar which is resolved from .minecraft/versions/1.8.9/1.8.9.jar. */
export const CLASSPATH_LIBRARIES = Object.freeze([
  'com/mojang/netty/1.8.8/netty-1.8.8.jar',
  'oshi-project/oshi-core/1.1/oshi-core-1.1.jar',
  'net/java/dev/jna/jna/3.4.0/jna-3.4.0.jar',
  'net/java/dev/jna/platform/3.4.0/platform-3.4.0.jar',
  'com/ibm/icu/icu4j-core-mojang/51.2/icu4j-core-mojang-51.2.jar',
  'net/sf/jopt-simple/jopt-simple/5.0.4/jopt-simple-5.0.4.jar',
  'com/paulscode/codecjorbis/20101023/codecjorbis-20101023.jar',
  'com/paulscode/codecwav/20101023/codecwav-20101023.jar',
  'com/paulscode/libraryjavasound/20101123/libraryjavasound-20101123.jar',
  'com/paulscode/librarylwjglopenal/20100824/librarylwjglopenal-20100824.jar',
  'com/paulscode/soundsystem/20120107/soundsystem-20120107.jar',
  'io/netty/netty-all/4.0.23.Final/netty-all-4.0.23.Final.jar',
  'com/google/guava/guava/17.0/guava-17.0.jar',
  'org/apache/commons/commons-lang3/3.3.2/commons-lang3-3.3.2.jar',
  'commons-io/commons-io/2.4/commons-io-2.4.jar',
  'commons-codec/commons-codec/1.9/commons-codec-1.9.jar',
  'net/java/jinput/jinput/2.0.5/jinput-2.0.5.jar',
  'net/java/jutils/jutils/1.0.0/jutils-1.0.0.jar',
  'com/google/code/gson/gson/2.10/gson-2.10.jar',
  'com/mojang/authlib/1.5.21/authlib-1.5.21.jar',
  'org/apache/commons/commons-compress/1.8.1/commons-compress-1.8.1.jar',
  'org/apache/httpcomponents/httpclient/4.3.3/httpclient-4.3.3.jar',
  'commons-logging/commons-logging/1.1.3/commons-logging-1.1.3.jar',
  'org/apache/httpcomponents/httpcore/4.3.2/httpcore-4.3.2.jar',
  'org/apache/logging/log4j/log4j-api/2.19.0/log4j-api-2.19.0.jar',
  'org/apache/logging/log4j/log4j-core/2.19.0/log4j-core-2.19.0.jar',
  'org/lwjgl/lwjgl/lwjgl/2.9.4+legacyfabric.15/lwjgl-2.9.4+legacyfabric.15.jar',
  'org/lwjgl/lwjgl/lwjgl_util/2.9.4+legacyfabric.15/lwjgl_util-2.9.4+legacyfabric.15.jar',
  'tv/twitch/twitch/6.5/twitch-6.5.jar',
  'net/ornithemc/calamus-intermediary-gen2/1.8.9/calamus-intermediary-gen2-1.8.9.jar',
  'org/ow2/asm/asm/9.10.1/asm-9.10.1.jar',
  'org/ow2/asm/asm-analysis/9.10.1/asm-analysis-9.10.1.jar',
  'org/ow2/asm/asm-commons/9.10.1/asm-commons-9.10.1.jar',
  'org/ow2/asm/asm-tree/9.10.1/asm-tree-9.10.1.jar',
  'org/ow2/asm/asm-util/9.10.1/asm-util-9.10.1.jar',
  'net/fabricmc/sponge-mixin/0.17.5+mixin.0.8.7/sponge-mixin-0.17.5+mixin.0.8.7.jar',
  'net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar',
  'org/slf4j/slf4j-api/2.0.17/slf4j-api-2.0.17.jar',
  'org/apache/logging/log4j/log4j-slf4j2-impl/2.19.0/log4j-slf4j2-impl-2.19.0.jar',
  'it/unimi/dsi/fastutil/8.5.9/fastutil-8.5.9.jar',
  'net/ornithemc/log4j-patch/1.0.0/log4j-patch-1.0.0.jar',
  'com/mojang/brigadier/1.3.11/brigadier-1.3.11.jar'
]);

export const NATIVE_LIBRARIES = Object.freeze([
  'org/lwjgl/lwjgl/lwjgl-platform/2.9.4+legacyfabric.15/lwjgl-platform-2.9.4+legacyfabric.15-natives-windows.jar',
  'net/java/jinput/jinput-platform/2.0.5/jinput-platform-2.0.5-natives-windows.jar'
]);

/* SHA-512-pinned managed Fabric runtime mods, including Argentum and its dependencies. */
export const FABRIC_RUNTIME_MODS = Object.freeze([
  {
    id: 'fabric-language-kotlin',
    file: 'fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar',
    url: 'https://cdn.modrinth.com/data/Ha28R6CL/versions/SKW1BTL3/fabric-language-kotlin-1.14.2%2Bkotlin.2.4.21.jar',
    sha512: '7fb475c4a7e7bdf8d0aca4b5798a58a354c51443d5b1fbde3e8cf34dfbf7191ef4238b5f07d08ec9490ec180b371624523326c3ad45d4ed2b2be541de9407e5d'
  },
  {
    id: 'ornithe-standard-libraries',
    file: 'ornithe-standard-libraries-0.23.1.jar',
    url: 'https://cdn.modrinth.com/data/EHGtwpJv/versions/840EtTTj/ornithe-standard-libraries-0.23.1.jar',
    sha512: '85210284ba82c90cefe06f0325cc3cac0497faf341cc5494843e4e1e6b272c5346e909b68021555e188fdbb61f7a4316e4e133388b0947b363c06029d7811bea'
  },
  {
    id: 'pylon',
    file: 'pylon-0.3.0.jar',
    url: 'https://cdn.modrinth.com/data/wx17t6U9/versions/pnIcE2ML/pylon-0.3.0.jar',
    sha512: '9cc12f8bf36e35b1fb58ea90c298ae9adb75b29e51417e45044cbab40b9aed0b8d824e17060a005f51c402419120120d2d70cc3e4b24f6f888022cf3d47738ef'
  },
  {
    id: 'argentum',
    file: 'argentum-1.1.0.jar',
    url: 'https://cdn.modrinth.com/data/QRMV06RW/versions/A9Knvoc8/argentum-1.1.0.jar',
    sha512: '4849f4dcddf3ceef5ff153e58ada61ec9d368b0504014d65fb3e26819411f4c6e6ae656d5bfd731af7c342421d02bf441a9edea23a315b46dba9a3c235f5ce3b'
  },
  {
    id: 'argentum-extras',
    file: 'argentum-extras-1.1.0.jar',
    url: 'https://cdn.modrinth.com/data/Tc8Lbsu7/versions/CRLbcslU/argentum-extras-1.1.0.jar',
    sha512: '3f3ffa4d1d38fd3d2e1ce99ca5bb2f97cdeeee10071a257bf2c4fa82618dad1bc6f9c9cdf5a3d7640ecfe2ffd05b38314246c872c1e8aa91975e6bbe0a0565e7'
  },
  {
    id: 'asynclogger',
    file: 'asynclogger-2.2.3+1.8.9-ornithe.jar',
    url: 'https://cdn.modrinth.com/data/zvNzKfGF/versions/LQj9vOzN/asynclogger-2.2.3%2B1.8.9-ornithe.jar',
    sha512: '95a4cd70e945acced55aa2261640889594d5923720a888ca192fc4f2301f3626b1ab4f58c7a5014c6a0d83db653542209aea4086f7652049a70034b2678e4c6d'
  },
  {
    id: 'legacyskinlayers',
    file: 'LegacySkinLayers-1.0.2.jar',
    url: 'https://cdn.modrinth.com/data/Ni3Wk7yd/versions/41fJ1MLQ/LegacySkinLayers-1.0.2.jar',
    sha512: '85e4b1fcfc5719b43f0e7a32fce4abbb429ac3cf5c94bae46e3632689963fe0b0aafadac05673177793fb207c23532be4f937c0bd56358c20d7be100d59740f2'
  },
  {
    id: 'legacywaveycapes',
    file: 'LegacyWaveyCapes-1.0.3.jar',
    url: 'https://cdn.modrinth.com/data/Hmd9emlf/versions/hUdkyzlL/LegacyWaveyCapes-1.0.3.jar',
    sha512: '72dac2320cbc4faa2e58a69bb4bec7971f0e15717e06e08ddde620050db27c041f633c4f2c22e10c93e8e2ebeab89426f2155428007b1ca9542d56f8b6e6f652'
  },
  {
    id: 'tooltip-scroll',
    file: 'Tooltip-Scroll-Ornithe-1.1.0.jar',
    url: 'https://cdn.modrinth.com/data/krmfSula/versions/hBrad5vH/Tooltip-Scroll-Ornithe-1.1.0.jar',
    sha512: '3cf0d35af8ebe71fd38d8653c67e914d3aacefd728862138eb6a72b3735cc7c643f9bb8881c9f93d0549aa37579146368c063f93f2ece177c54ce1156cf058dd'
  },
  {
    id: 'windowspriorityboost',
    file: 'WindowsPriorityBoost-1.0.0.jar',
    url: 'https://cdn.modrinth.com/data/7ZoK90Xo/versions/ZKOItDNB/WindowsPriorityBoost-1.0.0.jar',
    sha512: 'ff6d522295a0d80ead6dbce4d7d4823aa07c6e81110b4835e44f884849665d49f675e5a88f08e23b966e76bbd34cc56f5e54d2a66a2fd8fcdd512c880fa5d2d5'
  },
  {
    id: 'soundfix',
    file: 'soundfix-1.2.0+mc1.8.9.jar',
    url: 'https://client.luka.wtf/mods/soundfix-1.2.0.mc1.8.9.jar',
    sha512: 'ecd7165bfcf3f7c03d8f7480d6e012991777db6187096c23b4034fafbe98f8d1ece83671adacfa4d2e86a0e1ece07a7cb11f6f3f47123670149448acd7bc580d'
  }
]);

/* The Mix Client Ornithe jar (the shared GUI port) ships in dist next to the
   Forge artifacts. Loading it through -Dfabric.addMods keeps it out of the
   user's mods-fabric folder, exactly like the managed Fabric runtime mods. */
export function mixclientModPath(distDirectory) {
  if (!distDirectory) return null;
  const file = path.join(distDirectory, 'MixClient-ornithe.jar');
  return isValidZipJar(file) ? file : null;
}

export const fabricRoot = () => path.join(dataDir(), 'fabric-vulkan');
export const runtimeDir = () => path.join(fabricRoot(), 'runtime', 'java25');
export const libsDir = () => path.join(fabricRoot(), 'libs');
export const nativesDir = () => path.join(fabricRoot(), 'natives');
export const rendererModsDir = () => path.join(fabricRoot(), 'renderer-mods');

function javaBinName(gui = false) {
  if (process.platform === 'win32') return gui ? 'javaw.exe' : 'java.exe';
  return 'java';
}

export function javaExecutable(gui = true) {
  return path.join(runtimeDir(), 'bin', javaBinName(gui));
}

export function parseJavaMajor(text) {
  const match = /version\s+"([^"]+)"/i.exec(String(text ?? ''));
  if (!match) return -1;
  const parts = match[1].split(/[.\-+_]/);
  const first = parts[0] === '1' ? parts[1] : parts[0];
  const parsed = Number.parseInt(first, 10);
  return Number.isFinite(parsed) ? parsed : -1;
}

export function isValidZipJar(filePath) {
  try {
    const stat = fs.statSync(filePath);
    if (!stat.isFile() || stat.size < 22) return false;
    const fd = fs.openSync(filePath, 'r');
    try {
      const header = Buffer.alloc(4);
      fs.readSync(fd, header, 0, 4, 0);
      return header[0] === 0x50 && header[1] === 0x4b && (header[2] === 0x03 || header[2] === 0x05) && (header[3] === 0x04 || header[3] === 0x06);
    } finally {
      fs.closeSync(fd);
    }
  } catch {
    return false;
  }
}

export async function findJava25({ signal } = {}) {
  const cli = javaExecutable(false);
  const gui = javaExecutable(true);
  if (!fs.existsSync(cli) || !fs.existsSync(gui)) return null;
  try {
    const { stdout, stderr } = await execFileAsync(cli, ['-version'], {
      timeout: 8000,
      windowsHide: true,
      signal
    });
    const output = `${stderr ?? ''}\n${stdout ?? ''}`;
    const major = parseJavaMajor(output);
    if (major >= 25) {
      const versionMatch = /version\s+"([^"]+)"/i.exec(output);
      return { executable: gui, cli, major, version: versionMatch?.[1] ?? String(major) };
    }
  } catch {
    return null;
  }
  return null;
}

function extractZipEntries(zipPath, destination, { stripTopLevel = false, flatOnly = false } = {}) {
  const buffer = fs.readFileSync(zipPath);
  let eocd = -1;
  for (let i = buffer.length - 22; i >= Math.max(0, buffer.length - 65557); i -= 1) {
    if (buffer.readUInt32LE(i) === 0x06054b50 && i + 22 + buffer.readUInt16LE(i + 20) === buffer.length) {
      eocd = i;
      break;
    }
  }
  if (eocd < 0) {
    throw new Error(`Invalid ZIP archive: ${path.basename(zipPath)}`);
  }
  const count = buffer.readUInt16LE(eocd + 10);
  let offset = buffer.readUInt32LE(eocd + 16);
  fs.mkdirSync(destination, { recursive: true });
  for (let index = 0; index < count; index += 1) {
    if (offset + 46 > buffer.length || buffer.readUInt32LE(offset) !== 0x02014b50) {
      throw new Error(`Corrupt ZIP central directory in ${path.basename(zipPath)}`);
    }
    const method = buffer.readUInt16LE(offset + 10);
    const compressedSize = buffer.readUInt32LE(offset + 20);
    const nameLength = buffer.readUInt16LE(offset + 28);
    const extraLength = buffer.readUInt16LE(offset + 30);
    const commentLength = buffer.readUInt16LE(offset + 32);
    const localOffset = buffer.readUInt32LE(offset + 42);
    const rawName = buffer.toString('utf8', offset + 46, offset + 46 + nameLength).replace(/\\/g, '/');
    offset += 46 + nameLength + extraLength + commentLength;
    if (!rawName || rawName.endsWith('/') || rawName.startsWith('META-INF/')) {
      continue;
    }
    let relName = rawName;
    if (stripTopLevel) {
      const slash = relName.indexOf('/');
      if (slash < 0) continue;
      relName = relName.slice(slash + 1);
      if (!relName) continue;
    }
    if (flatOnly && relName.includes('/')) {
      continue;
    }
    const target = localFile(destination, relName);
    if (flatOnly && fs.existsSync(target) && fs.statSync(target).size > 0) {
      continue;
    }
    if (![0, 8].includes(method) || localOffset + 30 > buffer.length || buffer.readUInt32LE(localOffset) !== 0x04034b50) {
      throw new Error(`Unsupported or corrupt ZIP entry in ${path.basename(zipPath)}: ${rawName}`);
    }
    const localNameLength = buffer.readUInt16LE(localOffset + 26);
    const localExtraLength = buffer.readUInt16LE(localOffset + 28);
    const start = localOffset + 30 + localNameLength + localExtraLength;
    if (start + compressedSize > buffer.length) {
      throw new Error(`Truncated ZIP entry in ${path.basename(zipPath)}: ${rawName}`);
    }
    const raw = buffer.subarray(start, start + compressedSize);
    const content = method === 0 ? raw : zlib.inflateRawSync(raw);
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.writeFileSync(target, content);
  }
}

async function resolveJava25Download({ signal } = {}) {
  try {
    const assets = await fetchJson(ADOPTIUM_LATEST_25, { signal, timeoutMs: 15000 });
    const pkg = Array.isArray(assets) ? assets[0]?.binary?.package : null;
    if (pkg?.link && /^[a-f0-9]{64}$/i.test(pkg?.checksum ?? '') && typeof pkg?.name === 'string') {
      return {
        url: pkg.link,
        sha256: pkg.checksum.toLowerCase(),
        size: Number(pkg.size) || 0,
        file: path.basename(pkg.name)
      };
    }
  } catch {
    /* fall back to pinned release */
  }
  return JAVA25_PINNED;
}

export async function ensureJava25({ signal, onProgress = () => {}, force = false } = {}) {
  if (!force) {
    const existing = await findJava25({ signal });
    if (existing) {
      onProgress({ phase: 'java', done: 1, total: 1, label: `Java ${existing.version} ready` });
      return existing;
    }
  }
  if (process.platform !== 'win32' || process.arch !== 'x64') {
    throw new Error('Automatic Java 25 installation for Fabric Argentum/OpenGL currently targets Windows x64.');
  }

  const root = fabricRoot();
  fs.mkdirSync(root, { recursive: true });
  const installFromSpec = async (spec) => {
    const archive = path.join(root, `${path.basename(spec.file)}.download`);
    const staging = path.join(root, 'runtime', 'java25.installing');
    const target = runtimeDir();
    const backup = path.join(root, 'runtime', 'java25.old');
    try {
      onProgress({ phase: 'java', done: 0, total: 1, label: 'Downloading Java 25 for Fabric Argentum/OpenGL (first run only)…' });
      await downloadFile(spec.url, archive, {
        sha256: spec.sha256,
        size: spec.size || 0,
        signal,
        timeoutMs: 90000,
        onProgress: (value) => onProgress({
          phase: 'java',
          stage: value.stage,
          bytes: value.current,
          totalBytes: value.total,
          rate: value.rate,
          attempt: value.attempt,
          label: `${value.stage === 'verifying' ? 'Verifying' : 'Downloading'} Java 25…`
        })
      });
      signal?.throwIfAborted();
      onProgress({ phase: 'java', done: 0, total: 1, label: 'Extracting Java 25 runtime…' });
      fs.rmSync(staging, { recursive: true, force: true });
      extractZipEntries(archive, staging, { stripTopLevel: true });
      const stagedCli = path.join(staging, 'bin', javaBinName(false));
      const stagedGui = path.join(staging, 'bin', javaBinName(true));
      if (!fs.existsSync(stagedCli) || !fs.existsSync(stagedGui)) {
        throw new Error('Downloaded Java 25 archive is incomplete.');
      }
      fs.rmSync(backup, { recursive: true, force: true });
      if (fs.existsSync(target)) {
        fs.renameSync(target, backup);
      }
      try {
        fs.mkdirSync(path.dirname(target), { recursive: true });
        fs.renameSync(staging, target);
      } catch (error) {
        if (fs.existsSync(backup) && !fs.existsSync(target)) {
          fs.renameSync(backup, target);
        }
        throw error;
      }
      fs.rmSync(backup, { recursive: true, force: true });
      const verified = await findJava25({ signal });
      if (!verified) {
        throw new Error('Installed Java runtime failed the Java 25 version check.');
      }
      onProgress({ phase: 'java', done: 1, total: 1, label: `Java ${verified.version} ready` });
      return verified;
    } finally {
      fs.rmSync(archive, { force: true });
      fs.rmSync(staging, { recursive: true, force: true });
    }
  };

  try {
    return await installFromSpec(JAVA25_PINNED);
  } catch (pinnedError) {
    signal?.throwIfAborted();
    const fallback = await resolveJava25Download({ signal });
    if (fallback.url === JAVA25_PINNED.url) {
      throw pinnedError;
    }
    return await installFromSpec(fallback);
  }
}

export function reposFor(mavenRelPath) {
  let preferred = 'https://repo1.maven.org/maven2/';
  if (mavenRelPath.startsWith('net/fabricmc/')) {
    preferred = 'https://maven.fabricmc.net/';
  } else if (mavenRelPath.startsWith('net/ornithemc/')) {
    preferred = 'https://maven.ornithemc.net/releases/';
  } else if (mavenRelPath.includes('legacyfabric')) {
    preferred = 'https://maven.legacyfabric.net/releases/';
  } else if (mavenRelPath.startsWith('com/mojang/') || mavenRelPath.startsWith('net/java/') || mavenRelPath.startsWith('tv/twitch/')) {
    preferred = 'https://libraries.minecraft.net/';
  }
  return [preferred, ...MAVEN_REPOS.filter(repo => repo !== preferred)];
}

async function fetchRemoteSha1(url, signal) {
  try {
    const bytes = await fetchBytes(`${url}.sha1`, { signal, maxBytes: 1024, timeoutMs: 10000, attempts: 1 });
    const token = bytes.toString('utf8').trim().split(/\s+/)[0] ?? '';
    return /^[a-f0-9]{40}$/i.test(token) ? token.toLowerCase() : '';
  } catch {
    return '';
  }
}

async function ensureMavenArtifact(relPath, { repair = false, signal } = {}) {
  const localPath = localFile(libsDir(), relPath);
  const sharedPath = localFile(librariesDir(), relPath);

  /* Reuse already-verified vanilla 1.8.9 libraries from .minecraft/libraries when not forcing repair. */
  if (!repair && !fs.existsSync(localPath) && isValidZipJar(sharedPath)) {
    return sharedPath;
  }
  if (!repair && isValidZipJar(localPath)) {
    return localPath;
  }

  let lastError = null;
  for (const repo of reposFor(relPath)) {
    signal?.throwIfAborted();
    const url = `${repo}${relPath}`;
    const sha1 = await fetchRemoteSha1(url, signal);
    if (!repair && sha1 && await fileMatches(localPath, { sha1, signal })) {
      return localPath;
    }
    try {
      await downloadFile(url, localPath, { sha1: sha1 || undefined, signal, force: repair });
      if (!isValidZipJar(localPath)) {
        fs.rmSync(localPath, { force: true });
        throw new Error(`Downloaded artifact is not a valid JAR: ${path.basename(relPath)}`);
      }
      return localPath;
    } catch (error) {
      signal?.throwIfAborted();
      lastError = error;
    }
  }
  throw new Error(`Could not download Fabric library ${relPath}: ${lastError?.message ?? lastError}`);
}

async function runPool(items, concurrency, worker) {
  const results = new Array(items.length);
  let cursor = 0;
  const workers = Array.from({ length: Math.min(concurrency, items.length) }, async () => {
    while (cursor < items.length) {
      const index = cursor;
      cursor += 1;
      results[index] = await worker(items[index], index);
    }
  });
  await Promise.all(workers);
  return results;
}

export async function ensure({ signal, onProgress = () => {}, repair = false } = {}) {
  const java = await ensureJava25({ signal, onProgress, force: repair });
  signal?.throwIfAborted();

  const clientJar = path.join(versionDir(), `${MC_VERSION}.jar`);
  if (!isValidZipJar(clientJar)) {
    throw new Error(`Missing Minecraft ${MC_VERSION} client jar: ${clientJar}`);
  }

  const allMaven = [...CLASSPATH_LIBRARIES, ...NATIVE_LIBRARIES];
  const totalItems = allMaven.length + FABRIC_RUNTIME_MODS.length;
  let completed = 0;
  const reportLoader = (label, extra = {}) => onProgress({
    phase: 'forge',
    done: completed,
    total: totalItems,
    label,
    ...extra
  });

  reportLoader('Checking Fabric (Ornithe) & Argentum/OpenGL files…');
  const resolvedPaths = await runPool(allMaven, 6, async (relPath) => {
    const resolved = await ensureMavenArtifact(relPath, { repair, signal });
    completed += 1;
    reportLoader(`Fabric libraries ${completed}/${allMaven.length}`);
    return resolved;
  });

  const classpathFiles = [...resolvedPaths.slice(0, CLASSPATH_LIBRARIES.length), clientJar];
  const nativeFiles = resolvedPaths.slice(CLASSPATH_LIBRARIES.length);

  /* Extract LWJGL 2.9.4+legacyfabric.15 and jinput natives into our dedicated folder. */
  const natives = nativesDir();
  if (repair) {
    fs.rmSync(natives, { recursive: true, force: true });
  }
  fs.mkdirSync(natives, { recursive: true });
  for (const nativeJar of nativeFiles) {
    extractZipEntries(nativeJar, natives, { flatOnly: true });
  }

  /* Download and SHA-512 verify the managed Fabric runtime mods. */
  const rendererDir = rendererModsDir();
  fs.mkdirSync(rendererDir, { recursive: true });
  const expectedNames = new Set(FABRIC_RUNTIME_MODS.map(mod => mod.file.toLowerCase()));
  for (const entry of fs.readdirSync(rendererDir)) {
    if (entry.toLowerCase().endsWith('.jar') && !expectedNames.has(entry.toLowerCase())) {
      try {
        fs.rmSync(path.join(rendererDir, entry), { force: true });
      } catch {
        /* ignore locked stale jar while another instance is open; buildLaunchSpec only loads pinned mods */
      }
    }
  }
  for (const mod of FABRIC_RUNTIME_MODS) {
    signal?.throwIfAborted();
    const target = localFile(rendererDir, mod.file);
    await downloadFile(mod.url, target, {
      sha512: mod.sha512,
      signal,
      force: repair,
      onProgress: (value) => reportLoader(
        `${value.stage === 'verifying' ? 'Verifying' : 'Downloading'} ${mod.file}`,
        { stage: value.stage, bytes: value.current, totalBytes: value.total, rate: value.rate, attempt: value.attempt }
      )
    });
    completed += 1;
    reportLoader(`Argentum/OpenGL renderer ${completed - allMaven.length}/${FABRIC_RUNTIME_MODS.length}`);
  }

  reportLoader('Fabric (Argentum/OpenGL) ready');
  return {
    java,
    classpath: classpathFiles.join(path.delimiter),
    classpathFiles,
    nativesDir: natives,
    rendererModsDir: rendererDir,
    loaderVersion: FABRIC_LOADER_VERSION,
    rendererVersion: ARGENTUM_RENDERER_VERSION
  };
}

export function offlineUuid(username = 'Player') {
  const hash = crypto.createHash('md5').update(`OfflinePlayer:${username}`, 'utf8').digest();
  hash[6] = (hash[6] & 0x0f) | 0x30;
  hash[8] = (hash[8] & 0x3f) | 0x80;
  const hex = hash.toString('hex');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20, 32)}`;
}

export function buildLaunchSpec({
  javaExecutablePath,
  classpath,
  nativesDirPath,
  rendererModsDirPath,
  mixclientModPath: mixclientJarPath,
  gameDir,
  modsDir,
  assetsDirPath = assetsDir(),
  username = 'Player',
  uuid,
  accessToken,
  userType = 'legacy',
  profile,
  accentTheme,
  ramMb = 2048,
  width = 1600,
  height = 900,
  fullscreen = false,
  server,
  port = 25565
}) {
  const safeRam = Math.max(1024, Number.parseInt(ramMb, 10) || 2048);
  const resolvedUuid = uuid || offlineUuid(username);
  const resolvedToken = accessToken || '0';
  const addMods = [rendererModsDirPath, mixclientJarPath].filter(Boolean).join(path.delimiter);
  const validAccents = new Set(['silver', 'cobalt', 'emerald', 'amethyst', 'crimson', 'amber']);
  const normalizedAccent = typeof accentTheme === 'string' ? accentTheme.trim().toLowerCase() : '';

  const args = [
    '-Djava.net.preferIPv4Stack=true',
    '-Duser.language=en',
    '--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED',
    '--add-opens=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED',
    '--add-opens=java.base/java.nio=ALL-UNNAMED',
    '--add-opens=java.base/sun.nio.ch=ALL-UNNAMED',
    '--add-opens=java.base/java.lang=ALL-UNNAMED',
    '--add-opens=java.base/java.util=ALL-UNNAMED',
    '-XX:+UnlockExperimentalVMOptions',
    '-XX:+UseG1GC',
    '-XX:+ParallelRefProcEnabled',
    /* 20 ms, not 50: a 50 ms budget lets G1 take pauses long enough to feel as
       stutter in PvP. The rest is the usual G1 tuning for small-med heaps. */
    '-XX:MaxGCPauseMillis=20',
    '-XX:G1NewSizePercent=30',
    '-XX:G1MaxNewSizePercent=40',
    '-XX:G1HeapRegionSize=8M',
    '-XX:G1ReservePercent=20',
    '-XX:G1HeapWastePercent=5',
    '-XX:G1MixedGCCountTarget=4',
    '-XX:InitiatingHeapOccupancyPercent=15',
    '-XX:G1MixedGCLiveThresholdPercent=90',
    '-XX:G1RSetUpdatingPauseTimePercent=5',
    '-XX:SurvivorRatio=32',
    '-XX:MaxTenuringThreshold=1',
    '-XX:+PerfDisableSharedMem',
    '-XX:+DisableExplicitGC',
    '-Dfabric.fixPackageAccess=true',
    `-Dfabric.gameVersion=${MC_VERSION}`,
    `-Dfabric.modsFolder=${modsDir}`,
    `-Dfabric.addMods=${addMods}`,
    ...(profile ? [`-Dmixclient.profile=${String(profile).trim()}`] : []),
    ...(validAccents.has(normalizedAccent) ? [`-Dmixclient.accent=${normalizedAccent}`] : []),
    `-Xms${safeRam}m`,
    `-Xmx${safeRam}m`,
    `-Djava.library.path=${nativesDirPath}`,
    '-cp',
    classpath,
    MAIN_CLASS,
    '--username', String(username || 'Player'),
    '--version', 'MixClient-Fabric-Argentum',
    '--gameDir', gameDir,
    '--assetsDir', assetsDirPath,
    '--assetIndex', '1.8',
    '--uuid', resolvedUuid,
    '--accessToken', resolvedToken,
    '--userProperties', '{}',
    '--userType', userType || 'legacy'
  ];

  if (Number.isInteger(width) && width > 0 && Number.isInteger(height) && height > 0) {
    args.push('--width', String(width), '--height', String(height));
  }
  if (fullscreen) {
    args.push('--fullscreen');
  }
  if (server) {
    args.push('--server', String(server), '--port', String(port || 25565));
  }

  return {
    executable: javaExecutablePath,
    args,
    cwd: gameDir
  };
}

export async function verify({ repair = false, signal, onProgress = () => {} } = {}) {
  const report = { scope: 'Fabric/Argentum runtime files', checked: 0, total: 0, repaired: 0, remaining: 0, unverified: 0, issues: [] };
  const allMaven = [...CLASSPATH_LIBRARIES, ...NATIVE_LIBRARIES];
  report.total = 1 + allMaven.length + FABRIC_RUNTIME_MODS.length;

  const java = await findJava25({ signal });
  report.checked += 1;
  if (!java) {
    if (repair) {
      await ensureJava25({ signal, onProgress, force: true });
      report.repaired += 1;
    } else {
      report.remaining += 1;
      report.issues.push({ path: 'Fabric/Java25', reason: 'Java 25 runtime is not installed yet.', repairable: true, fixed: false });
    }
  }

  for (const relPath of allMaven) {
    signal?.throwIfAborted();
    report.checked += 1;
    const localPath = localFile(libsDir(), relPath);
    const sharedPath = localFile(librariesDir(), relPath);
    const present = isValidZipJar(localPath) || isValidZipJar(sharedPath);
    if (!present) {
      if (repair) {
        await ensureMavenArtifact(relPath, { repair: true, signal });
        report.repaired += 1;
      } else {
        report.remaining += 1;
        if (report.issues.length < 100) {
          report.issues.push({ path: `Fabric/${path.basename(relPath)}`, reason: 'Missing or invalid Fabric/Ornithe library.', repairable: true, fixed: false });
        }
      }
    }
    if (report.checked % 6 === 0 || report.checked === report.total) {
      onProgress({ phase: 'forge', stage: 'verifying', done: report.checked, total: report.total, label: `Verified ${report.checked}/${report.total} Fabric/Argentum runtime files` });
    }
  }

  const rendererDir = rendererModsDir();
  for (const mod of FABRIC_RUNTIME_MODS) {
    signal?.throwIfAborted();
    report.checked += 1;
    const target = localFile(rendererDir, mod.file);
    const valid = await fileMatches(target, { sha512: mod.sha512, signal });
    if (!valid) {
      if (repair) {
        await downloadFile(mod.url, target, { sha512: mod.sha512, signal, force: true });
        report.repaired += 1;
      } else {
        report.remaining += 1;
        if (report.issues.length < 100) {
          report.issues.push({ path: `Fabric/Argentum/${mod.file}`, reason: 'Missing or SHA-512 mismatch.', repairable: true, fixed: false });
        }
      }
    }
  }

  if (repair && report.repaired > 0) {
    const natives = nativesDir();
    fs.mkdirSync(natives, { recursive: true });
    for (const relPath of NATIVE_LIBRARIES) {
      const localPath = localFile(libsDir(), relPath);
      const sharedPath = localFile(librariesDir(), relPath);
      const source = isValidZipJar(localPath) ? localPath : sharedPath;
      if (isValidZipJar(source)) {
        extractZipEntries(source, natives, { flatOnly: true });
      }
    }
  }

  return report;
}

export function status() {
  const javaInstalled = fs.existsSync(javaExecutable(false)) && fs.existsSync(javaExecutable(true));
  const rendererDir = rendererModsDir();
  const rendererReady = FABRIC_RUNTIME_MODS.every(mod => isValidZipJar(localFile(rendererDir, mod.file)));
  const loaderJar = localFile(libsDir(), 'net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar');
  return {
    installed: javaInstalled && rendererReady && isValidZipJar(loaderJar),
    java25Ready: javaInstalled,
    loaderVersion: FABRIC_LOADER_VERSION,
    renderer: 'argentum-opengl',
    rendererVersion: ARGENTUM_RENDERER_VERSION
  };
}
