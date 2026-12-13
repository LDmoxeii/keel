[CmdletBinding()]
param(
    [Parameter(Mandatory)][string] $FactsFile,
    [string] $Lean = (Get-Command lean -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty Source)
)

$ErrorActionPreference = 'Stop'
$skill = Split-Path -Parent $PSScriptRoot
$repo = (Resolve-Path (Join-Path $skill '../../..')).Path
. (Join-Path $PSScriptRoot 'impact.ps1')
$routes = Get-Content -Raw -LiteralPath (Join-Path $skill 'routing.yaml') | ConvertFrom-Json
if (-not $routes -or ($routes | Group-Object task | Where-Object Count -gt 1)) { throw 'Missing or duplicate development route' }
$linked = @()
foreach ($route in $routes) {
    if (-not ($route.task -and $route.when -and $route.read)) { throw "Incomplete route: $($route.task)" }
    foreach ($read in $route.read) {
        $base = if ($read.StartsWith('references/')) { $skill } else { $repo }
        if (-not (Test-Path -LiteralPath (Join-Path $base $read) -PathType Leaf)) { throw "$($route.task): missing $read" }
        $linked += $read
    }
}
foreach ($file in Get-ChildItem -LiteralPath (Join-Path $skill 'references') -File -Filter '*.md') {
    if ("references/$($file.Name)" -notin $linked) { throw "Unreachable reference: $($file.Name)" }
}
& (Join-Path $PSScriptRoot 'validate-local-markdown-links.ps1') -RepoRoot $repo -Paths @(
    'AGENTS.md', '.agents/skills/keel-development/SKILL.md', '.agents/skills/keel-development/references'
) -Label 'Keel development'

$facts = Get-Content -Raw -LiteralPath $FactsFile | ConvertFrom-Json
$files = @(git -C $repo -c core.quotePath=false ls-files --cached --others --exclude-standard)
if ($LASTEXITCODE) { throw 'Failed to inventory product sources' }
# 先确定文件所属的源码集，再判断是否为内嵌的示例路径。
$production = @($files | Where-Object {
    $_ -match '^(?:[^/]+/)+keel-[^/]+/src/main/' -and $_ -notmatch '/src/test/.*/keel-[^/]+/src/main/' -and
        (Test-Path -LiteralPath (Join-Path $repo $_) -PathType Leaf)
})
if (-not $production) { throw 'No product source sets found' }
$impact = Get-KeelImpact -ChangedPaths $production -Facts $facts
foreach ($path in $production) {
    if (-not $impact.Matched[$path].Seeds.Count) { throw "No capability owner: $path" }
}
$unknown = 'new/keel-unassigned/src/main/kotlin/Example.kt'
try {
    $null = Get-KeelImpact -ChangedPaths @($unknown) -Facts $facts
    throw 'Production coverage accepted an unknown owner'
} catch {
    if (-not $_.Exception.Message.Contains("Unclassified production paths: $unknown")) { throw }
}
$changes = @(Get-ChangedPaths -Lines @("R100`truntime/keel-old/A.kt`tmodel/keel-new/B.kt", "C100`tmodel/keel-new/B.kt`tanalyzer/keel-other/C.kt"))
$cross = Get-KeelImpact -ChangedPaths $changes -Facts $facts
if (($cross.Direct -join ',') -ne 'surface.analyzer,surface.generator,surface.runtime' -or
    'projection.agent-facts' -notin $cross.Review -or 'projection.skill' -notin $cross.Review) {
    throw "Incomplete rename/copy impact: $($cross | ConvertTo-Json -Depth 5)"
}
Write-Host "OK: $($routes.Count) routes; $($production.Count) production paths with owners; unknown, rename and copy cases verified."
if ($Lean) {
    & (Join-Path $PSScriptRoot 'test-propagation-proof.ps1') -FactsFile $FactsFile -Lean $Lean
    if ($LASTEXITCODE) { throw 'Lean impact checks failed' }
} else {
    Write-Host 'Lean is not on PATH: exact-closure proof not run. Pass -Lean <executable> to check it.'
}
