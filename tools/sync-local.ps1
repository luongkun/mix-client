# Build the client (gradle dist) and copy the jars into the installed launcher, so the
# game on this machine runs the current source. Run after every code change.
#
#   powershell -ExecutionPolicy Bypass -File tools\sync-local.ps1            build + copy
#   powershell -ExecutionPolicy Bypass -File tools\sync-local.ps1 -SkipBuild copy only
#
# Workers stay sequential on purpose: parallel remap JVMs have drained this machine's
# commit limit before (dwm.exe died, black screen). Close the game before copying.
param([switch]$SkipBuild)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

# The tool shell may start with an empty APPDATA; the launcher then looks for
# .minecraft under the user profile and fails with "Missing 1.8.9.json".
if (-not $env:APPDATA) {
    $env:APPDATA = Join-Path $env:USERPROFILE 'AppData\Roaming'
}

if (-not $SkipBuild) {
    # Gradle's output goes to a file, not to this script's stdout: the daemon it leaves
    # behind inherits the handle, and a caller reading our output would wait for it forever.
    $gradleLog = Join-Path $root 'build\sync-local-gradle.log'
    & cmd.exe /c ".\gradlew.bat dist --offline --no-parallel --max-workers=1 > `"$gradleLog`" 2>&1"
    $gradleExit = $LASTEXITCODE
    Get-Content $gradleLog -Tail 8 | ForEach-Object { Write-Output $_ }
    if ($gradleExit -ne 0) {
        throw "gradle dist failed with exit code $gradleExit (see $gradleLog)"
    }
}

$source = Join-Path $root 'build\dist'
$target = Join-Path $env:USERPROFILE 'AppData\Local\Programs\MixClient\resources\dist'
if (-not (Test-Path (Join-Path $source 'MixClient.jar'))) {
    throw "nothing to copy: $source has no MixClient.jar"
}
if (-not (Test-Path $target)) {
    throw "installed client not found: $target"
}

# /XO: skip files that are older in the source, so nothing is ever rolled back;
# no /MIR or /PURGE, so extra files in the install are left alone.
& robocopy $source $target /E /XO /NFL /NDL /NJH /NP | Out-Null
if ($LASTEXITCODE -ge 8) {
    throw "robocopy failed with exit code $LASTEXITCODE"
}

Write-Output "Installed client dist now:"
Get-ChildItem $target -Filter 'MixClient*.jar' | ForEach-Object {
    Write-Output ("{0:MM-dd HH:mm}  {1,10}  {2}" -f $_.LastWriteTime, $_.Length, $_.Name)
}
Write-Output "sync ok -> $target"
