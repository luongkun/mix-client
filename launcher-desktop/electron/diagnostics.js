const RULES = [
  ['memory', /OutOfMemoryError|Could not reserve enough space|insufficient memory for the Java Runtime/i,
    'Minecraft ran out of memory', 'Close memory-heavy applications or adjust the game memory in Settings.', 'settings'],
  ['java', /UnsupportedClassVersionError|Unsupported major\.minor|Java 8|Java 25|wrong Java|wrong architecture|InvalidJava|java executable not found/i,
    'The Java runtime is not compatible', 'Forge 1.8.9 needs 64-bit Java 8; Fabric (Vulkan) uses a dedicated 64-bit Java 25 runtime managed by the launcher.', 'java'],
  ['corrupt', /ZipException|zip END header|Invalid or corrupt jarfile|checksum|hash mismatch|size mismatch|damaged archive/i,
    'A game file is damaged', 'Verify the installation to identify damaged files, then repair only the affected downloads.', 'repair'],
  ['files', /Missing (?:native|library|client|MCP|SRG|notch|Forge|Fabric)|Build files are missing|Launcher jar not found|Forge profile missing|Could not download Fabric/i,
    'Required game files are missing', 'Verify Minecraft and loader files. Missing Mix Client build files require a client update or a fresh build.', 'repair'],
  ['mods', /Mod compatibility|Saved mod is missing|differs from its saved SHA|Mixin apply failed|MixinTransformerError|NoSuchMethodError|NoSuchFieldError|MissingModsException|ModSortingException|DuplicateModsFoundException|ModResolutionException|Incompatible mods found|requires .*mod|missing.*dependenc/i,
    'A mod could not load', 'Check that your mods target Minecraft 1.8.9 and the selected loader. Review the error lines before changing the mod set.', 'mods'],
  ['graphics', /EXCEPTION_ACCESS_VIOLATION|SIGSEGV|Problematic frame|Pixel format not accelerated|OpenGL.*(?:error|failed)|GLFW.*error|VK_ERROR_|Vulkan.*(?:error|failed|unsupported)|Failed to create Vulkan/i,
    'The game failed in native or graphics code', 'Check the native crash log, Vulkan/OpenGL graphics driver, and rendering mods. Re-downloading assets may not fix this type of crash.', 'logs'],
  ['network', /fetch failed|ENOTFOUND|ECONN|ETIMEDOUT|HTTP (?:408|429|5\d\d)|network|timed? out/i,
    'A download or connection failed', 'Check the connection and try again. Verified partial downloads can resume when the server supports it.', 'retry'],
  ['account', /Session expired|refresh token|sign.?in|Account changed|authentication|XSTS/i,
    'The account needs attention', 'Open Accounts and sign in again, or reselect the account before retrying Play.', 'accounts']
];

export function createRedactor(secrets = []) {
  const known = new Set();
  const add = value => {
    if (typeof value !== 'string' || value.length < 6) return;
    known.add(value);
    known.add(encodeURIComponent(value));
  };
  secrets.forEach(add);
  const redact = value => {
    let text = String(value ?? '');
    for (const secret of known) text = text.split(secret).join('[redacted]');
    return text
      .replace(/(-Dmixclient\.gameArgs=)\S+/gi, '$1[redacted]')
      .replace(/(Bearer\s+)[A-Za-z0-9._~+\/-]+/gi, '$1[redacted]')
      .replace(/((?:access[_ -]?token|refresh[_ -]?token|authorization|client_secret|password|device_code)["']?\s*[:=]\s*["']?)[^\s"',}\]\[]+/gi, '$1[redacted]')
      .replace(/(--(?:accessToken|refreshToken|password)\s+["']?)[^\s"',}\]\[]+/gi, '$1[redacted]')
      .replace(/([?&](?:code|token|key|sig|signature|secret)=)[^&\s]+/gi, '$1[redacted]')
      .replace(/\u001b\[[0-9;]*m/g, '');
  };
  return { add, redact, clear: () => known.clear() };
}

export function diagnose(lines, exitCode, message = '') {
  const text = [...lines.slice(-500).map(line => typeof line === 'string' ? line : line.text), message].join('\n');
  for (const [kind, pattern, title, detail, action] of RULES) {
    if (!pattern.test(text)) continue;
    const evidence = text.split(/\r?\n/).filter(line => pattern.test(line)).slice(-4).map(line => line.slice(0, 1000));
    return { kind, title, detail, action, evidence, exitCode: exitCode ?? null };
  }
  if (exitCode === 0 && !message) return null;
  return { kind: 'unknown', title: 'The game could not complete this launch',
    detail: 'No specific cause was identified. Review the recent log lines or export a local diagnostics report.',
    action: 'logs', evidence: message ? [String(message).slice(0, 1000)] : [], exitCode: exitCode ?? null };
}
