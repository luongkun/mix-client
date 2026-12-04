param([int]$TargetPid, [string]$OutputFile)
$ErrorActionPreference = 'Stop'
while ($true) {
  $process = Get-Process -Id $TargetPid -ErrorAction SilentlyContinue
  if (!$process) { break }
  $process.Refresh()
  @{ at = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds(); pid = $TargetPid; workingSet = $process.WorkingSet64;
     privateBytes = $process.PrivateMemorySize64; handles = $process.HandleCount } |
    ConvertTo-Json -Compress | Add-Content -LiteralPath $OutputFile -Encoding UTF8
  Start-Sleep -Milliseconds 1000
}
