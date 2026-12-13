[CmdletBinding()]
param(
    [string] $RepoRoot,
    [Parameter(Mandatory = $true)]
    [string[]] $Paths,
    [string] $Label = 'Markdown',
    [switch] $CheckNavigation
)

$ErrorActionPreference = 'Stop'
$root = if ($RepoRoot) { (Resolve-Path -LiteralPath $RepoRoot).Path } else { (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../../../..')).Path }
$markdownFiles = @()
# 单独给出的文件是入口，目录内的页面应当能沿文档链接到达。
$entries = [System.Collections.Generic.Queue[string]]::new()
$links = @{}
foreach ($relativePath in $Paths) {
    $path = Join-Path $root $relativePath
    if (-not (Test-Path -LiteralPath $path)) { throw "Missing Markdown validation path: $relativePath" }
    if (Test-Path -LiteralPath $path -PathType Container) {
        $markdownFiles += Get-ChildItem -LiteralPath $path -Recurse -File -Filter '*.md'
    } elseif ([IO.Path]::GetExtension($path) -ieq '.md') {
        $entry = Get-Item -LiteralPath $path
        $markdownFiles += $entry
        $entries.Enqueue($entry.FullName)
    }
}
$markdownFiles = @($markdownFiles | Sort-Object FullName -Unique)
$brokenLinks = @()
$linkPattern = '\[[^\]]+\]\((?<target>[^)\s]+?\.(?:md|ps1|ya?ml|kts?))(?:[#?][^)\s]*)?(?:\s+"[^"]*")?\)'
$codeSpanPattern = '(?<!`)`(?<target>[^`\r\n]*?\.md(?:[#?][^`\s]+)?)`(?!`)'

function Get-MarkdownTargetPath { param([string] $Target) return ($Target -split '[#?]', 2)[0] }
function Test-CodeSpanMarkdownPath {
    param([string] $Target)
    if ($Target -match '^(?i:https?://)') { return $false }
    $targetPath = Get-MarkdownTargetPath -Target $Target
    return $targetPath -match '(?i)\.md$' -and ($targetPath -match '[\\/]' -or $targetPath -match '^\.')
}
function Test-LocalMarkdownTarget {
    param([System.IO.FileInfo] $File, [string] $Target)
    if ($Target -match '^(?i:https?://)') { return $true }
    $targetPath = Get-MarkdownTargetPath -Target $Target
    $resolvedTarget = if ([System.IO.Path]::IsPathRooted($targetPath)) { $targetPath } else { Join-Path $File.DirectoryName $targetPath }
    return Test-Path -LiteralPath $resolvedTarget -PathType Leaf
}

foreach ($file in $markdownFiles) {
    $text = Get-Content -LiteralPath $file.FullName -Raw -Encoding UTF8
    foreach ($match in [regex]::Matches($text, $linkPattern)) {
        $target = $match.Groups['target'].Value
        if (-not (Test-LocalMarkdownTarget -File $file -Target $target)) {
            $brokenLinks += "$([IO.Path]::GetRelativePath($root, $file.FullName).Replace('\','/')) -> $target"
        }
    }
    $lines = $text -split '\r?\n'
    $inFence = $false
    if ($CheckNavigation) {
        $links[$file.FullName] = [System.Collections.Generic.List[string]]::new()
        # 注释与代码示例不是导航。保留行号，与原文共用围栏判断。
        $navigation = ($text -replace '(?s)<!--.*?-->', { $_.Value -replace '[^\r\n]', ' ' }) -split '\r?\n'
    }
    for ($i = 0; $i -lt $lines.Count; $i++) {
        $line = $lines[$i]
        if ($line -match '^\s*(```|~~~)') { $inFence = -not $inFence; continue }
        if ($inFence) { continue }
        if ($CheckNavigation) {
            $visible = $navigation[$i] -replace '`[^`]*`', 'code'
            foreach ($match in [regex]::Matches($visible, $linkPattern)) {
                $target = $match.Groups['target'].Value
                if ($target -match '^https?://' -or $target -notmatch '\.md$') { continue }
                $links[$file.FullName].Add([IO.Path]::GetFullPath($target, $file.DirectoryName))
            }
        }
        foreach ($match in [regex]::Matches($line, $codeSpanPattern)) {
            $target = $match.Groups['target'].Value
            if (-not (Test-CodeSpanMarkdownPath -Target $target)) { continue }
            $before = if ($match.Index -gt 0) { $line[$match.Index - 1] } else { '' }
            $afterIndex = $match.Index + $match.Length
            $after = if ($afterIndex -lt $line.Length) { $line[$afterIndex] } else { '' }
            if ($before -eq '[' -and $after -eq ']') { continue }
            if (-not (Test-LocalMarkdownTarget -File $file -Target $target)) {
                $brokenLinks += "$([IO.Path]::GetRelativePath($root, $file.FullName).Replace('\','/')):$($i + 1) -> $target"
            }
        }
    }
}
if ($brokenLinks.Count -gt 0) { throw "Broken $Label local Markdown links: $($brokenLinks -join ', ')" }
if ($CheckNavigation) {
    # 仅有入链不够：一组互相引用的旧页面也可能已经退出导航。
    $seen = @{}
    while ($entries.Count) {
        $page = $entries.Dequeue()
        if ($seen.ContainsKey($page)) { continue }
        $seen[$page] = $true
        foreach ($next in $links[$page]) { $entries.Enqueue($next) }
    }
    $missing = @($markdownFiles | Where-Object { -not $seen.ContainsKey($_.FullName) } |
        ForEach-Object { [IO.Path]::GetRelativePath($root, $_.FullName).Replace('\', '/') })
    if ($missing.Count) { throw "Unreachable $Label Markdown pages: $($missing -join ', ')" }
}
Write-Output "OK: $Label local Markdown links resolve."
