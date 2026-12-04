# Resolve the JDK 25 that mixclient-ornithe builds with.
#
# Why a JDK 25: Loom 1.18 + Ploceus 1.18 are compiled for Java 25, so the Gradle
# daemon must run on one. The mod's own bytecode stays Java 8. The repo root
# keeps JAVA_HOME on JDK 8 for ForgeGradle, so this helper resolves a separate
# JDK 25 without touching the machine default.
#
#   powershell -NoProfile -ExecutionPolicy Bypass -File tools/bootstrap-ornithe-jdk.ps1
#   powershell ... -File tools/bootstrap-ornithe-jdk.ps1 -Build      # also build
#
# Resolution order (first JDK 25 wins):
#   1. -JdkHome <path>
#   2. MIXCLIENT_JDK25 environment variable
#   3. mixclient-ornithe/gradle.local.properties  (git-ignored, `jdk25.home=...`)
#   4. .tmp/toolchains/jdk-25*                    (output of a previous run)
#   5. download Temurin JDK 25 into .tmp/toolchains
#
# A machine that already has JDK 25 does not need this script at all:
# mixclient-ornithe/gradle/gradle-daemon-jvm.properties names the version and
# Gradle finds it (or provisions one through the foojay resolver).

[CmdletBinding()]
param(
    [string]$JdkHome = '',
    [switch]$Build,
    [switch]$Force
)

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$project = Join-Path $root 'mixclient-ornithe'
$toolchains = Join-Path $root '.tmp\toolchains'
$localFile = Join-Path $project 'gradle.local.properties'

function Test-Jdk25([string]$JdkPath) {
    if (-not $JdkPath) { return $false }
    $javac = Join-Path $JdkPath 'bin\javac.exe'
    if (-not (Test-Path $javac)) { return $false }
    $version = (& $javac -version 2>&1 | Out-String).Trim()
    return $version -match '^javac 25(\.|\s|$)'
}

function Find-LocalOverride {
    if (-not (Test-Path $localFile)) { return '' }
    $line = Get-Content -Path $localFile |
        Where-Object { $_ -match '^\s*jdk25\.home\s*=' } |
        Select-Object -First 1
    if (-not $line) { return '' }
    return ($line -replace '^\s*jdk25\.home\s*=', '').Trim().Trim('"', "'")
}

function Install-Jdk25 {
    New-Item -ItemType Directory -Force -Path $toolchains | Out-Null
    $zip = Join-Path $toolchains 'jdk25.zip'
    $url = 'https://api.adoptium.net/v3/binary/latest/25/ga/windows/x64/jdk/hotspot/normal/eclipse'

    Write-Host "Downloading JDK 25 (Temurin) to $zip ..."
    Invoke-WebRequest -Uri $url -OutFile $zip -UseBasicParsing
    try {
        Expand-Archive -Path $zip -DestinationPath $toolchains -Force
    } finally {
        Remove-Item $zip -Force -ErrorAction SilentlyContinue
    }

    $jdk = Get-ChildItem -Path $toolchains -Directory -Filter 'jdk-25*' |
        Sort-Object Name -Descending | Select-Object -First 1
    if (-not $jdk) { throw 'JDK 25 archive did not contain a jdk-25* directory' }
    if (-not (Test-Jdk25 $jdk.FullName)) { throw "Downloaded JDK is not 25: $($jdk.FullName)" }
    return $jdk.FullName
}

$resolved = ''

if ($Force) {
    Remove-Item -Recurse -Force (Join-Path $toolchains 'jdk-25*') -ErrorAction SilentlyContinue
}

if ($JdkHome) {
    if (-not (Test-Jdk25 $JdkHome)) { throw "-JdkHome is not a JDK 25: $JdkHome" }
    $resolved = (Resolve-Path $JdkHome).Path
}
elseif ($env:MIXCLIENT_JDK25) {
    if (-not (Test-Jdk25 $env:MIXCLIENT_JDK25)) {
        throw "MIXCLIENT_JDK25 is not a JDK 25: $($env:MIXCLIENT_JDK25)"
    }
    $resolved = (Resolve-Path $env:MIXCLIENT_JDK25).Path
}
elseif (Find-LocalOverride) {
    $candidate = Find-LocalOverride
    if (-not (Test-Jdk25 $candidate)) {
        throw "gradle.local.properties jdk25.home is not a JDK 25: $candidate"
    }
    $resolved = (Resolve-Path $candidate).Path
}
else {
    $existing = Get-ChildItem -Path $toolchains -Directory -Filter 'jdk-25*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($existing -and (Test-Jdk25 $existing.FullName)) {
        $resolved = $existing.FullName
    }
}

if (-not $resolved) {
    $resolved = Install-Jdk25
}

Write-Host "JDK 25: $resolved"
Write-Host ''
Write-Host 'Use it for this build with either:'
Write-Host "  `$env:JAVA_HOME = '$resolved'; cd mixclient-ornithe; ./gradlew build dist"
Write-Host "  cd mixclient-ornithe; ./gradlew ""-Dorg.gradle.java.installations.paths=$resolved"" build dist"
Write-Host ''
Write-Host '(`org.gradle.java.home` does not win over the daemon JVM criteria; use the two forms above.)'
Write-Host ''
Write-Host "Or pin it once in mixclient-ornithe/gradle.local.properties (git-ignored):"
Write-Host "  jdk25.home=$resolved"

if ($Build) {
    $env:JAVA_HOME = $resolved
    Push-Location $project
    try {
        & (Join-Path $project 'gradlew.bat') build dist
        if ($LASTEXITCODE -ne 0) { throw "gradlew build dist failed with exit code $LASTEXITCODE" }
    }
    finally {
        Pop-Location
    }
}
