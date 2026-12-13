[CmdletBinding(DefaultParameterSetName='Git')]
param(
    [Parameter(ParameterSetName='Git')][string] $Base = 'origin/master',
    [Parameter(Mandatory, ParameterSetName='File')][string] $ChangedFilesFile,
    [string] $FactsFile
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'impact.ps1')
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../../../..')).Path
if ($ChangedFilesFile) {
    $changed = @(Get-ChangedPaths -Path $ChangedFilesFile)
} else {
    $fork = git -C $repo merge-base $Base HEAD
    if ($LASTEXITCODE) { throw "No merge base for $Base and HEAD" }
    $diff = @(git -C $repo -c core.quotePath=false diff --name-status --find-renames $fork --)
    if ($LASTEXITCODE) { throw "Cannot read diff from $fork" }
    $untracked = @(git -C $repo -c core.quotePath=false ls-files --others --exclude-standard)
    if ($LASTEXITCODE) { throw "Cannot enumerate untracked files" }
    $changed = @(Get-ChangedPaths -Lines ($diff + $untracked))
}
if (-not $FactsFile) {
    & (Join-Path $PSScriptRoot 'export-capability-contract-facts.ps1') | Out-Null
    $FactsFile = Join-Path $repo 'build/keel/capability-contract-facts.json'
}
$facts = Get-Content -Raw -LiteralPath $FactsFile | ConvertFrom-Json
Get-KeelImpact -ChangedPaths $changed -Facts $facts | ConvertTo-Json -Depth 6
