# Regenerates src/main/resources/assets/jeiguess/pinyin.tsv from upstream data.
# Usage: pwsh tools/generate-pinyin.ps1 -InputFile C:\temp\pinyin.txt
param([Parameter(Mandatory=$true)][string]$InputFile)
$ErrorActionPreference = 'Stop'
$out = Join-Path $PSScriptRoot '..\src\main\resources\assets\jeiguess\pinyin.tsv'
$lines = [System.Collections.Generic.List[string]]::new()
$lines.Add('# pinyin-data (https://github.com/mozillazg/pinyin-data) - first reading, tones removed')
foreach ($line in [System.IO.File]::ReadLines($InputFile)) {
    if ($line -notmatch '^U\+([0-9A-Fa-f]{4,6}):\s*([^#]+)') { continue }
    $cp = [Convert]::ToInt32($Matches[1], 16)
    $first = ($Matches[2].Split(',')[0]).Trim()
    if (-not $first) { continue }
    $norm = $first.Normalize([Text.NormalizationForm]::FormD)
    $sb = [Text.StringBuilder]::new()
    foreach ($ch in $norm.ToCharArray()) {
        if ([Globalization.CharUnicodeInfo]::GetUnicodeCategory($ch) -eq [Globalization.UnicodeCategory]::NonSpacingMark) { continue }
        $sb.Append($ch) | Out-Null
    }
    $syllable = $sb.ToString().ToLowerInvariant().Replace('ü', 'v').Replace('u:', 'v')
    if ($syllable -notmatch '^[a-z]+$') { continue }
    $lines.Add(('{0:X4}' -f $cp) + [char]9 + $syllable)
}
[System.IO.File]::WriteAllLines([System.IO.Path]::GetFullPath($out), $lines, [Text.UTF8Encoding]::new($false))
Write-Output ('Wrote ' + $lines.Count + ' pinyin entries to ' + $out)
