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
    'AGENTS.md', '.agents/skills/keel-development/SKILL.md', '.agents/skills/keel-development/references',
    'docs/keel/keel-product-family-positioning.md', 'docs/keel/keel-regeneration-design.md'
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
# 历史页面不是当前用法，但移出公开目录时旧路径仍要触发公开文档审查。
$previous = 'docs/public/concepts/index.md'
$archived = 'docs/history/public/concepts/index.md'
$governance = @(
    $archived, 'docs/keel/keel-product-family-positioning.md', 'docs/reviews/previous.md',
    'skill/scripts/checks/structure-and-routing.ps1', '.codex/rules/comet-workflow-guard.md', '.comet/config.yaml'
)
$internal = Get-KeelImpact -ChangedPaths ($governance + '.gitattributes') -Facts $facts
foreach ($path in $governance) {
    if ($internal.Matched[$path].Classification -ne 'governance') { throw "未识别的治理文件：$path" }
}
if (($internal.Direct -join ',') -ne 'internal.governance' -or $internal.Relations.Count -or $internal.Matched['.gitattributes'].Classification -ne 'support') {
    throw '治理文件与检出设置不应直接修改产品能力'
}
$moved = Get-KeelImpact -ChangedPaths @(Get-ChangedPaths -Lines @("R096`t$previous`t$archived")) -Facts $facts
if (($moved.Direct -join ',') -ne 'internal.governance,projection.public-docs') { throw "Missing public documentation review: $previous" }
$unknown = 'new/keel-unassigned/src/main/kotlin/Example.kt'
try {
    $null = Get-KeelImpact -ChangedPaths @($unknown) -Facts $facts
    throw 'Production coverage accepted an unknown owner'
} catch {
    if (-not $_.Exception.Message.Contains("Unclassified production paths: $unknown")) { throw }
}
$changes = @(Get-ChangedPaths -Lines @("R100`truntime/keel-old/A.kt`tmodel/keel-new/B.kt", "C100`tmodel/keel-new/B.kt`tanalyzer/keel-other/C.kt"))
$cross = Get-KeelImpact -ChangedPaths $changes -Facts $facts
$model = $cross.Relations | Where-Object Source -eq 'Model'
if (($cross.Direct -join ',') -ne 'surface.analyzer,surface.model,surface.runtime' -or
    'AgentFacts' -notin $model.Consumers -or 'Skill' -notin $model.Consumers -or 'Analyzer' -notin $model.Consumers) {
    throw "Incomplete rename/copy impact: $($cross | ConvertTo-Json -Depth 5)"
}
Write-Host "OK: $($routes.Count) routes; $($production.Count) production paths with owners; unknown, rename and copy cases verified."
if ($Lean) {
    & (Join-Path $PSScriptRoot 'test-propagation-proof.ps1') -FactsFile $FactsFile -Lean $Lean
    if ($LASTEXITCODE) { throw 'Lean impact checks failed' }
} else {
    Write-Host 'Lean is not on PATH: exact-closure proof not run. Pass -Lean <executable> to check it.'
}
