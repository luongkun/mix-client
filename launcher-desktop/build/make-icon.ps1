Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$source = Join-Path $root 'icon.png'
if (-not (Test-Path $source)) {
    throw "Missing $source. Run tools/generate-mix-logo.py first."
}

$sizes = @(16, 24, 32, 48, 64, 128, 256)
$pngs = @{}
$master = [System.Drawing.Image]::FromFile($source)

foreach ($size in $sizes) {
    $bmp = New-Object System.Drawing.Bitmap $size, $size
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'HighQuality'
    $g.InterpolationMode = 'HighQualityBicubic'
    $g.PixelOffsetMode = 'HighQuality'
    $g.Clear([System.Drawing.Color]::Transparent)
    $g.DrawImage($master, 0, 0, $size, $size)
    $g.Dispose()

    $tmp = Join-Path $root ("icon-" + $size + ".png")
    $bmp.Save($tmp, [System.Drawing.Imaging.ImageFormat]::Png)
    $pngs[$size] = $tmp
    $bmp.Dispose()
}

$master.Dispose()

$stream = New-Object System.IO.MemoryStream
$writer = New-Object System.IO.BinaryWriter $stream
$writer.Write([UInt16]0)
$writer.Write([UInt16]1)
$writer.Write([UInt16]$sizes.Count)
$offset = 6 + 16 * $sizes.Count
$blobs = @{}
foreach ($size in $sizes) {
    $bytes = [System.IO.File]::ReadAllBytes($pngs[$size])
    $blobs[$size] = $bytes
    $dim = if ($size -ge 256) { 0 } else { $size }
    $writer.Write([Byte]$dim)
    $writer.Write([Byte]$dim)
    $writer.Write([Byte]0)
    $writer.Write([Byte]0)
    $writer.Write([UInt16]1)
    $writer.Write([UInt16]32)
    $writer.Write([UInt32]$bytes.Length)
    $writer.Write([UInt32]$offset)
    $offset += $bytes.Length
}
foreach ($size in $sizes) {
    $writer.Write($blobs[$size])
}
$writer.Flush()
[System.IO.File]::WriteAllBytes((Join-Path $root 'icon.ico'), $stream.ToArray())
$writer.Dispose()
$stream.Dispose()

foreach ($size in $sizes) {
    Remove-Item $pngs[$size] -Force
}

Write-Output ("icon.ico written to " + $root)
