# Mix Client system media bridge.
# Emits one JSON object per line on stdout every second describing the current
# system media session (SMTC - the same source the Windows taskbar reads), and
# accepts commands on stdin: playpause / next / prev.
# ASCII only on purpose: the script is stored without a BOM, and all non-ASCII
# data leaves through the JSON escaper below as \uXXXX.

param(
    [string]$CoverPath = ""
)

$ErrorActionPreference = 'Stop'
try { [Console]::OutputEncoding = [Text.Encoding]::UTF8 } catch { }

Add-Type -AssemblyName System.Runtime.WindowsRuntime

$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and
    $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]

function Await($WinRtTask, $ResultType) {
    $asTask = $asTaskGeneric.MakeGenericMethod($ResultType)
    $netTask = $asTask.Invoke($null, @($WinRtTask))
    $netTask.Wait(-1) | Out-Null
    $netTask.Result
}

function Esc([string]$s) {
    if ($null -eq $s) { return '' }
    $out = ''
    foreach ($ch in $s.ToCharArray()) {
        $code = [int]$ch
        if ($code -eq 34) { $out += '\"' }
        elseif ($code -eq 92) { $out += '\\' }
        elseif ($code -lt 32 -or $code -gt 126) { $out += '\u{0:x4}' -f $code }
        else { $out += $ch }
    }
    return $out
}

[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null
$manager = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) `
    ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])

# Non-blocking command reader: a read is always pending, completed reads are
# only drained once a full line has arrived.
$stdin = [Console]::OpenStandardInput()
$inBuffer = New-Object byte[] 4096
$inText = ''
$pending = $stdin.BeginRead($inBuffer, 0, $inBuffer.Length, $null, $null)

$script:lastCoverKey = ''

function Drain-Commands {
    # $pending and $inText live in the script scope: assigning them without the
    # $script: prefix creates function-local copies, so the script kept handing
    # the same already-consumed async read to EndRead over and over. After the
    # first command (play/pause from the hub) every tick then threw, the catch
    # below reported "present":false, and the client showed "Nothing is
    # Playing" with the song card gone until the bridge was restarted.
    $commands = @()
    while ($script:pending.IsCompleted) {
        $read = $stdin.EndRead($script:pending)
        if ($read -le 0) { exit 0 }
        $script:inText += [Text.Encoding]::ASCII.GetString($inBuffer, 0, $read)
        $script:pending = $stdin.BeginRead($inBuffer, 0, $inBuffer.Length, $null, $null)
        while ($true) {
            $nl = $script:inText.IndexOf("`n")
            if ($nl -lt 0) { break }
            $line = $script:inText.Substring(0, $nl).Trim()
            $script:inText = $script:inText.Substring($nl + 1)
            if ($line) { $commands += $line }
        }
    }
    return $commands
}

function Write-Cover($media) {
    if (-not $CoverPath -or $null -eq $media.Thumbnail) { return }
    $key = '{0}|{1}' -f $media.Title, $media.Artist
    if ($key -eq $script:lastCoverKey) { return }
    try {
        # The thumbnail stream only reads through the compiled helper: a raw
        # PowerShell cast of the WinRT stream fails (no IDispatch), and STA
        # threads deadlock waiting on the async op - hence -MTA on the host.
        $dll = Join-Path $PSScriptRoot 'ThumbHelper.dll'
        if (-not (Test-Path $dll)) { return }
        if (-not ('ThumbHelper' -as [type])) { Add-Type -Path $dll }
        $bytes = [ThumbHelper]::Read($media.Thumbnail.OpenReadAsync())
        if ($bytes -is [byte[]] -and $bytes.Length -gt 0) {
            $tmp = "$CoverPath.tmp"
            [IO.File]::WriteAllBytes($tmp, $bytes)
            Move-Item -Force $tmp $CoverPath
        }
        $script:lastCoverKey = $key
    } catch { }
}

while ($true) {
    try {
        foreach ($command in Drain-Commands) {
            $session = $manager.GetCurrentSession()
            if ($null -eq $session) { continue }
            try {
                if ($command -eq 'playpause') {
                    # a play/pause button is symmetric; Chrome also reports odd
                    # capability flags, so the plain toggle is the reliable call
                    Await ($session.TryTogglePlayPauseAsync()) ([bool]) | Out-Null
                } elseif ($command -eq 'next') {
                    Await ($session.TrySkipNextAsync()) ([bool]) | Out-Null
                } elseif ($command -eq 'prev') {
                    Await ($session.TrySkipPreviousAsync()) ([bool]) | Out-Null
                }
            } catch { }
        }

        $session = $manager.GetCurrentSession()
        if ($null -eq $session) {
            # a session that stopped playing can lose "current" status while still
            # being listed; the taskbar keeps showing those, so fall back to the list
            $listed = @($manager.GetSessions())
            if ($listed.Count -gt 0) { $session = $listed[0] }
        }
        if ($null -eq $session) {
            [Console]::Out.WriteLine('{"present":false}')
        } else {
            $media = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $info = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()

            $status = ''
            if ($null -ne $info.PlaybackStatus) { $status = [string]$info.PlaybackStatus }

            Write-Cover $media

            # SMTC reports the playhead as it was at LastUpdatedTime, and players
            # push a new timeline only every few seconds (Spotify: measured ~5 s),
            # so the raw value freezes in between while the audio keeps going.  The
            # bridge ships it untouched plus that timestamp, and
            # SystemMediaBridge.Snapshot.position() is the single place that turns
            # it into "now" - compensating here as well would count twice.
            $position = 0.0
            $endSeconds = 0.0
            $updatedMs = 0
            try {
                $position = $timeline.Position.TotalSeconds
                $endSeconds = $timeline.EndTime.TotalSeconds
                $updatedMs = [long]$timeline.LastUpdatedTime.ToUnixTimeMilliseconds()
            } catch {
                # keep whatever was read; the tick still reports the song
            }

            $json = '{{"present":true,"app":"{0}","title":"{1}","artist":"{2}","album":"{3}","status":"{4}","position":{5},"duration":{6},"play":{7},"pause":{8},"next":{9},"prev":{10},"updated":{11}}}' -f `
                (Esc $session.SourceAppUserModelId), (Esc $media.Title), (Esc $media.Artist), (Esc $media.AlbumTitle), (Esc $status.ToLower()), `
                ('{0}' -f [Math]::Round($position, 2)), `
                ('{0}' -f [Math]::Round($endSeconds, 2)), `
                ([bool]$info.Controls.IsPlayEnabled).ToString().ToLower(), ([bool]$info.Controls.IsPauseEnabled).ToString().ToLower(), `
                ([bool]$info.Controls.IsNextEnabled).ToString().ToLower(), ([bool]$info.Controls.IsPreviousEnabled).ToString().ToLower(), `
                $updatedMs
            [Console]::Out.WriteLine($json)
        }
    } catch {
        # a session vanishing mid-read or a WinRT hiccup: report nothing this tick
        try { [Console]::Out.WriteLine('{"present":false}') } catch { exit 1 }
    }
    Start-Sleep -Milliseconds 900
}
