import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import {
  ARGENTUM_RENDERER_VERSION,
  buildLaunchSpec,
  CLASSPATH_LIBRARIES,
  FABRIC_LOADER_VERSION,
  JAVA25_PINNED,
  MAIN_CLASS,
  mixclientModPath,
  NATIVE_LIBRARIES,
  offlineUuid,
  parseJavaMajor,
  reposFor,
  FABRIC_RUNTIME_MODS,
  status
} from '../../launcher-desktop/electron/fabric-vulkan.js';

test('parseJavaMajor parses Java 8, 17, 21 and 25 version banners accurately', () => {
  assert.equal(parseJavaMajor('openjdk version "25.0.5.1" 2026-10-20 LTS'), 25);
  assert.equal(parseJavaMajor('java version "1.8.0_402"'), 8);
  assert.equal(parseJavaMajor('openjdk version "21.0.4" 2024-07-16 LTS'), 21);
  assert.equal(parseJavaMajor('invalid banner'), -1);
});

test('pinned Fabric OpenGL Sodium manifest includes Java 25, Fabric Loader 0.20.1, Ornithe Calamus and SHA-512 Argentum/Pylon stack', () => {
  assert.equal(FABRIC_LOADER_VERSION, '0.20.1');
  assert.equal(ARGENTUM_RENDERER_VERSION, '1.1.0+mc1.8.9');
  assert.equal(status().renderer, 'argentum-opengl');
  assert.equal(status().rendererVersion, ARGENTUM_RENDERER_VERSION);
  assert.match(JAVA25_PINNED.sha256, /^[a-f0-9]{64}$/);
  assert.ok(CLASSPATH_LIBRARIES.some(entry => entry.includes('net/fabricmc/fabric-loader/0.20.1/')));
  assert.ok(CLASSPATH_LIBRARIES.some(entry => entry.includes('net/ornithemc/calamus-intermediary-gen2/1.8.9/')));
  assert.equal(NATIVE_LIBRARIES.length, 2);
  const ids = FABRIC_RUNTIME_MODS.map(mod => mod.id);
  for (const required of ['argentum', 'pylon', 'fabric-language-kotlin', 'ornithe-standard-libraries', 'soundfix']) {
    assert.ok(ids.includes(required), `missing required Fabric runtime mod: ${required}`);
  }
  for (const mod of FABRIC_RUNTIME_MODS) {
    assert.match(mod.sha512, /^[a-f0-9]{128}$/, `invalid SHA-512 on ${mod.file}`);
    assert.ok(mod.url.startsWith('https://'), `non-HTTPS URL on ${mod.file}`);
  }
});

test('reposFor prioritizes matching Maven repositories by artifact prefix', () => {
  assert.equal(reposFor('net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar')[0], 'https://maven.fabricmc.net/');
  assert.equal(reposFor('net/ornithemc/calamus-intermediary-gen2/1.8.9/calamus-intermediary-gen2-1.8.9.jar')[0], 'https://maven.ornithemc.net/releases/');
  assert.equal(reposFor('org/lwjgl/lwjgl/lwjgl/2.9.4+legacyfabric.15/lwjgl-2.9.4+legacyfabric.15.jar')[0], 'https://maven.legacyfabric.net/releases/');
  assert.equal(reposFor('com/mojang/authlib/1.5.21/authlib-1.5.21.jar')[0], 'https://libraries.minecraft.net/');
  assert.equal(reposFor('org/ow2/asm/asm/9.10.1/asm-9.10.1.jar')[0], 'https://repo1.maven.org/maven2/');
});

test('buildLaunchSpec constructs KnotClient command with isolated mods-fabric, addMods, window size and Quick Connect', () => {
  const spec = buildLaunchSpec({
    javaExecutablePath: 'C:\\mix\\java25\\bin\\javaw.exe',
    classpath: 'C:\\a.jar;C:\\b.jar',
    nativesDirPath: 'C:\\mix\\natives',
    rendererModsDirPath: 'C:\\mix\\renderer-mods',
    gameDir: 'C:\\mix\\game',
    modsDir: 'C:\\mix\\game\\mods-fabric',
    assetsDirPath: 'C:\\mc\\assets',
    username: 'Mix_Dz',
    ramMb: 4096,
    width: 1280,
    height: 720,
    fullscreen: true,
    server: 'mc.hypixel.net',
    port: 25565
  });
  assert.equal(spec.executable, 'C:\\mix\\java25\\bin\\javaw.exe');
  assert.equal(spec.cwd, 'C:\\mix\\game');
  assert.ok(spec.args.includes('-Dfabric.gameVersion=1.8.9'));
  assert.ok(spec.args.includes('--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED'));
  assert.ok(spec.args.includes('--add-opens=java.base/java.nio=ALL-UNNAMED'));
  assert.ok(spec.args.includes('-Dfabric.modsFolder=C:\\mix\\game\\mods-fabric'));
  assert.ok(spec.args.includes('-Dfabric.addMods=C:\\mix\\renderer-mods'));
  assert.ok(spec.args.includes('-Xms4096m'));
  assert.ok(spec.args.includes('-Xmx4096m'));
  assert.ok(spec.args.includes(MAIN_CLASS));
  assert.ok(spec.args.includes('--fullscreen'));
  assert.ok(spec.args.includes('--server'));
  assert.ok(spec.args.includes('mc.hypixel.net'));
  const uuidIdx = spec.args.indexOf('--uuid');
  assert.equal(spec.args[uuidIdx + 1], offlineUuid('Mix_Dz'));
});

test('mixclientModPath only accepts a real jar and buildLaunchSpec loads it after the renderer mods', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'mixclient-ornithe-'));
  try {
    assert.equal(mixclientModPath(dir), null, 'missing jar must not be returned');
    assert.equal(mixclientModPath(undefined), null);

    const jar = path.join(dir, 'MixClient-ornithe.jar');
    fs.writeFileSync(jar, Buffer.concat([Buffer.from([0x50, 0x4b, 0x03, 0x04]), Buffer.alloc(64)]));
    assert.equal(mixclientModPath(dir), jar);

    const spec = buildLaunchSpec({
      javaExecutablePath: 'C:\\mix\\java25\\bin\\javaw.exe',
      classpath: 'C:\\a.jar',
      nativesDirPath: 'C:\\mix\\natives',
      rendererModsDirPath: 'C:\\mix\\renderer-mods',
      mixclientModPath: jar,
      gameDir: 'C:\\mix\\game',
      modsDir: 'C:\\mix\\game\\mods-fabric',
      profile: 'PvP',
      accentTheme: 'cobalt'
    });
    const addMods = spec.args.find((arg) => arg.startsWith('-Dfabric.addMods='));
    assert.match(addMods, /^-Dfabric\.addMods=.*renderer-mods.+MixClient-ornithe\.jar$/);
    assert.ok(spec.args.includes('-Dmixclient.profile=PvP'));
    assert.ok(spec.args.includes('-Dmixclient.accent=cobalt'));
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});
