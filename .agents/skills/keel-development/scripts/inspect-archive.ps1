[CmdletBinding()]
param(
    [string] $Revision = 'HEAD',
    [string] $Name
)

# 只查 Git 快照。当前工作区和 Comet 运行时中的本机文件不能证明换机后仍能恢复。
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../../../..')).Path
$tree = git -C $repo rev-parse --verify --end-of-options "$Revision^{tree}"
if ($LASTEXITCODE) { throw "无法解析 Git 快照：$Revision" }
$files = @(git -C $repo ls-tree -r --name-only $tree -- docs/comet/archive)
if ($LASTEXITCODE) { throw "无法读取归档目录：$Revision" }

# 只读取两代状态文件共有的顶层字段，逐条解析验收报告直接引用的检查回执。
$records = @{}
foreach ($path in $files) {
    if ($path -cmatch '^(docs/comet/archive/[^/]+)/comet-state\.yaml$') {
        $records[$Matches[1]] = @{ Receipts = @() }
    }
}
if (-not $records.Count) { throw "快照中没有可识别的 Comet 归档：$Revision" }

$lines = git -C $repo grep -E '^(name|schema): |runtime/evidence/check-receipts/' $tree -- `
    ':(glob)docs/comet/archive/*/comet-state.yaml' ':(glob)docs/comet/archive/*/verification.md'
if ($LASTEXITCODE) { throw "无法读取归档元数据：$Revision" }
foreach ($line in $lines) {
    $object, $path, $body = $line -split ':', 3
    $dir = $path.Substring(0, $path.LastIndexOf('/'))
    $entry = $records[$dir]
    if ($path.EndsWith('/comet-state.yaml')) {
        if ($body -cmatch '^(name|schema): (.+)$') { $entry[$Matches[1]] = $Matches[2].Trim() }
    } else {
        foreach ($hit in [regex]::Matches($body, 'runtime/evidence/check-receipts/[a-zA-Z0-9._-]+\.json')) {
            $entry.Receipts += "$dir/$($hit.Value)"
        }
    }
}

$result = foreach ($dir in ($records.Keys | Sort-Object)) {
    $entry = $records[$dir]
    if (-not $entry.name -or -not $entry.schema) { throw "状态文件缺少名称或格式：$dir" }
    if ($Name -and $entry.name -cne $Name) { continue }
    $receipts = @($entry.Receipts | Sort-Object -Unique)
    $required = @("$dir/brief.md", "$dir/verification.md") + $receipts
    [pscustomobject]@{
        Name = $entry.name
        Schema = $entry.schema
        Directory = $dir
        Receipts = $receipts
        Missing = @($required | Where-Object { $_ -cnotin $files })
    }
}
if ($Name -and -not $result) { throw "在 $Revision 中找不到归档：$Name" }
$result
